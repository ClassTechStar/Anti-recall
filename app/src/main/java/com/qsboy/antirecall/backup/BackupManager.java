/*
 * Copyright © 2016 - 2026 by GitHub.com/JasonQS
 * anti-recall.qsboy.com
 * All Rights Reserved
 */

package com.qsboy.antirecall.backup;

import android.content.Context;
import android.util.Log;

import com.google.gson.Gson;
import com.qsboy.antirecall.core.model.CaptureSource;
import com.qsboy.antirecall.core.model.ConversationType;
import com.qsboy.antirecall.core.model.MessageKind;
import com.qsboy.antirecall.core.model.MsgEnvelope;
import com.qsboy.antirecall.core.model.SenderRef;
import com.qsboy.antirecall.core.parse.ConversationKeys;
import com.qsboy.antirecall.core.recall.RecallCandidate;
import com.qsboy.antirecall.core.recall.RecallReason;
import com.qsboy.antirecall.core.recall.RecallStatus;
import com.qsboy.antirecall.data.MessageRepository;
import com.qsboy.antirecall.data.entity.ConversationEntity;
import com.qsboy.antirecall.data.entity.SenderEntity;
import com.qsboy.antirecall.data.model.ArchiveMessageRow;
import com.qsboy.antirecall.media.MediaStoreHelper;

import org.bouncycastle.crypto.generators.Argon2BytesGenerator;
import org.bouncycastle.crypto.params.Argon2Parameters;

import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import java.util.zip.ZipOutputStream;

import javax.crypto.Cipher;
import javax.crypto.CipherInputStream;
import javax.crypto.CipherOutputStream;
import javax.crypto.Mac;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;

/**
 * 加密备份/恢复：
 * Argon2id 派生 64 字节（32 AES + 32 HMAC）→ zip 明文 → AES-256-GCM 流式加密。
 * 文件格式：magic(4) + version(4) + salt(16) + iv(12) + hmac(32) + ciphertext。
 */
public final class BackupManager {

    private static final String TAG = "Backup";
    private static final byte[] MAGIC = new byte[]{'A', 'R', 'B', 'K'};
    private static final int FORMAT_VERSION = 1;
    private static final int SALT_BYTES = 16;
    private static final int IV_BYTES = 12;
    private static final int MAC_BYTES = 32;
    private static final int HEADER_BYTES = 4 + 4 + SALT_BYTES + IV_BYTES + MAC_BYTES;
    private static final int ARGON_MEMORY_KB = 65_536;
    private static final int ARGON_ITERATIONS = 3;
    private static final int ARGON_PARALLELISM = 2;
    private static final int MAX_ENTRIES = 5_000;
    private static final long MAX_UNCOMPRESSED_BYTES = 2L * 1024 * 1024 * 1024;

    private static final Gson GSON = new Gson();

    private final Context context;
    private final MessageRepository repository;
    private final MediaStoreHelper mediaStore;

    public BackupManager(Context context, MessageRepository repository,
                         MediaStoreHelper mediaStore) {
        this.context = context.getApplicationContext();
        this.repository = repository;
        this.mediaStore = mediaStore;
    }

    public void backup(OutputStream output, char[] password) throws Exception {
        if (password == null || password.length == 0) {
            throw new IllegalArgumentException("empty password");
        }
        File zip = File.createTempFile("arbk-", ".zip", context.getCacheDir());
        byte[] keys = null;
        try {
            BackupPayload payload = writeZip(zip);
            byte[] salt = randomBytes(SALT_BYTES);
            byte[] iv = randomBytes(IV_BYTES);
            keys = deriveKeys(password, salt);
            byte[] mac = hmacFile(zip, Arrays.copyOfRange(keys, 32, 64));

            output.write(MAGIC);
            writeInt(output, FORMAT_VERSION);
            output.write(salt);
            output.write(iv);
            output.write(mac);

            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.ENCRYPT_MODE,
                    new SecretKeySpec(Arrays.copyOfRange(keys, 0, 32), "AES"),
                    new GCMParameterSpec(128, iv));
            try (CipherOutputStream cipherOutput = new CipherOutputStream(output, cipher);
                 InputStream input = new BufferedInputStream(new FileInputStream(zip))) {
                copy(input, cipherOutput);
            }
            Log.i(TAG, "backup complete: messages=" + payload.messages.size());
        } finally {
            Arrays.fill(password, '\0');
            if (keys != null) {
                Arrays.fill(keys, (byte) 0);
            }
            //noinspection ResultOfMethodCallIgnored
            zip.delete();
        }
    }

    public int restore(InputStream input, char[] password) throws Exception {
        if (password == null || password.length == 0) {
            throw new IllegalArgumentException("empty password");
        }
        byte[] header = new byte[HEADER_BYTES];
        readFully(input, header);
        if (header[0] != MAGIC[0] || header[1] != MAGIC[1]
                || header[2] != MAGIC[2] || header[3] != MAGIC[3]) {
            throw new IOException("not an Anti-recall backup");
        }
        int version = readInt(header, 4);
        if (version != FORMAT_VERSION) {
            throw new IOException("unsupported backup version: " + version);
        }
        byte[] salt = Arrays.copyOfRange(header, 8, 8 + SALT_BYTES);
        byte[] iv = Arrays.copyOfRange(header, 8 + SALT_BYTES, 8 + SALT_BYTES + IV_BYTES);
        byte[] expectedMac = Arrays.copyOfRange(header, 8 + SALT_BYTES + IV_BYTES, HEADER_BYTES);

        File zip = File.createTempFile("arbk-restore-", ".zip", context.getCacheDir());
        File dir = new File(context.getCacheDir(), "arbk-restore-" + System.nanoTime());
        byte[] keys = null;
        try {
            keys = deriveKeys(password, salt);
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.DECRYPT_MODE,
                    new SecretKeySpec(Arrays.copyOfRange(keys, 0, 32), "AES"),
                    new GCMParameterSpec(128, iv));
            try (CipherInputStream cipherInput = new CipherInputStream(input, cipher);
                 OutputStream output = new BufferedOutputStream(new FileOutputStream(zip))) {
                copy(cipherInput, output);
            } catch (IOException e) {
                throw new SecurityException("口令错误或备份已损坏", e);
            }

            byte[] actualMac = hmacFile(zip, Arrays.copyOfRange(keys, 32, 64));
            if (!MessageDigest.isEqual(expectedMac, actualMac)) {
                throw new SecurityException("备份校验失败（HMAC 不匹配）");
            }

            if (!dir.mkdirs() && !dir.isDirectory()) {
                throw new IOException("cannot create restore dir");
            }
            unzip(zip, dir);
            BackupPayload payload = readPayload(dir);
            int inserted = importPayload(payload, dir);
            Log.i(TAG, "restore complete: inserted=" + inserted);
            return inserted;
        } finally {
            Arrays.fill(password, '\0');
            if (keys != null) {
                Arrays.fill(keys, (byte) 0);
            }
            //noinspection ResultOfMethodCallIgnored
            zip.delete();
            deleteTree(dir);
        }
    }

    private BackupPayload writeZip(File zip) throws Exception {
        BackupPayload payload = new BackupPayload();
        payload.exportedAt = System.currentTimeMillis();
        for (ConversationEntity conversation : repository.allConversations()) {
            BackupPayload.Conversation item = new BackupPayload.Conversation();
            item.convKey = conversation.convKey;
            item.packageName = conversation.packageName;
            item.title = conversation.title;
            item.type = conversation.type;
            item.pinned = conversation.pinned;
            item.remark = conversation.remark;
            item.createdAt = conversation.createdAt;
            item.lastMessageAt = conversation.lastMessageAt;
            payload.conversations.add(item);
        }
        for (SenderEntity sender : repository.allSenders()) {
            BackupPayload.Sender item = new BackupPayload.Sender();
            item.senderKey = sender.senderKey;
            item.packageName = sender.packageName;
            item.name = sender.name;
            item.avatarPath = sender.avatarPath;
            item.remark = sender.remark;
            item.firstSeenAt = sender.firstSeenAt;
            item.lastSeenAt = sender.lastSeenAt;
            payload.senders.add(item);
        }

        List<MediaCandidate> mediaCandidates = new ArrayList<>();
        for (ArchiveMessageRow row : repository.archiveRows()) {
            BackupPayload.Message item = new BackupPayload.Message();
            item.dedupKey = row.dedupKey;
            item.convKey = row.convKey;
            item.conversationTitle = row.conversationTitle;
            item.packageName = row.packageName;
            item.conversationType = row.conversationType;
            item.senderKey = row.senderKey;
            item.senderName = row.senderName;
            item.kind = row.kind;
            item.text = row.text;
            item.timestamp = row.timestamp;
            item.capturedAt = row.capturedAt;
            item.source = row.source;
            item.confidence = row.confidence;
            item.parserVersion = row.parserVersion;
            item.appVersion = row.appVersion;
            item.notificationKey = row.notificationKey;
            if (row.recallStatus != null) {
                BackupPayload.Recall recall = new BackupPayload.Recall();
                recall.status = row.recallStatus;
                recall.reason = row.recallReason;
                recall.inferredBy = row.recallInferredBy;
                recall.confidence = row.recallConfidence == null ? 0f : row.recallConfidence;
                recall.recalledAt = row.recalledAt == null ? 0L : row.recalledAt;
                item.recall = recall;
            }
            if (row.mediaPath != null) {
                File file = new File(row.mediaPath);
                if (file.isFile()) {
                    String extension = extensionOf(file.getName());
                    String entryName = "media/" + row.dedupKey
                            + (extension.isEmpty() ? "" : "." + extension);
                    BackupPayload.Media media = new BackupPayload.Media();
                    media.entryName = entryName;
                    media.mime = row.mediaMime;
                    media.kind = row.kind;
                    media.size = file.length();
                    media.sha256 = mediaStore.sha256(file);
                    item.media = media;
                    mediaCandidates.add(new MediaCandidate(media, file));
                }
            }
            payload.messages.add(item);
        }

        BackupPayload.Manifest manifest = new BackupPayload.Manifest();
        manifest.createdAt = payload.exportedAt;
        manifest.conversations = payload.conversations.size();
        manifest.messages = payload.messages.size();
        manifest.media = mediaCandidates.size();

        try (ZipOutputStream zipOutput = new ZipOutputStream(
                new BufferedOutputStream(new FileOutputStream(zip)))) {
            zipOutput.putNextEntry(new ZipEntry("manifest.json"));
            zipOutput.write(GSON.toJson(manifest).getBytes(StandardCharsets.UTF_8));
            zipOutput.closeEntry();

            zipOutput.putNextEntry(new ZipEntry("data.json"));
            zipOutput.write(GSON.toJson(payload).getBytes(StandardCharsets.UTF_8));
            zipOutput.closeEntry();

            for (MediaCandidate candidate : mediaCandidates) {
                zipOutput.putNextEntry(new ZipEntry(candidate.media.entryName));
                try (InputStream mediaInput = new BufferedInputStream(
                        new FileInputStream(candidate.file))) {
                    copy(mediaInput, zipOutput);
                }
                zipOutput.closeEntry();
            }
        }
        return payload;
    }

    private BackupPayload readPayload(File dir) throws IOException {
        File manifestFile = new File(dir, "manifest.json");
        File dataFile = new File(dir, "data.json");
        if (!manifestFile.isFile() || !dataFile.isFile()) {
            throw new IOException("backup payload missing");
        }
        BackupPayload payload = GSON.fromJson(readFile(dataFile), BackupPayload.class);
        if (payload == null || payload.messages == null) {
            throw new IOException("invalid backup payload");
        }
        return payload;
    }

    private int importPayload(BackupPayload payload, File dir) throws IOException {
        Map<String, BackupPayload.Conversation> conversations = new HashMap<>();
        for (BackupPayload.Conversation conversation : payload.conversations) {
            conversations.put(conversation.convKey, conversation);
        }
        int inserted = 0;
        for (BackupPayload.Message message : payload.messages) {
            if (message.dedupKey == null || message.convKey == null) {
                continue;
            }
            BackupPayload.Conversation conversation = conversations.get(message.convKey);
            String packageName = message.packageName != null ? message.packageName
                    : conversation == null ? "" : conversation.packageName;
            String title = message.conversationTitle != null ? message.conversationTitle
                    : conversation == null ? "" : conversation.title;
            if (packageName.isEmpty()) {
                continue;
            }
            String senderName = message.senderName == null ? title : message.senderName;
            String senderKey = message.senderKey != null ? message.senderKey
                    : ConversationKeys.senderKey(packageName, message.convKey, senderName);
            MsgEnvelope envelope = MsgEnvelope.builder()
                    .packageName(packageName)
                    .notificationKey(message.notificationKey)
                    .conversationKey(message.convKey)
                    .conversationTitle(title)
                    .conversationType(safeConversationType(
                            message.conversationType != null ? message.conversationType
                                    : conversation == null ? null : conversation.type))
                    .sender(SenderRef.of(senderKey, senderName, null, false))
                    .kind(safeKind(message.kind))
                    .text(message.text)
                    .timestamp(message.timestamp)
                    .capturedAt(message.capturedAt)
                    .dedupKey(message.dedupKey)
                    .source(safeSource(message.source))
                    .confidence(message.confidence)
                    .parserVersion(message.parserVersion)
                    .appVersion(message.appVersion)
                    .build();
            long id = repository.insert(envelope);
            if (id > 0) {
                inserted++;
            }
            Long messageId = id > 0 ? id : repository.findMessageIdByDedupKey(message.dedupKey);
            if (messageId != null && message.media != null && message.media.entryName != null) {
                restoreMedia(message.media, messageId, dir);
            }
            if (message.recall != null) {
                BackupPayload.Recall recall = message.recall;
                repository.applyRecall(new RecallCandidate(
                        message.dedupKey, packageName, message.convKey, title, senderName,
                        message.text, message.timestamp,
                        recall.recalledAt > 0 ? recall.recalledAt : message.timestamp,
                        recall.confidence, safeReason(recall.reason), safeStatus(recall.status)));
            }
        }
        return inserted;
    }

    private void restoreMedia(BackupPayload.Media media, long messageId, File dir) {
        File source = new File(dir, media.entryName);
        try {
            String root = dir.getCanonicalPath();
            String target = source.getCanonicalPath();
            if (!target.startsWith(root + File.separator) || !source.isFile()) {
                return;
            }
            MediaStoreHelper.SavedMedia saved = mediaStore.saveRef(source.getAbsolutePath(),
                    media.mime);
            if (saved != null) {
                repository.attachMedia(messageId, saved,
                        media.kind == null ? "UNKNOWN" : media.kind, "IMPORT");
            }
        } catch (Exception e) {
            Log.w(TAG, "restore media failed: " + e.getClass().getSimpleName());
        }
    }

    private static byte[] deriveKeys(char[] password, byte[] salt) {
        Argon2Parameters parameters = new Argon2Parameters.Builder(Argon2Parameters.ARGON2_id)
                .withVersion(Argon2Parameters.ARGON2_VERSION_13)
                .withIterations(ARGON_ITERATIONS)
                .withMemoryAsKB(ARGON_MEMORY_KB)
                .withParallelism(ARGON_PARALLELISM)
                .withSalt(salt)
                .build();
        Argon2BytesGenerator generator = new Argon2BytesGenerator();
        generator.init(parameters);
        byte[] keys = new byte[64];
        generator.generateBytes(password, keys);
        return keys;
    }

    private static byte[] hmacFile(File file, byte[] macKey) throws Exception {
        Mac mac = Mac.getInstance("HmacSHA256");
        mac.init(new SecretKeySpec(macKey, "HmacSHA256"));
        try (InputStream input = new BufferedInputStream(new FileInputStream(file))) {
            byte[] buffer = new byte[8192];
            int read;
            while ((read = input.read(buffer)) != -1) {
                mac.update(buffer, 0, read);
            }
        }
        return mac.doFinal();
    }

    private static void unzip(File zip, File dir) throws IOException {
        int entries = 0;
        long total = 0;
        String root = dir.getCanonicalPath();
        try (ZipInputStream input = new ZipInputStream(
                new BufferedInputStream(new FileInputStream(zip)))) {
            ZipEntry entry;
            while ((entry = input.getNextEntry()) != null) {
                if (++entries > MAX_ENTRIES) {
                    throw new IOException("too many entries");
                }
                File target = new File(dir, entry.getName());
                String canonical = target.getCanonicalPath();
                if (!canonical.startsWith(root + File.separator)) {
                    throw new IOException("invalid entry path");
                }
                if (entry.isDirectory()) {
                    if (!target.mkdirs() && !target.isDirectory()) {
                        throw new IOException("cannot create dir");
                    }
                    continue;
                }
                File parent = target.getParentFile();
                if (parent != null && !parent.exists() && !parent.mkdirs()) {
                    throw new IOException("cannot create parent dir");
                }
                try (OutputStream output = new BufferedOutputStream(new FileOutputStream(target))) {
                    byte[] buffer = new byte[8192];
                    int read;
                    while ((read = input.read(buffer)) != -1) {
                        total += read;
                        if (total > MAX_UNCOMPRESSED_BYTES) {
                            throw new IOException("backup too large");
                        }
                        output.write(buffer, 0, read);
                    }
                }
            }
        }
    }

    private static String readFile(File file) throws IOException {
        try (InputStream input = new FileInputStream(file)) {
            java.io.ByteArrayOutputStream output = new java.io.ByteArrayOutputStream();
            byte[] buffer = new byte[8192];
            int read;
            int total = 0;
            while ((read = input.read(buffer)) != -1) {
                total += read;
                if (total > 64 * 1024 * 1024) {
                    throw new IOException("backup json too large");
                }
                output.write(buffer, 0, read);
            }
            return new String(output.toByteArray(), StandardCharsets.UTF_8);
        }
    }

    private static void readFully(InputStream input, byte[] target) throws IOException {
        int offset = 0;
        while (offset < target.length) {
            int read = input.read(target, offset, target.length - offset);
            if (read < 0) {
                throw new IOException("unexpected end of backup");
            }
            offset += read;
        }
    }

    private static void writeInt(OutputStream output, int value) throws IOException {
        output.write((value >>> 24) & 0xFF);
        output.write((value >>> 16) & 0xFF);
        output.write((value >>> 8) & 0xFF);
        output.write(value & 0xFF);
    }

    private static int readInt(byte[] data, int offset) {
        return ((data[offset] & 0xFF) << 24)
                | ((data[offset + 1] & 0xFF) << 16)
                | ((data[offset + 2] & 0xFF) << 8)
                | (data[offset + 3] & 0xFF);
    }

    private static void copy(InputStream input, OutputStream output) throws IOException {
        byte[] buffer = new byte[8192];
        int read;
        while ((read = input.read(buffer)) != -1) {
            output.write(buffer, 0, read);
        }
    }

    private static byte[] randomBytes(int size) {
        byte[] bytes = new byte[size];
        new SecureRandom().nextBytes(bytes);
        return bytes;
    }

    private static String extensionOf(String name) {
        int dot = name.lastIndexOf('.');
        if (dot < 0 || dot == name.length() - 1) {
            return "";
        }
        String extension = name.substring(dot + 1).toLowerCase(Locale.ROOT);
        return extension.matches("[a-z0-9]{1,8}") ? extension : "";
    }

    private static ConversationType safeConversationType(String value) {
        try {
            return ConversationType.valueOf(value);
        } catch (Exception e) {
            return ConversationType.UNKNOWN;
        }
    }

    private static MessageKind safeKind(String value) {
        try {
            return MessageKind.valueOf(value);
        } catch (Exception e) {
            return MessageKind.UNKNOWN;
        }
    }

    private static CaptureSource safeSource(String value) {
        try {
            return CaptureSource.valueOf(value);
        } catch (Exception e) {
            return CaptureSource.IMPORT;
        }
    }

    private static RecallStatus safeStatus(String value) {
        try {
            return RecallStatus.valueOf(value);
        } catch (Exception e) {
            return RecallStatus.SUSPECTED;
        }
    }

    private static RecallReason safeReason(String value) {
        try {
            return RecallReason.valueOf(value);
        } catch (Exception e) {
            return RecallReason.NOTIFICATION_UPDATED;
        }
    }

    private static void deleteTree(File file) {
        if (file == null || !file.exists()) {
            return;
        }
        File[] children = file.listFiles();
        if (children != null) {
            for (File child : children) {
                deleteTree(child);
            }
        }
        //noinspection ResultOfMethodCallIgnored
        file.delete();
    }

    private static final class MediaCandidate {
        private final BackupPayload.Media media;
        private final File file;

        private MediaCandidate(BackupPayload.Media media, File file) {
            this.media = media;
            this.file = file;
        }
    }
}
