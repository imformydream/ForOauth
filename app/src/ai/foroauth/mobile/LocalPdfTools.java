package ai.foroauth.mobile;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import org.json.JSONObject;
import java.io.File;
import java.io.FileOutputStream;
import java.util.List;
import java.util.UUID;

/** Client-side executors for crop_pdf_region and create_pdf. Protocol adapters call these through LocalToolRegistry. */
public final class LocalPdfTools {
    private LocalPdfTools() {}

    public static AppModels.DocumentAttachment findDocument(List<AppModels.ChatMessage> history, String docId) {
        if (history == null || docId == null) return null;
        for (int i = history.size() - 1; i >= 0; i--) {
            AppModels.ChatMessage m = history.get(i);
            if (m == null || m.documents == null) continue;
            for (AppModels.DocumentAttachment d : m.documents) if (docId.equals(d.docId)) return d;
        }
        return null;
    }

    public static JSONObject cropPdfRegion(Context context, List<AppModels.ChatMessage> history, String docId, int page, int ymin, int xmin, int ymax, int xmax, String label) throws Exception {
        AppModels.DocumentAttachment doc = findDocument(history, docId);
        if (doc == null) throw new Exception("PDF 문서를 찾지 못했습니다: " + docId);
        if (page < 1 || doc.pages == null || page > doc.pages.size()) throw new Exception("페이지 범위를 벗어났습니다: " + page);
        AppModels.ImageAttachment pageImage = doc.pages.get(page - 1);
        String source = pageImage.previewPath != null && !pageImage.previewPath.isEmpty() && new File(pageImage.previewPath).isFile() ? pageImage.previewPath : pageImage.filePath;
        if (source == null || !new File(source).isFile()) throw new Exception("페이지 캐시 파일이 없습니다.");
        BitmapFactory.Options bounds = new BitmapFactory.Options(); bounds.inJustDecodeBounds = true; BitmapFactory.decodeFile(source, bounds);
        int w = bounds.outWidth, h = bounds.outHeight; if (w <= 0 || h <= 0) throw new Exception("페이지 이미지를 읽을 수 없습니다.");
        BitmapFactory.Options opts = new BitmapFactory.Options(); opts.inSampleSize = 1; while (Math.max(w, h) / opts.inSampleSize > 3000) opts.inSampleSize *= 2;
        Bitmap original = BitmapFactory.decodeFile(source, opts); if (original == null) throw new Exception("페이지 디코딩 실패");
        try {
            int iw = original.getWidth(), ih = original.getHeight();
            ymin = Math.max(0, Math.min(1000, ymin)); ymax = Math.max(0, Math.min(1000, ymax)); xmin = Math.max(0, Math.min(1000, xmin)); xmax = Math.max(0, Math.min(1000, xmax));
            if (ymax <= ymin || xmax <= xmin) throw new Exception("잘못된 영역 좌표입니다.");
            int left = Math.max(0, Math.min(iw - 1, xmin * iw / 1000)), top = Math.max(0, Math.min(ih - 1, ymin * ih / 1000)), right = Math.max(left + 1, Math.min(iw, Math.round(xmax * iw / 1000f))), bottom = Math.max(top + 1, Math.min(ih, Math.round(ymax * ih / 1000f)));
            int minW = Math.min(iw - left, Math.max(1, Math.round(iw * 0.01f))), minH = Math.min(ih - top, Math.max(1, Math.round(ih * 0.01f))); if (right - left < minW) right = Math.min(iw, left + minW); if (bottom - top < minH) bottom = Math.min(ih, top + minH);
            Bitmap crop = Bitmap.createBitmap(original, left, top, right - left, bottom - top);
            String id = "crop_" + UUID.randomUUID().toString().replace("-", "").substring(0, 12);
            try { LocalAssetStore.saveBitmap(context, id, crop); } finally { if (!crop.isRecycled()) crop.recycle(); }
            JSONObject result = new JSONObject(); result.put("ok", true); result.put("tool", "crop_pdf_region"); result.put("doc_id", docId); result.put("page", page); result.put("label", label == null ? "" : label); result.put("asset_id", id); result.put("path", "local://" + id); result.put("width", right - left); result.put("height", bottom - top); result.put("normalized", new JSONObject().put("ymin", ymin).put("xmin", xmin).put("ymax", ymax).put("xmax", xmax)); return result;
        } finally { if (!original.isRecycled()) original.recycle(); }
    }

    public static JSONObject createPdf(Context context, List<AppModels.ChatMessage> history, String filename, String markdown) throws Exception {
        String base = filename == null || filename.trim().isEmpty() ? "ForOauth-" + System.currentTimeMillis() : filename.trim(); base = base.replaceAll("[\\\\/:*?\"<>|]", "_"); if (!base.toLowerCase(java.util.Locale.ROOT).endsWith(".pdf")) base += ".pdf";
        File dir = new File(context.getFilesDir(), "generated_docs"); if (!dir.exists() && !dir.mkdirs()) throw new Exception("생성 문서 폴더를 만들지 못했습니다."); final File file = new File(dir, base); if (!file.getCanonicalPath().startsWith(dir.getCanonicalPath() + File.separator)) throw new Exception("잘못된 파일 이름입니다.");
        int pages; FileOutputStream out = new FileOutputStream(file); try { pages = DocumentExporter.renderPdf(context, markdown == null ? "" : markdown, out); out.flush(); } finally { out.close(); }
        AppModels.DocumentAttachment doc = new AppModels.DocumentAttachment(base, "application/pdf", "[생성된 PDF 문서: " + base + " · " + pages + "페이지 · " + file.length() + " bytes]"); doc.docId = "gen_" + UUID.randomUUID().toString().replace("-", "").substring(0, 12); doc.totalPages = pages; doc.filePath = file.getAbsolutePath();
        LocalToolRegistry.lastCreatedDocument = doc;
        JSONObject result = new JSONObject(); result.put("ok", true); result.put("tool", "create_pdf"); result.put("filename", base); result.put("pages", pages); result.put("bytes", file.length()); result.put("doc_id", doc.docId); result.put("path", file.getAbsolutePath()); return result;
    }
}
