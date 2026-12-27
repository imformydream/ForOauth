package ai.foroauth.mobile;

import android.content.Context;
import org.json.JSONArray;
import org.json.JSONObject;
import java.util.List;

/** Protocol-neutral local tool schemas, conditional activation and argument dispatch. Transport loops call into this registry. */
public final class LocalToolRegistry {
    public static final int MAX_ROUNDS = 6;
    private LocalToolRegistry() {}

    public static boolean hasPdfAttachments(List<AppModels.ChatMessage> history) {
        if (history == null) return false;
        for (int i = history.size() - 1; i >= 0; i--) { AppModels.ChatMessage m = history.get(i); if (m != null && "user".equals(m.role) && m.documents != null) for (AppModels.DocumentAttachment d : m.documents) if ("application/pdf".equals(d.mime) || (d.name != null && d.name.toLowerCase(java.util.Locale.ROOT).endsWith(".pdf"))) return true; }
        return false;
    }
    public static boolean userRequestsPdf(List<AppModels.ChatMessage> history) {
        if (history == null) return false;
        for (int i = history.size() - 1; i >= 0; i--) { AppModels.ChatMessage m = history.get(i); if (m == null) continue; if (!"user".equals(m.role)) continue; String t = (m.content == null ? "" : m.content).toLowerCase(java.util.Locale.ROOT); boolean pdf = t.contains("pdf") || t.contains("피디에프") || t.contains("문서"); boolean make = t.contains("만들") || t.contains("생성") || t.contains("내보") || t.contains("저장") || t.contains("정리") || t.contains("요약") || t.contains("crop") || t.contains("자르") || t.contains("create"); return pdf && make; }
        return false;
    }
    public static boolean shouldEnable(List<AppModels.ChatMessage> history) { return hasPdfAttachments(history) || userRequestsPdf(history); }

    public static String systemInstruction(boolean enabled) {
        if (!enabled) return "";
        return "You can use local tools in this conversation. PDF metadata lines provide doc_id, total_pages and extracted images as local://<assetId> with page and pixel dimensions. Use crop_pdf_region when a figure, table or region should be enlarged: doc_id, 1-based page, normalized integers ymin/xmin/ymax/xmax in 0..1000, optional label. It creates a safe local asset and returns local://<assetId>; when you can see images the cropped image is provided back to check accuracy and retry coordinates if needed. Use create_pdf to create a downloadable/attachable PDF: filename and markdown. Markdown may contain headings, lists, tables and images written on standalone lines exactly as ![caption](local://<assetId>). Only reference local:// asset IDs that were supplied by the attachment metadata or returned by crop_pdf_region. Do not invent or rewrite asset IDs or filesystem paths. When the user asks to summarize PDFs into one PDF, write the consolidated Korean summary in markdown and call create_pdf once with a descriptive filename. After a tool result, continue the answer and report what was created. Do not call tools when they are irrelevant. At most six tool rounds are allowed.";
    }

    private static JSONObject schema() throws Exception {
        JSONObject root = new JSONObject(); root.put("type", "object"); JSONObject props = new JSONObject(); JSONArray required = new JSONArray();
        // Descriptions are kept here once; wire-format adapters wrap these definitions appropriately.
        return root;
    }
    private static JSONObject prop(String type, String description, Integer min, Integer max) throws Exception { JSONObject p = new JSONObject(); p.put("type", type); p.put("description", description); if (min != null) { p.put("minimum", min); p.put("maximum", max); } return p; }

    private static JSONObject cropFunction() throws Exception {
        JSONObject f = new JSONObject(); f.put("name", "crop_pdf_region"); f.put("description", "Crop a region from a cached PDF page using normalized 0..1000 coordinates and save it as a local:// asset for viewing or embedding."); JSONObject s = new JSONObject(); s.put("type", "object"); JSONObject p = new JSONObject(); p.put("doc_id", prop("string", "PDF doc_id from attachment metadata", null, null)); p.put("page", prop("integer", "1-based page number", 1, Integer.MAX_VALUE)); p.put("ymin", prop("integer", "top edge, 0..1000", 0, 1000)); p.put("xmin", prop("integer", "left edge, 0..1000", 0, 1000)); p.put("ymax", prop("integer", "bottom edge, 0..1000", 0, 1000)); p.put("xmax", prop("integer", "right edge, 0..1000", 0, 1000)); p.put("label", prop("string", "optional human label", null, null)); s.put("properties", p); s.put("required", new JSONArray(new String[]{"doc_id", "page", "ymin", "xmin", "ymax", "xmax"})); f.put("parameters", s); return f;
    }
    private static JSONObject createFunction() throws Exception {
        JSONObject f = new JSONObject(); f.put("name", "create_pdf"); f.put("description", "Create a real A4 PDF with Korean text, Markdown formatting and local:// images in the app cache and attach it to the answer."); JSONObject s = new JSONObject(); s.put("type", "object"); JSONObject p = new JSONObject(); p.put("filename", prop("string", "output filename ending in .pdf", null, null)); p.put("markdown", prop("string", "Full markdown document. Standalone lines ![caption](local://assetId) embed extracted or cropped images.", null, null)); s.put("properties", p); s.put("required", new JSONArray(new String[]{"filename", "markdown"})); f.put("parameters", s); return f;
    }
    public static JSONArray functions() throws Exception { JSONArray a = new JSONArray(); a.put(cropFunction()); a.put(createFunction()); return a; }
    /** OpenAI Chat Completions: tools[].type=function, tools[].function={name,...}. */
    public static JSONArray chatCompletionsTools() throws Exception { JSONArray tools = new JSONArray(); for (int i = 0; i < functions().length(); i++) { JSONObject t = new JSONObject(); t.put("type", "function"); t.put("function", functions().get(i)); tools.put(t); } return tools; }
    /** OpenAI Responses: flat function tools. */
    public static JSONArray responsesTools() throws Exception { JSONArray tools = new JSONArray(); for (int i = 0; i < functions().length(); i++) { JSONObject f = functions().getJSONObject(i); JSONObject t = new JSONObject(); t.put("type", "function"); t.put("name", f.getString("name")); t.put("description", f.getString("description")); t.put("parameters", f.getJSONObject("parameters")); tools.put(t); } return tools; }
    /** Anthropic Messages: input_schema instead of parameters. */
    public static JSONArray anthropicTools() throws Exception { JSONArray tools = new JSONArray(); for (int i = 0; i < functions().length(); i++) { JSONObject f = functions().getJSONObject(i); JSONObject t = new JSONObject(); t.put("name", f.getString("name")); t.put("description", f.getString("description")); t.put("input_schema", f.getJSONObject("parameters")); tools.put(t); } return tools; }

    public static volatile AppModels.DocumentAttachment lastCreatedDocument;
    public static JSONObject execute(Context context, List<AppModels.ChatMessage> history, String name, JSONObject args) throws Exception {
        if (name == null) throw new Exception("도구 이름이 없습니다.");
        if ("crop_pdf_region".equals(name)) return LocalPdfTools.cropPdfRegion(context, history, args.optString("doc_id", ""), args.optInt("page", 0), args.optInt("ymin", -1), args.optInt("xmin", -1), args.optInt("ymax", -1), args.optInt("xmax", -1), args.optString("label", ""));
        if ("create_pdf".equals(name)) return LocalPdfTools.createPdf(context, history, args.optString("filename", ""), args.optString("markdown", ""));
        JSONObject error = new JSONObject(); error.put("ok", false); error.put("error", "Unknown local tool: " + name); return error;
    }
}
