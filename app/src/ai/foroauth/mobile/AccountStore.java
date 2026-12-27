package ai.foroauth.mobile;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

import ai.foroauth.mobile.AppModels.ChatMessage;
import ai.foroauth.mobile.AppModels.CoralSession;
import ai.foroauth.mobile.AppModels.OpenCodeSession;

/**
 * Durable credentials and conversation history. Secrets only ever leave this
 * class as values passed to the network clients; they are never written to the
 * plain preferences file or logs.
 */
public final class AccountStore {
    private static final String K_CORAL = "coral_session_v1";
    private static final String K_OPENCODE = "opencode_session_v1";

    private final SecureVault vault;
    private final SharedPreferences plain;
    private static final String K_ROUTER = "openrouter_session_v1";
    private static final String K_DYNAMIC = "dynamic_providers_v1";
    private static final String K_CONVERSATIONS = "conversation_index_v1";
    private final java.util.LinkedHashMap<String, AppModels.DynamicProviderSession> dynamicProviders = new java.util.LinkedHashMap<>();
    private final java.util.LinkedHashMap<String, AppModels.ConversationMeta> conversations = new java.util.LinkedHashMap<>();
    private CoralSession coral;
    private OpenCodeSession openCode;
    private AppModels.RouterSession router;

    public AccountStore(Context context, SecureVault vault) {
        this.vault = vault;
        this.plain = context.getApplicationContext().getSharedPreferences("foroauth_data", Context.MODE_PRIVATE);
        load();
    }

    private void load() {
        try {
            String rawCoral = vault.getString(K_CORAL);
            if (rawCoral != null) {
                JSONObject o = new JSONObject(rawCoral);
                String key = o.optString("apiKey", "");
                if (!key.isEmpty()) coral = new CoralSession(key, o.optLong("savedAt", 0L));
            }
        } catch (Exception ignored) {
            coral = null;
        }
        try {
            String rawOc = vault.getString(K_OPENCODE);
            if (rawOc != null) {
                JSONObject o = new JSONObject(rawOc);
                OpenCodeSession s = new OpenCodeSession();
                s.clientId = o.optString("clientId", "");
                s.accessToken = o.optString("accessToken", "");
                s.refreshToken = o.optString("refreshToken", "");
                s.expiresAt = o.optLong("expiresAt", 0L);
                s.refreshAt = o.optLong("refreshAt", 0L);
                s.orgId = o.optString("orgId", "");
                s.orgName = o.optString("orgName", s.orgId);
                if (o.has("refreshedAt") && !o.isNull("refreshedAt")) s.refreshedAt = o.optLong("refreshedAt");
                if (!s.clientId.isEmpty() && !s.accessToken.isEmpty() && !s.refreshToken.isEmpty() && !s.orgId.isEmpty()) {
                    openCode = s;
                }
            }
        } catch (Exception ignored) {
            openCode = null;
        }
        try {
            String rawRouter = vault.getString(K_ROUTER);
            if (rawRouter != null) {
                JSONObject o = new JSONObject(rawRouter);
                String key = o.optString("apiKey", "");
                if (!key.isEmpty()) router = new AppModels.RouterSession(key, o.optString("authKind", "oauth"), o.optLong("savedAt", 0L));
            }
        } catch (Exception ignored) { router = null; }
        try {
            String raw = vault.getString(K_DYNAMIC);
            if (raw != null) {
                JSONArray arr = new JSONArray(raw);
                for (int i = 0; i < arr.length(); i++) {
                    JSONObject o = arr.optJSONObject(i); if (o == null) continue;
                    AppModels.DynamicProviderSession s = new AppModels.DynamicProviderSession();
                    s.id = o.optString("id", ""); s.name = o.optString("name", s.id); s.apiBase = o.optString("apiBase", ""); s.apiKey = o.optString("apiKey", "");
                    s.authKind = o.optString("authKind", "api_key"); s.refreshToken = o.optString("refreshToken", ""); s.expiresAt = o.optLong("expiresAt", 0L); s.clientId = o.optString("clientId", "");
                    s.models = ModelCache.decode(o.optString("models", "[]"));
                    if (!s.id.isEmpty() && !s.apiKey.isEmpty() && !s.models.isEmpty()) dynamicProviders.put(s.id, s);
                }
            }
        } catch (Exception ignored) { dynamicProviders.clear(); }
        try {
            String rawIndex = vault.getString(K_CONVERSATIONS);
            if (rawIndex != null) {
                JSONArray arr = new JSONArray(rawIndex);
                for (int i = 0; i < arr.length(); i++) {
                    JSONObject o = arr.optJSONObject(i); if (o == null) continue;
                    AppModels.ConversationMeta m = new AppModels.ConversationMeta();
                    m.id = o.optString("id", ""); m.provider = o.optString("provider", ""); m.providerName = o.optString("providerName", "");
                    m.dynamicId = o.optString("dynamicId", ""); m.modelId = o.optString("modelId", ""); m.title = o.optString("title", "새 채팅");
                    m.preview = o.optString("preview", ""); m.updatedAt = o.optLong("updatedAt", 0L);
                    if (!m.id.isEmpty() && !m.provider.isEmpty()) conversations.put(m.id, m);
                }
            }
        } catch (Exception ignored) { conversations.clear(); }
    }

    private void persistConversations() {
        try {
            JSONArray arr = new JSONArray();
            for (AppModels.ConversationMeta m : conversations.values()) {
                JSONObject o = new JSONObject(); o.put("id", m.id); o.put("provider", m.provider); o.put("providerName", m.providerName); o.put("dynamicId", m.dynamicId); o.put("modelId", m.modelId); o.put("title", m.title); o.put("preview", m.preview); o.put("updatedAt", m.updatedAt); arr.put(o);
            }
            vault.putString(K_CONVERSATIONS, arr.toString());
        } catch (Exception ignored) { }
    }

    private static String convStorageKey(String id) { return "conversation_" + id.replaceAll("[^a-zA-Z0-9_-]", "_"); }

    public synchronized List<AppModels.ConversationMeta> getConversations() {
        List<AppModels.ConversationMeta> out = new ArrayList<>(conversations.values());
        java.util.Collections.sort(out, new java.util.Comparator<AppModels.ConversationMeta>() { @Override public int compare(AppModels.ConversationMeta a, AppModels.ConversationMeta b) { return Long.compare(b.updatedAt, a.updatedAt); } });
        return out;
    }

    public synchronized AppModels.ConversationMeta getConversation(String id) { return id == null ? null : conversations.get(id); }

    public synchronized AppModels.ConversationMeta getLastConversation(String provider, String dynamicId) {
        AppModels.ConversationMeta best = null;
        for (AppModels.ConversationMeta m : conversations.values()) {
            if (!provider.equals(m.provider)) continue;
            if ("dynamic".equals(provider) && (dynamicId == null || !dynamicId.equals(m.dynamicId))) continue;
            if (best == null || m.updatedAt > best.updatedAt) best = m;
        }
        return best;
    }

    public synchronized void upsertConversation(AppModels.ConversationMeta meta) { if (meta == null || meta.id.isEmpty()) return; conversations.put(meta.id, meta); persistConversations(); }

    public synchronized void touchConversation(String id, long updatedAt, String preview) {
        AppModels.ConversationMeta m = conversations.get(id); if (m == null) return;
        m.updatedAt = updatedAt; if (preview != null) m.preview = preview; persistConversations();
    }

    public synchronized void deleteConversation(String id) {
        if (id == null || id.isEmpty()) return;
        conversations.remove(id); vault.remove("chat_" + convStorageKey(id) + "_v1"); persistConversations();
    }

    public synchronized void deleteConversationsForProvider(String provider, String dynamicId) {
        List<String> ids = new ArrayList<>();
        for (AppModels.ConversationMeta m : conversations.values()) {
            if (provider.equals(m.provider) && (!"dynamic".equals(provider) || dynamicId == null || dynamicId.equals(m.dynamicId))) ids.add(m.id);
        }
        for (String id : ids) { conversations.remove(id); vault.remove("chat_" + convStorageKey(id) + "_v1"); }
        if (!ids.isEmpty()) persistConversations();
    }

    public synchronized void saveConversationMessages(String conversationId, List<ChatMessage> messages) { if (conversationId == null || !conversations.containsKey(conversationId)) return; saveMessages(convStorageKey(conversationId), messages); }
    public List<ChatMessage> loadConversationMessages(String conversationId) { return loadMessages(convStorageKey(conversationId)); }

    private void persistDynamic() {
        try {
            JSONArray arr = new JSONArray();
            for (AppModels.DynamicProviderSession s : dynamicProviders.values()) {
                JSONObject o = new JSONObject(); o.put("id", s.id); o.put("name", s.name); o.put("apiBase", s.apiBase); o.put("apiKey", s.apiKey);
                o.put("authKind", s.authKind == null ? "api_key" : s.authKind); o.put("refreshToken", s.refreshToken == null ? "" : s.refreshToken); o.put("expiresAt", s.expiresAt); o.put("clientId", s.clientId == null ? "" : s.clientId); o.put("models", ModelCache.encode(s.models)); arr.put(o);
            }
            vault.putString(K_DYNAMIC, arr.toString());
        } catch (Exception e) { throw new IllegalStateException("동적 제공자 연결을 저장하지 못했습니다.", e); }
    }

    public synchronized java.util.List<AppModels.DynamicProviderSession> getDynamicProviders() { return new ArrayList<>(dynamicProviders.values()); }
    public synchronized AppModels.DynamicProviderSession getDynamicProvider(String id) { return id == null ? null : dynamicProviders.get(id); }
    public synchronized void saveDynamicProvider(AppModels.DynamicProviderSession s) { dynamicProviders.put(s.id, s); persistDynamic(); }
    public synchronized void removeDynamicProvider(String id) { dynamicProviders.remove(id); persistDynamic(); }

    public synchronized AppModels.RouterSession getRouter() { return router; }

    public synchronized void saveRouter(AppModels.RouterSession session) {
        try {
            JSONObject o = new JSONObject();
            o.put("apiKey", session.apiKey); o.put("authKind", session.authKind); o.put("savedAt", session.savedAt);
            vault.putString(K_ROUTER, o.toString());
            router = session;
        } catch (Exception e) { throw new IllegalStateException("OpenRouter 연결을 저장하지 못했습니다.", e); }
    }

    public synchronized void clearRouter() { router = null; vault.remove(K_ROUTER); }

    public synchronized CoralSession getCoral() {
        return coral;
    }

    public synchronized void saveCoral(CoralSession session) {
        try {
            JSONObject o = new JSONObject();
            o.put("apiKey", session.apiKey);
            o.put("savedAt", session.savedAt);
            vault.putString(K_CORAL, o.toString());
            coral = session;
        } catch (Exception e) {
            throw new IllegalStateException("CoralBricks 로그인을 저장하지 못했습니다.", e);
        }
    }

    public synchronized void clearCoral() {
        coral = null;
        vault.remove(K_CORAL);
    }

    public synchronized OpenCodeSession getOpenCode() {
        return openCode == null ? null : openCode.copy();
    }

    public synchronized void saveOpenCode(OpenCodeSession session) {
        try {
            JSONObject o = new JSONObject();
            o.put("version", 1);
            o.put("clientId", session.clientId);
            o.put("accessToken", session.accessToken);
            o.put("refreshToken", session.refreshToken);
            o.put("expiresAt", session.expiresAt);
            o.put("refreshAt", session.refreshAt);
            o.put("orgId", session.orgId);
            o.put("orgName", session.orgName);
            if (session.refreshedAt != null) o.put("refreshedAt", session.refreshedAt.longValue());
            else o.put("refreshedAt", JSONObject.NULL);
            vault.putString(K_OPENCODE, o.toString());
            openCode = session.copy();
        } catch (Exception e) {
            throw new IllegalStateException("OpenCode 로그인을 저장하지 못했습니다.", e);
        }
    }

    public synchronized void clearOpenCode() {
        openCode = null;
        vault.remove(K_OPENCODE);
    }

    public void saveMessages(String provider, List<ChatMessage> messages) {
        try {
            JSONArray arr = new JSONArray();
            for (ChatMessage m : messages) {
                JSONObject o = new JSONObject();
                o.put("role", m.role);
                o.put("content", m.content == null ? "" : m.content);
                o.put("reasoning", m.reasoning == null ? "" : m.reasoning);
                if (m.images != null && !m.images.isEmpty()) {
                    JSONArray imgs = new JSONArray();
                    for (AppModels.ImageAttachment img : m.images) {
                        if (img.internal) continue; // Stored once under the owning document's pages; reconstructed on load.
                        JSONObject io = new JSONObject(); io.put("mime", img.mime); io.put("base64", img.base64); imgs.put(io);
                    }
                    o.put("images", imgs);
                }
                if (m.documents != null && !m.documents.isEmpty()) {
                    JSONArray docs = new JSONArray();
                    for (AppModels.DocumentAttachment doc : m.documents) { JSONObject jo = new JSONObject(); jo.put("name", doc.name); jo.put("mime", doc.mime); jo.put("text", doc.text); if (doc.filePath != null && !doc.filePath.isEmpty()) jo.put("filePath", doc.filePath); if (doc.pages != null && !doc.pages.isEmpty()) { JSONArray pg = new JSONArray(); for (AppModels.ImageAttachment p : doc.pages) { JSONObject po = new JSONObject(); po.put("mime", p.mime); if (p.hasFile()) { po.put("file", p.filePath); if (p.previewPath != null && !p.previewPath.isEmpty()) po.put("preview", p.previewPath); } else po.put("base64", p.base64 == null ? "" : p.base64); pg.put(po); } jo.put("pages", pg); } if (doc.docId != null && !doc.docId.isEmpty()) { jo.put("docId", doc.docId); jo.put("totalPages", doc.totalPages); JSONArray aa = new JSONArray(); for (AppModels.DocumentAttachment.AssetInfo a : doc.assets) { JSONObject ao = new JSONObject(); ao.put("id", a.id); ao.put("page", a.page); ao.put("width", a.width); ao.put("height", a.height); ao.put("alt", a.alt); aa.put(ao); } jo.put("assets", aa); } docs.put(jo); }
                    o.put("documents", docs);
                }
                arr.put(o);
            }
            vault.putString("chat_" + provider + "_v1", arr.toString());
        } catch (Exception ignored) {
            // A failed history write never breaks the live conversation.
        }
    }

    public List<ChatMessage> loadMessages(String provider) {
        List<ChatMessage> out = new ArrayList<>();
        String raw = vault.getString("chat_" + provider + "_v1");
        if (raw == null) return out;
        try {
            JSONArray arr = new JSONArray(raw);
            for (int i = 0; i < arr.length(); i++) {
                JSONObject o = arr.optJSONObject(i);
                if (o == null) continue;
                String role = o.optString("role", "");
                if (!"user".equals(role) && !"assistant".equals(role)) continue;
                ChatMessage msg = new ChatMessage(role, o.optString("content", ""), o.optString("reasoning", ""));
                JSONArray imgs = o.optJSONArray("images");
                if (imgs != null && "user".equals(role)) for (int j = 0; j < imgs.length(); j++) {
                    JSONObject io = imgs.optJSONObject(j); if (io == null) continue;
                    String mime = io.optString("mime", "image/jpeg"), data = io.optString("base64", "");
                    if (!data.isEmpty()) msg.images.add(new AppModels.ImageAttachment(mime, data, io.optBoolean("internal", false)));
                }
                JSONArray docs = o.optJSONArray("documents");
                if (docs != null && "user".equals(role)) for (int j = 0; j < docs.length(); j++) {
                    JSONObject jo = docs.optJSONObject(j); if (jo == null) continue;
                    String text = jo.optString("text", ""); if (!text.isEmpty()) { AppModels.DocumentAttachment doc = new AppModels.DocumentAttachment(jo.optString("name", "document.txt"), jo.optString("mime", "text/plain"), text); JSONArray pg = jo.optJSONArray("pages"); if (pg != null) for (int k = 0; k < pg.length(); k++) { JSONObject po = pg.optJSONObject(k); if (po != null) { String pd = po.optString("base64", ""); String pf = po.optString("file", ""); if (!pf.isEmpty() && new java.io.File(pf).isFile()) { AppModels.ImageAttachment internalPage = new AppModels.ImageAttachment(po.optString("mime", "image/jpeg"), "", true); internalPage.filePath = pf; internalPage.previewPath = po.optString("preview", ""); doc.pages.add(internalPage); msg.images.add(internalPage); } else if (!pd.isEmpty()) { AppModels.ImageAttachment internalPage = new AppModels.ImageAttachment(po.optString("mime", "image/jpeg"), pd, true); doc.pages.add(internalPage); msg.images.add(internalPage); } } } doc.docId = jo.optString("docId", ""); doc.filePath = jo.optString("filePath", ""); doc.totalPages = jo.optInt("totalPages", 0); JSONArray aa = jo.optJSONArray("assets"); if (aa != null) for (int ai = 0; ai < aa.length(); ai++) { JSONObject ao = aa.optJSONObject(ai); if (ao != null) doc.assets.add(new AppModels.DocumentAttachment.AssetInfo(ao.optString("id", ""), ao.optInt("page", 0), ao.optInt("width", 0), ao.optInt("height", 0), ao.optString("alt", ""))); } msg.documents.add(doc); }
                }
                out.add(msg);
            }
        } catch (Exception ignored) {
            out.clear();
        }
        return out;
    }

    public SharedPreferences plain() {
        return plain;
    }
}
