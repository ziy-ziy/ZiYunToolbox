package zy.toolbox.feature;

/**
 * 经验数字调整：切换经验等级数字的描边 / 阴影显示，并调整其竖直位置。
 *
 * <p>配置保存在 {@code config/ziyuntoolbox.json} 的 {@code xpNumber} 节，在工具箱界面切换或保存后自动写入。</p>
 * <p>实际绘制由 {@code HudMixin} 接管原版的 {@code ContextualBar.extractExperienceLevel} 调用。</p>
 */
public final class XpNumberFeature {
	private static final String SECTION = "xpNumber";
	/** Y 偏移（像素）允许范围 */
	private static final int MIN_Y_OFFSET = -100;
	private static final int MAX_Y_OFFSET = 100;

	/** 配置文件结构：enabled 是否开启，outline 是否描边（关闭为阴影），yOffset 竖直偏移 */
	private static final class Config {
		boolean enabled = false;
		boolean outline = true;
		int yOffset = 0;
	}

	private static Config instance;

	private XpNumberFeature() {
	}

	/** 功能是否已开启 */
	public static boolean isEnabled() {
		return config().enabled;
	}

	/** 切换开关：自动保存 */
	public static void setEnabled(boolean enabled) {
		Config config = config();
		if (config.enabled == enabled) {
			return;
		}
		config.enabled = enabled;
		FeatureConfig.save(SECTION, config);
	}

	/** 是否使用描边显示；关闭时为阴影显示 */
	public static boolean isOutline() {
		return config().outline;
	}

	/** 切换描边 / 阴影：自动保存 */
	public static void setOutline(boolean outline) {
		Config config = config();
		if (config.outline == outline) {
			return;
		}
		config.outline = outline;
		FeatureConfig.save(SECTION, config);
	}

	/** 当前 Y 偏移（像素），正数向下、负数向上 */
	public static int yOffset() {
		return clamp(config().yOffset);
	}

	/** 设置 Y 偏移（像素）：自动保存，并限制在允许范围内 */
	public static void setYOffset(int yOffset) {
		int value = clamp(yOffset);
		Config config = config();
		if (config.yOffset == value) {
			return;
		}
		config.yOffset = value;
		FeatureConfig.save(SECTION, config);
	}

	private static int clamp(int value) {
		return Math.max(MIN_Y_OFFSET, Math.min(MAX_Y_OFFSET, value));
	}

	private static Config config() {
		if (instance == null) {
			Config loaded = FeatureConfig.load(SECTION, Config.class);
			instance = loaded != null ? loaded : new Config();
			instance.yOffset = clamp(instance.yOffset);
		}
		return instance;
	}
}
