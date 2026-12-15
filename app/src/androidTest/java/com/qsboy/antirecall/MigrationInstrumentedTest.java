/*
 * Copyright © 2016 - 2026 by GitHub.com/JasonQS
 * anti-recall.qsboy.com
 * All Rights Reserved
 */

package com.qsboy.antirecall;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import android.content.Context;
import android.database.Cursor;

import androidx.room.Room;
import androidx.sqlite.db.SupportSQLiteDatabase;
import androidx.sqlite.db.SupportSQLiteOpenHelper;
import androidx.test.core.app.ApplicationProvider;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.filters.SdkSuppress;

import com.qsboy.antirecall.data.AppDatabase;
import com.qsboy.antirecall.data.DatabaseKeyStore;

import net.zetetic.database.sqlcipher.SupportOpenHelperFactory;

import org.junit.Test;
import org.junit.runner.RunWith;

import java.util.HashSet;
import java.util.Set;

/**
 * 验证 v1（S1-S5 旧版）加密数据库可无损升级到 v2 架构（方案 §5.2）。
 */
@RunWith(AndroidJUnit4.class)
@SdkSuppress(minSdkVersion = 26)
public class MigrationInstrumentedTest {

    private static final String DB_NAME = "migration-v6-test.db";

    @Test
    public void migratesV1SchemaAndPreservesData() throws Exception {
        Context context = ApplicationProvider.getApplicationContext();
        context.deleteDatabase(DB_NAME);
        System.loadLibrary("sqlcipher");
        byte[] passphrase = DatabaseKeyStore.getOrCreatePassphrase(context);
        SupportOpenHelperFactory factory = new SupportOpenHelperFactory(passphrase);

        SupportSQLiteOpenHelper.Configuration config = SupportSQLiteOpenHelper.Configuration
                .builder(context)
                .name(DB_NAME)
                .callback(new SupportSQLiteOpenHelper.Callback(1) {
                    @Override
                    public void onCreate(SupportSQLiteDatabase db) {
                        createV1Schema(db);
                    }

                    @Override
                    public void onUpgrade(SupportSQLiteDatabase db, int oldVersion, int newVersion) {
                        // 由 Room Migration 处理升级
                    }
                })
                .build();
        SupportSQLiteOpenHelper helper = factory.create(config);
        SupportSQLiteDatabase old = helper.getWritableDatabase();
        old.execSQL("PRAGMA user_version = 1");
        old.execSQL("INSERT INTO conversations (convKey, packageName, title, type, pinned, createdAt, lastMessageAt) "
                + "VALUES ('conv-1', 'com.tencent.mm', '张三', 'PRIVATE', 0, 100, 200)");
        old.execSQL("INSERT INTO senders (senderKey, packageName, name, firstSeenAt, lastSeenAt) "
                + "VALUES ('sender-1', 'com.tencent.mm', '张三', 100, 200)");
        old.execSQL("INSERT INTO messages (dedupKey, conversationId, senderId, kind, text, timestamp, "
                + "capturedAt, source, confidence, parserVersion, hidden) "
                + "VALUES ('dedup-1', 1, 1, 'TEXT', '旧版消息', 200, 200, 'NOTIFICATION', 1.0, '2026.1', 0)");
        old.execSQL("INSERT INTO recalls (messageId, recalledAt, confidence, status, reason, inferredBy, createdAt) "
                + "VALUES (1, 300, 0.6, 'RECALLED', 'NOTIFICATION_UPDATED', 'NOTIFICATION', 300)");
        helper.close();

        AppDatabase database = Room.databaseBuilder(context, AppDatabase.class, DB_NAME)
                .openHelperFactory(factory)
                .addMigrations(AppDatabase.MIGRATION_1_2)
                .build();
        try {
            SupportSQLiteDatabase db = database.getOpenHelper().getWritableDatabase();
            Set<String> messageColumns = columns(db, "messages");
            assertTrue(messageColumns.contains("pinyinFull"));
            assertTrue(messageColumns.contains("pinyinInitials"));
            assertTrue(messageColumns.contains("timestampPost"));
            assertTrue(messageColumns.contains("timestampRecv"));
            assertTrue(messageColumns.contains("timestampMessage"));
            assertTrue(columns(db, "recalls").contains("signals"));
            assertTrue(columns(db, "media").contains("state"));
            assertTrue(columns(db, "conversations").contains("blacklisted"));
            assertTrue(columns(db, "events").contains("appVersion"));
            assertTrue(columns(db, "ruleset").contains("rollbackTo"));

            try (Cursor cursor = db.query("SELECT text, timestampPost FROM messages WHERE dedupKey = 'dedup-1'")) {
                assertTrue(cursor.moveToFirst());
                assertEquals("旧版消息", cursor.getString(0));
                assertEquals(0L, cursor.getLong(1));
            }
            try (Cursor cursor = db.query("SELECT status, signals FROM recalls WHERE messageId = 1")) {
                assertTrue(cursor.moveToFirst());
                assertEquals("RECALLED", cursor.getString(0));
                assertEquals("", cursor.getString(1));
            }
            // FTS 影子表在迁移中创建，可写入并可查询。
            try (Cursor cursor = db.query(
                    "SELECT COUNT(*) FROM sqlite_master WHERE type='table' AND name='message_fts'")) {
                assertTrue(cursor.moveToFirst());
                assertEquals(1, cursor.getInt(0));
            }
        } finally {
            database.close();
            context.deleteDatabase(DB_NAME);
        }
    }

    private static Set<String> columns(SupportSQLiteDatabase db, String table) {
        Set<String> names = new HashSet<>();
        try (Cursor cursor = db.query("PRAGMA table_info(" + table + ")")) {
            while (cursor.moveToNext()) {
                names.add(cursor.getString(1));
            }
        }
        return names;
    }

    /**
     * 与 v1（S1-S5 基线）Room 生成的表结构一致。
     */
    private static void createV1Schema(SupportSQLiteDatabase db) {
        db.execSQL("CREATE TABLE IF NOT EXISTS `conversations` ("
                + "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, "
                + "`convKey` TEXT NOT NULL, `packageName` TEXT NOT NULL, `title` TEXT NOT NULL, "
                + "`type` TEXT NOT NULL, `pinned` INTEGER NOT NULL, `remark` TEXT, "
                + "`createdAt` INTEGER NOT NULL, `lastMessageAt` INTEGER NOT NULL)");
        db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_conversations_convKey` "
                + "ON `conversations` (`convKey`)");
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_conversations_lastMessageAt` "
                + "ON `conversations` (`lastMessageAt`)");

        db.execSQL("CREATE TABLE IF NOT EXISTS `senders` ("
                + "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, "
                + "`senderKey` TEXT NOT NULL, `packageName` TEXT NOT NULL, `name` TEXT NOT NULL, "
                + "`avatarPath` TEXT, `remark` TEXT, `firstSeenAt` INTEGER NOT NULL, "
                + "`lastSeenAt` INTEGER NOT NULL)");
        db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_senders_senderKey` ON `senders` (`senderKey`)");

        db.execSQL("CREATE TABLE IF NOT EXISTS `messages` ("
                + "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, "
                + "`dedupKey` TEXT NOT NULL, `conversationId` INTEGER NOT NULL, "
                + "`senderId` INTEGER NOT NULL, `kind` TEXT NOT NULL, `text` TEXT NOT NULL, "
                + "`timestamp` INTEGER NOT NULL, `capturedAt` INTEGER NOT NULL, "
                + "`source` TEXT NOT NULL, `confidence` REAL NOT NULL, `parserVersion` TEXT, "
                + "`appVersion` TEXT, `notificationKey` TEXT, `hidden` INTEGER NOT NULL, "
                + "FOREIGN KEY(`conversationId`) REFERENCES `conversations`(`id`) "
                + "ON UPDATE NO ACTION ON DELETE CASCADE, "
                + "FOREIGN KEY(`senderId`) REFERENCES `senders`(`id`) "
                + "ON UPDATE NO ACTION ON DELETE CASCADE)");
        db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_messages_dedupKey` ON `messages` (`dedupKey`)");
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_messages_conversationId_timestamp` "
                + "ON `messages` (`conversationId`, `timestamp`)");
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_messages_senderId` ON `messages` (`senderId`)");
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_messages_timestamp` ON `messages` (`timestamp`)");

        db.execSQL("CREATE TABLE IF NOT EXISTS `media` ("
                + "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, "
                + "`messageId` INTEGER NOT NULL, `kind` TEXT NOT NULL, `mime` TEXT, "
                + "`size` INTEGER NOT NULL, `localPath` TEXT NOT NULL, `source` TEXT NOT NULL, "
                + "`sha256` TEXT, `createdAt` INTEGER NOT NULL, "
                + "FOREIGN KEY(`messageId`) REFERENCES `messages`(`id`) "
                + "ON UPDATE NO ACTION ON DELETE CASCADE)");
        db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_media_messageId` ON `media` (`messageId`)");
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_media_createdAt` ON `media` (`createdAt`)");

        db.execSQL("CREATE TABLE IF NOT EXISTS `recalls` ("
                + "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, "
                + "`messageId` INTEGER NOT NULL, `recalledAt` INTEGER NOT NULL, "
                + "`confidence` REAL NOT NULL, `status` TEXT NOT NULL, `reason` TEXT NOT NULL, "
                + "`inferredBy` TEXT NOT NULL, `createdAt` INTEGER NOT NULL, "
                + "FOREIGN KEY(`messageId`) REFERENCES `messages`(`id`) "
                + "ON UPDATE NO ACTION ON DELETE CASCADE)");
        db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_recalls_messageId` ON `recalls` (`messageId`)");
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_recalls_recalledAt` ON `recalls` (`recalledAt`)");

        db.execSQL("CREATE TABLE IF NOT EXISTS `events` ("
                + "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, "
                + "`type` TEXT NOT NULL, `packageName` TEXT, `conversationKey` TEXT, "
                + "`conversationTitle` TEXT, `detail` TEXT NOT NULL, `createdAt` INTEGER NOT NULL)");
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_events_createdAt` ON `events` (`createdAt`)");
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_events_type` ON `events` (`type`)");
    }
}
