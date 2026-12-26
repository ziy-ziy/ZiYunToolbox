package zy.toolbox.feature;

/**
 * 配置界面明暗主题：暗黑（默认）与亮色两种，切换后立即生效。
 *
 * <p>保存在 {@code config/ziyuntoolbox.json} 的 {@code theme} 节。</p>
 */
public final class ThemeFeature {
	private static final String SECTION = "theme";

	/** 配置文件结构：light 为 true 表示亮色主题，false（默认）表示暗黑主题 */
	private static final class Config {
		boolean light;
	}

	private static Config instance;

	private ThemeFeature() {
	}

	/** 当前是否为亮色主题（默认暗黑） */
	public static boolean isLight() {
		return config().light;
	}

	/** 在亮色与暗黑主题之间切换并保存 */
	public static void toggle() {
		Config config = config();
		config.light = !config.light;
		FeatureConfig.save(SECTION, config);
	}

	private static Config config() {
		if (instance == null) {
			Config loaded = FeatureConfig.load(SECTION, Config.class);
			instance = loaded != null ? loaded : new Config();
		}
		return instance;
	}
}
