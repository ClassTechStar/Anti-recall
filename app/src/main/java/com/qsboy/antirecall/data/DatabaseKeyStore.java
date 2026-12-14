/*
 * Copyright © 2016 - 2026 by GitHub.com/JasonQS
 * anti-recall.qsboy.com
 * All Rights Reserved
 */

package com.qsboy.antirecall.data;

import android.content.Context;
import android.content.SharedPreferences;
import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyProperties;
import android.util.Base64;

import java.security.KeyStore;
import java.security.SecureRandom;

import javax.crypto.Cipher;
import javax.crypto.KeyGenerator;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;

/**
 * 数据库口令由 Keystore 中的 AES-GCM 密钥包裹后落盘。
 * 数据库文件本身由 SQLCipher 加密，二者缺一不可。
 */
public final class DatabaseKeyStore {

    private static final String PREFS = "secure_db";
    private static final String KEY_ALIAS = "antirecall_db_key_v1";
    private static final String KEY_WRAPPED = "wrapped_passphrase";
    private static final int PASSPHRASE_BYTES = 32;
    private static final int GCM_IV_BYTES = 12;
    private static final int GCM_TAG_BITS = 128;

    private DatabaseKeyStore() {
    }

    public static synchronized byte[] getOrCreatePassphrase(Context context) {
        try {
            KeyStore keyStore = KeyStore.getInstance("AndroidKeyStore");
            keyStore.load(null);
            SecretKey key = (SecretKey) keyStore.getKey(KEY_ALIAS, null);
            if (key == null) {
                KeyGenerator generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore");
                generator.init(new KeyGenParameterSpec.Builder(KEY_ALIAS,
                        KeyProperties.PURPOSE_ENCRYPT | KeyProperties.PURPOSE_DECRYPT)
                        .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                        .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                        .setKeySize(256)
                        .build());
                key = generator.generateKey();
            }

            SharedPreferences preferences = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
            String wrapped = preferences.getString(KEY_WRAPPED, null);
            if (wrapped == null) {
                byte[] passphrase = new byte[PASSPHRASE_BYTES];
                new SecureRandom().nextBytes(passphrase);
                Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
                cipher.init(Cipher.ENCRYPT_MODE, key);
                byte[] iv = cipher.getIV();
                byte[] encrypted = cipher.doFinal(passphrase);
                byte[] blob = new byte[iv.length + encrypted.length];
                System.arraycopy(iv, 0, blob, 0, iv.length);
                System.arraycopy(encrypted, 0, blob, iv.length, encrypted.length);
                preferences.edit()
                        .putString(KEY_WRAPPED, Base64.encodeToString(blob, Base64.NO_WRAP))
                        .apply();
                return passphrase;
            }

            byte[] blob = Base64.decode(wrapped, Base64.NO_WRAP);
            if (blob.length <= GCM_IV_BYTES) {
                throw new IllegalStateException("invalid wrapped database key");
            }
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.DECRYPT_MODE, key,
                    new GCMParameterSpec(GCM_TAG_BITS, blob, 0, GCM_IV_BYTES));
            return cipher.doFinal(blob, GCM_IV_BYTES, blob.length - GCM_IV_BYTES);
        } catch (Exception e) {
            throw new IllegalStateException("无法初始化数据库加密密钥", e);
        }
    }
}
