package ai.coralcode.mobile;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import ai.coralcode.mobile.AppModels.ChatMessage;
import ai.coralcode.mobile.AppModels.CoralQuota;
import ai.coralcode.mobile.AppModels.ModelInfo;

/** CoralBricks inference gateway calls authenticated by the browser-issued device key. */
public final class CoralApi {
    public static final String BASE = "https://inference.coralbricks.ai/v1";
    private CoralApi() {}

    public static List<ModelInfo> fetchModels(String apiKey) throws Exception {
        Map<String, String> headers = new LinkedHashMap<>();
        headers.put("Authorization", "Bearer " + apiKey);
        headers.put("Accept", "application/json");
        Http.Response response = Http.get(BASE + "/models", headers, 30000);
        if (!response.ok()) throw Http.error(response, "CoralBricks 모델 목록을 읽지 못했습니다");
        JSONObject root = response.json();
        JSONArray data = root.optJSONArray("data");
        List<ModelInfo> models = new ArrayList<>();
        if (data == null) return models;
        for (int i = 0; i < data.length(); i++) {
            JSONObject o = data.optJSONObject(i);
            if (o == null) continue;
            boolean chat;
            if (o.has("supports_chat")) {
                chat = o.optBoolean("supports_chat", false);
            } else {
                chat = "chat".equals(o.optString("type", ""))
                        || (o.optJSONArray("endpoints") != null && o.optJSONArray("endpoints").toString().contains("chat/completions"));
            }
            if (!chat || o.optBoolean("supports_audio_output", false)) continue;
            String id = o.optString("id", "");
            if (id.startsWith("coralbricks/")) id = id.substring("coralbricks/".length());
            if (id.isEmpty()) continue;
            ModelInfo m = new ModelInfo();
            m.id = id;
            String providedName = o.optString("name", "").trim();
            m.name = providedName.isEmpty() ? prettyName(id) : providedName;
            m.provider = "coral";
            m.protocol = "chat";
            m.contextWindow = o.optInt("context_length", o.optInt("context_window", 0));
            m.maxOutput = o.optInt("max_output_tokens", o.optInt("max_tokens", 0));
            m.reasoning = o.optBoolean("supports_reasoning", false);
            m.image = o.optBoolean("supports_image_input", false);
            JSONObject reasoningMeta = o.optJSONObject("reasoning");
            if (reasoningMeta != null) {
                JSONArray supported = reasoningMeta.optJSONArray("supported_efforts");
                if (supported != null) {
                    for (int j = 0; j < supported.length(); j++) {
                        String e = supported.optString(j, "");
                        if (!e.isEmpty() && !m.efforts.contains(e)) m.efforts.add(e);
                    }
                }
            }
            if (m.efforts.isEmpty() && id.startsWith("deepseek-v4.1-flash")) {
                m.efforts.add("low"); m.efforts.add("high"); m.efforts.add("max");
            }
            models.add(m);
        }
        Collections.sort(models, new Comparator<ModelInfo>() {
            @Override
            public int compare(ModelInfo a, ModelInfo b) {
                return Integer.compare(rank(a.id), rank(b.id));
            }
            private int rank(String id) {
                if (id.startsWith("deepseek-v4.1-flash") && !id.contains("abliterated")) return 0;
                if (id.startsWith("deepseek") && !id.contains("abliterated")) return 1;
                if (id.startsWith("amazon-ergo") || id.startsWith("ergo")) return 2;
                if (id.startsWith("qwen") && !id.contains("abliterated")) return 3;
                if (id.startsWith("glm") || id.startsWith("gpt")) return 4;
                return 6;
            }
        });
        return models;
    }

    public static CoralQuota fetchQuota(String apiKey) throws Exception {
        Map<String, String> headers = new LinkedHashMap<>();
        headers.put("Authorization", "Bearer " + apiKey);
        headers.put("Accept", "application/json");
        Http.Response response = Http.get(BASE + "/quota", headers, 20000);
        if (!response.ok()) throw Http.error(response, "CoralBricks 플랜 정보를 읽지 못했습니다");
        JSONObject o = response.json();
        CoralQuota q = new CoralQuota();
        q.currency = o.optString("currency", "USD");
        q.balance = o.optDouble("balance", 0);
        q.pendingCents = o.optLong("pending_charge_cents", 0L);
        JSONObject sub = o.optJSONObject("subscription");
        if (sub != null) {
            q.plan = sub.optString("plan", "");
            q.status = sub.optString("status", "");
            q.tokensUsed = sub.optLong("tokens_used", 0L);
            q.tokensRemaining = sub.optLong("tokens_remaining", 0L);
            q.concurrency = sub.optLong("concurrency_limit", 0L);
            q.periodEnd = sub.optString("period_end", "");
        }
        return q;
    }

    public static void streamChat(String apiKey, String model, List<ChatMessage> history, String conversationId,
                                  String effort, StreamControl control, StreamControl.Sink sink) throws Exception {
        JSONObject body = new JSONObject();
        body.put("model", model);
        body.put("stream", true);
        body.put("prompt_cache_key", conversationId);
        if (effort != null && !effort.isEmpty() && !"auto".equals(effort)) body.put("reasoning_effort", effort);
        JSONArray messages = new JSONArray();
        for (ChatMessage m : history) {
            if ("assistant".equals(m.role) && m.content.isEmpty()) continue;
            JSONObject msg = ImagePayloads.openAiMessage(m);
            if ("assistant".equals(m.role) && m.reasoning != null && !m.reasoning.isEmpty()) {
                msg.put("reasoning_content", m.reasoning);
            }
            messages.put(msg);
        }
        body.put("messages", messages);
        Map<String, String> headers = new LinkedHashMap<>();
        headers.put("Authorization", "Bearer " + apiKey);
        headers.put("Content-Type", "application/json; charset=utf-8");
        headers.put("Accept", "text/event-stream");
        OpenAiSse.streamChat(BASE + "/chat/completions", headers, body, control, sink);
    }

    private static String prettyName(String id) {
        String[] parts = id.split("-");
        StringBuilder out = new StringBuilder();
        for (String part : parts) {
            if (part.isEmpty()) continue;
            if (out.length() > 0) out.append(' ');
            String lower = part.toLowerCase(Locale.US);
            if (lower.equals("deepseek")) {
                out.append("DeepSeek");
            } else if (lower.equals("glm") || lower.equals("gpt") || lower.equals("oss") || lower.equals("ai") || lower.equals("asr") || lower.equals("tts")) {
                out.append(lower.toUpperCase(Locale.US));
            } else if (part.matches("\\d+[a-z]+") || part.matches("[a-z]\\d+[a-z]+")) {
                out.append(part.toUpperCase(Locale.US));
            } else {
                out.append(Character.toUpperCase(part.charAt(0))).append(part.substring(1));
            }
        }
        return out.toString();
    }
}
