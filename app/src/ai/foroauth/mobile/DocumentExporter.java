package ai.foroauth.mobile;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.graphics.pdf.PdfDocument;

import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

/** Turns an assistant's Markdown answer into a real paginated PDF or Office Open XML DOCX on-device. */
public final class DocumentExporter {
    private DocumentExporter() {}
    public static String timestampName(String ext) { return "ForOauth-요약-" + new SimpleDateFormat("yyyyMMdd-HHmmss", Locale.ROOT).format(new Date()) + "." + ext; }

    private static String plain(String line) {
        String trimmed = line.trim();
        if (trimmed.matches("^\\|?\\s*:?-{2,}:?\\s*(\\|\\s*:?-{2,}:?\\s*)+\\|?$")) return "";
        if (trimmed.startsWith("|") && trimmed.endsWith("|") && trimmed.indexOf('|', 1) < trimmed.length() - 1) {
            String[] cells = trimmed.substring(1, trimmed.length() - 1).split("\\|", -1); StringBuilder tb = new StringBuilder();
            for (String c : cells) { String v = cleanInline(c.trim()); if (tb.length() > 0) tb.append("  │  "); tb.append(v); }
            return "▏ " + tb;
        }
        String s = line.trim().replaceAll("^#{1,6}\\s*", "").replaceAll("^>\\s?", "▍ ").replaceAll("^[-*+]\\s+\\[[xX]\\]\\s+", "☑ ").replaceAll("^[-*+]\\s+\\[ \\]\\s+", "☐ ").replaceAll("^[-*+]\\s+", "• ");
        if (s.matches("^([-*_])\\1{2,}$")) return "────────────────────────────────────────";
        return cleanInline(s);
    }

    private static String cleanInline(String text) {
        String s = text.replaceAll("!\\[([^]]*)\\]\\([^)]*\\)", "[이미지: $1]").replaceAll("\\[([^]]+)\\]\\([^)]*\\)", "$1");
        s = s.replaceAll("<br\\s*/?>", " • ").replaceAll("</?[A-Za-z][^>]*>", "");
        s = s.replace("**", "").replace("__", "").replace("~~", "").replace("`", "");
        return s;
    }

    private static boolean heading(String line) { return line.trim().matches("^#{1,6}\\s+.*"); }
    private static boolean boldLine(String line) { return line.contains("**") || line.contains("__"); }

    private static final class PdfFlow {
        final int W = 595, H = 842, margin = 46, bottom = 800; final float textWidth = W - margin * 2;
        final PdfDocument pdf = new PdfDocument(); PdfDocument.Page page; Canvas canvas; int pageNo = 0; float y = margin;
        final Paint base = new Paint(Paint.ANTI_ALIAS_FLAG), bold = new Paint(Paint.ANTI_ALIAS_FLAG), mono = new Paint(Paint.ANTI_ALIAS_FLAG), footer = new Paint(Paint.ANTI_ALIAS_FLAG), codeBg = new Paint();
        PdfFlow() {
            base.setTypeface(Typeface.create("sans-serif", Typeface.NORMAL)); base.setColor(Color.rgb(20, 30, 52));
            bold.setTypeface(Typeface.create("sans-serif", Typeface.BOLD)); bold.setColor(Color.rgb(15, 38, 84));
            mono.setTypeface(Typeface.create("monospace", Typeface.NORMAL)); mono.setColor(Color.rgb(15, 23, 42)); mono.setTextSize(9.1f);
            footer.setTypeface(Typeface.create("sans-serif", Typeface.NORMAL)); footer.setColor(Color.rgb(105, 118, 140)); footer.setTextSize(8.5f); codeBg.setColor(Color.rgb(238, 243, 250));
        }
        void newPage() { if (page != null) { canvas.drawText("ForOauth · " + pageNo, margin, H - 24, footer); pdf.finishPage(page); } pageNo++; page = pdf.startPage(new PdfDocument.PageInfo.Builder(W, H, pageNo).create()); canvas = page.getCanvas(); canvas.drawColor(Color.WHITE); y = margin; }
        void ensure(float h) { if (page == null || y + h > bottom) newPage(); }
        boolean finish() { if (page == null) newPage(); canvas.drawText("ForOauth · " + pageNo, margin, H - 24, footer); pdf.finishPage(page); page = null; return true; }
    }

    private static boolean tableSeparator(String line) { return line.trim().matches("^\\|?\\s*:?-{2,}:?\\s*(\\|\\s*:?-{2,}:?\\s*)+\\|?$"); }
    private static String[] tableCells(String line) { String t = line.trim(); if (t.startsWith("|")) t = t.substring(1); if (t.endsWith("|")) t = t.substring(0, t.length() - 1); String[] raw = t.split("\\|", -1); String[] out = new String[raw.length]; for (int i = 0; i < raw.length; i++) out[i] = cleanInline(raw[i].trim()).trim(); return out; }
    private static java.util.List<String> wrapCell(Paint p, String text, float maxWidth) {
        java.util.List<String> lines = new ArrayList<>(); String remaining = text == null ? "" : text.trim(); if (remaining.isEmpty()) { lines.add(""); return lines; }
        while (!remaining.isEmpty()) { int count = p.breakText(remaining, true, maxWidth, null); if (count <= 0) count = 1; if (count < remaining.length()) { int space = remaining.lastIndexOf(' ', count); if (space > count * 0.5f) count = space; } String piece = remaining.substring(0, count).trim(); if (!piece.isEmpty()) lines.add(piece); remaining = remaining.substring(count).trim(); }
        return lines;
    }
    private static void renderTable(PdfFlow f, String headerLine, String sepLine, java.util.List<String> dataRows) throws Exception {
        String[] header = tableCells(headerLine); int cols = header.length; for (String r : dataRows) cols = Math.max(cols, tableCells(r).length); if (cols <= 0) return;
        String[] alignTokens = tableCells(sepLine); String[] aligns = new String[cols]; for (int c = 0; c < cols; c++) { String t = c < alignTokens.length ? alignTokens[c] : ""; aligns[c] = t.startsWith(":") && t.endsWith(":") ? "center" : t.endsWith(":") ? "right" : "left"; }
        float pad = 5f, colW = f.textWidth / cols, lineH = 13.2f; Paint hp = new Paint(f.bold); hp.setTextSize(9.4f); hp.setColor(Color.rgb(23, 62, 168)); Paint bp = new Paint(f.base); bp.setTextSize(9.3f); Paint border = new Paint(); border.setStyle(Paint.Style.STROKE); border.setStrokeWidth(0.8f); border.setColor(Color.rgb(160, 180, 208));
        for (int r = -1; r < dataRows.size(); r++) {
            String[] cells = r < 0 ? header : tableCells(dataRows.get(r)); Paint cp = r < 0 ? hp : bp; java.util.List<java.util.List<String>> wrapped = new ArrayList<>(); int maxLines = 1;
            for (int c = 0; c < cols; c++) { java.util.List<String> ls = wrapCell(cp, c < cells.length ? cells[c] : "", Math.max(8f, colW - pad * 2)); wrapped.add(ls); maxLines = Math.max(maxLines, ls.size()); }
            float rowH = maxLines * lineH + pad * 2; if (f.y + rowH > f.bottom) f.newPage(); if (f.page == null) f.newPage();
            float top = f.y, left = f.margin, right = f.margin + f.textWidth, bottom = top + rowH;
            Paint fill = new Paint(); fill.setStyle(Paint.Style.FILL); fill.setColor(r < 0 ? Color.rgb(227, 237, 255) : (r % 2 == 0 ? Color.WHITE : Color.rgb(246, 249, 254))); f.canvas.drawRect(left, top, right, bottom, fill);
            f.canvas.drawRect(left, top, right, bottom, border); for (int c = 1; c < cols; c++) f.canvas.drawLine(left + colW * c, top, left + colW * c, bottom, border);
            for (int c = 0; c < cols; c++) { java.util.List<String> ls = wrapped.get(c); for (int k = 0; k < ls.size(); k++) { String s = ls.get(k); float tw = cp.measureText(s), x = "center".equals(aligns[c]) ? left + c * colW + (colW - tw) / 2f : "right".equals(aligns[c]) ? left + (c + 1) * colW - pad - tw : left + c * colW + pad; f.canvas.drawText(s, x, top + pad + 9.4f + k * lineH, cp); } }
            f.y = bottom;
        }
        f.y += 11;
    }

    public static int renderPdf(String markdown, OutputStream target) throws Exception { return renderPdf(null, markdown, target); }
    public static int renderPdf(android.content.Context context, String markdown, OutputStream target) throws Exception {
        PdfFlow f = new PdfFlow(); String[] lines = (markdown == null ? "" : markdown).replace("\r\n", "\n").replace('\r', '\n').split("\n", -1); boolean inCode = false;
        try {
            for (int li = 0; li < lines.length; li++) {
                String raw = lines[li], trimmedFence = raw.trim();
                if (trimmedFence.startsWith("```") || trimmedFence.startsWith("~~~")) { inCode = !inCode; f.y += inCode ? 4 : 7; continue; }
                if (inCode) {
                    if (trimmedFence.isEmpty()) { f.y += 7; continue; } String rem = raw.replace("\t", "    ");
                    while (!rem.isEmpty()) { f.ensure(13.2f); int cnt = f.mono.breakText(rem, true, f.textWidth - 12, null); if (cnt <= 0) cnt = 1; f.canvas.drawRect(f.margin - 4, f.y, f.margin + f.textWidth + 4, f.y + 13.2f, f.codeBg); f.canvas.drawText(rem.substring(0, cnt), f.margin + 4, f.y + 10.1f, f.mono); f.y += 13.2f; rem = rem.substring(cnt); }
                    continue;
                }
                if (li + 1 < lines.length && raw.contains("|") && tableSeparator(lines[li + 1])) { java.util.List<String> rows = new ArrayList<>(); int j = li + 2; while (j < lines.length && !lines[j].trim().isEmpty() && lines[j].contains("|")) { rows.add(lines[j]); j++; } renderTable(f, raw, lines[li + 1], rows); li = j - 1; continue; }
                java.util.regex.Matcher im = Pattern.compile("^!\\[([^\\]]*)\\]\\(local://([A-Za-z0-9_-]{1,96})\\)\\s*$").matcher(raw.trim());
                if (im.matches() && context != null) {
                    Bitmap picture = LocalAssetStore.decode(context, im.group(2), 1800); if (picture == null) raw = "[이미지 누락: " + im.group(1) + "]";
                    else { float availH = f.bottom - f.margin, dw = f.textWidth, dh = dw * picture.getHeight() / (float) picture.getWidth(); if (dh > availH) { dh = availH; dw = dh * picture.getWidth() / (float) picture.getHeight(); } f.ensure(dh + 6); Paint ip = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG); android.graphics.RectF dst = new android.graphics.RectF(f.margin + (f.textWidth - dw) / 2f, f.y + 2, f.margin + (f.textWidth + dw) / 2f, f.y + 2 + dh); f.canvas.drawBitmap(picture, null, dst, ip); f.y += dh + 12; picture.recycle(); continue; }
                }
                String line = plain(raw); if (line.trim().isEmpty()) { f.y += 6; continue; } boolean h = heading(raw), bl = boldLine(raw), quote = trimmedFence.startsWith(">"); float size = h ? (raw.startsWith("###") ? 12.5f : raw.startsWith("##") ? 14.5f : 17f) : quote ? 10.8f : 11.2f;
                Paint p = h || bl ? f.bold : f.base; p.setTextSize(size); p.setColor(h || bl ? Color.rgb(15, 38, 84) : quote ? Color.rgb(70, 85, 110) : Color.rgb(20, 30, 52)); float lineH = size * 1.48f; String remaining = line.trim();
                while (!remaining.isEmpty()) { f.ensure(lineH); int count = p.breakText(remaining, true, f.textWidth, null); if (count <= 0) count = 1; int split = count; if (count < remaining.length()) { int space = remaining.lastIndexOf(' ', count); if (space > count * 0.55f) split = space; } String piece = remaining.substring(0, split).trim(); if (!piece.isEmpty()) f.canvas.drawText(piece, f.margin, f.y + size, p); f.y += lineH; remaining = remaining.substring(split).trim(); }
                if (h) f.y += 3;
            }
            f.finish(); f.pdf.writeTo(target); target.flush(); return f.pageNo;
        } finally { if (f.page != null) try { f.pdf.finishPage(f.page); } catch (Throwable ignored) {} f.pdf.close(); }
    }
    private static String esc(String s) { return s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;"); }

    public static void writeDocx(String markdown, OutputStream target) throws Exception {
        ZipOutputStream zip = new ZipOutputStream(target, StandardCharsets.UTF_8);
        try {
            String[] lines = (markdown == null ? "" : markdown).replace("\r\n", "\n").replace('\r', '\n').split("\n", -1);
            StringBuilder body = new StringBuilder(); String title = "ForOauth 요약 문서";
            body.append("<w:p><w:pPr><w:jc w:val=\"center\"/></w:pPr><w:r><w:rPr><w:b/><w:color w:val=\"1D4ED8\"/><w:sz w:val=\"36\"/></w:rPr><w:t>").append(esc(title)).append("</w:t></w:r></w:p>");
            for (String raw : lines) {
                String text = plain(raw); if (text.trim().isEmpty()) { body.append("<w:p/>"); continue; }
                boolean h = heading(raw), bl = boldLine(raw); int sz = h ? (raw.startsWith("###") ? 26 : raw.startsWith("##") ? 30 : 36) : 22;
                body.append("<w:p><w:r><w:rPr>"); if (h || bl) body.append("<w:b/>"); if (h) body.append("<w:color w:val=\"173EA8\"/>"); body.append("<w:sz w:val=\"").append(sz).append("\"/></w:rPr><w:t xml:space=\"preserve\">").append(esc(text)).append("</w:t></w:r></w:p>");
            }
            String doc = "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?><w:document xmlns:w=\"http://schemas.openxmlformats.org/wordprocessingml/2006/main\"><w:body>" + body + "<w:sectPr><w:pgSz w:w=\"11906\" w:h=\"16838\"/><w:pgMar w:top=\"1134\" w:right=\"1134\" w:bottom=\"1134\" w:left=\"1134\"/></w:sectPr></w:body></w:document>";
            put(zip, "[Content_Types].xml", "<?xml version=\"1.0\" encoding=\"UTF-8\"?><Types xmlns=\"http://schemas.openxmlformats.org/package/2006/content-types\"><Default Extension=\"rels\" ContentType=\"application/vnd.openxmlformats-package.relationships+xml\"/><Default Extension=\"xml\" ContentType=\"application/xml\"/><Override PartName=\"/word/document.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.wordprocessingml.document.main+xml\"/></Types>");
            put(zip, "_rels/.rels", "<?xml version=\"1.0\" encoding=\"UTF-8\"?><Relationships xmlns=\"http://schemas.openxmlformats.org/package/2006/relationships\"><Relationship Id=\"rId1\" Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument\" Target=\"word/document.xml\"/></Relationships>");
            put(zip, "word/document.xml", doc); zip.finish(); target.flush();
        } finally { zip.close(); }
    }
    private static void put(ZipOutputStream z,String name,String xml)throws Exception{z.putNextEntry(new ZipEntry(name));z.write(xml.getBytes(StandardCharsets.UTF_8));z.closeEntry();}
}
