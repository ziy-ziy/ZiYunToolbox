package zy.toolbox.feature;

/**
 * 工具箱界面的外观设置：面板不透明度（半透明程度）与圆角大小，修改后立即生效。
 *
 * <p>保存在 {@code config/ziyuntoolbox.json} 的 {@code uiStyle} 节。</p>
 */
public final class UiStyleFeature {
	private static final String SECTION = "uiStyle";

	/** 不透明度范围与默认值 */
	public static final float MIN_OPACITY = 0.25f;
	public static final float MAX_OPACITY = 1.0f;
	public static final float DEFAULT_OPACITY = 0.55f;
	/** 圆角大小范围（设计稿像素，面板基准圆角）与默认值 */
	public static final float MAX_RADIUS = 40.0f;
	public static final float DEFAULT_RADIUS = 18.0f;
	/** 设计稿中各控件的圆角按此基准等比缩放 */
	public static final float BASE_RADIUS = 18.0f;

	/** 配置文件结构；使用包装类型区分「未设置」与 0 */
	private static final class Config {
		Float opacity;
		Float radius;
	}

	private static Config instance;

	private UiStyleFeature() {
	}

	/** 面板底色不透明度（0.25 ~ 1.0） */
	public static float opacity() {
		return config().opacity;
	}

	/** 面板圆角大小（设计稿像素，0 ~ 40） */
	public static float cornerRadius() {
		return config().radius;
	}

	/** 设置面板不透明度（按 1% 取整）：立即生效，延迟写入配置 */
	public static void setOpacity(float value) {
		Config config = config();
		float rounded = clamp(Math.round(value * 100.0f) / 100.0f, MIN_OPACITY, MAX_OPACITY);
		if (rounded != config.opacity) {
			config.opacity = rounded;
			FeatureConfig.saveLater(SECTION, config);
		}
	}

	/** 设置面板圆角大小（按 1 设计像素取整）：立即生效，延迟写入配置 */
	public static void setCornerRadius(float value) {
		Config config = config();
		float rounded = clamp(Math.round(value), 0.0f, MAX_RADIUS);
		if (rounded != config.radius) {
			config.radius = rounded;
			FeatureConfig.saveLater(SECTION, config);
		}
	}

	private static Config config() {
		if (instance == null) {
			Config loaded = FeatureConfig.load(SECTION, Config.class);
			if (loaded == null) {
				loaded = new Config();
			}
			loaded.opacity = loaded.opacity == null ? DEFAULT_OPACITY : clamp(loaded.opacity, MIN_OPACITY, MAX_OPACITY);
			loaded.radius = loaded.radius == null ? DEFAULT_RADIUS : clamp(loaded.radius, 0.0f, MAX_RADIUS);
			instance = loaded;
		}
		return instance;
	}

	private static float clamp(float value, float min, float max) {
		if (Float.isNaN(value)) {
			return min;
		}
		return Math.max(min, Math.min(max, value));
	}
}
