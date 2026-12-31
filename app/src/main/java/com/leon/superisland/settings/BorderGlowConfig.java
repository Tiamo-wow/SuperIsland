package com.leon.superisland.settings;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

/** 超级岛与中岛边框光影配置模型，使用纯 Java 以便主应用、SystemUI、插件进程与单测共用。 */
public final class BorderGlowConfig {
    public static final String MODE_UNIFIED = "unified";
    public static final String MODE_SEPARATE = "separate";

    public static final String INTENSITY_SOFT = "soft";
    public static final String INTENSITY_STANDARD = "standard";
    public static final String INTENSITY_VIVID = "vivid";

    public static final int MIN_COLORS = 1;
    public static final int MAX_COLORS = 5;

    public static final String PRESET_CUSTOM = "custom";
    public static final String PRESET_GLACIER = "glacier";
    public static final String PRESET_AURORA = "aurora";
    public static final String PRESET_PRISM = "prism";
    public static final String PRESET_SUNSET = "sunset";
    public static final String PRESET_EMERALD = "emerald";
    public static final String PRESET_AMETHYST = "amethyst";
    public static final String PRESET_PURE_WHITE = "pure_white";

    private static final int[] DEFAULT_COLORS = {
            0xFFE8F4FF, 0xFF8ED8FF, 0xFFC8E6FF
    };

    private static final List<Preset> PRESETS = Collections.unmodifiableList(Arrays.asList(
            new Preset(PRESET_GLACIER, "冰川冷白", new int[]{0xFFE8F4FF, 0xFF8ED8FF, 0xFFC8E6FF}),
            new Preset(PRESET_AURORA, "极光青蓝", new int[]{0xFF5EEAD4, 0xFF38BDF8, 0xFF818CF8}),
            new Preset(PRESET_PRISM, "灵动幻彩", new int[]{0xFFA855F7, 0xFFEC4899, 0xFFFB923C, 0xFF38BDF8}),
            new Preset(PRESET_SUNSET, "落日余晖", new int[]{0xFFFF7A59, 0xFFFFB36B, 0xFFFF5E9C}),
            new Preset(PRESET_EMERALD, "翡翠流光", new int[]{0xFF6EE7B7, 0xFF10B981, 0xFF38BDF8}),
            new Preset(PRESET_AMETHYST, "暗夜紫晶", new int[]{0xFFC084FC, 0xFF7C3AED, 0xFF60A5FA}),
            new Preset(PRESET_PURE_WHITE, "纯白微光", new int[]{0xFFFFFFFF})
    ));

    private BorderGlowConfig() {
    }

    public static List<Preset> presets() {
        return PRESETS;
    }

    public static Preset findPreset(String id) {
        if (id == null) return null;
        for (Preset preset : PRESETS) {
            if (preset.id.equals(id)) return preset;
        }
        return null;
    }

    public static String presetTitle(String id) {
        Preset preset = findPreset(id);
        return preset != null ? preset.title : "自定义";
    }

    public static String normalizeMode(String mode) {
        return MODE_SEPARATE.equals(mode) ? MODE_SEPARATE : MODE_UNIFIED;
    }

    public static String normalizeIntensity(String intensity) {
        if (INTENSITY_SOFT.equals(intensity)) return INTENSITY_SOFT;
        if (INTENSITY_VIVID.equals(intensity)) return INTENSITY_VIVID;
        return INTENSITY_STANDARD;
    }

    public static int[] normalizeColors(int[] input) {
        if (input == null || input.length == 0) {
            return DEFAULT_COLORS.clone();
        }
        int length = Math.max(MIN_COLORS, Math.min(MAX_COLORS, input.length));
        int[] result = new int[length];
        for (int i = 0; i < length; i++) {
            result[i] = (input[i] & 0x00FFFFFF) | 0xFF000000;
        }
        return result;
    }

    public static final class Preset {
        public final String id;
        public final String title;
        private final int[] colors;

        public Preset(String id, String title, int[] colors) {
            this.id = id;
            this.title = title;
            this.colors = normalizeColors(colors);
        }

        public int colorCount() {
            return colors.length;
        }

        public int colorAt(int index) {
            return colors[index];
        }

        public int[] colorsCopy() {
            return colors.clone();
        }
    }

    /** 单套边框光影样式：预设或自定义多点颜色 + 流光开关 + 强度档位。 */
    public static final class Style {
        public final String presetId;
        private final int[] colors;
        public final boolean flowEnabled;
        public final String intensity;

        public Style(String presetId, int[] colors, boolean flowEnabled, String intensity) {
            String normalizedId = presetId == null || presetId.trim().isEmpty()
                    ? PRESET_CUSTOM : presetId.trim();
            this.presetId = normalizedId;
            this.colors = normalizeColors(colors);
            this.flowEnabled = flowEnabled;
            this.intensity = normalizeIntensity(intensity);
        }

        public static Style defaultStyle() {
            return fromPreset(PRESET_GLACIER, false, INTENSITY_STANDARD);
        }

        public static Style fromPreset(String id, boolean flowEnabled, String intensity) {
            Preset preset = findPreset(id);
            if (preset == null) {
                Preset fallback = findPreset(PRESET_GLACIER);
                return new Style(fallback.id, fallback.colorsCopy(), flowEnabled, intensity);
            }
            return new Style(preset.id, preset.colorsCopy(), flowEnabled, intensity);
        }

        public static Style custom(int[] colors, boolean flowEnabled, String intensity) {
            return new Style(PRESET_CUSTOM, colors, flowEnabled, intensity);
        }

        public int colorCount() {
            return colors.length;
        }

        public int colorAt(int index) {
            return colors[index];
        }

        public int[] colorsCopy() {
            return colors.clone();
        }

        public String serialize() {
            StringBuilder builder = new StringBuilder();
            builder.append(presetId).append('|')
                    .append(flowEnabled ? '1' : '0').append('|')
                    .append(intensity).append('|');
            for (int i = 0; i < colors.length; i++) {
                if (i > 0) builder.append(',');
                builder.append(String.format(Locale.US, "#%08X", colors[i]));
            }
            return builder.toString();
        }

        public static Style parse(String raw) {
            if (raw == null) return defaultStyle();
            String trimmed = raw.trim();
            if (trimmed.isEmpty()) return defaultStyle();
            String[] parts = trimmed.split("\\|", -1);
            if (parts.length < 4) return defaultStyle();
            String id = parts[0].trim();
            if (id.isEmpty()) id = PRESET_CUSTOM;
            String flowPart = parts[1].trim();
            boolean flow = "1".equals(flowPart) || "true".equalsIgnoreCase(flowPart);
            String intensity = normalizeIntensity(parts[2].trim());
            int[] parsedColors = parseColorList(parts[3]);
            if (parsedColors.length == 0) {
                Preset preset = findPreset(id);
                if (preset != null) {
                    return new Style(preset.id, preset.colorsCopy(), flow, intensity);
                }
                return defaultStyle();
            }
            return new Style(id, parsedColors, flow, intensity);
        }

        private static int[] parseColorList(String rawColors) {
            if (rawColors == null || rawColors.trim().isEmpty()) return new int[0];
            String[] tokens = rawColors.split(",");
            List<Integer> valid = new ArrayList<>();
            for (String token : tokens) {
                if (valid.size() >= MAX_COLORS) break;
                Integer parsed = parseHexColor(token.trim());
                if (parsed != null) {
                    valid.add((parsed & 0x00FFFFFF) | 0xFF000000);
                }
            }
            int[] result = new int[valid.size()];
            for (int i = 0; i < valid.size(); i++) {
                result[i] = valid.get(i);
            }
            return result;
        }

        private static Integer parseHexColor(String token) {
            if (token == null || token.isEmpty()) return null;
            String hex = token.startsWith("#") ? token.substring(1) : token;
            if (hex.length() == 6) {
                try {
                    int rgb = Integer.parseInt(hex, 16);
                    return 0xFF000000 | rgb;
                } catch (NumberFormatException ignored) {
                    return null;
                }
            }
            if (hex.length() == 8) {
                try {
                    return (int) Long.parseLong(hex, 16);
                } catch (NumberFormatException ignored) {
                    return null;
                }
            }
            return null;
        }

        @Override
        public boolean equals(Object other) {
            if (this == other) return true;
            if (!(other instanceof Style)) return false;
            Style that = (Style) other;
            return flowEnabled == that.flowEnabled
                    && presetId.equals(that.presetId)
                    && intensity.equals(that.intensity)
                    && Arrays.equals(colors, that.colors);
        }

        @Override
        public int hashCode() {
            int result = presetId.hashCode();
            result = 31 * result + Arrays.hashCode(colors);
            result = 31 * result + (flowEnabled ? 1 : 0);
            result = 31 * result + intensity.hashCode();
            return result;
        }
    }

    /** 完整边框光影配置快照，支持 4 项独立开关与统一/分开独立配色。 */
    public static final class Snapshot {
        public final boolean superEnabled;
        public final boolean expandedCardEnabled;
        public final boolean headsUpEnabled;
        public final boolean middleEnabled;
        public final String colorMode;
        public final Style unifiedStyle;
        public final Style superStyle;
        public final Style expandedCardStyle;
        public final Style headsUpStyle;
        public final Style middleStyle;

        public Snapshot(boolean superEnabled, boolean expandedCardEnabled,
                boolean headsUpEnabled, boolean middleEnabled,
                String colorMode, Style unifiedStyle, Style superStyle,
                Style expandedCardStyle, Style headsUpStyle, Style middleStyle) {
            this.superEnabled = superEnabled;
            this.expandedCardEnabled = expandedCardEnabled;
            this.headsUpEnabled = headsUpEnabled;
            this.middleEnabled = middleEnabled;
            this.colorMode = normalizeMode(colorMode);
            this.unifiedStyle = unifiedStyle == null ? Style.defaultStyle() : unifiedStyle;
            this.superStyle = superStyle == null ? this.unifiedStyle : superStyle;
            this.expandedCardStyle = expandedCardStyle == null ? this.unifiedStyle : expandedCardStyle;
            this.headsUpStyle = headsUpStyle == null ? this.unifiedStyle : headsUpStyle;
            this.middleStyle = middleStyle == null ? this.unifiedStyle : middleStyle;
        }

        public Snapshot(boolean superEnabled, boolean middleEnabled, String colorMode,
                Style unifiedStyle, Style superStyle, Style middleStyle) {
            this(superEnabled, false, false, middleEnabled, colorMode,
                    unifiedStyle, superStyle, unifiedStyle, unifiedStyle, middleStyle);
        }

        public static Snapshot defaultSnapshot() {
            Style fallback = Style.defaultStyle();
            return new Snapshot(false, false, false, false, MODE_UNIFIED,
                    fallback, fallback, fallback, fallback, fallback);
        }

        public boolean isSeparateMode() {
            return MODE_SEPARATE.equals(colorMode);
        }

        public Style effectiveSuperStyle() {
            return isSeparateMode() ? superStyle : unifiedStyle;
        }

        public Style effectiveExpandedCardStyle() {
            return isSeparateMode() ? expandedCardStyle : unifiedStyle;
        }

        public Style effectiveHeadsUpStyle() {
            return isSeparateMode() ? headsUpStyle : unifiedStyle;
        }

        public Style effectiveMiddleStyle() {
            return isSeparateMode() ? middleStyle : unifiedStyle;
        }

        public int enabledCount() {
            int count = 0;
            if (superEnabled) count++;
            if (expandedCardEnabled) count++;
            if (headsUpEnabled) count++;
            if (middleEnabled) count++;
            return count;
        }

        public String summaryText() {
            int count = enabledCount();
            if (count == 0) return "已关闭";
            if (count == 1) {
                if (superEnabled) return "超级岛";
                if (expandedCardEnabled) return "大卡片";
                if (headsUpEnabled) return "悬浮通知";
                return "中岛";
            }
            return isSeparateMode() ? "分开配色" : "统一配色";
        }

        @Override
        public boolean equals(Object other) {
            if (this == other) return true;
            if (!(other instanceof Snapshot)) return false;
            Snapshot that = (Snapshot) other;
            return superEnabled == that.superEnabled
                    && expandedCardEnabled == that.expandedCardEnabled
                    && headsUpEnabled == that.headsUpEnabled
                    && middleEnabled == that.middleEnabled
                    && colorMode.equals(that.colorMode)
                    && unifiedStyle.equals(that.unifiedStyle)
                    && superStyle.equals(that.superStyle)
                    && expandedCardStyle.equals(that.expandedCardStyle)
                    && headsUpStyle.equals(that.headsUpStyle)
                    && middleStyle.equals(that.middleStyle);
        }

        @Override
        public int hashCode() {
            int result = superEnabled ? 1 : 0;
            result = 31 * result + (expandedCardEnabled ? 1 : 0);
            result = 31 * result + (headsUpEnabled ? 1 : 0);
            result = 31 * result + (middleEnabled ? 1 : 0);
            result = 31 * result + colorMode.hashCode();
            result = 31 * result + unifiedStyle.hashCode();
            result = 31 * result + superStyle.hashCode();
            result = 31 * result + expandedCardStyle.hashCode();
            result = 31 * result + headsUpStyle.hashCode();
            result = 31 * result + middleStyle.hashCode();
            return result;
        }
    }
}
