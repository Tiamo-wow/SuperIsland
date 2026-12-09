package com.leon.superisland.diagnostics;

/** 一条完整的历史日志事件，保留原始详情供查看与复制。 */
public final class DiagnosticLogEntry {
    public final String timestamp, level, source, title, details;

    public DiagnosticLogEntry(String timestamp, String level, String source, String title, String details) {
        this.timestamp = timestamp;
        this.level = level;
        this.source = source;
        this.title = title;
        this.details = details;
    }
}
