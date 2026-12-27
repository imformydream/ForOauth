package ai.coralcode.mobile;

import android.content.Context;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.ViewGroup;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.TableLayout;
import android.widget.TableRow;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;

/** Renders assistant Markdown as native block views. Tables use real measured cells rather than fragile character grids. */
public final class RichMarkdownRenderer {
    private RichMarkdownRenderer() {}

    public static boolean hasTable(String markdown) {
        if (markdown == null || !markdown.contains("|")) return false;
        String[] lines = markdown.replace("\r\n", "\n").replace('\r', '\n').split("\n", -1);
        boolean fenced = false;
        for (int i = 0; i + 1 < lines.length; i++) {
            String t = lines[i].trim();
            if (t.startsWith("```") || t.startsWith("~~~")) { fenced = !fenced; continue; }
            if (!fenced && lines[i].contains("|") && MarkdownRenderer.isTableSeparator(lines[i + 1])) return true;
        }
        return false;
    }

    public static void render(Context context, LinearLayout host, String markdown, int contentWidthPx) {
        host.removeAllViews();
        String normalized = markdown == null ? "" : markdown.replace("\r\n", "\n").replace('\r', '\n');
        while (normalized.endsWith("\n")) normalized = normalized.substring(0, normalized.length() - 1);
        String[] lines = normalized.split("\n", -1);
        StringBuilder prose = new StringBuilder(); boolean fenced = false;
        for (int i = 0; i < lines.length; i++) {
            String line = lines[i]; String trimmed = line.trim();
            if (trimmed.startsWith("```") || trimmed.startsWith("~~~")) { fenced = !fenced; prose.append(line).append('\n'); continue; }
            if (!fenced && i + 1 < lines.length && line.contains("|") && MarkdownRenderer.isTableSeparator(lines[i + 1])) {
                flushProse(context, host, prose);
                List<String> headerRaw = MarkdownRenderer.splitTableCells(line);
                List<List<String>> cells = new ArrayList<>(); cells.add(headerRaw);
                List<String> aligns = new ArrayList<>();
                for (String sep : MarkdownRenderer.splitTableCells(lines[i + 1])) { String t = sep.trim(); aligns.add(t.startsWith(":") && t.endsWith(":") ? "center" : t.endsWith(":") ? "right" : "left"); }
                i += 2;
                while (i < lines.length && !lines[i].trim().isEmpty() && lines[i].contains("|")) { cells.add(MarkdownRenderer.splitTableCells(lines[i])); i++; }
                i--;
                addNativeTable(context, host, cells, aligns, contentWidthPx);
                continue;
            }
            prose.append(line).append('\n');
        }
        flushProse(context, host, prose);
    }

    private static void flushProse(Context context, LinearLayout host, StringBuilder prose) {
        String text = prose.toString().trim(); prose.setLength(0);
        if (text.isEmpty()) return;
        TextView tv = UiKit.text(context, "", 15.1f, UiKit.TEXT);
        tv.setTextIsSelectable(true); tv.setLineSpacing(UiKit.dpF(3.8f), 1.0f);
        MarkdownRenderer.apply(context, tv, text);
        host.addView(tv, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
    }

    private static void addNativeTable(Context context, LinearLayout host, List<List<String>> rows, List<String> aligns, int contentWidthPx) {
        int cols = 0; for (List<String> r : rows) cols = Math.max(cols, r.size()); if (cols == 0) return;
        int minCol = UiKit.dp(104); int tableWidth = Math.max(contentWidthPx, cols * minCol); int colWidth = tableWidth / cols; tableWidth = colWidth * cols;
        HorizontalScrollView scroll = new HorizontalScrollView(context);
        scroll.setHorizontalScrollBarEnabled(true); scroll.setFillViewport(true); scroll.setOverScrollMode(android.view.View.OVER_SCROLL_IF_CONTENT_SCROLLS);
        TableLayout table = new TableLayout(context);
        table.setBackground(UiKit.roundedStroke(UiKit.PAPER, UiKit.OUTLINE_STRONG, 16f, 1.1f)); table.setClipToOutline(true); table.setPadding(1, 0, 1, 0);
        GradientDrawable divider = new GradientDrawable(); divider.setColor(UiKit.OUTLINE); divider.setSize(1, UiKit.dp(1)); table.setDividerDrawable(divider); table.setShowDividers(LinearLayout.SHOW_DIVIDER_MIDDLE);
        for (int r = 0; r < rows.size(); r++) {
            boolean header = r == 0; TableRow row = new TableRow(context); row.setBackgroundColor(header ? UiKit.blend(UiKit.LAVENDER, UiKit.PRIMARY, 0.055f) : (r % 2 == 1 ? UiKit.PAPER : UiKit.SURFACE_2));
            List<String> data = rows.get(r);
            for (int c = 0; c < cols; c++) {
                String raw = MarkdownRenderer.plainCell(c < data.size() ? data.get(c) : "");
                TextView cell = header ? UiKit.bold(context, raw, 13.4f, UiKit.PRIMARY_INK) : UiKit.text(context, raw, 13.6f, UiKit.TEXT);
                String align = c < aligns.size() ? aligns.get(c) : "left";
                cell.setGravity(("center".equals(align) ? Gravity.CENTER_HORIZONTAL : "right".equals(align) ? Gravity.END : Gravity.START) | Gravity.CENTER_VERTICAL);
                cell.setPadding(UiKit.dp(11), UiKit.dp(10), UiKit.dp(11), UiKit.dp(10)); cell.setLineSpacing(UiKit.dpF(3), 1f); cell.setMaxLines(Integer.MAX_VALUE); cell.setSingleLine(false);
                row.addView(cell, new TableRow.LayoutParams(colWidth, ViewGroup.LayoutParams.MATCH_PARENT));
            }
            table.addView(row, new TableLayout.LayoutParams(tableWidth, ViewGroup.LayoutParams.WRAP_CONTENT));
        }
        scroll.addView(table, new android.widget.FrameLayout.LayoutParams(tableWidth, ViewGroup.LayoutParams.WRAP_CONTENT));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT); lp.topMargin = UiKit.dp(4); lp.bottomMargin = UiKit.dp(4);
        host.addView(scroll, lp);
    }
}
