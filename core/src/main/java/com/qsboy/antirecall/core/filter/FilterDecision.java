/*
 * Copyright © 2016 - 2026 by GitHub.com/JasonQS
 * anti-recall.qsboy.com
 * All Rights Reserved
 */

package com.qsboy.antirecall.core.filter;

public final class FilterDecision {

    private static final FilterDecision STORE = new FilterDecision(true, "ok");

    private final boolean store;
    private final String reason;

    private FilterDecision(boolean store, String reason) {
        this.store = store;
        this.reason = reason;
    }

    public static FilterDecision store() {
        return STORE;
    }

    public static FilterDecision drop(String reason) {
        return new FilterDecision(false, reason);
    }

    public boolean isStore() {
        return store;
    }

    public String getReason() {
        return reason;
    }
}
