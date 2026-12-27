package ai.foroauth.mobile;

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
        String s = line.trim().replaceAll("^#{1,6}\\s*", "").replaceAll("^[-*+]\\s+\\[[ xX]\\]\\s+", "☐ ").replaceAll("^[-*+]\\s+", "• ");
        s = s.replace("**", "").replace("__", "").replace("~~", "").replace("`", "");
        s = s.replaceAll("!\\[([^]]*)\\]\\([^)]*\\)", "[이미지: $1]").replaceAll("\\[([^]]+)\\]\\([^)]*\\)", "$1");
        return s;
    }

    private static boolean heading(String line) { return line.matches("^#{1,6}\\s+.*"); }
    private static boolean boldLine(String line) { return line.matches("^\\*\\*[^*]+\\*\\*$"); }

    public static int renderPdf(String markdown, OutputStream target) throws Exception {
        final int W = 595, H = 842, margin = 46, bottom = H - 48, textWidth = W - margin * 2;
        PdfDocument pdf = new PdfDocument();
        Paint base = new Paint(Paint.ANTI_ALIAS_FLAG); base.setTypeface(Typeface.create("sans-serif", Typeface.NORMAL)); base.setColor(Color.rgb(20, 30, 52));
        Paint bold = new Paint(Paint.ANTI_ALIAS_FLAG); bold.setTypeface(Typeface.create("sans-serif", Typeface.BOLD)); bold.setColor(Color.rgb(15, 38, 84));
        Paint footer = new Paint(Paint.ANTI_ALIAS_FLAG); footer.setTypeface(Typeface.create("sans-serif", Typeface.NORMAL)); footer.setColor(Color.rgb(105, 118, 140)); footer.setTextSize(8.5f);
        int pageNo = 0; PdfDocument.Page page = null; Canvas canvas = null; float y = margin;
        try {
            String[] lines = (markdown == null ? "" : markdown).replace("\r\n", "\n").replace('\r', '\n').split("\n", -1);
            for (String raw : lines) {
                String line = plain(raw); if (line.trim().isEmpty()) { y += 6; continue; }
                boolean h = heading(raw); boolean bl = boldLine(raw); float size = h ? (raw.startsWith("###") ? 12.5f : raw.startsWith("##") ? 14.5f : 17f) : raw.startsWith(">") ? 10.8f : raw.startsWith("|") || raw.startsWith("```") ? 9.2f : 11.2f;
                Paint p = h || bl ? bold : base; p.setTextSize(size); float lineH = size * 1.48f;
                String remaining = line.trim();
                while (!remaining.isEmpty()) {
                    int count = p.breakText(remaining, true, textWidth, null); if (count <= 0) count = 1;
                    int split = count; if (count < remaining.length()) { int space = remaining.lastIndexOf(' ', count); if (space > count * 0.55f) split = space; }
                    if (y + lineH > bottom) {
                        footer.setTextSize(8.5f); canvas.drawText("ForOauth · " + (++pageNo), margin, H - 24, footer);
                        pdf.finishPage(page); page = pdf.startPage(new PdfDocument.PageInfo.Builder(W, H, pageNo + 1).create()); canvas = page.getCanvas(); canvas.drawColor(Color.WHITE); y = margin + 4;
                    }
                    if (canvas == null) { pageNo = 1; page = pdf.startPage(new PdfDocument.PageInfo.Builder(W, H, pageNo).create()); canvas = page.getCanvas(); canvas.drawColor(Color.WHITE); }
                    String piece = remaining.substring(0, split).trim(); if (!piece.isEmpty()) canvas.drawText(piece, margin, y + size, p);
                    y += lineH; remaining = remaining.substring(split).trim();
                }
                if (h) y += 3;
            }
            if (canvas == null) { pageNo = 1; page = pdf.startPage(new PdfDocument.PageInfo.Builder(W, H, pageNo).create()); canvas = page.getCanvas(); canvas.drawColor(Color.WHITE); canvas.drawText("ForOauth", margin, margin + 16, bold); }
            footer.setTextSize(8.5f); canvas.drawText("ForOauth · " + pageNo, margin, H - 24, footer); pdf.finishPage(page); page = null; pdf.writeTo(target); target.flush(); return pageNo;
        } finally { if (page != null) try { pdf.finishPage(page); } catch (Throwable ignored) {} pdf.close(); }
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
