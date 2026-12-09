package com.leon.superisland.diagnostics;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** 按事件边界解析现有文本日志，无法识别的内容继续保留。 */
public final class DiagnosticLogParser {
    private static final Pattern EVENT = Pattern.compile("^(\\d{4}-\\d{2}-\\d{2} \\d{2}:\\d{2}:\\d{2}(?:\\.\\d+)?) \\[([A-Z]+)] \\[([^]]+)] (.*)$");

    private DiagnosticLogParser() { }

    /** 按完整事件裁剪旧记录，保留原文件头和最后一个事件的全部详情。 */
    public static String trimRecentEvents(String text, int maxLines) {
        String[] lines = text.split("\n", -1);
        List<Integer> starts = new ArrayList<>();
        for (int i = 0; i < lines.length; i++) {
            if (EVENT.matcher(lines[i].stripTrailing()).matches()) starts.add(i);
        }
        if (starts.isEmpty() || lines.length - starts.get(0) <= maxLines) return text;
        int keep = starts.get(starts.size() - 1);
        for (int i = starts.size() - 2; i >= 0; i--) {
            if (lines.length - starts.get(i) > maxLines) break;
            keep = starts.get(i);
        }
        StringBuilder result = new StringBuilder();
        for (int i = 0; i < lines.length; i++) {
            if (i >= starts.get(0) && i < keep) continue;
            result.append(lines[i]);
            if (i < lines.length - 1) result.append('\n');
        }
        return result.toString();
    }

    public static List<DiagnosticLogEntry> parse(String text) {
        List<DiagnosticLogEntry> entries = new ArrayList<>();
        String timestamp = "", level = "INFO", source = "原始记录", title = "日志文件信息";
        StringBuilder details = new StringBuilder();
        for (String line : (text == null ? "" : text).split("\\r?\\n")) {
            if (line.equals("===== 超级岛诊断日志 =====") && (!timestamp.isEmpty() || details.length() > 0)) {
                // 轮转后的文件头是新段落，不能作为上一条事件的详情。
                append(entries, timestamp, level, source, title, details);
                timestamp = "";
                level = "INFO";
                source = "原始记录";
                title = "日志文件信息";
                details.setLength(0);
            }
            Matcher match = EVENT.matcher(line);
            if (match.matches()) {
                append(entries, timestamp, level, source, title, details);
                timestamp = match.group(1);
                level = match.group(2);
                source = match.group(3);
                title = match.group(4);
                details.setLength(0);
            } else if (!line.equals("暂无记录") && !line.isBlank()) {
                if (details.length() > 0) details.append('\n');
                details.append(line.stripLeading());
            }
        }
        append(entries, timestamp, level, source, title, details);
        Collections.reverse(entries);
        return entries;
    }

    private static void append(List<DiagnosticLogEntry> output, String timestamp, String level,
            String source, String title, StringBuilder details) {
        if (!timestamp.isEmpty() || details.length() > 0) {
            output.add(new DiagnosticLogEntry(timestamp, level, source, title, details.toString()));
        }
    }
}
