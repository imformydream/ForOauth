package ai.foroauth.mobile;

import android.content.Context;
import org.json.JSONArray;
import org.json.JSONObject;

import java.net.HttpURLConnection;
import java.net.URI;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import ai.foroauth.mobile.AppModels.ChatMessage;
import ai.foroauth.mobile.AppModels.ModelInfo;
import ai.foroauth.mobile.AppModels.UsageInfo;
import ai.foroauth.mobile.AppModels.UsageMeter;

/**
 * OpenCode Console OAuth device flow + OpenCode GO inference.
 * Endpoints and headers mirror the working DSH plugin (RFC 8628 device grant,
 * dynamically registered public client, rotating single-use refresh tokens).
 */
public final class OpenCodeApi {
    public static final String ORIGIN = "https://opencode.ai";
    public static final String CONSOLE = ORIGIN + "/console";
    public static final String CLIENT_NAME = "ForOauth Android";
    public static final String DEVICE_GRANT = "urn:ietf:params:oauth:grant-type:device_code";
    private static final String CATALOG_URL = "https://models.dev/api.json";
    private static final String CLIENT_TAG = "foroauth-android";

    private OpenCodeApi() {}

    public static final class Registration {
        public String clientId;
    }

    public static final class DeviceStart {
        public String deviceCode;
        public String userCode;
        public String activationUrl;
        public long intervalMs;
        public long expiresAt;
    }

    public static final class Tokens {
        public String accessToken;
        public String refreshToken;
        public long expiresAt;
        public long refreshAt;
        public double expiresIn;
        public String orgId = "";
    }

    public static final class PollResult {
        public String state; // pending | approved | denied | expired | error
        public boolean slowDown;
        public Tokens tokens;
        public String error = "";
    }

    public static final class Workspace {
        public String id;
        public String name;
    }

    private static Http.Response postJson(String url, String body, int timeoutMs) throws Exception {
        Map<String, String> headers = new LinkedHashMap<>();
        headers.put("Accept", "application/json");
        headers.put("Content-Type", "application/json; charset=utf-8");
        headers.put("User-Agent", "ModuuiAI/1.0 (Android)");
        return Http.post(url, headers, body, timeoutMs);
    }

    public static Registration register() throws Exception {
        JSONObject body = new JSONObject();
        body.put("client_name", CLIENT_NAME);
        body.put("redirect_uris", new JSONArray(Collections.singletonList("http://127.0.0.1:0/callback")));
        body.put("grant_types", new JSONArray(Arrays.asList("authorization_code", "refresh_token")));
        body.put("response_types", new JSONArray(Collections.singletonList("code")));
        body.put("token_endpoint_auth_method", "none");
        Http.Response response = postJson(CONSOLE + "/auth/oauth/register", body.toString(), 25000);
        if (!response.ok()) throw Http.error(response, "OpenCode OAuth 클라이언트를 등록하지 못했습니다");
        String id = response.json().optString("client_id", "").trim();
        if (id.isEmpty()) throw new ApiException("OpenCode가 client_id를 반환하지 않았습니다.", response.code, "invalid_registration");
        Registration reg = new Registration();
        reg.clientId = id;
        return reg;
    }

    public static DeviceStart startDevice(String clientId) throws Exception {
        JSONObject body = new JSONObject();
        body.put("client_id", clientId);
        body.put("supports_org_scope", false);
        Http.Response response = postJson(CONSOLE + "/auth/device/code", body.toString(), 25000);
        if (!response.ok()) throw Http.error(response, "OpenCode 기기 승인을 시작하지 못했습니다");
        JSONObject o = response.json();
        String deviceCode = o.optString("device_code", "").trim();
        String userCode = o.optString("user_code", "").trim();
        if (deviceCode.isEmpty() || userCode.isEmpty()) {
            throw new ApiException("OpenCode가 불완전한 기기 코드를 반환했습니다.", response.code, "invalid_device_start");
        }
        String link = o.optString("verification_uri_complete", "").trim();
        if (link.isEmpty()) link = o.optString("verification_uri", "").trim();
        if (link.isEmpty()) throw new ApiException("OpenCode가 승인 주소를 반환하지 않았습니다.", response.code, "invalid_device_start");
        String resolved = resolveOpenCodeLink(link);
        double interval = o.optDouble("interval", 5.0);
        if (!(interval > 0) || Double.isNaN(interval)) interval = 5.0;
        double expiresIn = o.optDouble("expires_in", 600.0);
        if (!(expiresIn > 0) || Double.isNaN(expiresIn)) expiresIn = 600.0;
        long now = System.currentTimeMillis();
        DeviceStart d = new DeviceStart();
        d.deviceCode = deviceCode;
        d.userCode = userCode;
        d.activationUrl = resolved;
        d.intervalMs = Math.max(1000L, (long) (interval * 1000));
        d.expiresAt = now + (long) (expiresIn * 1000);
        return d;
    }

    private static String resolveOpenCodeLink(String raw) throws ApiException {
        try {
            URI uri = raw.startsWith("/") ? new URI(ORIGIN + raw) : new URI(raw);
            if (!"https".equalsIgnoreCase(uri.getScheme()) || uri.getHost() == null
                    || !"opencode.ai".equalsIgnoreCase(uri.getHost()) || uri.getUserInfo() != null) {
                throw new ApiException("OpenCode가 opencode.ai 바깥의 승인 주소를 반환했습니다.", 0, "invalid_verification_uri");
            }
            return uri.toString();
        } catch (ApiException e) {
            throw e;
        } catch (Exception e) {
            throw new ApiException("OpenCode 승인 주소 형식이 올바르지 않습니다.", 0, "invalid_verification_uri");
        }
    }

    private static Tokens normalizeTokens(JSONObject body, long now, String fallbackRefresh) throws ApiException {
        String access = body.optString("access_token", "").trim();
        String refresh = body.optString("refresh_token", "").trim();
        if (refresh.isEmpty() && fallbackRefresh != null) refresh = fallbackRefresh;
        double expiresIn = body.optDouble("expires_in", -1);
        if (access.isEmpty() || refresh.isEmpty() || !(expiresIn > 0) || Double.isNaN(expiresIn)) {
            throw new ApiException("OpenCode가 올바른 로그인 토큰을 반환하지 않았습니다.", 0, "invalid_token_response");
        }
        long lifetime = (long) (expiresIn * 1000);
        Tokens t = new Tokens();
        t.accessToken = access;
        t.refreshToken = refresh;
        t.expiresIn = expiresIn;
        t.expiresAt = now + lifetime;
        t.refreshAt = t.expiresAt - Math.min(300000L, lifetime / 2);
        t.orgId = body.optString("org_id", "").trim();
        return t;
    }

    private static String errorCode(JSONObject body) {
        JSONObject error = body.optJSONObject("error");
        String code = error != null ? error.optString("code", error.optString("type", "")) : "";
        if (code.isEmpty()) {
            Object raw = body.opt("error");
            if (raw instanceof String) code = (String) raw;
        }
        if (code.isEmpty()) code = body.optString("_tag", "");
        return code.trim();
    }

    private static String errorDetail(JSONObject body) {
        JSONObject error = body.optJSONObject("error");
        String detail = body.optString("error_description", "").trim();
        if (detail.isEmpty() && error != null) detail = error.optString("message", "").trim();
        if (detail.isEmpty()) detail = body.optString("message", "").trim();
        return detail;
    }

    public static PollResult pollDevice(String clientId, String deviceCode) throws Exception {
        JSONObject req = new JSONObject();
        req.put("client_id", clientId);
        req.put("grant_type", DEVICE_GRANT);
        req.put("device_code", deviceCode);
        Http.Response response;
        try {
            response = postJson(CONSOLE + "/auth/device/token", req.toString(), 20000);
        } catch (java.io.IOException e) {
            throw e;
        }
        PollResult out = new PollResult();
        JSONObject body = response.json();
        if (response.ok()) {
            if (!body.optString("access_token", "").trim().isEmpty()) {
                try {
                    out.tokens = normalizeTokens(body, System.currentTimeMillis(), null);
                    out.state = "approved";
                } catch (ApiException e) {
                    out.state = "error";
                    out.error = e.getMessage();
                }
            } else {
                out.state = "error";
                out.error = "OpenCode가 access token 없이 응답했습니다.";
            }
            return out;
        }
        String code = errorCode(body).toLowerCase(Locale.US);
        String detail = errorDetail(body);
        String lowerDetail = detail.toLowerCase(Locale.US);
        if (code.equals("authorization_pending") || lowerDetail.equals("authorization_pending")) {
            out.state = "pending";
        } else if (code.equals("slow_down")) {
            out.state = "pending";
            out.slowDown = true;
        } else if (response.code == 429 || ((response.code == 400 || response.code == 429) && code.isEmpty() && detail.isEmpty())) {
            out.state = "pending";
            out.slowDown = response.code == 429;
        } else if (code.equals("access_denied")) {
            out.state = "denied";
            out.error = "브라우저에서 OpenCode 승인이 거부되었습니다.";
        } else if (code.equals("expired_token") || (response.code == 400 && code.equals("invalid_grant") && lowerDetail.contains("expired"))) {
            out.state = "expired";
            out.error = "승인 코드가 만료되었습니다. 다시 시도하세요.";
        } else {
            out.state = "error";
            String why = !detail.isEmpty() ? detail : (!code.isEmpty() ? code : "HTTP " + response.code);
            out.error = "OpenCode 로그인 요청이 거부되었습니다 (" + response.code + "): " + why;
        }
        return out;
    }

    public static Tokens refreshTokens(String clientId, String refreshToken) throws Exception {
        JSONObject req = new JSONObject();
        req.put("client_id", clientId);
        req.put("grant_type", "refresh_token");
        req.put("refresh_token", refreshToken);
        Http.Response response = postJson(CONSOLE + "/auth/device/token", req.toString(), 20000);
        if (!response.ok()) throw Http.error(response, "OpenCode 로그인을 갱신하지 못했습니다");
        return normalizeTokens(response.json(), System.currentTimeMillis(), refreshToken);
    }

    public static List<Workspace> fetchWorkspaces(String accessToken) throws Exception {
        Map<String, String> headers = new LinkedHashMap<>();
        headers.put("Accept", "application/json");
        headers.put("Authorization", "Bearer " + accessToken);
        headers.put("User-Agent", "ModuuiAI/1.0 (Android)");
        Http.Response response = Http.get(CONSOLE + "/api/user/workspaces", headers, 25000);
        if (!response.ok()) throw Http.error(response, "OpenCode 워크스페이스를 불러오지 못했습니다");
        String raw = response.body.trim();
        JSONArray arr = null;
        if (raw.startsWith("[")) {
            try {
                arr = new JSONArray(raw);
            } catch (Exception ignored) {}
        }
        JSONObject obj = response.json();
        if (arr == null) arr = obj.optJSONArray("data");
        if (arr == null) arr = obj.optJSONArray("workspaces");
        if (arr == null) throw new ApiException("OpenCode 워크스페이스 응답 형식이 올바르지 않습니다.", response.code, "invalid_workspaces");
        List<Workspace> out = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        for (int i = 0; i < arr.length(); i++) {
            JSONObject w = arr.optJSONObject(i);
            if (w == null) continue;
            String id = w.optString("id", "").trim();
            if (id.isEmpty() || !seen.add(id)) continue;
            Workspace ws = new Workspace();
            ws.id = id;
            String name = w.optString("name", "").trim();
            ws.name = name.isEmpty() ? id : name;
            out.add(ws);
        }
        return out;
    }

    public static void revoke(String clientId, String accessToken, String refreshToken) throws Exception {
        Set<String> unique = new HashSet<>();
        if (accessToken != null && !accessToken.trim().isEmpty()) unique.add(accessToken.trim());
        if (refreshToken != null && !refreshToken.trim().isEmpty()) unique.add(refreshToken.trim());
        Exception first = null;
        for (String token : unique) {
            try {
                JSONObject body = new JSONObject();
                body.put("token", token);
                body.put("client_id", clientId);
                Http.Response response = postJson(CONSOLE + "/auth/oauth/revoke", body.toString(), 10000);
                if (!response.ok()) throw Http.error(response, "OpenCode 토큰을 해지하지 못했습니다");
            } catch (Exception e) {
                if (first == null) first = e;
            }
        }
        if (first != null) throw first;
    }

    public static UsageInfo fetchUsage(String accessToken, String orgId) throws Exception {
        Map<String, String> headers = new LinkedHashMap<>();
        headers.put("Accept", "application/json");
        headers.put("Authorization", "Bearer " + accessToken);
        headers.put("x-org-id", orgId);
        headers.put("User-Agent", "ModuuiAI/1.0 (Android)");
        Http.Response response = Http.get(CONSOLE + "/api/go/status", headers, 25000);
        if (!response.ok()) throw Http.error(response, "OpenCode GO 사용량을 불러오지 못했습니다");
        JSONObject root = response.json();
        UsageInfo info = new UsageInfo();
        info.product = root.optString("product", "");
        JSONObject access = root.optJSONObject("access");
        if (access == null) throw new ApiException("이 워크스페이스에 활성 OpenCode GO 구독이 없습니다.", 403, "no_go_subscription");
        info.accessEndsAt = access.optString("endsAt", "");
        JSONObject meters = access.optJSONObject("meters");
        if (meters == null) throw new ApiException("OpenCode GO 사용량 정보가 비어 있습니다.", 0, "invalid_usage");
        addMeter(info, meters, "fiveHour", "rolling", "5시간");
        addMeter(info, meters, "week", "weekly", "주간");
        addMeter(info, meters, "month", "monthly", "월간");
        if (info.meters.isEmpty()) throw new ApiException("표시할 OpenCode GO 사용량이 없습니다.", 0, "invalid_usage");
        return info;
    }

    private static void addMeter(UsageInfo info, JSONObject meters, String sourceKey, String id, String label) {
        JSONObject m = meters.optJSONObject(sourceKey);
        if (m == null) return;
        double used;
        double limit;
        try {
            used = Double.parseDouble(m.optString("usedMicroCents", "NaN"));
            limit = Double.parseDouble(m.optString("limitMicroCents", "NaN"));
        } catch (Exception e) {
            return;
        }
        if (Double.isNaN(used) || Double.isNaN(limit) || used < 0 || limit <= 0) return;
        double percent = Math.max(0, Math.min(100, used / limit * 100.0));
        percent = Math.round(percent * 100.0) / 100.0;
        UsageMeter out = new UsageMeter();
        out.id = id;
        out.label = label;
        out.percent = percent;
        out.resetsAt = m.optString("resetsAt", "");
        out.status = m.optString("status", percent >= 100 ? "rate-limited" : "ok");
        info.meters.add(out);
    }

    public static List<ModelInfo> fetchCatalog() throws Exception {
        Map<String, String> headers = new LinkedHashMap<>();
        headers.put("Accept", "application/json");
        Http.Response response = Http.get(CATALOG_URL, headers, 45000);
        if (!response.ok()) throw Http.error(response, "models.dev 모델 카탈로그를 불러오지 못했습니다");
        JSONObject root = response.json();
        JSONObject provider = root.optJSONObject("opencode-go");
        if (provider == null) throw new ApiException("models.dev에 opencode-go 제공자가 없습니다.", 0, "catalog_missing");
        String defaultNpm = provider.optString("npm", "");
        JSONObject modelsObj = provider.optJSONObject("models");
        if (modelsObj == null) throw new ApiException("OpenCode GO 모델 목록이 비어 있습니다.", 0, "catalog_empty");
        List<ModelInfo> out = new ArrayList<>();
        Iterator<String> keys = modelsObj.keys();
        while (keys.hasNext()) {
            String id = keys.next();
            JSONObject m = modelsObj.optJSONObject(id);
            if (m == null) continue;
            JSONObject prov = m.optJSONObject("provider");
            String npm = prov != null ? prov.optString("npm", "") : "";
            if (npm.isEmpty()) npm = defaultNpm;
            String protocol;
            if ("@ai-sdk/anthropic".equals(npm)) protocol = "anthropic";
            else if ("@ai-sdk/openai".equals(npm)) protocol = "responses";
            else if ("@ai-sdk/openai-compatible".equals(npm) || npm.isEmpty()) protocol = "chat";
            else continue; // Gemini's native google wire is intentionally not advertised.
            ModelInfo info = new ModelInfo();
            info.id = id;
            info.name = m.optString("name", id);
            info.provider = "opencode";
            info.protocol = protocol;
            JSONObject limit = m.optJSONObject("limit");
            if (limit != null) {
                info.contextWindow = limit.optInt("context", 0);
                info.maxOutput = limit.optInt("output", 0);
            }
            info.reasoning = m.optBoolean("reasoning", false);
            JSONArray reasoningOptions = m.optJSONArray("reasoning_options");
            if (reasoningOptions != null) {
                for (int r = 0; r < reasoningOptions.length(); r++) {
                    JSONObject opt = reasoningOptions.optJSONObject(r);
                    if (opt == null || !"effort".equals(opt.optString("type"))) continue;
                    JSONArray values = opt.optJSONArray("values");
                    if (values == null) continue;
                    for (int v = 0; v < values.length(); v++) {
                        String value = values.optString(v, "");
                        if (!value.isEmpty() && !info.efforts.contains(value)) info.efforts.add(value);
                    }
                }
            }
            JSONObject modalities = m.optJSONObject("modalities");
            if (modalities != null) {
                JSONArray input = modalities.optJSONArray("input");
                if (input != null) {
                    for (int i = 0; i < input.length(); i++) {
                        if ("image".equals(input.optString(i))) info.image = true;
                    }
                }
            }
            out.add(info);
        }
        if (out.isEmpty()) throw new ApiException("표시할 OpenCode GO 모델이 없습니다.", 0, "catalog_empty");
        Collections.sort(out, new Comparator<ModelInfo>() {
            @Override
            public int compare(ModelInfo a, ModelInfo b) {
                int ra = favoriteRank(a.id);
                int rb = favoriteRank(b.id);
                if (ra != rb) return Integer.compare(ra, rb);
                return a.name.compareToIgnoreCase(b.name);
            }
        });
        return out;
    }

    private static final String[] FAVORITES = {
            "deepseek-v4.1-flash", "deepseek-v4.1-flash-fast", "claude-haiku-5-5",
            "gpt-6-luna", "gpt-5.6-luna", "glm-5.4", "kimi-k3.2-flash",
            "qwen3.8-max", "grok-4.7", "deepseek-v4-pro", "minimax-m3.1-flash", "glm-5.3-fast"
    };

    private static int favoriteRank(String id) {
        for (int i = 0; i < FAVORITES.length; i++) {
            if (FAVORITES[i].equals(id)) return i;
        }
        return FAVORITES.length + 10;
    }

    /** Offline seed used only when the live models.dev catalog cannot be reached. */
    public static List<ModelInfo> fallbackCatalog() {
        List<ModelInfo> out = new ArrayList<>();
        out.add(model("deepseek-v4.1-flash", "DeepSeek V4.1 Flash 1214", "chat", 1000000, 384000, true, true));
        out.add(model("deepseek-v4.1-flash-fast", "DeepSeek V4.1 Flash 1214 Fast", "chat", 1000000, 384000, true, true));
        out.add(model("claude-haiku-5-5", "Claude Haiku 5.5", "anthropic", 1000000, 128000, true, true));
        out.add(model("gpt-6-luna", "GPT-6 Luna", "responses", 1050000, 128000, true, true));
        out.add(model("gpt-5.6-luna", "GPT-5.6 Luna", "responses", 1050000, 128000, true, true));
        out.add(model("glm-5.4", "GLM-5.4", "chat", 1000000, 131072, true, true));
        out.add(model("kimi-k3.2-flash", "Kimi K3.2 Flash", "chat", 1048576, 1048576, true, true));
        out.add(model("qwen3.8-max", "Qwen3.8 Max", "anthropic", 1000000, 131072, true, true));
        out.add(model("grok-4.7", "Grok 4.7", "responses", 500000, 500000, true, true));
        out.add(model("deepseek-v4-pro", "DeepSeek V4 Pro", "chat", 1000000, 384000, true, false));
        out.add(model("minimax-m3.1-flash", "MiniMax M3.1 Flash", "chat", 1000000, 524288, true, true));
        out.add(model("glm-5.3-fast", "GLM-5.3 Fast", "chat", 1000000, 131072, true, false));
        List<ModelInfo> seeded = new ArrayList<>();
        for (ModelInfo m : out) {
            if ("deepseek".equals(m.id) || m.id.startsWith("deepseek")) { m.efforts.add("low"); m.efforts.add("high"); m.efforts.add("max"); }
            else if ("claude".equals(m.id) || m.id.startsWith("claude")) { m.efforts.add("low"); m.efforts.add("medium"); m.efforts.add("high"); m.efforts.add("xhigh"); m.efforts.add("max"); }
            else if (m.id.startsWith("gpt-")) { m.efforts.add("none"); m.efforts.add("low"); m.efforts.add("medium"); m.efforts.add("high"); m.efforts.add("xhigh"); m.efforts.add("max"); }
            else { m.efforts.add("low"); m.efforts.add("medium"); m.efforts.add("high"); }
            seeded.add(m);
        }
        return seeded;
    }

    private static ModelInfo model(String id, String name, String protocol, int context, int maxOutput, boolean reasoning, boolean image) {
        ModelInfo m = new ModelInfo();
        m.id = id;
        m.name = name;
        m.provider = "opencode";
        m.protocol = protocol;
        m.contextWindow = context;
        m.maxOutput = maxOutput;
        m.reasoning = reasoning;
        m.image = image;
        return m;
    }

    public static void streamChat(Context context, String accessToken, String orgId, ModelInfo model, List<ChatMessage> history,
                                  String conversationId, String effort, StreamControl control, StreamControl.Sink sink) throws Exception {
        if ("anthropic".equals(model.protocol)) {
            streamAnthropic(context, accessToken, orgId, model, history, conversationId, effort, control, sink);
        } else if ("responses".equals(model.protocol)) {
            streamResponses(context, accessToken, orgId, model, history, conversationId, effort, control, sink);
        } else {
            streamCompletions(context, accessToken, orgId, model, history, conversationId, effort, control, sink);
        }
    }

    private static Map<String, String> openAiHeaders(String accessToken, String orgId, String conversationId) {
        Map<String, String> headers = new LinkedHashMap<>();
        headers.put("Authorization", "Bearer " + accessToken);
        headers.put("Content-Type", "application/json; charset=utf-8");
        headers.put("Accept", "text/event-stream");
        headers.put("x-opencode-org-id", orgId);
        headers.put("x-opencode-client", CLIENT_TAG);
        headers.put("x-opencode-request", UUID.randomUUID().toString());
        headers.put("x-opencode-session", conversationId);
        return headers;
    }

    private static boolean toolUnsupported(ApiException e) { return e.status == 400 || e.status == 422; }

    private static void streamCompletions(final Context context, String token, String orgId, final ModelInfo model, final List<ChatMessage> history,
            String conversationId, String effort, final StreamControl control, final StreamControl.Sink sink) throws Exception {
        boolean toolOffered = context != null && LocalToolRegistry.shouldEnable(history);
        final JSONArray baseMessages = new JSONArray();
        for (ChatMessage m : history) {
            if ("assistant".equals(m.role) && m.content.isEmpty()) continue;
            JSONObject msg = ImagePayloads.openAiMessage(m, true);
            if ("assistant".equals(m.role) && m.reasoning != null && !m.reasoning.isEmpty()) msg.put("reasoning_content", m.reasoning);
            baseMessages.put(msg);
        }
        JSONArray messages = baseMessages;
        final LocalToolAccumulator accumulator = new LocalToolAccumulator();
        while (true) {
            control.throwIfCancelled();
            JSONObject body = new JSONObject(); body.put("model", model.id); body.put("stream", true);
            if (effort != null && !effort.isEmpty() && !"auto".equals(effort)) body.put("reasoning_effort", effort);
            JSONArray sentMessages = new JSONArray();
            if (toolOffered) { JSONObject sys = new JSONObject(); sys.put("role", "system"); sys.put("content", LocalToolRegistry.systemInstruction(true)); sentMessages.put(sys); }
            for (int mi = 0; mi < messages.length(); mi++) sentMessages.put(messages.get(mi));
            body.put("messages", sentMessages);
            if (toolOffered) { body.put("tools", LocalToolRegistry.chatCompletionsTools()); body.put("tool_choice", "auto"); }
            accumulator.clear(); final boolean[] emitted = {false};
            StreamControl.Sink roundSink = new StreamControl.Sink() {
                @Override public void onDelta(String text, boolean reasoning) { emitted[0] = true; sink.onDelta(text, reasoning); }
                @Override public void onToolCallDelta(int index, String id, String name, String fragment) { accumulator.onDelta(index, id, name, fragment); }
            };
            try {
                OpenAiSse.streamChat(ORIGIN + "/inference/go/openai/v1/chat/completions", openAiHeaders(token, orgId, conversationId), body, control, roundSink);
            } catch (ApiException e) {
                if (toolOffered && accumulator.rounds() == 0 && !emitted[0] && toolUnsupported(e)) { toolOffered = false; messages = baseMessages; accumulator.clear(); continue; }
                throw e;
            }
            control.throwIfCancelled();
            List<LocalToolAccumulator.Call> pending = accumulator.snapshot();
            if (pending.isEmpty()) return;
            if (accumulator.exhausted()) throw new ApiException("도구 호출이 최대 6라운드에 도달해 중단했습니다.", 400, "tool_round_limit");
            accumulator.beginRound();
            JSONObject assistant = new JSONObject(); assistant.put("role", "assistant"); assistant.put("content", ""); assistant.put("tool_calls", accumulator.chatCompletionsCalls()); messages.put(assistant);
            for (LocalToolAccumulator.Call call : pending) {
                control.throwIfCancelled();
                String status = "create_pdf".equals(call.name) ? "PDF 문서 생성 중…" : ("crop_pdf_region".equals(call.name) ? "PDF 영역 자르는 중…" : "로컬 도구 실행 중…");
                sink.onToolStatus(status);
                LocalToolRegistry.lastCreatedDocument = null;
                JSONObject result = accumulator.execute(context, history, call);
                control.throwIfCancelled();
                AppModels.DocumentAttachment created = LocalToolRegistry.lastCreatedDocument; LocalToolRegistry.lastCreatedDocument = null;
                if (created != null) sink.onToolDocument(created);
                JSONObject toolMessage = new JSONObject(); toolMessage.put("role", "tool"); toolMessage.put("tool_call_id", call.id); toolMessage.put("content", result.toString()); messages.put(toolMessage);
            }
            // Next iteration requests the model's continuation with assistant tool_calls and role:tool results in messages.
        }
    }
    private static void streamResponses(final Context context, final String token, final String orgId, final ModelInfo model, final List<ChatMessage> history,
            final String conversationId, String effort, final StreamControl control, final StreamControl.Sink sink) throws Exception {
        boolean toolOffered = context != null && LocalToolRegistry.shouldEnable(history);
        final JSONArray baseInput = new JSONArray();
        for (ChatMessage m : history) { if ("assistant".equals(m.role) && m.content.isEmpty()) continue; baseInput.put(ImagePayloads.responsesMessage(m, true)); }
        JSONArray input = baseInput;
        final LocalToolAccumulator accumulator = new LocalToolAccumulator();
        while (true) {
            control.throwIfCancelled();
            JSONObject body = new JSONObject(); body.put("model", model.id); body.put("stream", true); body.put("store", false);
            if (effort != null && !effort.isEmpty() && !"auto".equals(effort)) { JSONObject reasoning = new JSONObject(); reasoning.put("effort", "none".equals(effort) ? "none" : effort); body.put("reasoning", reasoning); }
            int cap = model.maxOutput > 0 ? Math.min(model.maxOutput, 32768) : 16384; body.put("max_output_tokens", Math.max(1024, cap)); body.put("input", input);
            if (toolOffered) { body.put("tools", LocalToolRegistry.responsesTools()); body.put("tool_choice", "auto"); body.put("instructions", LocalToolRegistry.systemInstruction(true)); }
            Map<String, String> headers = openAiHeaders(token, orgId, conversationId);
            accumulator.clear(); final boolean[] emitted = {false}; final java.util.Set<Integer> argumentDeltas = new java.util.HashSet<>();
            HttpURLConnection connection;
            try { connection = Sse.openJsonPost(ORIGIN + "/inference/go/openai/v1/responses", headers, body, control, "OpenCode 응답 스트림"); }
            catch (ApiException e) { if (toolOffered && accumulator.rounds() == 0 && !emitted[0] && toolUnsupported(e)) { toolOffered = false; input = baseInput; accumulator.clear(); continue; } throw e; }
            try {
                Sse.consume(connection.getInputStream(), control, new Sse.Handler() {
                    @Override public boolean onData(String data) throws Exception {
                        String trimmed = data.trim(); if (trimmed.isEmpty() || "[DONE]".equals(trimmed)) return "[DONE]".equals(trimmed);
                        JSONObject obj; try { obj = new JSONObject(trimmed); } catch (Exception ignored) { return false; }
                        String type = obj.optString("type", "");
                        if ("response.output_text.delta".equals(type)) { String delta = obj.optString("delta", ""); if (!delta.isEmpty()) { emitted[0] = true; sink.onDelta(delta, false); } }
                        else if (type.startsWith("response.reasoning") && type.endsWith(".delta")) { String delta = obj.optString("delta", ""); if (!delta.isEmpty()) { emitted[0] = true; sink.onDelta(delta, true); } }
                        else if ("response.output_item.added".equals(type)) { JSONObject item = obj.optJSONObject("item"); if (item != null && "function_call".equals(item.optString("type", ""))) { int index = obj.optInt("output_index", 0); String cid = item.optString("call_id", item.optString("id", "")); String name = item.optString("name", ""); String initial = item.optString("arguments", ""); accumulator.onDelta(index, cid, name, initial); if (!initial.isEmpty()) argumentDeltas.add(index); } }
                        else if ("response.function_call_arguments.delta".equals(type)) { int index = obj.optInt("output_index", 0); String delta = obj.optString("delta", ""); if (!delta.isEmpty()) { argumentDeltas.add(index); accumulator.onDelta(index, "", "", delta); } }
                        else if ("response.function_call_arguments.done".equals(type)) { int index = obj.optInt("output_index", 0); String full = obj.optString("arguments", ""); if (!full.isEmpty() && !argumentDeltas.contains(index)) accumulator.onDelta(index, "", "", full); }
                        else if ("response.failed".equals(type)) { JSONObject resp = obj.optJSONObject("response"); JSONObject err = resp != null ? resp.optJSONObject("error") : null; String message = err != null ? err.optString("message", err.toString()) : "OpenCode 응답이 실패했습니다."; String code = err != null ? err.optString("code", "") : ""; throw new ApiException(message, 200, code); }
                        else if ("error".equals(type)) { JSONObject err = obj.optJSONObject("error"); String message = err != null ? err.optString("message", err.toString()) : obj.optString("message", "OpenCode 스트림 오류"); String code = err != null ? err.optString("code", "") : ""; throw new ApiException(message, 200, code); }
                        else if ("response.completed".equals(type)) {
                            if (!emitted[0]) { JSONObject resp = obj.optJSONObject("response"); JSONArray output = resp != null ? resp.optJSONArray("output") : null; if (output != null) for (int i = 0; i < output.length(); i++) { JSONObject item = output.optJSONObject(i); if (item == null) continue; JSONArray content = item.optJSONArray("content"); if (content == null) continue; for (int j = 0; j < content.length(); j++) { JSONObject part = content.optJSONObject(j); if (part != null && "output_text".equals(part.optString("type")) && !part.optString("text").isEmpty()) { sink.onDelta(part.optString("text"), false); emitted[0] = true; } } } }
                            return true;
                        }
                        return false;
                    }
                });
            } finally { control.clear(); connection.disconnect(); }
            control.throwIfCancelled();
            List<LocalToolAccumulator.Call> pending = accumulator.snapshot(); if (pending.isEmpty()) return;
            if (accumulator.exhausted()) throw new ApiException("도구 호출이 최대 6라운드에 도달해 중단했습니다.", 400, "tool_round_limit");
            accumulator.beginRound();
            JSONArray assistantItems = accumulator.responsesCalls(); for (int ai = 0; ai < assistantItems.length(); ai++) input.put(assistantItems.get(ai));
            for (LocalToolAccumulator.Call call : pending) {
                control.throwIfCancelled();
                String status = "create_pdf".equals(call.name) ? "PDF 문서 생성 중…" : ("crop_pdf_region".equals(call.name) ? "PDF 영역 자르는 중…" : "로컬 도구 실행 중…"); sink.onToolStatus(status);
                LocalToolRegistry.lastCreatedDocument = null; JSONObject result = accumulator.execute(context, history, call); control.throwIfCancelled();
                AppModels.DocumentAttachment created = LocalToolRegistry.lastCreatedDocument; LocalToolRegistry.lastCreatedDocument = null; if (created != null) sink.onToolDocument(created);
                JSONObject outItem = new JSONObject(); outItem.put("type", "function_call_output"); outItem.put("call_id", call.id); outItem.put("output", result.toString()); input.put(outItem);
            }
            // Next iteration sends accumulated function_call items plus function_call_output results to Responses.
        }
    }
    private static void streamAnthropic(final Context context, final String token, final String orgId, final ModelInfo model, final List<ChatMessage> history,
            final String conversationId, String effort, final StreamControl control, final StreamControl.Sink sink) throws Exception {
        boolean toolOffered = context != null && LocalToolRegistry.shouldEnable(history);
        final JSONArray baseMessages = new JSONArray();
        for (ChatMessage m : history) { if ("assistant".equals(m.role) && m.content.isEmpty()) continue; baseMessages.put(ImagePayloads.anthropicMessage(m, true)); }
        JSONArray messages = baseMessages;
        final LocalToolAccumulator accumulator = new LocalToolAccumulator();
        while (true) {
            control.throwIfCancelled();
            JSONObject body = new JSONObject();
            body.put("model", model.id); int cap = model.maxOutput > 0 ? Math.min(model.maxOutput, 32768) : 16384; body.put("max_tokens", Math.max(1024, cap)); body.put("stream", true);
            if (effort != null && !effort.isEmpty() && !"auto".equals(effort)) {
                if ("none".equals(effort)) { JSONObject thinking = new JSONObject(); thinking.put("type", "disabled"); body.put("thinking", thinking); }
                else { JSONObject thinking = new JSONObject(); thinking.put("type", "adaptive"); body.put("thinking", thinking); JSONObject outputConfig = new JSONObject(); outputConfig.put("effort", effort); body.put("output_config", outputConfig); }
            }
            body.put("messages", messages);
            if (toolOffered) { body.put("tools", LocalToolRegistry.anthropicTools()); body.put("system", LocalToolRegistry.systemInstruction(true)); }
            Map<String, String> headers = new LinkedHashMap<>();
            headers.put("x-api-key", token); headers.put("anthropic-version", "2023-06-01"); headers.put("Content-Type", "application/json; charset=utf-8"); headers.put("Accept", "text/event-stream"); headers.put("x-opencode-org-id", orgId); headers.put("x-opencode-client", CLIENT_TAG); headers.put("x-opencode-request", UUID.randomUUID().toString()); headers.put("x-opencode-session", conversationId);
            accumulator.clear(); final boolean[] emitted = {false}; final StringBuilder roundText = new StringBuilder(); final java.util.Set<Integer> argumentDeltas = new java.util.HashSet<>();
            HttpURLConnection connection;
            try { connection = Sse.openJsonPost(ORIGIN + "/inference/go/anthropic/v1/messages", headers, body, control, "OpenCode Claude 응답 스트림"); }
            catch (ApiException e) { if (toolOffered && accumulator.rounds() == 0 && !emitted[0] && toolUnsupported(e)) { toolOffered = false; messages = baseMessages; accumulator.clear(); continue; } throw e; }
            try {
                Sse.consume(connection.getInputStream(), control, new Sse.Handler() {
                    @Override public boolean onData(String data) throws Exception {
                        String trimmed = data.trim(); if (trimmed.isEmpty()) return false;
                        JSONObject obj; try { obj = new JSONObject(trimmed); } catch (Exception ignored) { return false; }
                        String type = obj.optString("type", "");
                        if ("content_block_delta".equals(type)) {
                            JSONObject delta = obj.optJSONObject("delta");
                            if (delta != null) {
                                String dtype = delta.optString("type", "");
                                if ("text_delta".equals(dtype)) { String text = delta.optString("text", ""); if (!text.isEmpty()) { emitted[0] = true; roundText.append(text); sink.onDelta(text, false); } }
                                else if ("thinking_delta".equals(dtype)) { String thinking = delta.optString("thinking", ""); if (!thinking.isEmpty()) { emitted[0] = true; sink.onDelta(thinking, true); } }
                                else if ("input_json_delta".equals(dtype)) { int index = obj.optInt("index", 0); String partial = delta.optString("partial_json", ""); if (!partial.isEmpty()) { argumentDeltas.add(index); accumulator.onDelta(index, "", "", partial); } }
                            }
                        } else if ("content_block_start".equals(type)) {
                            JSONObject block = obj.optJSONObject("content_block"); int index = obj.optInt("index", 0);
                            if (block != null) {
                                String btype = block.optString("type", "");
                                if ("text".equals(btype) && !block.optString("text", "").isEmpty()) { String text = block.optString("text", ""); emitted[0] = true; roundText.append(text); sink.onDelta(text, false); }
                                else if ("thinking".equals(btype) && !block.optString("thinking", "").isEmpty()) { emitted[0] = true; sink.onDelta(block.optString("thinking", ""), true); }
                                else if ("tool_use".equals(btype)) { JSONObject initial = block.optJSONObject("input"); String init = initial != null && initial.length() > 0 ? initial.toString() : ""; accumulator.onDelta(index, block.optString("id", ""), block.optString("name", ""), init); if (!init.isEmpty()) argumentDeltas.add(index); }
                            }
                        } else if ("content_block_stop".equals(type)) {
                            control.throwIfCancelled();
                        } else if ("error".equals(type)) { JSONObject err = obj.optJSONObject("error"); String message = err != null ? err.optString("message", err.toString()) : "Anthropic 스트림 오류"; String code = err != null ? err.optString("type", "") : ""; throw new ApiException(message, 200, code); }
                        else if ("message_stop".equals(type)) return true;
                        return false;
                    }
                });
            } finally { control.clear(); connection.disconnect(); }
            control.throwIfCancelled();
            List<LocalToolAccumulator.Call> pending = accumulator.snapshot(); if (pending.isEmpty()) return;
            if (accumulator.exhausted()) throw new ApiException("도구 호출이 최대 6라운드에 도달해 중단했습니다.", 400, "tool_round_limit");
            accumulator.beginRound();
            JSONArray assistantContent = new JSONArray(); if (roundText.length() > 0) { JSONObject tb = new JSONObject(); tb.put("type", "text"); tb.put("text", roundText.toString()); assistantContent.put(tb); }
            JSONArray toolBlocks = accumulator.anthropicCalls(); for (int ti = 0; ti < toolBlocks.length(); ti++) assistantContent.put(toolBlocks.get(ti));
            JSONObject assistantMessage = new JSONObject(); assistantMessage.put("role", "assistant"); assistantMessage.put("content", assistantContent); messages.put(assistantMessage);
            JSONArray resultBlocks = new JSONArray();
            for (LocalToolAccumulator.Call call : pending) {
                control.throwIfCancelled();
                String status = "create_pdf".equals(call.name) ? "PDF 문서 생성 중…" : ("crop_pdf_region".equals(call.name) ? "PDF 영역 자르는 중…" : "로컬 도구 실행 중…"); sink.onToolStatus(status);
                LocalToolRegistry.lastCreatedDocument = null; JSONObject result = accumulator.execute(context, history, call); control.throwIfCancelled();
                AppModels.DocumentAttachment created = LocalToolRegistry.lastCreatedDocument; LocalToolRegistry.lastCreatedDocument = null; if (created != null) sink.onToolDocument(created);
                JSONObject block = new JSONObject(); block.put("type", "tool_result"); block.put("tool_use_id", call.id); block.put("content", result.toString()); resultBlocks.put(block);
            }
            JSONObject toolMessage = new JSONObject(); toolMessage.put("role", "user"); toolMessage.put("content", resultBlocks); messages.put(toolMessage);
            // Next iteration sends assistant tool_use blocks followed by user tool_result blocks.
        }
    }
}
