package ai.foroauth.mobile;

import org.json.JSONArray;
import org.json.JSONObject;

import ai.foroauth.mobile.AppModels.ChatMessage;
import ai.foroauth.mobile.AppModels.ImageAttachment;
import ai.foroauth.mobile.AppModels.DocumentAttachment;

/** Wire-format builders for image-bearing user turns across OpenAI, Responses and Anthropic protocols. */
public final class ImagePayloads {
    private ImagePayloads() {}

    private static boolean hasImages(ChatMessage m) { return m.images != null && !m.images.isEmpty(); }

    /** Inline plain-text/code attachments are sent as delimited context to any text-capable model. */
    public static String effectiveText(ChatMessage m) {
        String base = m.content == null ? "" : m.content;
        if (!"user".equals(m.role) || m.documents == null || m.documents.isEmpty()) return base;
        StringBuilder b = new StringBuilder(base);
        for (AppModels.DocumentAttachment d : m.documents) {
            if (b.length() > 0) b.append("\n\n");
            b.append("[첨부 파일: ").append(d.name).append(" · ").append(d.mime).append("]\n```\n").append(d.text).append("\n```");
            if (d.docId != null && !d.docId.isEmpty()) { b.append("\n[LOCAL PDF METADATA doc_id=").append(d.docId).append(" total_pages=").append(d.totalPages); if (!d.assets.isEmpty()) { b.append(" images:"); for (DocumentAttachment.AssetInfo a : d.assets) b.append(" local://").append(a.id).append("(page=").append(a.page).append(",").append(a.width).append("x").append(a.height).append(")").append(","); } b.append("]"); }
        }
        return b.toString();
    }

    public static final String FILE_URI = "foroauth-local-uri:";
    public static final String FILE_B64 = "foroauth-local-b64:";

    public static JSONObject openAiMessage(ChatMessage m) throws Exception { return openAiMessage(m, false); }
    public static JSONObject openAiMessage(ChatMessage m, boolean lazyFiles) throws Exception {
        JSONObject o = new JSONObject(); o.put("role", m.role);
        String content = effectiveText(m);
        if ("user".equals(m.role) && hasImages(m)) {
            JSONArray parts = new JSONArray();
            if (!content.isEmpty()) { JSONObject t = new JSONObject(); t.put("type", "text"); t.put("text", content); parts.put(t); }
            for (ImageAttachment img : m.images) { JSONObject p = new JSONObject(); p.put("type", "image_url"); JSONObject u = new JSONObject(); u.put("url", lazyFiles && img.hasFile() ? FILE_URI + img.mime + ":" + img.filePath : img.dataUri()); p.put("image_url", u); parts.put(p); }
            o.put("content", parts);
        } else o.put("content", content);
        return o;
    }

    public static JSONObject responsesMessage(ChatMessage m) throws Exception { return responsesMessage(m, false); }
    public static JSONObject responsesMessage(ChatMessage m, boolean lazyFiles) throws Exception {
        JSONObject msg = new JSONObject(); msg.put("role", m.role); JSONArray parts = new JSONArray(); String content = effectiveText(m);
        if ("user".equals(m.role) && hasImages(m)) {
            for (ImageAttachment img : m.images) { JSONObject p = new JSONObject(); p.put("type", "input_image"); p.put("image_url", lazyFiles && img.hasFile() ? FILE_URI + img.mime + ":" + img.filePath : img.dataUri()); parts.put(p); }
            if (!content.isEmpty()) { JSONObject p = new JSONObject(); p.put("type", "input_text"); p.put("text", content); parts.put(p); }
        } else { JSONObject p = new JSONObject(); p.put("type", "user".equals(m.role) ? "input_text" : "output_text"); p.put("text", content); parts.put(p); }
        msg.put("content", parts); return msg;
    }

    public static JSONObject anthropicMessage(ChatMessage m) throws Exception { return anthropicMessage(m, false); }
    public static JSONObject anthropicMessage(ChatMessage m, boolean lazyFiles) throws Exception {
        JSONObject msg = new JSONObject(); msg.put("role", m.role); String content = effectiveText(m);
        if ("user".equals(m.role) && hasImages(m)) {
            JSONArray parts = new JSONArray();
            for (ImageAttachment img : m.images) { JSONObject p = new JSONObject(); p.put("type", "image"); JSONObject src = new JSONObject(); src.put("type", "base64"); src.put("media_type", img.mime); src.put("data", lazyFiles && img.hasFile() ? FILE_B64 + img.filePath : img.encoded()); p.put("source", src); parts.put(p); }
            if (!content.isEmpty()) { JSONObject p = new JSONObject(); p.put("type", "text"); p.put("text", content); parts.put(p); }
            msg.put("content", parts);
        } else msg.put("content", content);
        return msg;
    }
}
