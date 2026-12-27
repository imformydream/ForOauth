package ai.foroauth.mobile;

import android.util.Base64;

import java.util.ArrayList;
import java.util.List;

/** Plain data objects shared by the Android UI and the two OAuth-backed clients. */
public final class AppModels {
    private AppModels() {}

    public static final class CoralSession {
        public String apiKey;
        public long savedAt;

        public CoralSession(String apiKey, long savedAt) {
            this.apiKey = apiKey;
            this.savedAt = savedAt;
        }
    }

    public static final class OpenCodeSession {
        public String clientId;
        public String accessToken;
        public String refreshToken;
        public long expiresAt;
        public long refreshAt;
        public String orgId;
        public String orgName;
        public Long refreshedAt;

        public OpenCodeSession copy() {
            OpenCodeSession s = new OpenCodeSession();
            s.clientId = clientId;
            s.accessToken = accessToken;
            s.refreshToken = refreshToken;
            s.expiresAt = expiresAt;
            s.refreshAt = refreshAt;
            s.orgId = orgId;
            s.orgName = orgName;
            s.refreshedAt = refreshedAt;
            return s;
        }
    }

    public static final class RouterSession {
        public String apiKey;
        public String authKind; // oauth | api_key
        public long savedAt;
        public RouterSession(String apiKey, String authKind, long savedAt) {
            this.apiKey = apiKey; this.authKind = authKind; this.savedAt = savedAt;
        }
    }

    public static final class ConversationMeta {
        public String id = "";
        public String provider = "";
        public String providerName = "";
        public String dynamicId = "";
        public String modelId = "";
        public String title = "";
        public String preview = "";
        public long updatedAt = 0L;
    }

    public static final class DynamicProviderSession {
        public String id, name, apiBase, apiKey;
        public String authKind = "api_key";
        public String refreshToken = "";
        public String clientId = "";
        public long expiresAt = 0L;
        public List<ModelInfo> models = new ArrayList<>();
    }

    public static final class ImageAttachment {
        public String mime = "image/jpeg";
        public String base64 = "";
        public ImageAttachment() {}
        public boolean internal = false;
        public String filePath = "";
        public String previewPath = "";
        public ImageAttachment(String mime, String base64) { this.mime = mime; this.base64 = base64; }
        public ImageAttachment(String mime, String base64, boolean internal) { this.mime = mime; this.base64 = base64; this.internal = internal; }
        public boolean hasFile() { return filePath != null && !filePath.isEmpty(); }
        public String encoded() {
            if (base64 != null && !base64.isEmpty()) return base64;
            if (!hasFile()) return "";
            try { byte[] raw = java.nio.file.Files.readAllBytes(java.nio.file.Paths.get(filePath)); return Base64.encodeToString(raw, Base64.NO_WRAP); }
            catch (Throwable t) { return ""; }
        }
        public String dataUri() { String payload = encoded(); return "data:" + mime + ";base64," + payload; }
    }

    public static final class DocumentAttachment {
        public String name = "document.txt";
        public String mime = "text/plain";
        public String text = "";
        public List<ImageAttachment> pages = new ArrayList<>();
        public java.util.List<AssetInfo> assets = new ArrayList<>();
        public String docId = "";
        public String filePath = "";
        public int totalPages = 0;
        public DocumentAttachment() {}
        public static final class AssetInfo { public String id = "", alt = ""; public int page = 0, width = 0, height = 0; public AssetInfo() {} public AssetInfo(String id, int page, int width, int height, String alt) { this.id = id; this.page = page; this.width = width; this.height = height; this.alt = alt == null ? "" : alt; } }
        public DocumentAttachment(String name, String mime, String text) { this.name = name; this.mime = mime; this.text = text; }
    }

    public static final class ChatMessage {
        public String role;
        public String content;
        public String reasoning;
        public List<ImageAttachment> images = new ArrayList<>();
        public List<DocumentAttachment> documents = new ArrayList<>();

        public ChatMessage(String role, String content, String reasoning) {
            this.role = role;
            this.content = content == null ? "" : content;
            this.reasoning = reasoning == null ? "" : reasoning;
        }
    }

    public static final class ModelInfo {
        public String id = "";
        public String name = "";
        public String provider = "";
        public String protocol = "chat"; // chat | responses | anthropic
        public int contextWindow;
        public int maxOutput;
        public boolean reasoning;
        public boolean image;
        public List<String> efforts = new ArrayList<>();

        public String meta() {
            List<String> parts = new ArrayList<>();
            if (contextWindow > 0) parts.add(contextLabel(contextWindow) + " context");
            if (reasoning) parts.add("추론");
            if (image) parts.add("이미지");
            return join(parts, " · ");
        }

        public String compactMeta() {
            List<String> parts = new ArrayList<>();
            if (contextWindow > 0) parts.add(contextLabel(contextWindow));
            if (reasoning) parts.add("추론");
            if (image) parts.add("이미지");
            return join(parts, " · ");
        }
    }

    public static final class CoralQuota {
        public String currency = "USD";
        public double balance;
        public long pendingCents;
        public String plan;
        public String status;
        public long tokensUsed;
        public long tokensRemaining;
        public long concurrency;
        public String periodEnd;
    }

    public static final class UsageMeter {
        public String id;
        public String label;
        public double percent;
        public String status;
        public String resetsAt;
    }

    public static final class UsageInfo {
        public String product = "";
        public List<UsageMeter> meters = new ArrayList<>();
        public String accessEndsAt = "";
    }

    public static String contextLabel(int tokens) {
        if (tokens >= 1000000) {
            double m = tokens / 1000000.0;
            if (Math.abs(m - Math.rint(m)) < 0.05) return ((int) Math.rint(m)) + "M";
            return String.format(java.util.Locale.US, "%.1fM", m);
        }
        if (tokens >= 1000) {
            int k = (int) Math.round(tokens / 1000.0);
            return k + "K";
        }
        return String.valueOf(tokens);
    }

    public static String join(List<String> parts, String sep) {
        StringBuilder b = new StringBuilder();
        for (String part : parts) {
            if (part == null || part.isEmpty()) continue;
            if (b.length() > 0) b.append(sep);
            b.append(part);
        }
        return b.toString();
    }
}
