/*
 * Copyright © 2016 - 2026 by GitHub.com/JasonQS
 * anti-recall.qsboy.com
 * All Rights Reserved
 */

package com.qsboy.antirecall.data.model;

import androidx.room.ColumnInfo;

public class CountRow {

    @ColumnInfo(name = "name")
    public String name;

    @ColumnInfo(name = "count")
    public int count;
}
