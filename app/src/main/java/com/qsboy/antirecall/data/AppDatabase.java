/*
 * Copyright © 2016 - 2026 by GitHub.com/JasonQS
 * anti-recall.qsboy.com
 * All Rights Reserved
 */

package com.qsboy.antirecall.data;

import android.content.Context;

import androidx.room.Database;
import androidx.room.Room;
import androidx.room.RoomDatabase;

import com.qsboy.antirecall.data.dao.ConversationDao;
import com.qsboy.antirecall.data.dao.EventDao;
import com.qsboy.antirecall.data.dao.MediaDao;
import com.qsboy.antirecall.data.dao.MessageDao;
import com.qsboy.antirecall.data.dao.RecallDao;
import com.qsboy.antirecall.data.dao.SenderDao;
import com.qsboy.antirecall.data.entity.ConversationEntity;
import com.qsboy.antirecall.data.entity.EventEntity;
import com.qsboy.antirecall.data.entity.MediaEntity;
import com.qsboy.antirecall.data.entity.MessageEntity;
import com.qsboy.antirecall.data.entity.RecallEntity;
import com.qsboy.antirecall.data.entity.SenderEntity;

import net.zetetic.database.sqlcipher.SupportOpenHelperFactory;

@Database(
        entities = {
                ConversationEntity.class,
                SenderEntity.class,
                MessageEntity.class,
                MediaEntity.class,
                RecallEntity.class,
                EventEntity.class
        },
        version = 1,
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

    public static AppDatabase create(Context context) {
        System.loadLibrary("sqlcipher");
        byte[] passphrase = DatabaseKeyStore.getOrCreatePassphrase(context);
        SupportOpenHelperFactory factory = new SupportOpenHelperFactory(passphrase);
        return Room.databaseBuilder(context.getApplicationContext(), AppDatabase.class, DB_NAME)
                .openHelperFactory(factory)
                .setJournalMode(JournalMode.WRITE_AHEAD_LOGGING)
                .build();
    }
}
