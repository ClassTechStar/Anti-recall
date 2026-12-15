/*
 * Copyright © 2016 - 2026 by GitHub.com/JasonQS
 * anti-recall.qsboy.com
 * All Rights Reserved
 */

package com.qsboy.antirecall.data;

import androidx.sqlite.db.SupportSQLiteDatabase;

/**
 * FTS4 影子表（方案 §6 搜索）。表名 message_fts 不注册为 Room Entity，
 * 由迁移/建库回调创建，写入与删除通过显式 SQL 与触发器保持同步。
 */
public final class MessageFts {

    public static final String TABLE = "message_fts";

    private MessageFts() {
    }

    public static boolean create(SupportSQLiteDatabase db) {
        try {
            db.execSQL("CREATE VIRTUAL TABLE IF NOT EXISTS " + TABLE
                    + " USING fts4(dedupKey, content)");
            db.execSQL("CREATE TRIGGER IF NOT EXISTS messages_fts_delete "
                    + "AFTER DELETE ON messages BEGIN "
                    + "DELETE FROM " + TABLE + " WHERE dedupKey = old.dedupKey; END");
            return true;
        } catch (RuntimeException e) {
            // 个别 SQLCipher 构建未启用 FTS；Repository 会回退到 LIKE 检索。
            return false;
        }
    }

    public static void index(SupportSQLiteDatabase db, String dedupKey, String content) {
        if (dedupKey == null || dedupKey.isEmpty()) {
            return;
        }
        db.execSQL("DELETE FROM " + TABLE + " WHERE dedupKey = ?", new Object[]{dedupKey});
        db.execSQL("INSERT INTO " + TABLE + "(dedupKey, content) VALUES(?, ?)",
                new Object[]{dedupKey, content == null ? "" : content});
    }

    public static void clear(SupportSQLiteDatabase db) {
        try {
            db.execSQL("DELETE FROM " + TABLE);
        } catch (RuntimeException ignored) {
            // 表不存在/未启用 FTS 时忽略。
        }
    }
}
