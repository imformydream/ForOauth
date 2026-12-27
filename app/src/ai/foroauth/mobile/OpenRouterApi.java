package ai.foroauth.mobile;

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
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import ai.foroauth.mobile.AppModels.ChatMessage;
import ai.foroauth.mobile.AppModels.ModelInfo;

/** OpenRouter: official public-client OAuth PKCE (issues a user-controlled key) plus optional normal API key login. */
public final class OpenRouterApi {
    public static final String ORIGIN = "https://openrouter.ai";
    public static final String API = ORIGIN + "/api/v1";
    private OpenRouterApi() {}

    public static final class Pending {
        public String verifier, state, url;
        public int port;
        public ServerSocket server;
        volatile boolean closed;
    }
    public interface Listener { void onCode(String code); void onError(String message); }

    public static Pending startOAuth() throws Exception {
        byte[] rnd = new byte[32]; new SecureRandom().nextBytes(rnd);
        String verifier = Base64.encodeToString(rnd, Base64.URL_SAFE | Base64.NO_WRAP | Base64.NO_PADDING);
        byte[] st = new byte[16]; new SecureRandom().nextBytes(st);
        Pending p = new Pending();
        p.verifier = verifier;
        p.state = Base64.encodeToString(st, Base64.URL_SAFE | Base64.NO_WRAP | Base64.NO_PADDING);
        String challenge = Base64.encodeToString(MessageDigest.getInstance("SHA-256").digest(verifier.getBytes(StandardCharsets.US_ASCII)), Base64.URL_SAFE | Base64.NO_WRAP | Base64.NO_PADDING);
        p.server = new ServerSocket(); p.server.setReuseAddress(true);
        p.server.bind(new InetSocketAddress(InetAddress.getByName("127.0.0.1"), 0), 8);
        p.port = p.server.getLocalPort();
        String callback = "http://127.0.0.1:" + p.port + "/callback";
        p.url = ORIGIN + "/auth?" + "callback_url=" + URLEncoder.encode(callback, "UTF-8")
                + "&code_challenge=" + URLEncoder.encode(challenge, "UTF-8") + "&code_challenge_method=S256";
        return p;
    }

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
                        String line = br.readLine();
                        String[] bits = line == null ? new String[0] : line.split(" ");
                        String target = bits.length > 1 ? bits[1] : "/";
                        android.net.Uri u = android.net.Uri.parse(target);
                        OutputStream out = s.getOutputStream();
                        if ("/callback".equals(u.getPath())) {
                            String code = u.getQueryParameter("code");
                            String err = u.getQueryParameter("error_description");
                            if (err == null) err = u.getQueryParameter("error");
                            String body;
                            if (code != null && !code.trim().isEmpty()) {
                                p.closed = true;
                                body = "<!doctype html><meta name=viewport content='width=device-width,initial-scale=1'><body style='font-family:sans-serif;background:#f3eaff;color:#312a45;padding:40px;text-align:center'><h2>OpenRouter 연결 승인 완료</h2><p>ForOauth 앱으로 돌아가면 자동으로 연결이 끝납니다.</p></body>";
                                byte[] b = body.getBytes(StandardCharsets.UTF_8);
                                out.write(("HTTP/1.1 200 OK\r\nContent-Type: text/html; charset=utf-8\r\nContent-Length: " + b.length + "\r\nConnection: close\r\n\r\n").getBytes(StandardCharsets.ISO_8859_1));
                                out.write(b); out.flush();
                                listener.onCode(code.trim()); p.closed = true;
                                try { p.server.close(); } catch (Exception ignored) {}
                                return;
                            }
                            body = "<!doctype html><meta name=viewport content='width=device-width,initial-scale=1'><body style='font-family:sans-serif;padding:40px'>OpenRouter 승인이 취소되었습니다. 앱으로 돌아가세요.</body>";
                            byte[] b = body.getBytes(StandardCharsets.UTF_8);
                            out.write(("HTTP/1.1 400 Bad Request\r\nContent-Type: text/html; charset=utf-8\r\nContent-Length: " + b.length + "\r\nConnection: close\r\n\r\n").getBytes(StandardCharsets.ISO_8859_1));
                            out.write(b); out.flush();
                            listener.onError(err == null ? "OpenRouter 승인이 취소되었습니다." : err);
                            p.closed = true;
                            return;
                        }
                        out.write("HTTP/1.1 404 Not Found\r\nContent-Length: 0\r\nConnection: close\r\n\r\n".getBytes(StandardCharsets.ISO_8859_1)); out.flush();
                    } finally { try { s.close(); } catch (Exception ignored) {} }
                }
                if (!p.closed) listener.onError("OpenRouter 승인 시간이 초과되었습니다.");
            } catch (Exception e) { if (!p.closed) listener.onError("OpenRouter 콜백을 받지 못했습니다."); }
            finally { try { p.server.close(); } catch (Exception ignored) {} }
        }}, "foroauth-openrouter-oauth");
        t.setDaemon(true); t.start();
    }

    public static void cancel(Pending p) { if (p == null) return; p.closed = true; try { p.server.close(); } catch (Exception ignored) {} }

    public static String exchangeCode(String code, String verifier) throws Exception {
        JSONObject body = new JSONObject();
        body.put("code", code); body.put("code_verifier", verifier); body.put("code_challenge_method", "S256");
        Map<String,String> h = new LinkedHashMap<>();
        h.put("Content-Type", "application/json"); h.put("Accept", "application/json");
        Http.Response r = Http.post(API + "/auth/keys", h, body.toString(), 30000);
        if (!r.ok()) throw Http.error(r, "OpenRouter OAuth 키 교환에 실패했습니다");
        String key = r.json().optString("key", "").trim();
        if (key.isEmpty()) throw new ApiException("OpenRouter가 키를 반환하지 않았습니다.", r.code, "invalid_key_exchange");
        return key;
    }

    public static void verifyKey(String key) throws Exception {
        Map<String,String> h = auth(key);
        h.put("Accept", "application/json");
        Http.Response r = Http.get(API + "/key", h, 20000);
        if (!r.ok()) throw Http.error(r, "OpenRouter 키를 확인하지 못했습니다");
    }

    private static Map<String,String> auth(String key) {
        Map<String,String> h = new LinkedHashMap<>();
        h.put("Authorization", "Bearer " + key);
        h.put("HTTP-Referer", "https://github.com/imformydream/ForOauth");
        h.put("X-Title", "ModuuiAI");
        return h;
    }

    public static List<ModelInfo> fetchModels(String key) throws Exception {
        Map<String,String> h = auth(key); h.put("Accept", "application/json");
        Http.Response r = Http.get(API + "/models", h, 45000);
        if (!r.ok()) throw Http.error(r, "OpenRouter 모델 목록을 불러오지 못했습니다");
        JSONArray data = r.json().optJSONArray("data");
        List<ModelInfo> out = new ArrayList<>();
        if (data == null) return out;
        for (int i = 0; i < data.length(); i++) {
            JSONObject o = data.optJSONObject(i); if (o == null) continue;
            String id = o.optString("id", ""); if (id.isEmpty()) continue;
            ModelInfo m = new ModelInfo(); m.id = id; m.name = o.optString("name", id); m.provider = "openrouter"; m.protocol = "chat";
            m.contextWindow = o.optInt("context_length", 0);
            JSONObject top = o.optJSONObject("top_provider"); if (top != null) m.maxOutput = top.optInt("max_completion_tokens", 0);
            JSONObject arch = o.optJSONObject("architecture");
            if (arch != null) {
                JSONArray in = arch.optJSONArray("input_modalities");
                if (in != null) for (int j = 0; j < in.length(); j++) if ("image".equals(in.optString(j))) m.image = true;
                JSONArray outs = arch.optJSONArray("output_modalities");
                if (outs != null) {
                    boolean text = false; for (int j = 0; j < outs.length(); j++) if ("text".equals(outs.optString(j))) text = true;
                    if (!text) continue;
                }
            }
            JSONArray params = o.optJSONArray("supported_parameters");
            if (params != null) for (int j = 0; j < params.length(); j++) {
                String p = params.optString(j);
                if ("reasoning".equals(p) || "include_reasoning".equals(p) || "reasoning_effort".equals(p)) m.reasoning = true;
            }
            if (m.reasoning) { m.efforts.add("low"); m.efforts.add("medium"); m.efforts.add("high"); }
            out.add(m);
        }
        return out;
    }

    public static void streamChat(String key, String model, List<ChatMessage> history, String conversationId,
                                  String effort, StreamControl control, StreamControl.Sink sink) throws Exception {
        JSONObject body = new JSONObject();
        body.put("model", model); body.put("stream", true);
        JSONArray messages = new JSONArray();
        for (ChatMessage m : history) {
            if ("assistant".equals(m.role) && m.content.isEmpty()) continue;
            JSONObject o = ImagePayloads.openAiMessage(m);
            if ("assistant".equals(m.role) && m.reasoning != null && !m.reasoning.isEmpty()) o.put("reasoning", m.reasoning);
            messages.put(o);
        }
        body.put("messages", messages);
        if (effort != null && !effort.isEmpty() && !"auto".equals(effort)) {
            JSONObject reasoning = new JSONObject(); reasoning.put("effort", effort); body.put("reasoning", reasoning);
        }
        Map<String,String> h = auth(key); h.put("Content-Type", "application/json"); h.put("Accept", "text/event-stream");
        OpenAiSse.streamChat(API + "/chat/completions", h, body, control, sink);
    }
}
