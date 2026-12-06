package com.safecode.auditor.model;

import java.awt.Color;
import java.util.Locale;

/**
 * 漏洞危险等级定义。
 */
public enum Severity {
    CRITICAL("严重", 4, new Color(185, 28, 28), new Color(254, 226, 226)),
    HIGH("高危", 3, new Color(220, 38, 38), new Color(254, 242, 242)),
    MEDIUM("中危", 2, new Color(217, 119, 6), new Color(254, 243, 199)),
    LOW("低危", 1, new Color(37, 99, 235), new Color(219, 234, 254)),
    INFO("提示", 0, new Color(100, 116, 139), new Color(241, 245, 249));

    private final String displayName;
    private final int weight;
    private final Color foreground;
    private final Color background;

    Severity(String displayName, int weight, Color foreground, Color background) {
        this.displayName = displayName;
        this.weight = weight;
        this.foreground = foreground;
        this.background = background;
    }

    public String getDisplayName() {
        return displayName;
    }

    public int getWeight() {
        return weight;
    }

    public Color getForeground() {
        return foreground;
    }

    public Color getBackground() {
        return background;
    }

    public static Severity fromString(String raw) {
        if (raw == null || raw.isBlank()) {
            return MEDIUM;
        }
        String normalized = raw.trim().toUpperCase(Locale.ROOT);
        if (normalized.contains("CRITICAL") || normalized.contains("严重") || normalized.contains("致命")) {
            return CRITICAL;
        }
        if (normalized.contains("HIGH") || normalized.contains("高")) {
            return HIGH;
        }
        if (normalized.contains("MEDIUM") || normalized.contains("MODERATE") || normalized.contains("中")) {
            return MEDIUM;
        }
        if (normalized.contains("LOW") || normalized.contains("低")) {
            return LOW;
        }
        if (normalized.contains("INFO") || normalized.contains("提示") || normalized.contains("建议")) {
            return INFO;
        }
        return MEDIUM;
    }
}
