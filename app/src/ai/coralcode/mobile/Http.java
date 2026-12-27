package ai.coralcode.mobile;

import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.Map;

/** Tiny HttpURLConnection client. All calls run on background executors. */
public final class Http {
    public static final String USER_AGENT = "ModuuiAI/1.0 (Android; OAuth)";

    private Http() {}

    public static final class Response {
        public final int code;
        public final String body;
        public final String contentType;

        Response(int code, String body, String contentType) {
            this.code = code;
            this.body = body == null ? "" : body;
            this.contentType = contentType == null ? "" : contentType;
        }

        public boolean ok() {
            return code >= 200 && code < 300;
        }

        public JSONObject json() {
            try {
                return new JSONObject(body);
            } catch (Exception e) {
                return new JSONObject();
            }
        }
    }

    public static Response request(String method, String url, Map<String, String> headers, String body,
                                   int connectTimeoutMs, int readTimeoutMs) throws IOException {
        HttpURLConnection connection = (HttpURLConnection) new URL(url).openConnection();
        try {
            connection.setRequestMethod(method);
            connection.setConnectTimeout(connectTimeoutMs);
            connection.setReadTimeout(readTimeoutMs);
            connection.setUseCaches(false);
            connection.setInstanceFollowRedirects(true);
            connection.setRequestProperty("Accept-Encoding", "identity");
            connection.setRequestProperty("User-Agent", USER_AGENT);
            if (headers != null) {
                for (Map.Entry<String, String> e : headers.entrySet()) {
                    connection.setRequestProperty(e.getKey(), e.getValue());
                }
            }
            if (body != null) {
                byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
                connection.setDoOutput(true);
                connection.setFixedLengthStreamingMode(bytes.length);
                if (!containsHeader(headers, "Content-Type")) {
                    connection.setRequestProperty("Content-Type", "application/json; charset=utf-8");
                }
                OutputStream out = connection.getOutputStream();
                try {
                    out.write(bytes);
                    out.flush();
                } finally {
                    out.close();
                }
            }
            int code = connection.getResponseCode();
            InputStream stream = code >= 400 ? connection.getErrorStream() : connection.getInputStream();
            String text = stream == null ? "" : readAll(stream);
            return new Response(code, text, connection.getContentType());
        } finally {
            connection.disconnect();
        }
    }

    public static Response get(String url, Map<String, String> headers, int readTimeoutMs) throws IOException {
        return request("GET", url, headers, null, 20000, readTimeoutMs);
    }

    public static Response post(String url, Map<String, String> headers, String body, int readTimeoutMs) throws IOException {
        return request("POST", url, headers, body, 20000, readTimeoutMs);
    }

    private static boolean containsHeader(Map<String, String> headers, String name) {
        if (headers == null) return false;
        for (String key : headers.keySet()) {
            if (key != null && key.equalsIgnoreCase(name)) return true;
        }
        return false;
    }

    public static String readAll(InputStream input) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] buffer = new byte[8192];
        int n;
        while ((n = input.read(buffer)) != -1) out.write(buffer, 0, n);
        return new String(out.toByteArray(), StandardCharsets.UTF_8);
    }

    /** Extract a human-meaningful and machine-readable error from an upstream body. */
    public static ApiException error(Response response, String fallback) {
        JSONObject obj = response.json();
        JSONObject errObj = obj.optJSONObject("error");
        String code = "";
        String message = "";
        if (errObj != null) {
            message = errObj.optString("message", "").trim();
            code = errObj.optString("code", "").trim();
            if (code.isEmpty()) code = errObj.optString("type", "").trim();
        }
        if (message.isEmpty()) {
            Object err = obj.opt("error");
            if (err instanceof String) {
                String s = ((String) err).trim();
                if (code.isEmpty()) code = s;
                String desc = obj.optString("error_description", "").trim();
                message = desc.isEmpty() ? s : desc;
            }
        }
        if (message.isEmpty()) message = obj.optString("message", "").trim();
        if (message.isEmpty()) message = obj.optString("detail", "").trim();
        if (message.isEmpty()) {
            String raw = response.body.trim();
            if (raw.startsWith("<")) raw = "";
            if (raw.length() > 500) raw = raw.substring(0, 500);
            message = raw;
        }
        if (message.isEmpty()) message = fallback + " (HTTP " + response.code + ")";
        return new ApiException(message, response.code, code);
    }

    public static boolean isTerminalOAuthCode(String code) {
        if (code == null) return false;
        String c = code.toLowerCase(java.util.Locale.US);
        return c.equals("invalid_grant") || c.equals("invalid_client") || c.equals("unauthorized_client")
                || c.equals("access_denied") || c.equals("invalid_token") || c.equals("missing_refresh_token");
    }

    public static String utf8(String value) {
        if (value == null) return "";
        try {
            return new String(value.getBytes(StandardCharsets.ISO_8859_1), StandardCharsets.UTF_8);
        } catch (Exception e) {
            return value;
        }
    }
}
