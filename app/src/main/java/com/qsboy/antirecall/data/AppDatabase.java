/*
 * Copyright © 2016 - 2026 by GitHub.com/JasonQS
 * anti-recall.qsboy.com
 * All Rights Reserved
 */

package com.qsboy.antirecall.data;

import android.content.Context;

import androidx.annotation.NonNull;
import androidx.room.Database;
import androidx.room.Room;
import androidx.room.RoomDatabase;
import androidx.room.migration.Migration;
import androidx.sqlite.db.SupportSQLiteDatabase;

import com.qsboy.antirecall.data.dao.ConversationDao;
import com.qsboy.antirecall.data.dao.EventDao;
import com.qsboy.antirecall.data.dao.MediaDao;
import com.qsboy.antirecall.data.dao.MessageDao;
import com.qsboy.antirecall.data.dao.RecallDao;
import com.qsboy.antirecall.data.dao.RuleSetDao;
import com.qsboy.antirecall.data.dao.SenderDao;
import com.qsboy.antirecall.data.entity.ConversationEntity;
import com.qsboy.antirecall.data.entity.EventEntity;
import com.qsboy.antirecall.data.entity.MediaEntity;
import com.qsboy.antirecall.data.entity.MessageEntity;
import com.qsboy.antirecall.data.entity.RecallEntity;
import com.qsboy.antirecall.data.entity.RuleSetEntity;
import com.qsboy.antirecall.data.entity.SenderEntity;

import net.zetetic.database.sqlcipher.SupportOpenHelperFactory;

@Database(
        entities = {
                ConversationEntity.class,
                SenderEntity.class,
                MessageEntity.class,
                MediaEntity.class,
                RecallEntity.class,
                EventEntity.class,
                RuleSetEntity.class
        },
        version = 2,
        exportSchema = false
)
public abstract class AppDatabase extends RoomDatabase {

    private static final String DB_NAME = "anti-recall.db";

    public abstract ConversationDao conversationDao();

    public abstract SenderDao senderDao();

    public abstract MessageDao messageDao();

    public abstract MediaDao mediaDao();

    public abstract RecallDao recallDao();

    public abstract EventDao eventDao();

    public abstract RuleSetDao ruleSetDao();

    /**
     * v1 → v2（方案 §5.2）：新增拼音/原始时间列、撤回信号、会话黑名单、事件 app_ver、
     * 媒体三态、规则包表与 FTS4 检索影子表；全部使用 ADD COLUMN / CREATE IF NOT EXISTS，
     * 不删除、不重建既有表，保证旧数据无损升级。
     */
    public static final Migration MIGRATION_1_2 = new Migration(1, 2) {
        @Override
        public void migrate(@NonNull SupportSQLiteDatabase db) {
            db.execSQL("ALTER TABLE conversations ADD COLUMN blacklisted INTEGER NOT NULL DEFAULT 0");
            db.execSQL("ALTER TABLE messages ADD COLUMN pinyinFull TEXT NOT NULL DEFAULT ''");
            db.execSQL("ALTER TABLE messages ADD COLUMN pinyinInitials TEXT NOT NULL DEFAULT ''");
            db.execSQL("ALTER TABLE messages ADD COLUMN timestampPost INTEGER NOT NULL DEFAULT 0");
            db.execSQL("ALTER TABLE messages ADD COLUMN timestampRecv INTEGER NOT NULL DEFAULT 0");
            db.execSQL("ALTER TABLE messages ADD COLUMN timestampMessage INTEGER NOT NULL DEFAULT 0");
            db.execSQL("ALTER TABLE recalls ADD COLUMN signals TEXT NOT NULL DEFAULT ''");
            db.execSQL("ALTER TABLE media ADD COLUMN state TEXT NOT NULL DEFAULT 'OK'");
            db.execSQL("ALTER TABLE events ADD COLUMN appVersion TEXT");
            db.execSQL("CREATE TABLE IF NOT EXISTS `ruleset` ("
                    + "`ver` TEXT NOT NULL, "
                    + "`source` TEXT NOT NULL, "
                    + "`sha256` TEXT NOT NULL, "
                    + "`appliedAt` INTEGER NOT NULL, "
                    + "`active` INTEGER NOT NULL, "
                    + "`payload` TEXT NOT NULL, "
                    + "`rollbackTo` TEXT, "
                    + "`issuedAt` INTEGER NOT NULL, "
                    + "`keyId` TEXT, "
                    + "PRIMARY KEY(`ver`))");
            MessageFts.create(db);
        }
    };

    public static AppDatabase create(Context context) {
        System.loadLibrary("sqlcipher");
        byte[] passphrase = DatabaseKeyStore.getOrCreatePassphrase(context);
        SupportOpenHelperFactory factory = new SupportOpenHelperFactory(passphrase);
        return Room.databaseBuilder(context.getApplicationContext(), AppDatabase.class, DB_NAME)
                .openHelperFactory(factory)
                .setJournalMode(JournalMode.WRITE_AHEAD_LOGGING)
                .addMigrations(MIGRATION_1_2)
                .addCallback(new Callback() {
                    @Override
                    public void onCreate(@NonNull SupportSQLiteDatabase db) {
                        super.onCreate(db);
                        MessageFts.create(db);
                    }
                })
                .build();
    }
}
