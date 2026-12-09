package com.leon.superisland.settings;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** 解析明确的 HyperOS 主版本，未知格式返回负值。 */
public final class HyperOsVersion {
    private static final Pattern VERSION = Pattern.compile("(?i)^(?:HyperOS\\s*|OS\\s*)(\\d+)(?:[.\\s].*)?$");

    private HyperOsVersion() { }

    public static int major(String value) {
        if (value == null) return -1;
        String normalized = value.trim();
        Matcher matcher = VERSION.matcher(normalized);
        if (matcher.matches()) {
            try { return Integer.parseInt(matcher.group(1)); }
            catch (NumberFormatException ignored) { return -1; }
        }
        return normalized.matches("(?i)^(?:MIUI\\s*|V)\\d.*") ? 0 : -1;
    }
}
