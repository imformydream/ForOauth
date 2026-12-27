package ai.coralcode.mobile;

import org.json.JSONObject;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;

/** Official huggingface_hub CLI OAuth device flow (public client, RFC 8628) with refresh-token rotation. */
public final class HuggingFaceOAuth {
    private static final String ORIGIN = "https://huggingface.co";
    private static final String CLIENT_ID = "26be6b09-91c5-47da-9861-d2d2bb7a7e36";
    private static final String GRANT = "urn:ietf:params:oauth:grant-type:device_code";
    private HuggingFaceOAuth() {}

    public static final class Device {
        public String deviceCode, userCode, verificationUrl;
        public long expiresAt;
    }
    public static final class Poll {
        public String state = "pending", error = "";
        public Tokens tokens;
    }
    public static final class Tokens {
        public String accessToken, refreshToken; public long expiresAt;
    }

    private static Http.Response postForm(String url, Map<String,String> form, int timeout) throws Exception {
        StringBuilder b = new StringBuilder();
        for (Map.Entry<String,String> e : form.entrySet()) { if (b.length() > 0) b.append('&'); b.append(URLEncoder.encode(e.getKey(), "UTF-8")).append('=').append(URLEncoder.encode(e.getValue() == null ? "" : e.getValue(), "UTF-8")); }
        Map<String,String> h = new LinkedHashMap<>(); h.put("Content-Type", "application/x-www-form-urlencoded"); h.put("Accept", "application/json");
        return Http.post(url, h, b.toString(), timeout);
    }

    public static Device startDevice() throws Exception {
        Map<String,String> f = new LinkedHashMap<>(); f.put("client_id", CLIENT_ID);
        Http.Response r = postForm(ORIGIN + "/oauth/device", f, 25000);
        if (!r.ok()) throw Http.error(r, "Hugging Face 기기 코드를 요청하지 못했습니다");
        JSONObject o = r.json();
        Device d = new Device(); d.deviceCode = o.optString("device_code", ""); d.userCode = o.optString("user_code", "");
        String uri = o.optString("verification_uri_complete", ""); if (uri.isEmpty()) uri = o.optString("verification_uri", "https://huggingface.co/oauth/device");
        if (d.deviceCode.isEmpty() || d.userCode.isEmpty()) throw new ApiException("Hugging Face가 불완전한 기기 코드를 반환했습니다.", r.code, "invalid_device_start");
        if (uri.startsWith("/")) uri = ORIGIN + uri;
        d.verificationUrl = uri;
        double exp = o.optDouble("expires_in", 900); d.expiresAt = System.currentTimeMillis() + (long) ((exp > 0 ? exp : 900) * 1000);
        return d;
    }

    public static Poll poll(String deviceCode) throws Exception {
        Map<String,String> f = new LinkedHashMap<>(); f.put("grant_type", GRANT); f.put("device_code", deviceCode); f.put("client_id", CLIENT_ID);
        Http.Response r = postForm(ORIGIN + "/oauth/token", f, 25000);
        Poll p = new Poll(); JSONObject o = r.json();
        if (r.ok() && !o.optString("access_token", "").isEmpty()) {
            p.state = "approved"; p.tokens = normalize(o, null); return p;
        }
        String code = o.optString("error", "").toLowerCase(Locale.ROOT); String desc = o.optString("error_description", "");
        if ("authorization_pending".equals(code) || "slow_down".equals(code)) { p.state = "pending"; return p; }
        if ("access_denied".equals(code)) { p.state = "denied"; p.error = "Hugging Face 승인이 거부되었습니다."; return p; }
        if ("expired_token".equals(code)) { p.state = "expired"; p.error = "Hugging Face 기기 코드가 만료되었습니다."; return p; }
        p.state = "error"; p.error = (desc.isEmpty() ? code : desc) + " (HTTP " + r.code + ")"; return p;
    }

    public static Tokens refresh(String refreshToken) throws Exception {
        if (refreshToken == null || refreshToken.trim().isEmpty()) throw new ApiException("Hugging Face 갱신 토큰이 없습니다. 다시 로그인하세요.", 401, "missing_refresh_token");
        Map<String,String> f = new LinkedHashMap<>(); f.put("grant_type", "refresh_token"); f.put("refresh_token", refreshToken); f.put("client_id", CLIENT_ID);
        Http.Response r = postForm(ORIGIN + "/oauth/token", f, 25000);
        if (!r.ok()) throw Http.error(r, "Hugging Face 로그인을 갱신하지 못했습니다");
        return normalize(r.json(), refreshToken);
    }

    private static Tokens normalize(JSONObject o, String fallbackRefresh) throws ApiException {
        String access = o.optString("access_token", "").trim(); String refresh = o.optString("refresh_token", "").trim();
        if (refresh.isEmpty() && fallbackRefresh != null) refresh = fallbackRefresh;
        double exp = o.optDouble("expires_in", 3600); if (!(exp > 0) || Double.isNaN(exp)) exp = 3600;
        if (access.isEmpty()) throw new ApiException("Hugging Face가 access token을 반환하지 않았습니다.", 0, "invalid_token_response");
        Tokens t = new Tokens(); t.accessToken = access; t.refreshToken = refresh; t.expiresAt = System.currentTimeMillis() + (long) (exp * 1000); return t;
    }
}
