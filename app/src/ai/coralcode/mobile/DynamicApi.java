package ai.coralcode.mobile;

import org.json.JSONArray;
import org.json.JSONObject;

import java.net.HttpURLConnection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import ai.coralcode.mobile.AppModels.ChatMessage;
import ai.coralcode.mobile.AppModels.ModelInfo;

/** Generic API-key transport for providers discovered live from models.dev: chat/completions, responses and messages. */
public final class DynamicApi {
    private DynamicApi() {}

    private static String normalized(String apiBase) { return apiBase.replaceAll("/+$", ""); }

    private static Map<String,String> headers(String apiKey, String protocol, boolean sse) {
        Map<String,String> h = new LinkedHashMap<>();
        if ("anthropic".equals(protocol)) {
            h.put("x-api-key", apiKey);
            h.put("anthropic-version", "2023-06-01");
        } else {
            h.put("Authorization", "Bearer " + apiKey);
        }
        h.put("Accept", sse ? "text/event-stream" : "application/json");
        if (sse) h.put("Content-Type", "application/json");
        return h;
    }

    public static void verifyKey(String apiBase, String apiKey, String protocol) throws Exception {
        String base = normalized(apiBase);
        String url = base.endsWith("/models") ? base : base + "/models";
        Http.Response r = Http.get(url, headers(apiKey, protocol, false), 25000);
        if (r.ok()) return;
        if (r.code == 401 || r.code == 403) throw Http.error(r, "제공자가 API 키를 거부했습니다");
        throw Http.error(r, "제공자 키 확인에 실패했습니다");
    }

    public static void streamChat(String apiBase, String apiKey, ModelInfo model, List<ChatMessage> history,
                                  String effort, StreamControl control, StreamControl.Sink sink) throws Exception {
        if ("responses".equals(model.protocol)) streamResponses(apiBase, apiKey, model, history, effort, control, sink);
        else if ("anthropic".equals(model.protocol)) streamAnthropic(apiBase, apiKey, model, history, effort, control, sink);
        else streamCompletions(apiBase, apiKey, model, history, effort, control, sink);
    }

    private static void streamCompletions(String apiBase, String apiKey, ModelInfo model, List<ChatMessage> history,
                                          String effort, StreamControl control, StreamControl.Sink sink) throws Exception {
        String base = normalized(apiBase);
        String url = base.endsWith("/chat/completions") ? base : (base.matches(".*/v\\d+$") ? base + "/chat/completions" : base + "/v1/chat/completions");
        JSONObject body = new JSONObject();
        body.put("model", model.id); body.put("stream", true);
        if (effort != null && !effort.isEmpty() && !"auto".equals(effort)) body.put("reasoning_effort", effort);
        JSONArray messages = new JSONArray();
        for (ChatMessage m : history) {
            if ("assistant".equals(m.role) && m.content.isEmpty()) continue;
            JSONObject o = ImagePayloads.openAiMessage(m);
            if ("assistant".equals(m.role) && m.reasoning != null && !m.reasoning.isEmpty()) o.put("reasoning_content", m.reasoning);
            messages.put(o);
        }
        body.put("messages", messages);
        OpenAiSse.streamChat(url, headers(apiKey, "chat", true), body, control, sink);
    }

    private static void streamResponses(final String apiBase, String apiKey, ModelInfo model, final List<ChatMessage> history,
                                        String effort, final StreamControl control, final StreamControl.Sink sink) throws Exception {
        String base = normalized(apiBase);
        String url = base.endsWith("/responses") ? base : base + "/responses";
        JSONObject body = new JSONObject();
        body.put("model", model.id); body.put("stream", true); body.put("store", false);
        int cap = model.maxOutput > 0 ? Math.min(model.maxOutput, 32768) : 16384;
        body.put("max_output_tokens", Math.max(1024, cap));
        if (effort != null && !effort.isEmpty() && !"auto".equals(effort)) { JSONObject r = new JSONObject(); r.put("effort", effort); body.put("reasoning", r); }
        JSONArray input = new JSONArray();
        for (ChatMessage m : history) {
            if ("assistant".equals(m.role) && m.content.isEmpty()) continue;
            input.put(ImagePayloads.responsesMessage(m));
        }
        body.put("input", input);
        HttpURLConnection c = Sse.openPost(url, headers(apiKey, "responses", true), body.toString(), control, "Responses 스트림");
        final boolean[] emitted = {false};
        try {
            Sse.consume(c.getInputStream(), control, new Sse.Handler() { @Override public boolean onData(String data) throws Exception {
                String trimmed = data.trim(); if (trimmed.isEmpty() || "[DONE]".equals(trimmed)) return "[DONE]".equals(trimmed);
                JSONObject o; try { o = new JSONObject(trimmed); } catch (Exception e) { return false; }
                String type = o.optString("type", "");
                if ("response.output_text.delta".equals(type)) { String d = o.optString("delta", ""); if (!d.isEmpty()) { emitted[0] = true; sink.onDelta(d, false); } }
                else if (type.startsWith("response.reasoning") && type.endsWith(".delta")) { String d = o.optString("delta", ""); if (!d.isEmpty()) { emitted[0] = true; sink.onDelta(d, true); } }
                else if ("response.failed".equals(type)) { JSONObject resp = o.optJSONObject("response"); JSONObject err = resp == null ? null : resp.optJSONObject("error"); throw new ApiException(err == null ? "Responses 요청이 실패했습니다." : err.optString("message", err.toString()), 200, err == null ? "" : err.optString("code", "")); }
                else if ("error".equals(type)) { JSONObject err = o.optJSONObject("error"); throw new ApiException(err == null ? o.optString("message", "Responses 스트림 오류") : err.optString("message", err.toString()), 200, err == null ? "" : err.optString("code", "")); }
                else if ("response.completed".equals(type)) {
                    if (!emitted[0]) { JSONObject resp = o.optJSONObject("response"); JSONArray out = resp == null ? null : resp.optJSONArray("output"); if (out != null) for (int i = 0; i < out.length(); i++) { JSONObject item = out.optJSONObject(i); if (item == null) continue; JSONArray content = item.optJSONArray("content"); if (content == null) continue; for (int j = 0; j < content.length(); j++) { JSONObject part = content.optJSONObject(j); if (part != null && "output_text".equals(part.optString("type")) && !part.optString("text").isEmpty()) { sink.onDelta(part.optString("text"), false); emitted[0] = true; } } } }
                    return true;
                }
                return false;
            }});
        } finally { control.clear(); c.disconnect(); }
    }

    private static void streamAnthropic(String apiBase, String apiKey, ModelInfo model, List<ChatMessage> history,
                                        String effort, StreamControl control, final StreamControl.Sink sink) throws Exception {
        String base = normalized(apiBase);
        String url = base.endsWith("/messages") ? base : base + "/messages";
        JSONObject body = new JSONObject();
        body.put("model", model.id); body.put("stream", true);
        int cap = model.maxOutput > 0 ? Math.min(model.maxOutput, 32768) : 16384;
        body.put("max_tokens", Math.max(1024, cap));
        if (effort != null && !effort.isEmpty() && !"auto".equals(effort)) {
            JSONObject thinking = new JSONObject();
            if ("none".equals(effort)) { thinking.put("type", "disabled"); body.put("thinking", thinking); }
            else {
                // Official Anthropic models use adaptive thinking; other Messages-compatible gateways may ignore or implement it.
                thinking.put("type", "adaptive"); body.put("thinking", thinking);
                JSONObject oc = new JSONObject(); oc.put("effort", effort); body.put("output_config", oc);
            }
        }
        JSONArray messages = new JSONArray();
        for (ChatMessage m : history) {
            if ("assistant".equals(m.role) && m.content.isEmpty()) continue;
            messages.put(ImagePayloads.anthropicMessage(m));
        }
        body.put("messages", messages);
        HttpURLConnection c = Sse.openPost(url, headers(apiKey, "anthropic", true), body.toString(), control, "Messages 스트림");
        try {
            Sse.consume(c.getInputStream(), control, new Sse.Handler() { @Override public boolean onData(String data) throws Exception {
                String trimmed = data.trim(); if (trimmed.isEmpty()) return false;
                JSONObject o; try { o = new JSONObject(trimmed); } catch (Exception e) { return false; }
                String type = o.optString("type", "");
                if ("content_block_delta".equals(type)) {
                    JSONObject d = o.optJSONObject("delta");
                    if (d != null) { String dt = d.optString("type", ""); if ("text_delta".equals(dt)) { String t = d.optString("text", ""); if (!t.isEmpty()) sink.onDelta(t, false); } else if ("thinking_delta".equals(dt)) { String t = d.optString("thinking", ""); if (!t.isEmpty()) sink.onDelta(t, true); } }
                } else if ("content_block_start".equals(type)) {
                    JSONObject b = o.optJSONObject("content_block");
                    if (b != null) { String bt = b.optString("type", ""); if ("text".equals(bt) && !b.optString("text", "").isEmpty()) sink.onDelta(b.optString("text", ""), false); if ("thinking".equals(bt) && !b.optString("thinking", "").isEmpty()) sink.onDelta(b.optString("thinking", ""), true); }
                } else if ("error".equals(type)) { JSONObject err = o.optJSONObject("error"); throw new ApiException(err == null ? "Anthropic 스트림 오류" : err.optString("message", err.toString()), 200, err == null ? "" : err.optString("type", "")); }
                else if ("message_stop".equals(type)) return true;
                return false;
            }});
        } finally { control.clear(); c.disconnect(); }
    }
}
