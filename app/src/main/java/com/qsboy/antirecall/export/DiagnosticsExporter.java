/*
 * Copyright © 2016 - 2026 by GitHub.com/JasonQS
 * anti-recall.qsboy.com
 * All Rights Reserved
 */

package com.qsboy.antirecall.export;

import android.content.Context;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.qsboy.antirecall.BuildConfig;
import com.qsboy.antirecall.capture.CaptureTargets;
import com.qsboy.antirecall.core.model.EventType;
import com.qsboy.antirecall.data.MessageRepository;
import com.qsboy.antirecall.data.RuleSetRepository;
import com.qsboy.antirecall.data.SettingsRepository;
import com.qsboy.antirecall.data.entity.EventEntity;
import com.qsboy.antirecall.data.entity.RuleSetEntity;
import com.qsboy.antirecall.data.model.CountRow;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 脱敏诊断包（方案 §11/§12）：仅包含版本、规则版本、阈值计数与事件类型/原因，
 * 不包含任何消息正文、联系人或会话标题。
 */
public final class DiagnosticsExporter {

    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

    private DiagnosticsExporter() {
    }

    public static String build(Context context, MessageRepository repository,
                               RuleSetRepository ruleSetRepository,
                               SettingsRepository settings) {
        Map<String, Object> root = new LinkedHashMap<>();
        root.put("format", "anti-recall-diagnostics/1");
        root.put("appVersion", BuildConfig.VERSION_NAME);
        root.put("generatedAt", System.currentTimeMillis());

        if (ruleSetRepository != null) {
            RuleSetEntity active = ruleSetRepository.active();
            if (active != null) {
                Map<String, Object> rule = new LinkedHashMap<>();
                rule.put("ver", active.ver);
                rule.put("source", active.source);
                rule.put("sha256", active.sha256);
                rule.put("appliedAt", active.appliedAt);
                rule.put("rollbackTo", active.rollbackTo);
                root.put("ruleset", rule);
            }
        }
        if (settings != null) {
            Map<String, Object> threshold = new LinkedHashMap<>();
            threshold.put("live", settings.getRecallThreshold());
            threshold.put("decided", settings.getRecallDecided());
            threshold.put("falsePositives", settings.getRecallFalsePositives());
            threshold.put("ruleCheckDue", settings.isRuleCheckDue());
            root.put("recallThreshold", threshold);
        }
        if (repository != null) {
            root.put("counts", counts(repository.countByPackage(), true));
            root.put("recallCounts", counts(repository.countRecallsByStatus(), false));
            root.put("eventCounts", counts(repository.countEventsByType(), false));
            List<Map<String, Object>> events = new ArrayList<>();
            for (EventEntity event : repository.recentEvents(60)) {
                Map<String, Object> item = new LinkedHashMap<>();
                item.put("type", event.type);
                item.put("target", targetLabel(event.packageName));
                item.put("appVersion", event.appVersion == null ? "" : event.appVersion);
                item.put("detail", sanitizeDetail(event.type, event.detail));
                item.put("at", event.createdAt);
                events.add(item);
            }
            root.put("recentEvents", events);
        }
        return GSON.toJson(root);
    }

    private static List<Map<String, Object>> counts(List<CountRow> rows, boolean packageNames) {
        List<Map<String, Object>> list = new ArrayList<>();
        if (rows == null) {
            return list;
        }
        for (CountRow row : rows) {
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("name", packageNames ? targetLabel(row.name) : row.name);
            item.put("count", row.count);
            list.add(item);
        }
        return list;
    }

    private static String targetLabel(String packageName) {
        if (CaptureTargets.WECHAT.equals(packageName)) {
            return "wechat";
        }
        if (CaptureTargets.QQ.equals(packageName)) {
            return "qq";
        }
        if (CaptureTargets.TIM.equals(packageName)) {
            return "tim";
        }
        return "other";
    }

    private static String sanitizeDetail(String type, String detail) {
        if (detail == null) {
            return "";
        }
        if (type == null) {
            return detail.length() > 80 ? detail.substring(0, 80) : detail;
        }
        try {
            EventType.valueOf(type);
            return detail.length() > 80 ? detail.substring(0, 80) : detail;
        } catch (IllegalArgumentException e) {
            return "";
        }
    }
}
