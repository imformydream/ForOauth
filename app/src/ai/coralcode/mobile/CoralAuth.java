package ai.coralcode.mobile;

import android.net.Uri;
import android.util.Base64;

import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.math.BigInteger;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.net.SocketException;
import java.net.SocketTimeoutException;
import java.nio.charset.StandardCharsets;
import java.security.KeyFactory;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.MessageDigest;
import java.security.PrivateKey;
import java.security.PublicKey;
import java.security.SecureRandom;
import java.security.spec.ECGenParameterSpec;
import java.security.spec.ECParameterSpec;
import java.security.spec.ECPoint;
import java.security.spec.ECPublicKeySpec;
import java.util.Arrays;

import javax.crypto.Cipher;
import javax.crypto.KeyAgreement;
import javax.crypto.Mac;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;

/**
 * CoralBricks browser approval.
 *
 * This mirrors the official coralbricks CLI handoff: a one-off P-256 key pair
 * is created on the phone. The signed-in console seals a newly minted,
 * device-scoped key to that public key (ECDH -> HKDF-SHA256 -> AES-256-GCM)
 * and redirects the browser to a loopback listener owned by this app. The
 * sealed blob can therefore be opened only here. No key is ever typed by the
 * user or embedded in the APK.
 */
public final class CoralAuth {
    public static final String CONSOLE_ROOT = "https://www.coralbricks.ai";
    private static final String HKDF_INFO = "coralbricks-cli-login/v1";
    private static final String CROCKFORD = "0123456789ABCDEFGHJKMNPQRSTVWXYZ";
    private static final long LOGIN_TIMEOUT_MS = 10L * 60L * 1000L;

    private CoralAuth() {}

    public interface Listener {
        void onCode(String sealedCode);
        void onError(String message);
    }

    public static final class Handoff {
        public final PrivateKey privateKey;
        public final PublicKey publicKey;
        public final byte[] rawPublicKey;
        public final String state;
        public final String checkCode;
        public final String loginUrl;
        public final int port;
        private final ServerSocket server;
        private volatile boolean closed;
        private volatile boolean delivered;

        Handoff(PrivateKey privateKey, PublicKey publicKey, byte[] rawPublicKey, String state,
                String checkCode, String loginUrl, int port, ServerSocket server) {
            this.privateKey = privateKey;
            this.publicKey = publicKey;
            this.rawPublicKey = rawPublicKey;
            this.state = state;
            this.checkCode = checkCode;
            this.loginUrl = loginUrl;
            this.port = port;
            this.server = server;
        }

        public void close() {
            closed = true;
            try {
                server.close();
            } catch (Exception ignored) {}
        }
    }

    public static Handoff create(String deviceName) throws Exception {
        KeyPairGenerator generator = KeyPairGenerator.getInstance("EC");
        generator.initialize(new ECGenParameterSpec("secp256r1"), new SecureRandom());
        KeyPair pair = generator.generateKeyPair();
        byte[] raw = uncompressed(((java.security.interfaces.ECPublicKey) pair.getPublic()));
        String pk = Base64.encodeToString(raw, Base64.URL_SAFE | Base64.NO_WRAP | Base64.NO_PADDING);

        byte[] stateBytes = new byte[16];
        new SecureRandom().nextBytes(stateBytes);
        String state = Base64.encodeToString(stateBytes, Base64.URL_SAFE | Base64.NO_WRAP | Base64.NO_PADDING);
        String checkCode = checkCodeFor(raw);

        ServerSocket server = new ServerSocket();
        server.setReuseAddress(true);
        server.bind(new InetSocketAddress(InetAddress.getByName("127.0.0.1"), 0), 8);
        int port = server.getLocalPort();
        String safeName = deviceName == null || deviceName.trim().isEmpty() ? "ForOauth Android" : deviceName.trim();
        Uri url = Uri.parse(CONSOLE_ROOT + "/cli/login").buildUpon()
                .appendQueryParameter("pk", pk)
                .appendQueryParameter("state", state)
                .appendQueryParameter("name", safeName)
                .appendQueryParameter("port", String.valueOf(port))
                .build();
        return new Handoff(pair.getPrivate(), pair.getPublic(), raw, state, checkCode, url.toString(), port, server);
    }

    public static String checkCodeFor(byte[] rawPublicKey) throws Exception {
        byte[] digest = MessageDigest.getInstance("SHA-256").digest(rawPublicKey);
        StringBuilder out = new StringBuilder(9);
        int bitPos = 0;
        for (int k = 0; k < 8; k++) {
            int value = 0;
            for (int j = 0; j < 5; j++) {
                int bit = (digest[bitPos >> 3] >> (7 - (bitPos & 7))) & 1;
                value = (value << 1) | bit;
                bitPos++;
            }
            if (k == 4) out.append('-');
            out.append(CROCKFORD.charAt(value));
        }
        return out.toString();
    }

    static byte[] uncompressed(java.security.interfaces.ECPublicKey key) {
        byte[] out = new byte[65];
        out[0] = 0x04;
        copyUnsigned(key.getW().getAffineX(), out, 1, 32);
        copyUnsigned(key.getW().getAffineY(), out, 33, 32);
        return out;
    }

    private static void copyUnsigned(BigInteger n, byte[] target, int offset, int length) {
        byte[] raw = n.toByteArray();
        int src = raw.length > length ? raw.length - length : 0;
        int count = Math.min(raw.length, length);
        System.arraycopy(raw, src, target, offset + (length - count), count);
    }

    /** Starts the loopback callback listener; callbacks arrive on its background thread. */
    public static void listen(final Handoff handoff, final Listener listener) {
        Thread thread = new Thread(new Runnable() {
            @Override
            public void run() {
                final long deadline = System.currentTimeMillis() + LOGIN_TIMEOUT_MS;
                try {
                    handoff.server.setSoTimeout(1000);
                    while (!handoff.closed && !handoff.delivered) {
                        if (System.currentTimeMillis() > deadline) {
                            if (!handoff.closed) listener.onError("브라우저 승인 시간이 초과되었습니다. 다시 시도하세요.");
                            return;
                        }
                        Socket socket;
                        try {
                            socket = handoff.server.accept();
                        } catch (SocketTimeoutException timeout) {
                            continue;
                        } catch (SocketException closed) {
                            return;
                        }
                        handle(socket, handoff, listener);
                        if (handoff.delivered) return;
                    }
                } catch (Exception e) {
                    if (!handoff.closed) listener.onError("로컬 콜백을 받지 못했습니다. 다시 시도하세요.");
                } finally {
                    try {
                        handoff.server.close();
                    } catch (Exception ignored) {}
                }
            }
        }, "coralcode-coral-handoff");
        thread.setDaemon(true);
        thread.start();
    }

    private static void handle(Socket socket, Handoff handoff, Listener listener) {
        try {
            socket.setSoTimeout(5000);
            BufferedReader reader = new BufferedReader(new InputStreamReader(socket.getInputStream(), StandardCharsets.ISO_8859_1));
            String requestLine = reader.readLine();
            if (requestLine == null) return;
            String[] pieces = requestLine.split(" ");
            if (pieces.length < 2) return;
            Uri target = Uri.parse(pieces[1]);
            String path = target.getPath();
            String state = target.getQueryParameter("state");
            String code = target.getQueryParameter("code");
            OutputStream out = socket.getOutputStream();
            if ("/callback".equals(path) && handoff.state.equals(state) && code != null && !code.trim().isEmpty()) {
                String location = CONSOLE_ROOT + "/cli/login?connected=1&state=" + Uri.encode(handoff.state);
                String response = "HTTP/1.1 302 Found\r\nLocation: " + location
                        + "\r\nCache-Control: no-store\r\nContent-Length: 0\r\nConnection: close\r\n\r\n";
                out.write(response.getBytes(StandardCharsets.ISO_8859_1));
                out.flush();
                handoff.delivered = true;
                handoff.closed = true;
                listener.onCode(code.trim());
                try {
                    handoff.server.close();
                } catch (Exception ignored) {}
            } else {
                String response = "HTTP/1.1 404 Not Found\r\nContent-Length: 0\r\nConnection: close\r\n\r\n";
                out.write(response.getBytes(StandardCharsets.ISO_8859_1));
                out.flush();
            }
        } catch (Exception ignored) {
        } finally {
            try {
                socket.close();
            } catch (Exception ignored) {}
        }
    }

    /** Opens a sealed browser handoff and returns the device-scoped CoralBricks key. */
    public static String openSealed(Handoff handoff, String sealedCode) throws Exception {
        if (sealedCode == null) throw new IllegalArgumentException("빈 코드입니다.");
        String cleaned = sealedCode.replaceAll("\\s+", "");
        if (cleaned.isEmpty()) throw new IllegalArgumentException("빈 코드입니다.");
        byte[] blob;
        try {
            blob = Base64.decode(cleaned, Base64.URL_SAFE | Base64.NO_WRAP | Base64.NO_PADDING);
        } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException("코드 형식이 올바르지 않습니다.");
        }
        if (blob.length < 65 + 12 + 16 + 1) throw new IllegalArgumentException("코드가 잘렸거나 올바르지 않습니다.");
        byte[] peerRaw = Arrays.copyOfRange(blob, 0, 65);
        if (peerRaw[0] != 0x04) throw new IllegalArgumentException("코드의 공개 키 형식이 올바르지 않습니다.");
        byte[] iv = Arrays.copyOfRange(blob, 65, 77);
        byte[] cipherWithTag = Arrays.copyOfRange(blob, 77, blob.length);

        byte[] secret = null;
        byte[] prk = null;
        byte[] okm = null;
        try {
            BigInteger x = new BigInteger(1, Arrays.copyOfRange(peerRaw, 1, 33));
            BigInteger y = new BigInteger(1, Arrays.copyOfRange(peerRaw, 33, 65));
            ECParameterSpec params = ((java.security.interfaces.ECPublicKey) handoff.publicKey).getParams();
            PublicKey peer = KeyFactory.getInstance("EC").generatePublic(new ECPublicKeySpec(new ECPoint(x, y), params));

            KeyAgreement agreement = KeyAgreement.getInstance("ECDH");
            agreement.init(handoff.privateKey);
            agreement.doPhase(peer, true);
            secret = agreement.generateSecret();

            Mac extract = Mac.getInstance("HmacSHA256");
            extract.init(new SecretKeySpec(handoff.state.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            prk = extract.doFinal(secret);

            Mac expand = Mac.getInstance("HmacSHA256");
            expand.init(new SecretKeySpec(prk, "HmacSHA256"));
            expand.update(HKDF_INFO.getBytes(StandardCharsets.UTF_8));
            expand.update((byte) 0x01);
            byte[] expanded = expand.doFinal();
            okm = Arrays.copyOf(expanded, 32);
            Arrays.fill(expanded, (byte) 0);

            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.DECRYPT_MODE, new SecretKeySpec(okm, "AES"), new GCMParameterSpec(128, iv));
            byte[] plain = cipher.doFinal(cipherWithTag);
            try {
                JSONObject payload = new JSONObject(new String(plain, StandardCharsets.UTF_8));
                String apiKey = payload.optString("apiKey", "").trim();
                if (apiKey.isEmpty()) throw new IllegalArgumentException("브라우저가 빈 키를 보냈습니다.");
                return apiKey;
            } finally {
                Arrays.fill(plain, (byte) 0);
            }
        } catch (IllegalArgumentException e) {
            throw e;
        } catch (Exception e) {
            throw new IllegalArgumentException("이 기기로 발급된 코드가 아닙니다. CoralBricks 로그인을 다시 시도하세요.", e);
        } finally {
            if (secret != null) Arrays.fill(secret, (byte) 0);
            if (prk != null) Arrays.fill(prk, (byte) 0);
            if (okm != null) Arrays.fill(okm, (byte) 0);
        }
    }
}
