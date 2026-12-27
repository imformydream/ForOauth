package ai.coralcode.mobile;

import org.json.JSONObject;

import java.util.LinkedHashMap;
import java.util.Map;

/** Official NanoGPT CLI device login: public app name, no client secret, returns a long-lived app-specific sk-nano key. */
public final class NanoGptOAuth {
    private static final String ORIGIN = "https://nano-gpt.com";
    private NanoGptOAuth() {}

    public static final class Device {
        public String deviceCode, userCode, verificationUri, verificationComplete;
        public long expiresAt;
        public int interval;
    }
    public static final class Poll {
        public String state = "pending", apiKey = "", error = "";
    }

    private static Http.Response postJson(String path, JSONObject body) throws Exception {
        Map<String,String> h = new LinkedHashMap<>(); h.put("Content-Type", "application/json"); h.put("Accept", "application/json");
        return Http.post(ORIGIN + path, h, body.toString(), 25000);
    }

    public static Device start() throws Exception {
        JSONObject req = new JSONObject(); req.put("client_name", "ForOauth");
        Http.Response r = postJson("/api/cli-login/start", req);
        if (!r.ok()) throw Http.error(r, "NanoGPT 로그인 코드를 요청하지 못했습니다");
        JSONObject o = r.json();
        Device d = new Device(); d.deviceCode = o.optString("device_code", ""); d.userCode = o.optString("user_code", "");
        d.verificationUri = o.optString("verification_uri", "https://nano-gpt.com/cli-login/verify");
        d.verificationComplete = o.optString("verification_uri_complete", d.verificationUri);
        int interval = o.optInt("interval", 2); d.interval = Math.max(2, interval);
        double expires = o.optDouble("expires_in", 600); d.expiresAt = System.currentTimeMillis() + (long) ((expires > 0 ? expires : 600) * 1000);
        if (d.deviceCode.isEmpty() || d.userCode.isEmpty()) throw new ApiException("NanoGPT가 불완전한 로그인 코드를 반환했습니다.", r.code, "invalid_device_start");
        if (!d.verificationUri.startsWith("https://") || !d.verificationComplete.startsWith("https://")) throw new ApiException("NanoGPT 승인 주소가 HTTPS가 아닙니다.", r.code, "invalid_verification_uri");
        return d;
    }

    public static Poll poll(String deviceCode) throws Exception {
        JSONObject req = new JSONObject(); req.put("device_code", deviceCode);
        Http.Response r = postJson("/api/cli-login/poll", req);
        Poll out = new Poll(); JSONObject o = null;
        try { o = r.json(); } catch (Exception ignored) {}
        String status = o == null ? "" : o.optString("status", "").toLowerCase(java.util.Locale.ROOT);
        if (r.code == 202 || "authorization_pending".equals(status) || "pending".equals(status)) { out.state = "pending"; return out; }
        if (r.code == 200 && "approved".equals(status)) {
            String key = o.optString("key", "").trim(); if (key.isEmpty()) key = o.optString("access_token", "").trim();
            if (key.isEmpty()) { out.state = "error"; out.error = "NanoGPT가 API 키를 반환하지 않았습니다."; return out; }
            out.state = "approved"; out.apiKey = key; return out;
        }
        if (r.code == 410 || "expired".equals(status)) { out.state = "expired"; out.error = "NanoGPT 로그인 코드가 만료되었습니다. 다시 시도하세요."; return out; }
        if (r.code == 409 || "consumed".equals(status)) { out.state = "consumed"; out.error = "이미 사용된 로그인 코드입니다. 다시 시도하세요."; return out; }
        if (r.code == 429) { out.state = "pending"; return out; }
        out.state = "error";
        String err = o == null ? "" : o.optString("error_description", o.optString("error", o.optString("message", "")));
        out.error = err.isEmpty() ? "NanoGPT 승인 확인에 실패했습니다 (HTTP " + r.code + ")" : err + " (HTTP " + r.code + ")";
        return out;
    }
}
