package com.leon.superisland.diagnostics;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;

/** 按完整事件轮转诊断日志；调用方负责持有进程锁。 */
public final class DiagnosticFileStore {
    private final File file;
    private final long maxBytes;
    private final int backups;
    private final File truncatedMarker;

    public DiagnosticFileStore(File file, long maxBytes, int backups) {
        if (maxBytes <= 0 || backups < 1) throw new IllegalArgumentException();
        this.file = file;
        this.maxBytes = maxBytes;
        this.backups = backups;
        this.truncatedMarker = new File(file.getPath() + ".truncated");
    }

    /** 在事件边界轮转；单个超大事件保持完整。 */
    public void append(String header, String event) throws IOException {
        File dir = file.getParentFile();
        if (!dir.isDirectory() && !dir.mkdirs() && !dir.isDirectory()) throw new IOException("无法创建日志目录");
        byte[] bytes = event.getBytes(StandardCharsets.UTF_8);
        if (file.exists() && file.length() > 0 && file.length() + bytes.length > maxBytes) rotate();
        try (FileOutputStream out = new FileOutputStream(file, true)) {
            if (file.length() == 0) out.write(header.getBytes(StandardCharsets.UTF_8));
            out.write(bytes);
        }
    }

    private File backup(int index) { return new File(file.getPath() + "." + index); }

    private void rotate() throws IOException {
        File oldest = backup(backups);
        if (oldest.exists()) {
            try (FileOutputStream marker = new FileOutputStream(truncatedMarker, true)) {
                marker.write("历史日志已覆盖\n".getBytes(StandardCharsets.UTF_8));
            }
            if (!oldest.delete()) throw new IOException("无法删除最旧日志");
        }
        for (int i = backups - 1; i >= 1; i--) {
            File from = backup(i);
            if (from.exists() && !from.renameTo(backup(i + 1))) throw new IOException("无法轮转日志");
        }
        if (!file.renameTo(backup(1))) throw new IOException("无法轮转当前日志");
    }

    /** 从旧到新复制完整文件，输出流由调用方关闭。 */
    public Snapshot snapshot(OutputStream out) throws IOException {
        int count = 0;
        long bytes = 0;
        byte[] buffer = new byte[8192];
        for (int i = backups; i >= 0; i--) {
            File source = i == 0 ? file : backup(i);
            if (!source.exists()) continue;
            try (FileInputStream in = new FileInputStream(source)) {
                int n;
                while ((n = in.read(buffer)) != -1) { out.write(buffer, 0, n); bytes += n; }
            }
            count++;
        }
        return new Snapshot(truncatedMarker.exists(), count, bytes);
    }

    /** 保留异常的全部堆栈、原因及附带异常。 */
    public static String exceptionTrace(Throwable error) {
        java.io.StringWriter text = new java.io.StringWriter();
        error.printStackTrace(new java.io.PrintWriter(text));
        return text.toString();
    }

    /** 删除当前、轮转文件和覆盖标记。 */
    public void clear() throws IOException {
        for (int i = 0; i <= backups; i++) {
            File target = i == 0 ? file : backup(i);
            if (target.exists() && !target.delete()) throw new IOException("无法删除日志：" + target.getName());
        }
        if (truncatedMarker.exists() && !truncatedMarker.delete()) throw new IOException("无法删除轮转标记");
    }

    public static final class Snapshot {
        public final boolean truncated;
        public final int fileCount;
        public final long bytes;
        Snapshot(boolean truncated, int fileCount, long bytes) {
            this.truncated = truncated; this.fileCount = fileCount; this.bytes = bytes;
        }
    }
}
