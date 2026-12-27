package ai.foroauth.mobile;

import android.content.ContentResolver;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.pdf.PdfRenderer;
import android.net.Uri;
import android.os.ParcelFileDescriptor;
import android.util.Base64;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.TreeMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

import com.tom_roush.pdfbox.android.PDFBoxResourceLoader;
import com.tom_roush.pdfbox.pdmodel.PDDocument;
import com.tom_roush.pdfbox.text.PDFTextStripper;
import com.tom_roush.pdfbox.pdmodel.PDResources;
import com.tom_roush.pdfbox.pdmodel.PDPage;
import com.tom_roush.pdfbox.pdmodel.graphics.PDXObject;
import com.tom_roush.pdfbox.pdmodel.graphics.image.PDImageXObject;
import com.tom_roush.pdfbox.cos.COSName;

import ai.foroauth.mobile.AppModels.DocumentAttachment;
import ai.foroauth.mobile.AppModels.ImageAttachment;

/** Native extractors for PDF, DOCX, XLSX, PPTX, ODF, EPUB, RTF and UTF-8 text/code. No network or heavyweight SDK required. */
public final class DocumentExtractor {
    private static final int MAX_CHARS = Integer.MAX_VALUE;
    private static final int MAX_XML_BYTES = 64 * 1024 * 1024;
    
    private static final int MAX_PDF_DIM = 2200;

    public static final class Result {
        DocumentAttachment document;
        public final List<ImageAttachment> images = new ArrayList<>();
        public final List<ImageAttachment> pages = new ArrayList<>();
        public boolean hasExtractedText;
    }

    private DocumentExtractor() {}

    public static Result extract(Context context, Uri uri, String displayName, String mime) throws Exception {
        String name = displayName == null || displayName.trim().isEmpty() ? "document" : displayName.trim();
        String lower = name.toLowerCase(Locale.ROOT), m = mime == null ? "" : mime.toLowerCase(Locale.ROOT);
        Result out = new Result();
        if (m.equals("application/pdf") || lower.endsWith(".pdf")) {
            extractPdf(context, uri, name, out);
            return out;
        }
        if (lower.endsWith(".docx") || m.contains("wordprocessingml")) {
            String body = extractDocx(context, uri); out.document = new DocumentAttachment(name, m.isEmpty() ? "application/vnd.openxmlformats-officedocument.wordprocessingml.document" : m, limit("=== DOCX 문서: " + name + " ===\n" + body)); return out;
        }
        if (lower.endsWith(".xlsx") || m.contains("spreadsheetml")) {
            String body = extractXlsx(context, uri); out.document = new DocumentAttachment(name, m.isEmpty() ? "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet" : m, limit("=== XLSX 스프레드시트: " + name + " ===\n" + body)); return out;
        }
        if (lower.endsWith(".pptx") || m.contains("presentationml")) {
            String body = extractPptx(context, uri); out.document = new DocumentAttachment(name, m.isEmpty() ? "application/vnd.openxmlformats-officedocument.presentationml.presentation" : m, limit("=== PPTX 프레젠테이션: " + name + " ===\n" + body)); return out;
        }
        if (lower.endsWith(".odt") || lower.endsWith(".ods") || lower.endsWith(".odp") || lower.endsWith(".fodt") || lower.endsWith(".fods") || lower.endsWith(".fodp")) {
            String body = extractOpenDocument(context, uri); out.document = new DocumentAttachment(name, m.isEmpty() ? "application/vnd.oasis.opendocument" : m, limit("=== OpenDocument: " + name + " ===\n" + body)); return out;
        }
        if (lower.endsWith(".epub") || m.equals("application/epub+zip")) {
            String body = extractEpub(context, uri); out.document = new DocumentAttachment(name, "application/epub+zip", limit("=== EPUB: " + name + " ===\n" + body)); return out;
        }
        if (lower.endsWith(".rtf") || m.contains("rtf")) {
            String body = extractRtf(readBytes(context, uri, 64_000_000)); out.document = new DocumentAttachment(name, "application/rtf", limit(body)); return out;
        }
        if (isTextLike(name, m)) {
            byte[] raw = readBytes(context, uri, 64_000_000); for (byte b : raw) if (b == 0) throw new Exception("바이너리 파일 형식은 지원하지 않습니다: " + name);
            String text = new String(raw, StandardCharsets.UTF_8).replace("\uFEFF", ""); out.document = new DocumentAttachment(name, m.isEmpty() ? "text/plain" : m, limit(text)); return out;
        }
        throw new Exception("지원하지 않는 파일 형식: " + name + " · 지원: PDF, DOCX, XLSX, PPTX, ODT/ODS/ODP, EPUB, RTF, TXT/MD/CSV/JSON/XML/YAML/코드, 이미지");
    }

    private static String limit(String text) {
        if (text == null) return "";
        if (text.length() <= MAX_CHARS) return text;
        return text.substring(0, MAX_CHARS) + "\n… (문서가 길어 이하 생략)";
    }

    private static boolean isTextLike(String name, String mime) {
        String m = mime == null ? "" : mime.toLowerCase(Locale.ROOT); String n = name == null ? "" : name.toLowerCase(Locale.ROOT);
        if (m.startsWith("text/") || m.contains("json") || m.contains("xml") || m.contains("javascript") || m.contains("yaml") || m.contains("csv")) return true;
        String[] exts = {".txt", ".md", ".markdown", ".json", ".jsonl", ".csv", ".tsv", ".xml", ".yaml", ".yml", ".js", ".mjs", ".cjs", ".ts", ".tsx", ".jsx", ".java", ".kt", ".kts", ".gradle", ".groovy", ".py", ".c", ".h", ".cpp", ".hpp", ".cc", ".cs", ".go", ".rs", ".rb", ".php", ".swift", ".m", ".mm", ".dart", ".lua", ".r", ".sh", ".bash", ".zsh", ".bat", ".cmd", ".ps1", ".sql", ".html", ".htm", ".css", ".scss", ".less", ".vue", ".svelte", ".properties", ".toml", ".ini", ".cfg", ".conf", ".env", ".dockerfile", ".gitignore", ".log", ".srt", ".vtt", ".tex", ".proto", ".graphql", ".gql", ".diff", ".patch", ".makefile", ".cmake"};
        for (String e : exts) if (n.endsWith(e) || n.equals(e.substring(1))) return true;
        return false;
    }

    private static byte[] readBytes(Context context, Uri uri, int max) throws Exception {
        InputStream in = context.getContentResolver().openInputStream(uri); if (in == null) throw new Exception("파일을 열 수 없습니다.");
        try { ByteArrayOutputStream out = new ByteArrayOutputStream(); byte[] buf = new byte[8192]; int total = 0, n; while ((n = in.read(buf)) != -1) { total += n; if (total > max) throw new Exception("파일이 너무 큽니다."); out.write(buf, 0, n); } return out.toByteArray(); } finally { in.close(); }
    }

    private static void extractPdf(Context context, Uri uri, String name, Result out) throws Exception {
        ParcelFileDescriptor pfd = context.getContentResolver().openFileDescriptor(uri, "r");
        if (pfd == null) throw new Exception("PDF 파일을 열 수 없습니다.");
        PdfRenderer renderer = null; int totalPages = 0;
        try {
            renderer = new PdfRenderer(pfd); int total = renderer.getPageCount(); totalPages = total; if (total <= 0) throw new Exception("빈 PDF 파일입니다.");
            int count = total;
            File pageDir = new File(context.getFilesDir(), "pdf_pages/" + java.util.UUID.randomUUID().toString());
            if (!pageDir.exists() && !pageDir.mkdirs()) throw new Exception("PDF 페이지 저장 폴더를 만들지 못했습니다.");
            for (int i = 0; i < count; i++) {
                PdfRenderer.Page page = renderer.openPage(i);
                try {
                    int pw = page.getWidth(), ph = page.getHeight(); if (pw <= 0 || ph <= 0) continue;
                    int pct = Math.min(270, Math.max(100, (int) Math.round(MAX_PDF_DIM * 100.0 / Math.max(pw, ph))));
                    int bw = Math.max(1, pw * pct / 100), bh = Math.max(1, ph * pct / 100);
                    Bitmap bm = Bitmap.createBitmap(bw, bh, Bitmap.Config.ARGB_8888); bm.eraseColor(Color.WHITE);
                    try {
                        page.render(bm, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY);
                        File pageFile = new File(pageDir, String.format(Locale.ROOT, "%04d.jpg", i + 1));
                        File previewFile = new File(pageDir, String.format(Locale.ROOT, "view-%04d.jpg", i + 1));
                        FileOutputStream fos = new FileOutputStream(previewFile);
                        try { if (!bm.compress(Bitmap.CompressFormat.JPEG, 84, fos)) throw new Exception("PDF 페이지 미리보기 인코딩에 실패했습니다."); fos.flush(); } finally { fos.close(); }
                        if (previewFile.length() <= 0) throw new Exception("PDF 페이지 미리보기 파일이 비어 있습니다.");
                        int transportMax = 1280; float ts = Math.min(1f, transportMax / (float) Math.max(bw, bh));
                        int tw = Math.max(1, Math.round(bw * ts)), th = Math.max(1, Math.round(bh * ts));
                        Bitmap transport = ts < 1f ? Bitmap.createScaledBitmap(bm, tw, th, true) : bm;
                        try {
                            FileOutputStream tf = new FileOutputStream(pageFile);
                            try { if (!transport.compress(Bitmap.CompressFormat.JPEG, 60, tf)) throw new Exception("PDF 전송용 페이지 인코딩에 실패했습니다."); tf.flush(); } finally { tf.close(); }
                        } finally { if (transport != bm) transport.recycle(); }
                        if (pageFile.length() <= 0) throw new Exception("PDF 전송용 페이지 파일이 비어 있습니다.");
                        ImageAttachment pageImage = new ImageAttachment("image/jpeg", "", true); pageImage.filePath = pageFile.getAbsolutePath(); pageImage.previewPath = previewFile.getAbsolutePath(); out.images.add(pageImage); out.pages.add(pageImage);
                    }
                    finally { bm.recycle(); }
                } finally { page.close(); }
            }
        } finally { if (renderer != null) renderer.close(); pfd.close(); }
        if (out.pages.isEmpty()) throw new Exception("PDF 페이지를 이미지로 변환하지 못했습니다.");
        String extracted = ""; final String docId = "doc_" + java.util.UUID.randomUUID().toString().replace("-", "").substring(0, 12); final List<DocumentAttachment.AssetInfo> assets = new ArrayList<>();
        try {
            PDFBoxResourceLoader.init(context.getApplicationContext());
            InputStream textIn = context.getContentResolver().openInputStream(uri);
            if (textIn != null) {
                PDDocument pdf = null;
                try {
                    pdf = PDDocument.load(textIn); PDFTextStripper stripper = new PDFTextStripper(); stripper.setSortByPosition(true); stripper.setLineSeparator("\n"); extracted = stripper.getText(pdf).trim();
                    int pages = Math.min(totalPages, pdf.getNumberOfPages());
                    for (int p = 0; p < pages; p++) {
                        try {
                            PDPage pd = pdf.getPage(p); PDResources resources = pd.getResources(); if (resources == null) continue; int idx = 0;
                            for (COSName objName : resources.getXObjectNames()) {
                                PDXObject xo;
                                try { xo = resources.getXObject(objName); } catch (Throwable skip) { continue; }
                                if (!(xo instanceof PDImageXObject)) continue;
                                PDImageXObject image = (PDImageXObject) xo; int iw = image.getWidth(), ih = image.getHeight(); if (iw < 64 || ih < 64) continue;
                                Bitmap ib = null;
                                try {
                                    ib = image.getImage(); if (ib == null) continue;
                                    if (Math.max(ib.getWidth(), ib.getHeight()) > 1600) { float s = 1600f / Math.max(ib.getWidth(), ib.getHeight()); Bitmap scaled = Bitmap.createScaledBitmap(ib, Math.max(1, Math.round(ib.getWidth() * s)), Math.max(1, Math.round(ib.getHeight() * s)), true); ib.recycle(); ib = scaled; }
                                    String id = docId + "_p" + (p + 1) + "_img" + idx; idx++;
                                    LocalAssetStore.saveBitmap(context, id, ib); assets.add(new DocumentAttachment.AssetInfo(id, p + 1, ib.getWidth(), ib.getHeight(), "PDF p" + (p + 1) + " image " + idx));
                                } catch (Throwable ignoreImage) { if (ib != null && !ib.isRecycled()) ib.recycle(); }
                                finally { if (ib != null && !ib.isRecycled()) ib.recycle(); }
                            }
                        } catch (Throwable ignorePage) {}
                    }
                } catch (Throwable ignoreScan) {} finally { if (pdf != null) try { pdf.close(); } catch (Exception ignored) {} textIn.close(); }
            }
        } catch (Throwable ignored) { extracted = ""; }
        out.hasExtractedText = extracted != null && extracted.trim().length() > 0;
        StringBuilder body = new StringBuilder();
        body.append("[PDF 문서 첨부: ").append(name).append(" · 전체 ").append(totalPages).append("페이지]");
        if (out.hasExtractedText) body.append("\n[PDF 텍스트 레이어 추출 결과]\n").append(extracted).append("\n[추출 텍스트 끝]");
        else body.append("\n(이 PDF에는 추출 가능한 텍스트 레이어가 없습니다. 스캔 이미지 PDF는 페이지 이미지가 모델에 자동 전송되지 않으므로 내용을 읽게 하려면 OCR 텍스트를 함께 제공해야 합니다. 페이지 미리보기는 첨부 문서를 탭해 기기에서 확인할 수 있습니다.)");
        out.document = new DocumentAttachment(name, "application/pdf", limit(body.toString())); out.document.docId = docId; out.document.totalPages = totalPages; out.document.assets.addAll(assets);
    }

    private static String readEntry(ZipInputStream zip, int limit) throws Exception {
        ByteArrayOutputStream out = new ByteArrayOutputStream(); byte[] buf = new byte[8192]; int n, total = 0;
        while ((n = zip.read(buf)) != -1) { total += n; if (total > limit) throw new Exception("문서 내부 데이터가 너무 큽니다."); out.write(buf, 0, n); }
        return new String(out.toByteArray(), StandardCharsets.UTF_8);
    }

    private static String extractDocx(Context context, Uri uri) throws Exception {
        InputStream raw = context.getContentResolver().openInputStream(uri); if (raw == null) throw new Exception("DOCX를 열 수 없습니다.");
        ZipInputStream zip = new ZipInputStream(raw); StringBuilder result = new StringBuilder(); boolean found = false;
        try {
            ZipEntry e; while ((e = zip.getNextEntry()) != null) {
                if ("word/document.xml".equals(e.getName())) { found = true; String xml = readEntry(zip, MAX_XML_BYTES); Matcher m = Pattern.compile("(<w:t(?:\\s[^>]*)?>(.*?)</w:t>|</w:p>|<w:tab(?:\\s[^>]*)?/>|<w:br(?:\\s[^>]*)?/>|<w:cr(?:\\s[^>]*)?/>)", Pattern.DOTALL).matcher(xml);
                    while (m.find()) { if (m.group(2) != null) result.append(unescape(m.group(2))); else { String t = m.group(1); if (t.startsWith("</w:p")) result.append('\n'); else if (t.startsWith("<w:tab")) result.append('\t'); else result.append('\n'); } }
                } else if (e.getName().startsWith("word/header") || e.getName().startsWith("word/footer") || e.getName().startsWith("word/footnotes") || e.getName().startsWith("word/endnotes")) { String xml = readEntry(zip, MAX_XML_BYTES); Matcher m = Pattern.compile("<w:t(?:\\s[^>]*)?>(.*?)</w:t>|</w:p>", Pattern.DOTALL).matcher(xml); StringBuilder part = new StringBuilder(); while (m.find()) part.append(m.group(1) != null ? unescape(m.group(1)) : "\n"); if (part.toString().trim().length() > 0) result.append("\n[").append(e.getName()).append("]\n").append(part); }
            }
        } finally { zip.close(); raw.close(); }
        if (!found) throw new Exception("올바른 DOCX 문서가 아닙니다."); return result.toString().trim();
    }

    private static List<String> sharedStrings(String xml) {
        List<String> list = new ArrayList<>(); Matcher si = Pattern.compile("<si(?:\\s[^>]*)?>(.*?)</si>", Pattern.DOTALL).matcher(xml);
        while (si.find()) { StringBuilder b = new StringBuilder(); Matcher t = Pattern.compile("<t(?:\\s[^>]*)?>(.*?)</t>", Pattern.DOTALL).matcher(si.group(1)); while (t.find()) b.append(unescape(t.group(1))); list.add(b.toString()); }
        return list;
    }

    private static String extractXlsx(Context context, Uri uri) throws Exception {
        InputStream raw = context.getContentResolver().openInputStream(uri); if (raw == null) throw new Exception("XLSX를 열 수 없습니다.");
        ZipInputStream zip = new ZipInputStream(raw); List<String> shared = new ArrayList<>(); TreeMap<Integer,String> sheets = new TreeMap<>(); boolean found = false;
        try {
            ZipEntry e; while ((e = zip.getNextEntry()) != null) {
                String n = e.getName();
                if ("xl/sharedStrings.xml".equals(n)) shared = sharedStrings(readEntry(zip, MAX_XML_BYTES));
                else if (n.matches("xl/worksheets/sheet\\d+\\.xml")) { found = true; Matcher num = Pattern.compile("(\\d+)\\.xml$").matcher(n); int idx = num.find() ? Integer.parseInt(num.group(1)) : sheets.size() + 1; sheets.put(idx, extractSheet(readEntry(zip, MAX_XML_BYTES), shared)); }
            }
        } finally { zip.close(); raw.close(); }
        if (!found) throw new Exception("올바른 XLSX 문서가 아닙니다.");
        StringBuilder out = new StringBuilder(); for (java.util.Map.Entry<Integer,String> s : sheets.entrySet()) { out.append("\n[Sheet ").append(s.getKey()).append("]\n").append(s.getValue()); } return out.toString().trim();
    }

    private static String extractSheet(String xml, List<String> shared) {
        StringBuilder out = new StringBuilder(); Matcher rows = Pattern.compile("<row(?:\\s[^>]*)?>(.*?)</row>", Pattern.DOTALL).matcher(xml);
        while (rows.find()) { StringBuilder line = new StringBuilder(); boolean first = true; Matcher cells = Pattern.compile("<c\\b([^>]*)>(.*?)</c>", Pattern.DOTALL).matcher(rows.group(1));
            while (cells.find()) { String attrs = cells.group(1), body = cells.group(2); String type = ""; Matcher ta = Pattern.compile("\\bt=\"([^\"]+)\"").matcher(attrs); if (ta.find()) type = ta.group(1); String val = ""; Matcher v = Pattern.compile("<v>(.*?)</v>", Pattern.DOTALL).matcher(body); if (v.find()) val = unescape(v.group(1)); else { Matcher t = Pattern.compile("<t(?:\\s[^>]*)?>(.*?)</t>", Pattern.DOTALL).matcher(body); while (t.find()) val += unescape(t.group(1)); }
                if ("s".equals(type)) { try { int i = Integer.parseInt(val.trim()); if (i >= 0 && i < shared.size()) val = shared.get(i); } catch (Exception ignored) {} }
                if (!first) line.append(" | "); first = false; line.append(val.replace("\n", " "));
            }
            if (line.toString().trim().replace("|", "").trim().length() > 0) out.append(line).append('\n');
        }
        return out.toString();
    }

    private static String extractPptx(Context context, Uri uri) throws Exception {
        InputStream raw = context.getContentResolver().openInputStream(uri); if (raw == null) throw new Exception("PPTX를 열 수 없습니다.");
        ZipInputStream zip = new ZipInputStream(raw); TreeMap<Integer,String> slides = new TreeMap<>();
        try {
            ZipEntry e; while ((e = zip.getNextEntry()) != null) { String n = e.getName(); if (n.matches("ppt/slides/slide\\d+\\.xml")) { Matcher num = Pattern.compile("(\\d+)\\.xml$").matcher(n); int idx = num.find() ? Integer.parseInt(num.group(1)) : slides.size() + 1; String xml = readEntry(zip, MAX_XML_BYTES), body = extractPresentationText(xml); slides.put(idx, body); } }
        } finally { zip.close(); raw.close(); }
        if (slides.isEmpty()) throw new Exception("올바른 PPTX 문서가 아닙니다.");
        StringBuilder out = new StringBuilder(); for (java.util.Map.Entry<Integer,String> s : slides.entrySet()) { if (s.getValue().trim().isEmpty()) continue; out.append("\n[슬라이드 ").append(s.getKey()).append("]\n").append(s.getValue().trim()).append('\n'); } return out.toString().trim();
    }

    private static String extractPresentationText(String xml) {
        StringBuilder b = new StringBuilder(); Matcher m = Pattern.compile("(<a:t(?:\\s[^>]*)?>(.*?)</a:t>|</a:p>|</a:tc>)", Pattern.DOTALL).matcher(xml);
        while (m.find()) { if (m.group(2) != null) b.append(unescape(m.group(2))); else b.append(m.group(1).equals("</a:tc>") ? " | " : "\n"); }
        return b.toString();
    }

    private static String extractOpenDocument(Context context, Uri uri) throws Exception {
        InputStream raw = context.getContentResolver().openInputStream(uri); if (raw == null) throw new Exception("문서를 열 수 없습니다.");
        ZipInputStream zip = new ZipInputStream(raw); String content = null;
        try { ZipEntry e; while ((e = zip.getNextEntry()) != null) { if ("content.xml".equals(e.getName())) { content = readEntry(zip, MAX_XML_BYTES); break; } } } finally { zip.close(); raw.close(); }
        if (content == null) throw new Exception("올바른 OpenDocument 파일이 아닙니다.");
        String s = content.replaceAll("(?i)</text:(p|h)>", "\n").replaceAll("(?i)</table:table-cell>", "\t").replaceAll("(?i)</table:table-row>", "\n").replaceAll("(?i)<text:tab[^>]*/>", "\t").replaceAll("(?i)<text:line-break[^>]*/>", "\n");
        s = s.replaceAll("(?s)<office:binary-data>.*?</office:binary-data>", ""); s = s.replaceAll("<[^>]+>", ""); return unescape(s).replaceAll("[ \\t]+\\n", "\n").replaceAll("\\n{3,}", "\n\n").trim();
    }

    private static String extractEpub(Context context, Uri uri) throws Exception {
        InputStream raw = context.getContentResolver().openInputStream(uri); if (raw == null) throw new Exception("EPUB을 열 수 없습니다.");
        ZipInputStream zip = new ZipInputStream(raw); TreeMap<String,String> parts = new TreeMap<>();
        try { ZipEntry e; while ((e = zip.getNextEntry()) != null) { String n = e.getName().toLowerCase(Locale.ROOT); if (n.endsWith(".xhtml") || n.endsWith(".html") || n.endsWith(".htm")) { String html = readEntry(zip, MAX_XML_BYTES); String text = html.replaceAll("(?is)<(script|style|head)[^>]*>.*?</\\1>", "").replaceAll("(?i)<br[^>]*>", "\n").replaceAll("(?i)</(p|div|h[1-6]|li|tr)>", "\n").replaceAll("<[^>]+>", " "); parts.put(e.getName(), unescape(text).replaceAll("[ \\t]+", " ").replaceAll("\\n\\s*\\n+", "\n").trim()); } } }
        finally { zip.close(); raw.close(); }
        if (parts.isEmpty()) throw new Exception("올바른 EPUB 파일이 아닙니다."); StringBuilder b = new StringBuilder(); for (java.util.Map.Entry<String,String> p : parts.entrySet()) { if (!p.getValue().isEmpty()) b.append("\n[").append(p.getKey()).append("]\n").append(p.getValue()).append('\n'); } return b.toString().trim();
    }

    private static String extractRtf(byte[] raw) {
        String s = new String(raw, StandardCharsets.ISO_8859_1);
        s = s.replaceAll("(?s)\\\\fonttbl.*?\\}", "").replaceAll("(?s)\\\\colortbl.*?\\}", "").replaceAll("\\\\'([0-9a-fA-F]{2})", " ").replaceAll("\\\\par[d]?\\s*", "\n").replaceAll("\\\\line\\s*", "\n").replaceAll("\\\\tab\\s*", "\t").replaceAll("\\\\u(-?\\d+)\\??", " ").replaceAll("\\\\[a-zA-Z]+-?\\d* ?", "").replace("{", "").replace("}", ""); return s.trim();
    }

    private static String unescape(String s) {
        if (s == null) return ""; String r = s.replace("&lt;", "<").replace("&gt;", ">").replace("&quot;", "\"").replace("&apos;", "'").replace("&#39;", "'");
        Matcher dec = Pattern.compile("&#(\\d+);").matcher(r); StringBuffer b = new StringBuffer(); while (dec.find()) { try { dec.appendReplacement(b, Matcher.quoteReplacement(new String(Character.toChars(Integer.parseInt(dec.group(1)))))); } catch (Exception e) { dec.appendReplacement(b, ""); } } dec.appendTail(b); r = b.toString();
        Matcher hex = Pattern.compile("&#x([0-9a-fA-F]+);").matcher(r); b = new StringBuffer(); while (hex.find()) { try { hex.appendReplacement(b, Matcher.quoteReplacement(new String(Character.toChars(Integer.parseInt(hex.group(1), 16))))); } catch (Exception e) { hex.appendReplacement(b, ""); } } hex.appendTail(b); return b.toString().replace("&amp;", "&");
    }
}
