package ai.coralcode.mobile;

import android.util.Base64;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.net.SocketTimeoutException;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.math.BigInteger;
import java.security.KeyFactory;
import java.security.PublicKey;
import java.security.Signature;
import java.security.spec.RSAPublicKeySpec;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

/** OpenAI official Sign in with ChatGPT token-sharing flow: dynamic user-owned agent client + PKCE. */
public final class ChatGptOAuth {
    private static final String ISSUER = "https://auth.openai.com";
    private static final String RESOURCE = "https://api.openai.com/v1";
    private static final String TOKEN_SHARING_SCOPE = "chatgpt.tokens.use.direct";
    private ChatGptOAuth() {}

    public static final class Pending {
        public String verifier, state, nonce, hostId, redirectUri, url;
        public ServerSocket server; volatile boolean closed;
    }
    public interface Listener { void onCode(String code, String clientId); void onError(String message); }
    public static final class Tokens {
        public String accessToken, refreshToken, clientId; public long expiresAt;
    }

    public static Pending start() throws Exception {
        byte[] r = new byte[32]; new SecureRandom().nextBytes(r);
        String verifier = Base64.encodeToString(r, Base64.URL_SAFE | Base64.NO_WRAP | Base64.NO_PADDING);
        byte[] st = new byte[16]; new SecureRandom().nextBytes(st); byte[] no = new byte[16]; new SecureRandom().nextBytes(no);
        Pending p = new Pending(); p.verifier = verifier; p.state = b64(st); p.nonce = b64(no); p.hostId = "urn:uuid:" + UUID.randomUUID();
        String challenge = b64(MessageDigest.getInstance("SHA-256").digest(verifier.getBytes(StandardCharsets.US_ASCII)));
        p.server = new ServerSocket(); p.server.setReuseAddress(true); p.server.bind(new InetSocketAddress(InetAddress.getByName("127.0.0.1"), 0), 8);
        p.redirectUri = "http://127.0.0.1:" + p.server.getLocalPort() + "/auth/callback";
        p.url = ISSUER + "/api/accounts/authorize?" + "client_id=dynamic_agent_client&agent_name_hint=ModuuiAI&ext_agent_host_id=" + enc(p.hostId)
                + "&response_type=code&redirect_uri=" + enc(p.redirectUri)
                + "&scope=" + enc("openid profile email offline_access resource.invoke " + TOKEN_SHARING_SCOPE) + "&resource=" + enc(RESOURCE)
                + "&state=" + enc(p.state) + "&nonce=" + enc(p.nonce) + "&code_challenge_method=S256&code_challenge=" + enc(challenge);
        return p;
    }
    private static String b64(byte[] b) { return Base64.encodeToString(b, Base64.URL_SAFE | Base64.NO_WRAP | Base64.NO_PADDING); }
    private static String enc(String s) { try { return URLEncoder.encode(s, "UTF-8"); } catch (Exception e) { return s; } }
    public static void cancel(Pending p) { if (p == null) return; p.closed = true; try { p.server.close(); } catch (Exception ignored) {} }

    public static void listen(final Pending p, final Listener listener) {
        Thread t = new Thread(new Runnable() { @Override public void run() {
            long deadline = System.currentTimeMillis() + 600000L;
            try {
                p.server.setSoTimeout(1000);
                while (!p.closed && System.currentTimeMillis() < deadline) {
                    Socket s; try { s = p.server.accept(); } catch (SocketTimeoutException e) { continue; }
                    try {
                        s.setSoTimeout(4000);
                        BufferedReader br = new BufferedReader(new InputStreamReader(s.getInputStream(), StandardCharsets.ISO_8859_1));
                        String line = br.readLine(); String[] bits = line == null ? new String[0] : line.split(" "); android.net.Uri u = android.net.Uri.parse(bits.length > 1 ? bits[1] : "/"); OutputStream out = s.getOutputStream();
                        if ("/auth/callback".equals(u.getPath())) {
                            String code = u.getQueryParameter("code"), state = u.getQueryParameter("state"), cid = u.getQueryParameter("client_id");
                            String err = u.getQueryParameter("error_description"); if (err == null) err = u.getQueryParameter("error");
                            if (code != null && !code.trim().isEmpty() && p.state.equals(state)) {
                                p.closed = true; byte[] html = "<!doctype html><meta name=viewport content='width=device-width,initial-scale=1'><body style='font-family:sans-serif;background:#f3eaff;color:#312a45;padding:40px;text-align:center'><h2>ChatGPT 연결 승인 완료</h2><p>ForOauth 앱으로 돌아가면 연결이 끝납니다.</p></body>".getBytes(StandardCharsets.UTF_8);
                                out.write(("HTTP/1.1 200 OK\r\nContent-Type: text/html; charset=utf-8\r\nContent-Length: " + html.length + "\r\nConnection: close\r\n\r\n").getBytes(StandardCharsets.ISO_8859_1)); out.write(html); out.flush();
                                listener.onCode(code.trim(), cid == null ? "" : cid.trim()); p.closed = true; try { p.server.close(); } catch (Exception ignored) {} return;
                            }
                            byte[] html = "<!doctype html><meta name=viewport content='width=device-width,initial-scale=1'><body style='font-family:sans-serif;padding:40px'>ChatGPT 승인이 완료되지 않았습니다.</body>".getBytes(StandardCharsets.UTF_8);
                            out.write(("HTTP/1.1 400 Bad Request\r\nContent-Type: text/html; charset=utf-8\r\nContent-Length: " + html.length + "\r\nConnection: close\r\n\r\n").getBytes(StandardCharsets.ISO_8859_1)); out.write(html); out.flush();
                            listener.onError(err == null ? "ChatGPT 승인이 취소되었거나 state가 일치하지 않습니다." : err); p.closed = true; return;
                        }
                        out.write("HTTP/1.1 404 Not Found\r\nContent-Length: 0\r\nConnection: close\r\n\r\n".getBytes(StandardCharsets.ISO_8859_1)); out.flush();
                    } finally { try { s.close(); } catch (Exception ignored) {} }
                }
                if (!p.closed) listener.onError("ChatGPT 승인 시간이 초과되었습니다.");
            } catch (Exception e) { if (!p.closed) listener.onError("ChatGPT 콜백을 받지 못했습니다."); }
            finally { try { p.server.close(); } catch (Exception ignored) {} }
        }}, "coralcode-chatgpt-oauth"); t.setDaemon(true); t.start();
    }

    public static Tokens exchange(Pending p, String code, String returnedClientId) throws Exception {
        String clientId = returnedClientId == null || returnedClientId.trim().isEmpty() ? "" : returnedClientId.trim();
        if (clientId.isEmpty()) throw new ApiException("ChatGPT 로그인이 발급된 클라이언트 ID를 반환하지 않았습니다.", 0, "missing_client_id");
        Map<String,String> form = new LinkedHashMap<>();
        form.put("grant_type", "authorization_code"); form.put("client_id", clientId); form.put("code", code); form.put("code_verifier", p.verifier); form.put("redirect_uri", p.redirectUri); form.put("resource", RESOURCE);
        JSONObject o = postForm(form);
        String access = o.optString("access_token", ""), refresh = o.optString("refresh_token", ""), scope = o.optString("scope", "");
        if (access.isEmpty() || refresh.isEmpty()) throw new ApiException("ChatGPT가 올바른 토큰을 반환하지 않았습니다.", 0, "invalid_token_response");
        if (!scope.contains(TOKEN_SHARING_SCOPE)) throw new ApiException("ChatGPT 승인에 토큰 공유(chatgpt.tokens.use.direct)가 포함되지 않았습니다.", 0, "missing_token_sharing_scope");
        verifyIdToken(o.optString("id_token", ""), clientId, p.nonce);
        Tokens t = new Tokens(); t.accessToken = access; t.refreshToken = refresh; t.clientId = clientId; double exp = o.optDouble("expires_in", 3600); if (!(exp > 0) || Double.isNaN(exp)) exp = 3600; t.expiresAt = System.currentTimeMillis() + (long) (exp * 1000); return t;
    }

    public static Tokens refresh(String clientId, String refreshToken) throws Exception {
        Map<String,String> form = new LinkedHashMap<>(); form.put("grant_type", "refresh_token"); form.put("client_id", clientId); form.put("refresh_token", refreshToken); form.put("resource", RESOURCE);
        JSONObject o = postForm(form); String access = o.optString("access_token", ""); if (access.isEmpty()) throw new ApiException("ChatGPT 토큰 갱신 응답이 비었습니다.", 401, "invalid_token_response");
        Tokens t = new Tokens(); t.accessToken = access; t.refreshToken = o.optString("refresh_token", refreshToken); t.clientId = clientId; double exp = o.optDouble("expires_in", 3600); if (!(exp > 0) || Double.isNaN(exp)) exp = 3600; t.expiresAt = System.currentTimeMillis() + (long) (exp * 1000); return t;
    }

    private static JSONObject postForm(Map<String,String> form) throws Exception {
        StringBuilder b = new StringBuilder(); for (Map.Entry<String,String> e : form.entrySet()) { if (b.length() > 0) b.append('&'); b.append(enc(e.getKey())).append('=').append(enc(e.getValue() == null ? "" : e.getValue())); }
        Map<String,String> h = new LinkedHashMap<>(); h.put("Content-Type", "application/x-www-form-urlencoded"); h.put("Accept", "application/json");
        Http.Response r = Http.post(ISSUER + "/api/accounts/oauth/token", h, b.toString(), 30000); if (!r.ok()) throw Http.error(r, "ChatGPT OAuth 토큰 요청에 실패했습니다"); return r.json();
    }

    private static void verifyIdToken(String jwt, String clientId, String nonce) throws Exception {
        if (jwt == null || jwt.split("\\.").length != 3) throw new ApiException("ChatGPT ID 토큰이 없습니다.", 0, "invalid_id_token");
        String[] segments = jwt.split("\\.");
        // 1) Cryptographic signature verification against OpenAI's published JWKS (RS256 only).
        JSONObject header = new JSONObject(new String(Base64.decode(segments[0], Base64.URL_SAFE | Base64.NO_WRAP | Base64.NO_PADDING), StandardCharsets.UTF_8));
        if (!"RS256".equals(header.optString("alg", ""))) throw new ApiException("ChatGPT ID 토큰 서명 알고리즘이 RS256이 아닙니다.", 0, "invalid_id_token");
        String kid = header.optString("kid", "");
        Map<String,String> jh = new LinkedHashMap<>(); jh.put("Accept", "application/json");
        Http.Response jwksRes = Http.get(ISSUER + "/.well-known/jwks.json", jh, 20000);
        if (!jwksRes.ok()) throw new ApiException("OpenAI 서명 키(JWKS)를 가져오지 못했습니다.", jwksRes.code, "jwks_unavailable");
        JSONArray keys = jwksRes.json().optJSONArray("keys");
        JSONObject jwk = null;
        if (keys != null) for (int i = 0; i < keys.length(); i++) { JSONObject k = keys.optJSONObject(i); if (k != null && kid.equals(k.optString("kid", "")) && "RSA".equals(k.optString("kty", ""))) { jwk = k; break; } }
        if (jwk == null) throw new ApiException("ChatGPT ID 토큰에 해당하는 서명 키를 찾지 못했습니다.", 0, "invalid_id_token");
        BigInteger modulus = new BigInteger(1, Base64.decode(jwk.optString("n", ""), Base64.URL_SAFE | Base64.NO_WRAP | Base64.NO_PADDING));
        BigInteger exponent = new BigInteger(1, Base64.decode(jwk.optString("e", ""), Base64.URL_SAFE | Base64.NO_WRAP | Base64.NO_PADDING));
        PublicKey pub = KeyFactory.getInstance("RSA").generatePublic(new RSAPublicKeySpec(modulus, exponent));
        Signature verifier = Signature.getInstance("SHA256withRSA");
        verifier.initVerify(pub); verifier.update((segments[0] + "." + segments[1]).getBytes(StandardCharsets.US_ASCII));
        boolean valid;
        try { valid = verifier.verify(Base64.decode(segments[2], Base64.URL_SAFE | Base64.NO_WRAP | Base64.NO_PADDING)); } catch (Exception e) { valid = false; }
        if (!valid) throw new ApiException("ChatGPT ID 토큰 서명이 유효하지 않습니다.", 0, "invalid_id_token");
        // 2) Claims: issuer, audience, nonce, expiry.
        String payload = segments[1]; byte[] decoded = Base64.decode(payload, Base64.URL_SAFE | Base64.NO_WRAP | Base64.NO_PADDING); JSONObject c = new JSONObject(new String(decoded, StandardCharsets.UTF_8));
        String iss = c.optString("iss", ""); if (!iss.startsWith(ISSUER)) throw new ApiException("ChatGPT ID 토큰 issuer가 올바르지 않습니다.", 0, "invalid_id_token");
        boolean audOk = false; Object aud = c.opt("aud"); if (aud instanceof String) audOk = clientId.equals(aud); else if (aud instanceof JSONArray) { JSONArray a = (JSONArray) aud; for (int i = 0; i < a.length(); i++) if (clientId.equals(a.optString(i))) audOk = true; }
        if (!audOk) throw new ApiException("ChatGPT ID 토큰 audience가 이 클라이언트와 다릅니다.", 0, "invalid_id_token");
        if (!nonce.equals(c.optString("nonce", ""))) throw new ApiException("ChatGPT ID 토큰 nonce가 일치하지 않습니다.", 0, "invalid_id_token");
        if (c.optLong("exp", 0L) * 1000L <= System.currentTimeMillis()) throw new ApiException("ChatGPT ID 토큰이 만료되었습니다.", 0, "invalid_id_token");
    }
}
