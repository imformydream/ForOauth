package ai.coralcode.mobile;

import android.util.Base64;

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
import java.util.LinkedHashMap;
import java.util.Map;

/** Official Sign in with Poe: OAuth 2.0 authorization code + mandatory PKCE S256, returns a Poe API key. */
public final class PoeOAuth {
    private static final String AUTH = "https://poe.com/oauth/authorize";
    private static final String TOKEN = "https://api.poe.com/token";
    private PoeOAuth() {}

    public static final class Pending {
        public String clientId, verifier, state, redirectUri, url;
        public ServerSocket server;
        volatile boolean closed;
    }
    public interface Listener { void onCode(String code); void onError(String message); }
    public static final class Token { public String apiKey; public long expiresAt; }

    public static Pending start(String clientId) throws Exception {
        String id = clientId == null ? "" : clientId.trim();
        if (id.isEmpty()) throw new IllegalArgumentException("Poe Client ID가 필요합니다.");
        byte[] r = new byte[32]; new SecureRandom().nextBytes(r);
        String verifier = Base64.encodeToString(r, Base64.URL_SAFE | Base64.NO_WRAP | Base64.NO_PADDING);
        byte[] st = new byte[16]; new SecureRandom().nextBytes(st);
        String challenge = Base64.encodeToString(MessageDigest.getInstance("SHA-256").digest(verifier.getBytes(StandardCharsets.US_ASCII)), Base64.URL_SAFE | Base64.NO_WRAP | Base64.NO_PADDING);
        Pending p = new Pending(); p.clientId = id; p.verifier = verifier; p.state = Base64.encodeToString(st, Base64.URL_SAFE | Base64.NO_WRAP | Base64.NO_PADDING);
        p.server = new ServerSocket(); p.server.setReuseAddress(true); p.server.bind(new InetSocketAddress(InetAddress.getByName("127.0.0.1"), 0), 8);
        p.redirectUri = "http://127.0.0.1:" + p.server.getLocalPort() + "/callback";
        p.url = AUTH + "?client_id=" + URLEncoder.encode(id, "UTF-8") + "&redirect_uri=" + URLEncoder.encode(p.redirectUri, "UTF-8")
                + "&response_type=code&scope=" + URLEncoder.encode("apikey:create", "UTF-8") + "&code_challenge=" + URLEncoder.encode(challenge, "UTF-8")
                + "&code_challenge_method=S256&state=" + URLEncoder.encode(p.state, "UTF-8");
        return p;
    }

    public static void cancel(Pending p) { if (p == null) return; p.closed = true; try { p.server.close(); } catch (Exception ignored) {} }

    public static void listen(final Pending p, final Listener listener) {
        Thread t = new Thread(new Runnable() { @Override public void run() {
            long deadline = System.currentTimeMillis() + 600000L;
            try {
                p.server.setSoTimeout(1000);
                while (!p.closed && System.currentTimeMillis() < deadline) {
                    Socket s;
                    try { s = p.server.accept(); } catch (SocketTimeoutException e) { continue; }
                    try {
                        s.setSoTimeout(4000);
                        BufferedReader br = new BufferedReader(new InputStreamReader(s.getInputStream(), StandardCharsets.ISO_8859_1));
                        String line = br.readLine(); String[] bits = line == null ? new String[0] : line.split(" ");
                        android.net.Uri u = android.net.Uri.parse(bits.length > 1 ? bits[1] : "/");
                        OutputStream out = s.getOutputStream();
                        if ("/callback".equals(u.getPath())) {
                            String code = u.getQueryParameter("code"); String state = u.getQueryParameter("state");
                            String err = u.getQueryParameter("error_description"); if (err == null) err = u.getQueryParameter("error");
                            String body;
                            if (code != null && !code.trim().isEmpty() && p.state.equals(state)) {
                                p.closed = true;
                                body = "<!doctype html><meta name=viewport content='width=device-width,initial-scale=1'><body style='font-family:sans-serif;background:#f3eaff;color:#312a45;padding:40px;text-align:center'><h2>Poe 연결 승인 완료</h2><p>ForOauth 앱으로 돌아가면 연결이 끝납니다.</p></body>";
                                byte[] b = body.getBytes(StandardCharsets.UTF_8);
                                out.write(("HTTP/1.1 200 OK\r\nContent-Type: text/html; charset=utf-8\r\nContent-Length: " + b.length + "\r\nConnection: close\r\n\r\n").getBytes(StandardCharsets.ISO_8859_1)); out.write(b); out.flush();
                                listener.onCode(code.trim()); p.closed = true; try { p.server.close(); } catch (Exception ignored) {} return;
                            }
                            body = "<!doctype html><meta name=viewport content='width=device-width,initial-scale=1'><body style='font-family:sans-serif;padding:40px'>Poe 승인이 완료되지 않았습니다. 앱으로 돌아가세요.</body>";
                            byte[] b = body.getBytes(StandardCharsets.UTF_8);
                            out.write(("HTTP/1.1 400 Bad Request\r\nContent-Type: text/html; charset=utf-8\r\nContent-Length: " + b.length + "\r\nConnection: close\r\n\r\n").getBytes(StandardCharsets.ISO_8859_1)); out.write(b); out.flush();
                            listener.onError(err == null ? "Poe 승인이 취소되었거나 state가 일치하지 않습니다." : err); p.closed = true; return;
                        }
                        out.write("HTTP/1.1 404 Not Found\r\nContent-Length: 0\r\nConnection: close\r\n\r\n".getBytes(StandardCharsets.ISO_8859_1)); out.flush();
                    } finally { try { s.close(); } catch (Exception ignored) {} }
                }
                if (!p.closed) listener.onError("Poe 승인 시간이 초과되었습니다.");
            } catch (Exception e) { if (!p.closed) listener.onError("Poe 콜백을 받지 못했습니다."); }
            finally { try { p.server.close(); } catch (Exception ignored) {} }
        }}, "coralcode-poe-oauth"); t.setDaemon(true); t.start();
    }

    public static Token exchange(Pending p, String code) throws Exception {
        Map<String,String> form = new LinkedHashMap<>();
        form.put("grant_type", "authorization_code"); form.put("client_id", p.clientId); form.put("code", code); form.put("redirect_uri", p.redirectUri); form.put("code_verifier", p.verifier);
        StringBuilder b = new StringBuilder();
        for (Map.Entry<String,String> e : form.entrySet()) { if (b.length() > 0) b.append('&'); b.append(URLEncoder.encode(e.getKey(), "UTF-8")).append('=').append(URLEncoder.encode(e.getValue(), "UTF-8")); }
        Map<String,String> h = new LinkedHashMap<>(); h.put("Content-Type", "application/x-www-form-urlencoded"); h.put("Accept", "application/json");
        Http.Response r = Http.post(TOKEN, h, b.toString(), 30000);
        if (!r.ok()) throw Http.error(r, "Poe OAuth 키 교환에 실패했습니다");
        JSONObject o = r.json(); String key = o.optString("api_key", "").trim();
        if (key.isEmpty()) throw new ApiException("Poe가 API 키를 반환하지 않았습니다.", r.code, "invalid_key_exchange");
        Token t = new Token(); t.apiKey = key;
        Object exp = o.opt("api_key_expires_in");
        t.expiresAt = exp == null || exp == JSONObject.NULL ? 0L : System.currentTimeMillis() + o.optLong("api_key_expires_in", 0L) * 1000L;
        return t;
    }
}
