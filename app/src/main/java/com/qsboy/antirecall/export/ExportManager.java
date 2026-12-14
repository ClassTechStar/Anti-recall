/*
 * Copyright © 2016 - 2026 by GitHub.com/JasonQS
 * anti-recall.qsboy.com
 * All Rights Reserved
 */

package com.qsboy.antirecall.export;

import android.text.TextUtils;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.qsboy.antirecall.data.MessageRepository;
import com.qsboy.antirecall.data.model.ArchiveMessageRow;

import java.io.IOException;
import java.io.OutputStream;
import java.io.OutputStreamWriter;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * txt / html / json 导出。只导出逻辑数据，不导出数据库密钥与原始文件路径。
 */
public final class ExportManager {

    public static final String FORMAT_TXT = "txt";
    public static final String FORMAT_HTML = "html";
    public static final String FORMAT_JSON = "json";

    private ExportManager() {
    }

    public static String fileName(String format) {
        String stamp = new SimpleDateFormat("yyyyMMdd-HHmm", Locale.US).format(new Date());
        return "anti-recall-" + stamp + "." + format;
    }

    public static void export(MessageRepository repository, String format, OutputStream output)
            throws IOException {
        List<ArchiveMessageRow> rows = repository.archiveRows();
        switch (format) {
            case FORMAT_HTML:
                writeHtml(rows, output);
                break;
            case FORMAT_JSON:
                writeJson(rows, output);
                break;
            case FORMAT_TXT:
            default:
                writeText(rows, output);
                break;
        }
    }

    private static void writeText(List<ArchiveMessageRow> rows, OutputStream output)
            throws IOException {
        OutputStreamWriter writer = new OutputStreamWriter(output, StandardCharsets.UTF_8);
        writer.write("Anti-recall 导出\n");
        writer.write("生成时间: " + formatTime(System.currentTimeMillis()) + "\n");
        writer.write("消息总数: " + rows.size() + "\n\n");
        String current = null;
        for (ArchiveMessageRow row : rows) {
            if (!TextUtils.equals(current, row.convKey)) {
                current = row.convKey;
                writer.write("\n=== " + safe(row.conversationTitle)
                        + " (" + safe(row.packageName) + ") ===\n");
            }
            writer.write("[" + formatTime(row.timestamp) + "] ");
            writer.write(safe(row.senderName));
            writer.write(": ");
            writer.write(displayText(row));
            if (row.recallStatus != null) {
                writer.write("  [撤回:" + row.recallStatus + "]");
            }
            writer.write("\n");
        }
        writer.flush();
    }

    private static void writeHtml(List<ArchiveMessageRow> rows, OutputStream output)
            throws IOException {
        OutputStreamWriter writer = new OutputStreamWriter(output, StandardCharsets.UTF_8);
        writer.write("<!DOCTYPE html><html lang=\"zh-CN\"><head><meta charset=\"utf-8\">");
        writer.write("<meta name=\"viewport\" content=\"width=device-width, initial-scale=1\">");
        writer.write("<title>Anti-recall 导出</title><style>"
                + "body{font-family:-apple-system,'Segoe UI',sans-serif;max-width:900px;margin:0 auto;"
                + "padding:24px;background:#f6f8fb;color:#1b2430;}"
                + "h1{font-size:20px}h2{font-size:16px;margin-top:28px;border-bottom:1px solid #e3e8ef;"
                + "padding-bottom:8px}.msg{padding:8px 0;border-bottom:1px solid #eef2f7}"
                + ".meta{color:#5c6b7a;font-size:12px}.text{white-space:pre-wrap;margin-top:4px}"
                + ".recall{color:#c0392b;font-size:12px;margin-left:8px}"
                + ".footer{color:#5c6b7a;font-size:12px;margin-top:32px}</style></head><body>");
        writer.write("<h1>Anti-recall 导出</h1><div class=\"meta\">生成时间 "
                + escape(formatTime(System.currentTimeMillis())) + " · 消息 " + rows.size()
                + " 条</div>");
        String current = null;
        for (ArchiveMessageRow row : rows) {
            if (!TextUtils.equals(current, row.convKey)) {
                if (current != null) {
                    writer.write("</section>");
                }
                current = row.convKey;
                writer.write("<h2>" + escape(safe(row.conversationTitle)) + " · "
                        + escape(safe(row.packageName)) + "</h2><section>");
            }
            writer.write("<div class=\"msg\"><div class=\"meta\">");
            writer.write(escape(formatTime(row.timestamp)) + " · "
                    + escape(safe(row.senderName)));
            writer.write("</div><div class=\"text\">" + escape(displayText(row)) + "</div>");
            if (row.recallStatus != null) {
                writer.write("<span class=\"recall\">撤回:"
                        + escape(row.recallStatus) + "</span>");
            }
            writer.write("</div>");
        }
        if (current != null) {
            writer.write("</section>");
        }
        writer.write("<div class=\"footer\">由 Anti-recall 本地导出，未上传任何服务器。</div>");
        writer.write("</body></html>");
        writer.flush();
    }

    private static void writeJson(List<ArchiveMessageRow> rows, OutputStream output)
            throws IOException {
        Map<String, Object> root = new LinkedHashMap<>();
        root.put("app", "Anti-recall");
        root.put("version", 1);
        root.put("exportedAt", System.currentTimeMillis());
        List<Map<String, Object>> messages = new ArrayList<>();
        for (ArchiveMessageRow row : rows) {
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("conversationId", row.conversationId);
            item.put("conversation", row.conversationTitle);
            item.put("packageName", row.packageName);
            item.put("conversationType", row.conversationType);
            item.put("sender", row.senderName);
            item.put("kind", row.kind);
            item.put("text", row.text);
            item.put("timestamp", row.timestamp);
            item.put("recalled", row.recallStatus != null);
            item.put("recallStatus", row.recallStatus);
            item.put("recallConfidence", row.recallConfidence);
            item.put("recalledAt", row.recalledAt);
            item.put("hasMedia", row.mediaPath != null);
            item.put("mediaMime", row.mediaMime);
            messages.add(item);
        }
        root.put("messages", messages);
        Gson gson = new GsonBuilder().setPrettyPrinting().create();
        OutputStreamWriter writer = new OutputStreamWriter(output, StandardCharsets.UTF_8);
        writer.write(gson.toJson(root));
        writer.flush();
    }

    private static String displayText(ArchiveMessageRow row) {
        if (row.text != null && !row.text.trim().isEmpty()) {
            return row.text;
        }
        return "[" + safe(row.kind) + "]";
    }

    private static String formatTime(long timestamp) {
        return new SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault())
                .format(new Date(timestamp));
    }

    private static String safe(String value) {
        return value == null ? "" : value;
    }

    private static String escape(String value) {
        return safe(value)
                .replace("&", "&amp;")
                .replace("<", "&lt;")
                .replace(">", "&gt;")
                .replace("\"", "&quot;")
                .replace("'", "&#39;");
    }
}
