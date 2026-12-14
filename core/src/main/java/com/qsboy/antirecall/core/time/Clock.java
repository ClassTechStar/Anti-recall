/*
 * Copyright © 2016 - 2026 by GitHub.com/JasonQS
 * anti-recall.qsboy.com
 * All Rights Reserved
 */

package com.qsboy.antirecall.core.time;

public interface Clock {

    long now();

    Clock SYSTEM = System::currentTimeMillis;
}
