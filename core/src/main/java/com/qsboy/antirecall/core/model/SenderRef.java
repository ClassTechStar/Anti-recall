/*
 * Copyright © 2016 - 2026 by GitHub.com/JasonQS
 * anti-recall.qsboy.com
 * All Rights Reserved
 */

package com.qsboy.antirecall.core.model;

import java.util.Objects;

/**
 * 发送者快照。通知里没有稳定 UID，这里用「包名 + 会话 + 昵称」派生稳定 key。
 */
public final class SenderRef {

    private final String key;
    private final String name;
    private final String avatarRef;
    private final boolean self;

    private SenderRef(String key, String name, String avatarRef, boolean self) {
        this.key = key;
        this.name = name == null ? "" : name;
        this.avatarRef = avatarRef;
        this.self = self;
    }

    public static SenderRef of(String key, String name, String avatarRef, boolean self) {
        return new SenderRef(Objects.requireNonNull(key, "key"), name, avatarRef, self);
    }

    public String getKey() {
        return key;
    }

    public String getName() {
        return name;
    }

    public String getAvatarRef() {
        return avatarRef;
    }

    public boolean isSelf() {
        return self;
    }
}
