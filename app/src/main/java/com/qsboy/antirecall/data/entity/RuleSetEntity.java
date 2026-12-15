/*
 * Copyright © 2016 - 2026 by GitHub.com/JasonQS
 * anti-recall.qsboy.com
 * All Rights Reserved
 */

package com.qsboy.antirecall.data.entity;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.room.Entity;
import androidx.room.PrimaryKey;

/**
 * 规则包版本记录（方案 §5.2 ruleset / §8 签名与回滚）。
 */
@Entity(tableName = "ruleset")
public class RuleSetEntity {

    @PrimaryKey
    @NonNull
    public String ver = "";

    /** BUILTIN / REMOTE。 */
    @NonNull
    public String source = "BUILTIN";

    @NonNull
    public String sha256 = "";

    public long appliedAt;

    public boolean active;

    /** 已解码的规则载荷 JSON；内置规则为空串。 */
    @NonNull
    public String payload = "";

    /** 回滚指针：上一生效版本。 */
    @Nullable
    public String rollbackTo;

    public long issuedAt;

    @Nullable
    public String keyId;
}
