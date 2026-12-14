/*
 * Copyright © 2016 - 2026 by GitHub.com/JasonQS
 * anti-recall.qsboy.com
 * All Rights Reserved
 */

package com.qsboy.antirecall.ui;

import android.content.Context;

import com.qsboy.antirecall.R;
import com.qsboy.antirecall.capture.CaptureTargets;
import com.qsboy.antirecall.core.model.MessageKind;

public final class MessageText {

    private MessageText() {
    }

    public static String display(Context context, String kind, String text) {
        if (text != null && !text.trim().isEmpty()) {
            return text;
        }
        if (kind == null) {
            return context.getString(R.string.message_kind_unknown);
        }
        try {
            switch (MessageKind.valueOf(kind)) {
                case IMAGE:
                    return context.getString(R.string.message_kind_image);
                case VIDEO:
                    return context.getString(R.string.message_kind_video);
                case VOICE:
                    return context.getString(R.string.message_kind_voice);
                case FILE:
                    return context.getString(R.string.message_kind_file);
                case STICKER:
                    return context.getString(R.string.message_kind_sticker);
                case LINK:
                    return context.getString(R.string.message_kind_link);
                case CARD:
                    return context.getString(R.string.message_kind_card);
                case MINI_PROGRAM:
                    return context.getString(R.string.message_kind_mini_program);
                case RED_PACKET:
                    return context.getString(R.string.message_kind_red_packet);
                case TRANSFER:
                    return context.getString(R.string.message_kind_transfer);
                case SYSTEM:
                    return context.getString(R.string.message_kind_system);
                default:
                    return context.getString(R.string.message_kind_unknown);
            }
        } catch (IllegalArgumentException e) {
            return context.getString(R.string.message_kind_unknown);
        }
    }

    public static String preview(Context context, String kind, String text) {
        String value = display(context, kind, text);
        return value.replace('\n', ' ').replace('\r', ' ').trim();
    }

    public static String channel(Context context, String packageName) {
        if (CaptureTargets.WECHAT.equals(packageName)) {
            return context.getString(R.string.conversation_package_wechat);
        }
        if (CaptureTargets.QQ.equals(packageName)) {
            return context.getString(R.string.conversation_package_qq);
        }
        if (CaptureTargets.TIM.equals(packageName)) {
            return context.getString(R.string.conversation_package_tim);
        }
        return packageName == null ? "" : packageName;
    }

    public static String conversationType(Context context, String type) {
        if ("GROUP".equals(type)) {
            return context.getString(R.string.conversation_type_group);
        }
        if ("PRIVATE".equals(type)) {
            return context.getString(R.string.conversation_type_private);
        }
        if ("OFFICIAL".equals(type)) {
            return context.getString(R.string.conversation_type_official);
        }
        if ("TEMP".equals(type)) {
            return context.getString(R.string.conversation_type_temp);
        }
        return context.getString(R.string.conversation_type_unknown);
    }
}
