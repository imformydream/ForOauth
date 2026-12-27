package ai.foroauth.mobile;

import org.json.JSONArray;
import org.json.JSONObject;

import java.net.HttpURLConnection;
import java.util.Map;

/** OpenAI Chat Completions SSE parser shared by CoralBricks and OpenCode GO. */
public final class OpenAiSse {
    private OpenAiSse() {}

    public static void streamChat(String url, Map<String, String> headers, JSONObject requestBody,
                                  StreamControl control, StreamControl.Sink sink) throws Exception {
        HttpURLConnection connection = Sse.openJsonPost(url, headers, requestBody, control, "채팅 스트림");
        try {
            Sse.consume(connection.getInputStream(), control, new Sse.Handler() {
                @Override
                public boolean onData(String data) throws Exception {
                    String trimmed = data.trim();
                    if (trimmed.isEmpty()) return false;
                    if ("[DONE]".equals(trimmed)) return true;
                    JSONObject obj;
                    try {
                        obj = new JSONObject(trimmed);
                    } catch (Exception ignored) {
                        return false;
                    }
                    JSONObject error = obj.optJSONObject("error");
                    if (error != null) {
                        String message = error.optString("message", error.toString());
                        String code = error.optString("code", error.optString("type", ""));
                        throw new ApiException(message, 200, code);
                    }
                    JSONArray choices = obj.optJSONArray("choices");
                    if (choices == null || choices.length() == 0) return false;
                    JSONObject choice = choices.optJSONObject(0);
                    if (choice == null) return false;
                    JSONObject delta = choice.optJSONObject("delta");
                    if (delta == null) return false;
                    Object content = delta.opt("content");
                    if (content instanceof String && !((String) content).isEmpty()) {
                        sink.onDelta((String) content, false);
                    }
                    String reasoning = null;
                    Object r = delta.opt("reasoning_content");
                    if (r instanceof String) reasoning = (String) r;
                    if (reasoning == null) {
                        Object r2 = delta.opt("reasoning");
                        if (r2 instanceof String) reasoning = (String) r2;
                    }
                    if (reasoning != null && !reasoning.isEmpty()) sink.onDelta(reasoning, true);
                    JSONArray toolCalls = delta.optJSONArray("tool_calls");
                    if (toolCalls != null) for (int ti = 0; ti < toolCalls.length(); ti++) {
                        JSONObject tc = toolCalls.optJSONObject(ti); if (tc == null) continue;
                        int index = tc.optInt("index", ti); String id = tc.optString("id", ""); JSONObject fn = tc.optJSONObject("function"); String name = fn == null ? "" : fn.optString("name", ""); String arguments = fn == null ? "" : fn.optString("arguments", "");
                        sink.onToolCallDelta(index, id, name, arguments);
                    }
                    return false;
                }
            });
        } finally {
            control.clear();
            connection.disconnect();
        }
    }
}
