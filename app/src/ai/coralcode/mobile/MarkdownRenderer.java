package ai.coralcode.mobile;

import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.Typeface;
import android.net.Uri;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.TextPaint;
import android.text.method.LinkMovementMethod;
import android.text.style.BackgroundColorSpan;
import android.text.style.ClickableSpan;
import android.text.style.ForegroundColorSpan;
import android.text.style.RelativeSizeSpan;
import android.text.style.StrikethroughSpan;
import android.text.style.StyleSpan;
import android.text.style.TypefaceSpan;
import android.text.style.UnderlineSpan;
import android.view.View;
import android.widget.TextView;
import android.widget.Toast;

/** Lightweight offline Markdown renderer for assistant bubbles. No WebView or external library. */
public final class MarkdownRenderer {
    private static final int CODE_BG = Color.parseColor("#F1EBFF");
    private static final int CODE_FG = Color.parseColor("#3B2D64");
    private static final int LINK = Color.parseColor("#4E34B6");
    private static final int QUOTE = Color.parseColor("#625A7D");
    private MarkdownRenderer() {}

    public static void apply(Context context, TextView view, String markdown) {
        view.setText(render(context.getApplicationContext(), markdown == null ? "" : markdown));
        view.setMovementMethod(LinkMovementMethod.getInstance());
        view.setHighlightColor(Color.TRANSPARENT);
    }

    public static CharSequence render(Context context, String source) {
        SpannableStringBuilder out = new SpannableStringBuilder();
        String normalized = source.replace("\r\n", "\n").replace('\r', '\n');
        while (normalized.endsWith("\n")) normalized = normalized.substring(0, normalized.length() - 1);
        String[] lines = normalized.split("\n", -1);
        boolean inCode = false; String language = ""; StringBuilder code = new StringBuilder();
        for (int li = 0; li < lines.length; li++) {
            String line = lines[li];
            String trimmed = line.trim();
            if (trimmed.startsWith("```") || trimmed.startsWith("~~~")) {
                if (!inCode) { inCode = true; language = trimmed.substring(3).trim(); code.setLength(0); }
                else { appendCode(context, out, code.toString(), language); inCode = false; language = ""; }
                continue;
            }
            if (inCode) { code.append(line).append('\n'); continue; }
            if (li + 1 < lines.length && line.contains("|") && isTableSeparator(lines[li + 1])) {
                li = appendTable(out, lines, li);
                continue;
            }
            appendLine(context, out, line);
        }
        if (inCode) appendCode(context, out, code.toString(), language);
        while (out.length() > 1 && out.charAt(out.length() - 1) == '\n' && out.charAt(out.length() - 2) == '\n') out.delete(out.length() - 1, out.length());
        return out;
    }

    private static void appendLine(Context context, SpannableStringBuilder out, String raw) {
        String line = raw == null ? "" : raw;
        if (line.trim().isEmpty()) { out.append("\n"); return; }
        String t = line.trim();
        if (t.equalsIgnoreCase("<br>") || t.equalsIgnoreCase("<br/>") || t.equalsIgnoreCase("<br />")) { out.append("\n"); return; }
        if (t.matches("[-*_]{3,}")) {
            int s = out.length(); out.append("────────────────"); out.setSpan(new ForegroundColorSpan(Color.parseColor("#CFC3E6")), s, out.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE); out.append("\n"); return;
        }
        if (t.startsWith("#")) {
            int level = 0; while (level < t.length() && level < 6 && t.charAt(level) == '#') level++;
            if (level > 0 && level < t.length() && t.charAt(level) == ' ') {
                String heading = t.substring(level + 1).trim();
                int s = out.length(); appendInline(context, out, heading);
                out.setSpan(new StyleSpan(Typeface.BOLD), s, out.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                out.setSpan(new RelativeSizeSpan(level <= 1 ? 1.24f : level == 2 ? 1.16f : 1.08f), s, out.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                out.setSpan(new ForegroundColorSpan(Color.parseColor("#2A2142")), s, out.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                out.append("\n"); return;
            }
        }
        if (t.startsWith("> ") || t.equals(">")) {
            String quote = t.equals(">") ? "" : t.substring(2);
            int s = out.length(); out.append("▍ "); out.setSpan(new ForegroundColorSpan(Color.parseColor("#9A7EF5")), s, out.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            s = out.length(); appendInline(context, out, quote); out.setSpan(new StyleSpan(Typeface.ITALIC), s, out.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE); out.setSpan(new ForegroundColorSpan(QUOTE), s, out.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            out.append("\n"); return;
        }
        java.util.regex.Matcher bullet = java.util.regex.Pattern.compile("^(\\s*)[-*+]\\s+(.*)$").matcher(line);
        if (bullet.matches()) {
            int depth = Math.min(3, bullet.group(1).length() / 2);
            for (int i = 0; i < depth; i++) out.append("    ");
            String item = bullet.group(2);
            if (item.startsWith("[ ] ") || item.startsWith("[x] ") || item.startsWith("[X] ")) {
                boolean done = !item.startsWith("[ ] ");
                int cs = out.length(); out.append(done ? "☑  " : "☐  "); out.setSpan(new StyleSpan(Typeface.BOLD), cs, out.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE); out.setSpan(new ForegroundColorSpan(LINK), cs, out.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                item = item.substring(4);
            } else { int bs = out.length(); out.append("•  "); out.setSpan(new ForegroundColorSpan(LINK), bs, out.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE); }
            appendInline(context, out, item); out.append("\n"); return;
        }
        java.util.regex.Matcher number = java.util.regex.Pattern.compile("^(\\s*)(\\d+[.)])\\s+(.*)$").matcher(line);
        if (number.matches()) {
            out.append(number.group(1)); int ns = out.length(); out.append(number.group(2)).append("  ");
            out.setSpan(new StyleSpan(Typeface.BOLD), ns, out.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE); out.setSpan(new ForegroundColorSpan(LINK), ns, out.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            appendInline(context, out, number.group(3)); out.append("\n"); return;
        }
        appendInline(context, out, line); out.append("\n");
    }

    private static boolean isUrlStart(String s, int i) {
        return (s.startsWith("https://", i) || s.startsWith("http://", i)) && (i == 0 || !Character.isLetterOrDigit(s.charAt(i - 1)));
    }

    private static int urlEnd(String s, int start) {
        int e = start; while (e < s.length()) { char c = s.charAt(e); if (Character.isWhitespace(c) || c == '<' || c == '>' || c == ')' || c == ']' || c == '"') break; e++; }
        while (e > start && ".,;:!?".indexOf(s.charAt(e - 1)) >= 0) e--; return e;
    }

    private static void appendInline(Context context, SpannableStringBuilder out, String text) {
        int i = 0, n = text.length();
        while (i < n) {
            char ch = text.charAt(i);
            if (ch == '\\' && i + 1 < n && "\\`*_{}[]()#+-.!~|>".indexOf(text.charAt(i + 1)) >= 0) { out.append(text.charAt(i + 1)); i += 2; continue; }
            if (text.startsWith("~~", i)) {
                int end = text.indexOf("~~", i + 2);
                if (end > i + 2) { int s = out.length(); appendInlineCodeAndLinks(context, out, text.substring(i + 2, end)); out.setSpan(new StrikethroughSpan(), s, out.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE); i = end + 2; continue; }
            }
            if (text.startsWith("**", i) || text.startsWith("__", i)) {
                String marker = text.substring(i, i + 2); int end = text.indexOf(marker, i + 2);
                if (end > i + 2) { int s = out.length(); appendInlineCodeAndLinks(context, out, text.substring(i + 2, end)); out.setSpan(new StyleSpan(Typeface.BOLD), s, out.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE); i = end + 2; continue; }
            }
            if (ch == '`') {
                int ticks = 1; while (i + ticks < n && text.charAt(i + ticks) == '`') ticks++;
                String fence = text.substring(i, i + ticks); int end = text.indexOf(fence, i + ticks);
                if (end > i + ticks) { int s = out.length(); out.append(text, i + ticks, end); int e = out.length(); out.setSpan(new TypefaceSpan("monospace"), s, e, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE); out.setSpan(new BackgroundColorSpan(CODE_BG), s, e, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE); out.setSpan(new ForegroundColorSpan(CODE_FG), s, e, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE); i = end + ticks; continue; }
            }
            if (ch == '<') {
                int end = text.indexOf('>', i + 1);
                if (end > i + 1) { String inside = text.substring(i + 1, end).trim(); if (isUrlStart(inside, 0)) { int s = out.length(); out.append(inside); out.setSpan(new SafeLink(context, inside), s, out.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE); out.setSpan(new UnderlineSpan(), s, out.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE); out.setSpan(new ForegroundColorSpan(LINK), s, out.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE); i = end + 1; continue; } if (inside.equalsIgnoreCase("br") || inside.equalsIgnoreCase("br/")) { out.append('\n'); i = end + 1; continue; } }
            }
            if (ch == '!' && i + 2 < n && text.charAt(i + 1) == '[') {
                int close = text.indexOf("](", i + 2);
                if (close > i + 2) { int end = text.indexOf(')', close + 2); if (end > close + 2) { String alt = text.substring(i + 2, close), url = text.substring(close + 2, end).trim(); if (url.startsWith("https://") || url.startsWith("http://")) { int s = out.length(); out.append("🖼 ").append(alt.isEmpty() ? "이미지" : alt); out.setSpan(new SafeLink(context, url), s, out.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE); out.setSpan(new ForegroundColorSpan(LINK), s, out.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE); i = end + 1; continue; } } }
            }
            if (ch == '[') {
                int close = text.indexOf("](", i + 1);
                if (close > i + 1) { int end = text.indexOf(')', close + 2); if (end > close + 2) { String label = text.substring(i + 1, close), url = text.substring(close + 2, end).trim(); if (url.startsWith("https://") || url.startsWith("http://")) { int s = out.length(); appendInlineCodeAndLinks(context, out, label); out.setSpan(new SafeLink(context, url), s, out.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE); out.setSpan(new UnderlineSpan(), s, out.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE); out.setSpan(new ForegroundColorSpan(LINK), s, out.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE); i = end + 1; continue; } } }
            }
            if (isUrlStart(text, i)) {
                int end = urlEnd(text, i); if (end > i + 7) { String url = text.substring(i, end); int s = out.length(); out.append(url); out.setSpan(new SafeLink(context, url), s, out.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE); out.setSpan(new UnderlineSpan(), s, out.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE); out.setSpan(new ForegroundColorSpan(LINK), s, out.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE); i = end; continue; }
            }
            if ((ch == '*' || ch == '_') && i + 1 < n && !Character.isWhitespace(text.charAt(i + 1))) {
                boolean underscoreOk = ch != '_' || i == 0 || !Character.isLetterOrDigit(text.charAt(i - 1));
                int end = text.indexOf(ch, i + 1);
                if (underscoreOk && end > i + 1 && end < i + 180 && (ch != '_' || end + 1 >= n || !Character.isLetterOrDigit(text.charAt(end + 1)))) {
                    int s = out.length(); appendInlineCodeAndLinks(context, out, text.substring(i + 1, end)); out.setSpan(new StyleSpan(Typeface.ITALIC), s, out.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE); i = end + 1; continue;
                }
            }
            out.append(ch); i++;
        }
    }

    private static void appendInlineCodeAndLinks(Context context, SpannableStringBuilder out, String text) {
        int i = 0, n = text.length();
        while (i < n) {
            char ch = text.charAt(i);
            if (ch == '\\' && i + 1 < n && "\\`*_{}[]()#+-.!~|>".indexOf(text.charAt(i + 1)) >= 0) { out.append(text.charAt(i + 1)); i += 2; continue; }
            if (text.startsWith("~~", i)) { int end = text.indexOf("~~", i + 2); if (end > i + 2) { int s = out.length(); out.append(text, i + 2, end); out.setSpan(new StrikethroughSpan(), s, out.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE); i = end + 2; continue; } }
            if (ch == '`') {
                int ticks = 1; while (i + ticks < n && text.charAt(i + ticks) == '`') ticks++; String fence = text.substring(i, i + ticks); int end = text.indexOf(fence, i + ticks);
                if (end > i + ticks) { int s = out.length(); out.append(text, i + ticks, end); int e = out.length(); out.setSpan(new TypefaceSpan("monospace"), s, e, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE); out.setSpan(new BackgroundColorSpan(CODE_BG), s, e, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE); out.setSpan(new ForegroundColorSpan(CODE_FG), s, e, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE); i = end + ticks; continue; }
            }
            if (ch == '[') { int close = text.indexOf("](", i + 1); if (close > i + 1) { int end = text.indexOf(')', close + 2); if (end > close + 2) { String label = text.substring(i + 1, close), url = text.substring(close + 2, end).trim(); if (url.startsWith("https://") || url.startsWith("http://")) { int s = out.length(); out.append(label); int e = out.length(); out.setSpan(new SafeLink(context, url), s, e, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE); out.setSpan(new ForegroundColorSpan(LINK), s, e, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE); i = end + 1; continue; } } } }
            if (isUrlStart(text, i)) { int end = urlEnd(text, i); if (end > i + 7) { String url = text.substring(i, end); int s = out.length(); out.append(url); out.setSpan(new SafeLink(context, url), s, out.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE); out.setSpan(new ForegroundColorSpan(LINK), s, out.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE); i = end; continue; } }
            out.append(ch); i++;
        }
    }
    static boolean isTableSeparator(String line) {
        if (line == null || !line.contains("-") || !line.contains("|")) return false;
        java.util.List<String> cells = splitTableCells(line); if (cells.isEmpty()) return false;
        for (String c : cells) if (!c.trim().matches(":?-{3,}:?")) return false;
        return true;
    }

    static java.util.List<String> splitTableCells(String line) {
        String s = line.trim().replace("\\|", "\u0001");
        if (s.startsWith("|")) s = s.substring(1);
        if (s.endsWith("|")) s = s.substring(0, s.length() - 1);
        String[] raw = s.split("\\|", -1); java.util.List<String> cells = new java.util.ArrayList<>();
        for (String c : raw) cells.add(c.replace("\u0001", "|").trim());
        return cells;
    }

    static String plainCell(String cell) {
        String s = cell == null ? "" : cell;
        s = s.replaceAll("\\[([^\\]]+)\\]\\([^)]+\\)", "$1").replace("<br>", " ").replace("<br/>", " ");
        return s.replace("**", "").replace("__", "").replace("~~", "").replace("`", "").replaceAll("(?<!\\*)\\*(?!\\*)", "").trim();
    }

    private static int cellWidth(String s) { int w = 0; for (int i = 0; i < s.length();) { int cp = s.codePointAt(i); w += cpWidth(cp); i += Character.charCount(cp); } return w; }

    private static int cpWidth(int cp) {
        if (cp == 0 || Character.isISOControl(cp)) return 0;
        int type = Character.getType(cp); if (type == Character.NON_SPACING_MARK || type == Character.ENCLOSING_MARK) return 0;
        if ((cp >= 0x1100 && cp <= 0x115F) || (cp >= 0x2E80 && cp <= 0xA4CF) || (cp >= 0xAC00 && cp <= 0xD7A3) || (cp >= 0xF900 && cp <= 0xFAFF) || (cp >= 0xFE10 && cp <= 0xFE6F) || (cp >= 0xFF00 && cp <= 0xFF60) || (cp >= 0xFFE0 && cp <= 0xFFE6) || (cp >= 0x1F000 && cp <= 0x1FAFF)) return 2;
        return 1;
    }

    private static java.util.List<String> wrapCell(String text, int width) {
        java.util.List<String> lines = new java.util.ArrayList<>(); String s = text == null ? "" : text; StringBuilder cur = new StringBuilder(); int w = 0;
        for (int i = 0; i < s.length();) {
            int cp = s.codePointAt(i); i += Character.charCount(cp); int cw = cpWidth(cp);
            if (cp == '\n') { lines.add(cur.toString()); cur.setLength(0); w = 0; continue; }
            if (w + cw > width && cur.length() > 0) { lines.add(cur.toString().trim()); cur.setLength(0); w = 0; if (cp == ' ') continue; }
            if (cp == ' ' && cur.length() == 0) continue;
            cur.appendCodePoint(cp); w += cw;
        }
        if (cur.length() > 0 || lines.isEmpty()) lines.add(cur.toString().trim()); return lines;
    }

    private static void tableBorder(StringBuilder b, char left, char mid, char right, char fill, int[] widths) {
        b.append(left); for (int c = 0; c < widths.length; c++) { if (c > 0) b.append(mid); for (int k = 0; k < widths[c] + 2; k++) b.append(fill); } b.append(right).append('\n');
    }

    private static void tableRow(StringBuilder b, java.util.List<java.util.List<String>> cells, int[] widths) {
        int height = 1; for (int c = 0; c < widths.length; c++) height = Math.max(height, cells.get(c).size());
        for (int h = 0; h < height; h++) {
            b.append('|');
            for (int c = 0; c < widths.length; c++) { String text = h < cells.get(c).size() ? cells.get(c).get(h) : ""; b.append(' ').append(text); for (int k = 0; k < Math.max(0, widths[c] - cellWidth(text)); k++) b.append(' '); b.append(' ').append('|'); }
            b.append('\n');
        }
    }

    private static int appendTable(SpannableStringBuilder out, String[] lines, int start) {
        java.util.List<String> headerRaw = splitTableCells(lines[start]); java.util.List<java.util.List<String>> rows = new java.util.ArrayList<>(); int i = start + 2;
        while (i < lines.length && !lines[i].trim().isEmpty() && lines[i].contains("|")) { rows.add(splitTableCells(lines[i])); i++; }
        int cols = headerRaw.size(); for (java.util.List<String> r : rows) cols = Math.max(cols, r.size());
        java.util.List<String> headerPlain = new java.util.ArrayList<>(); for (int c = 0; c < cols; c++) headerPlain.add(plainCell(c < headerRaw.size() ? headerRaw.get(c) : ""));
        int[] natural = new int[cols]; for (int c = 0; c < cols; c++) { natural[c] = Math.max(3, cellWidth(headerPlain.get(c))); for (java.util.List<String> r : rows) natural[c] = Math.max(natural[c], cellWidth(plainCell(c < r.size() ? r.get(c) : ""))); }
        int available = Math.max(cols * 4, 48 - (3 * cols + 1)); int sum = 0; for (int n : natural) sum += n; int[] widths = new int[cols];
        if (sum <= available) widths = natural.clone(); else { int base = Math.max(3, available / cols), used = 0; for (int c = 0; c < cols; c++) { widths[c] = Math.min(natural[c], base); used += widths[c]; } int left = available - used; boolean grew = true; while (left > 0 && grew) { grew = false; for (int c = 0; c < cols && left > 0; c++) if (widths[c] < natural[c]) { widths[c]++; left--; grew = true; } } }
        java.util.List<java.util.List<String>> headerWrapped = new java.util.ArrayList<>(); for (int c = 0; c < cols; c++) headerWrapped.add(wrapCell(headerPlain.get(c), widths[c]));
        java.util.List<java.util.List<java.util.List<String>>> wrappedRows = new java.util.ArrayList<>(); for (java.util.List<String> r : rows) { java.util.List<java.util.List<String>> wr = new java.util.ArrayList<>(); for (int c = 0; c < cols; c++) wr.add(wrapCell(plainCell(c < r.size() ? r.get(c) : ""), widths[c])); wrappedRows.add(wr); }
        StringBuilder b = new StringBuilder(); tableBorder(b, '+', '+', '+', '-', widths); int headerStart = b.length(); tableRow(b, headerWrapped, widths); int headerEnd = b.length(); tableBorder(b, '+', '+', '+', '-', widths);
        for (int r = 0; r < wrappedRows.size(); r++) { tableRow(b, wrappedRows.get(r), widths); if (r < wrappedRows.size() - 1) tableBorder(b, '+', '+', '+', '-', widths); }
        tableBorder(b, '+', '+', '+', '-', widths); int ts = out.length(); out.append(b); int te = out.length();
        out.setSpan(new TypefaceSpan("monospace"), ts, te, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE); out.setSpan(new BackgroundColorSpan(CODE_BG), ts, te, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE); out.setSpan(new ForegroundColorSpan(CODE_FG), ts, te, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE); out.setSpan(new RelativeSizeSpan(0.9f), ts, te, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        if (headerEnd > headerStart) out.setSpan(new StyleSpan(Typeface.BOLD), ts + headerStart, ts + headerEnd, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE); return i - 1;
    }
    private static void appendCode(final Context context, SpannableStringBuilder out, final String code, String language) {
        if (out.length() > 0 && out.charAt(out.length() - 1) != '\n') out.append("\n");
        if (language != null && !language.isEmpty()) {
            int ls = out.length(); out.append(language.toUpperCase(java.util.Locale.ROOT)); out.setSpan(new StyleSpan(Typeface.BOLD), ls, out.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE); out.setSpan(new RelativeSizeSpan(0.78f), ls, out.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE); out.setSpan(new ForegroundColorSpan(LINK), ls, out.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE); out.append("\n");
        }
        String body = code.endsWith("\n") ? code.substring(0, code.length() - 1) : code;
        int s = out.length(); out.append(body); int e = out.length();
        out.setSpan(new TypefaceSpan("monospace"), s, e, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE); out.setSpan(new BackgroundColorSpan(CODE_BG), s, e, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE); out.setSpan(new ForegroundColorSpan(CODE_FG), s, e, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE); out.setSpan(new RelativeSizeSpan(0.91f), s, e, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        out.append("\n");
        final String payload = body + "\n";
        int cs = out.length(); out.append("▣ 코드 복사"); int ce = out.length();
        out.setSpan(new ClickableSpan() { @Override public void onClick(View widget) {
            ClipboardManager cm = (ClipboardManager) context.getSystemService(Context.CLIPBOARD_SERVICE);
            if (cm != null) { cm.setPrimaryClip(ClipData.newPlainText("ForOauth 코드", payload)); Toast.makeText(context, "코드를 복사했습니다.", Toast.LENGTH_SHORT).show(); }
        } @Override public void updateDrawState(TextPaint ds) { ds.setColor(LINK); ds.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL)); ds.setUnderlineText(false); } }, cs, ce, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        out.append("\n\n");
    }

    private static final class SafeLink extends ClickableSpan {
        private final Context context; private final String url;
        SafeLink(Context context, String url) { this.context = context; this.url = url; }
        @Override public void onClick(View widget) {
            try { Intent i = new Intent(Intent.ACTION_VIEW, Uri.parse(url)); i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK); context.startActivity(i); }
            catch (Exception ignored) { Toast.makeText(context, "링크를 열 수 없습니다.", Toast.LENGTH_SHORT).show(); }
        }
        @Override public void updateDrawState(TextPaint ds) { ds.setColor(LINK); ds.setUnderlineText(true); }
    }
}
