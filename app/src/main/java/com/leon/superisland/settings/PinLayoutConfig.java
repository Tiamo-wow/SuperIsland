package com.leon.superisland.settings;

/**
 * 数字密码界面布局的保存范围、默认值与运行时快照。
 *
 * <p>默认关闭，关闭时系统键盘与柔光玻璃键盘都保持原有表现；
 * 开启后由四个增量参数接管普通竖屏 PIN 页的布局。</p>
 */
public final class PinLayoutConfig {
    public static final boolean DEFAULT_ENABLED = false;

    public static final int DEFAULT_ROW_SPACING_DP = 0;
    public static final int MIN_ROW_SPACING_DP = -16;
    public static final int MAX_ROW_SPACING_DP = 40;
    public static final int STEP_ROW_SPACING_DP = 1;

    public static final int DEFAULT_KEYBOARD_HEIGHT_DELTA_DP = 0;
    public static final int MIN_KEYBOARD_HEIGHT_DELTA_DP = -120;
    public static final int MAX_KEYBOARD_HEIGHT_DELTA_DP = 120;
    public static final int STEP_KEYBOARD_HEIGHT_DELTA_DP = 2;

    public static final int DEFAULT_HORIZONTAL_MARGIN_DP = 0;
    public static final int MIN_HORIZONTAL_MARGIN_DP = -40;
    public static final int MAX_HORIZONTAL_MARGIN_DP = 48;
    public static final int STEP_HORIZONTAL_MARGIN_DP = 1;

    /** 以百分比保存，界面显示为 0.70 ~ 1.30。 */
    public static final int DEFAULT_BUTTON_RADIUS_PERCENT = 110;
    public static final int MIN_BUTTON_RADIUS_PERCENT = 70;
    public static final int MAX_BUTTON_RADIUS_PERCENT = 130;
    public static final int STEP_BUTTON_RADIUS_PERCENT = 5;

    /**
     * 原生数字键的基准短边，取自 HyperOS 4 {@code miui_keyguard_pin_view_num_pad_width = 61.82dp}
     * 与 FOD 行高 62dp。按钮半径一律以它为基准，不随行间距、纵向位置或左右边距变化。
     */
    public static final float BASE_BUTTON_DIAMETER_DP = 62f;

    /** 柔光玻璃在默认半径下的原始文字放大比例，用于按半径换算。 */
    private static final float GLASS_BASE_TEXT_SCALE = 1.2f;
    private static final float GLASS_BASE_RADIUS_SCALE = DEFAULT_BUTTON_RADIUS_PERCENT / 100f;
    private static final float GLASS_MIN_TEXT_SCALE = .85f;
    private static final float GLASS_MAX_TEXT_SCALE = 1.35f;

    private PinLayoutConfig() { }

    public static int normalizeRowSpacing(int dp) {
        return Math.max(MIN_ROW_SPACING_DP, Math.min(MAX_ROW_SPACING_DP, dp));
    }

    public static int normalizeKeyboardHeightDelta(int dp) {
        return Math.max(MIN_KEYBOARD_HEIGHT_DELTA_DP, Math.min(MAX_KEYBOARD_HEIGHT_DELTA_DP, dp));
    }

    public static int normalizeHorizontalMargin(int dp) {
        return Math.max(MIN_HORIZONTAL_MARGIN_DP, Math.min(MAX_HORIZONTAL_MARGIN_DP, dp));
    }

    public static int normalizeButtonRadiusPercent(int percent) {
        return Math.max(MIN_BUTTON_RADIUS_PERCENT, Math.min(MAX_BUTTON_RADIUS_PERCENT, percent));
    }

    /** 玻璃圆直径与原生数字键短边的比例，默认 1.1 保持现有观感。 */
    public static float buttonRadiusScale(int percent) {
        return normalizeButtonRadiusPercent(percent) / 100f;
    }

    /** 玻璃圆半径变化时同步缩放数字与字母，避免字撑满或过小。 */
    public static float glassTextScale(float radiusScale) {
        float scale = GLASS_BASE_TEXT_SCALE * (radiusScale / GLASS_BASE_RADIUS_SCALE);
        return Math.max(GLASS_MIN_TEXT_SCALE, Math.min(GLASS_MAX_TEXT_SCALE, scale));
    }

    /** 一次读取的布局参数，供 SystemUI 侧热比较。 */
    public static final class Snapshot {
        public final boolean enabled;
        public final int rowSpacingDeltaDp;
        public final int keyboardHeightDeltaDp;
        public final int horizontalMarginDp;
        public final int buttonRadiusPercent;

        public Snapshot(boolean enabled, int rowSpacingDeltaDp, int keyboardHeightDeltaDp,
                        int horizontalMarginDp, int buttonRadiusPercent) {
            this.enabled = enabled;
            this.rowSpacingDeltaDp = normalizeRowSpacing(rowSpacingDeltaDp);
            this.keyboardHeightDeltaDp = normalizeKeyboardHeightDelta(keyboardHeightDeltaDp);
            this.horizontalMarginDp = normalizeHorizontalMargin(horizontalMarginDp);
            this.buttonRadiusPercent = normalizeButtonRadiusPercent(buttonRadiusPercent);
        }

        public float buttonRadiusScale() {
            return PinLayoutConfig.buttonRadiusScale(buttonRadiusPercent);
        }

        public float glassTextScale() {
            return PinLayoutConfig.glassTextScale(buttonRadiusScale());
        }

        public boolean isDefaultEnabled() {
            return enabled
                    && rowSpacingDeltaDp == DEFAULT_ROW_SPACING_DP
                    && keyboardHeightDeltaDp == DEFAULT_KEYBOARD_HEIGHT_DELTA_DP
                    && horizontalMarginDp == DEFAULT_HORIZONTAL_MARGIN_DP
                    && buttonRadiusPercent == DEFAULT_BUTTON_RADIUS_PERCENT;
        }

        @Override public boolean equals(Object other) {
            if (this == other) return true;
            if (!(other instanceof Snapshot)) return false;
            Snapshot value = (Snapshot) other;
            return enabled == value.enabled
                    && rowSpacingDeltaDp == value.rowSpacingDeltaDp
                    && keyboardHeightDeltaDp == value.keyboardHeightDeltaDp
                    && horizontalMarginDp == value.horizontalMarginDp
                    && buttonRadiusPercent == value.buttonRadiusPercent;
        }

        @Override public int hashCode() {
            int result = enabled ? 1 : 0;
            result = 31 * result + rowSpacingDeltaDp;
            result = 31 * result + keyboardHeightDeltaDp;
            result = 31 * result + horizontalMarginDp;
            result = 31 * result + buttonRadiusPercent;
            return result;
        }

        @Override public String toString() {
            return "PinLayout(enabled=" + enabled + ", rowSpacing=" + rowSpacingDeltaDp
                    + "dp, heightDelta=" + keyboardHeightDeltaDp + "dp, margin="
                    + horizontalMarginDp + "dp, radius=" + buttonRadiusPercent + "%)";
        }
    }

    /** 关闭自定义布局的默认快照。 */
    public static final Snapshot DEFAULT = new Snapshot(DEFAULT_ENABLED,
            DEFAULT_ROW_SPACING_DP, DEFAULT_KEYBOARD_HEIGHT_DELTA_DP,
            DEFAULT_HORIZONTAL_MARGIN_DP, DEFAULT_BUTTON_RADIUS_PERCENT);
}
