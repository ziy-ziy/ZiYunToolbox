package zy.stb.feature;

import java.util.List;

import zy.stb.config.ConfigSchema;
import zy.stb.config.ConfigSection;
import zy.stb.config.FeatureConfig;
import zy.stb.feature.api.Control;
import zy.stb.feature.api.Feature;

/**
 * 经验数字调整：切换经验等级数字的描边 / 阴影显示，并调整其竖直位置。
 *
 * <p>配置保存在 {@code config/simple-toolbox.json} 的 {@code xpNumber} 节，在工具箱界面切换或保存后自动写入。</p>
 * <p>实际绘制由 {@code HudMixin} 接管原版的 {@code ContextualBar.extractExperienceLevel} 调用。</p>
 */
public final class XpNumberFeature {
	private static final String SECTION = ConfigSchema.XP_NUMBER;
	/** Y 偏移（像素）允许范围 */
	private static final int MIN_Y_OFFSET = -100;
	private static final int MAX_Y_OFFSET = 100;

	/** 配置文件结构：enabled 是否开启，outline 是否描边（关闭为阴影），yOffset 竖直偏移 */
	static final class Config {
		boolean enabled = false;
		boolean outline = true;
		int yOffset = 0;
	}

	private static final ConfigSection<Config> CONFIG = new ConfigSection<>(
			FeatureConfig.store(), SECTION, Config.class, Config::new, XpNumberFeature::sanitize);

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
		return CONFIG.get();
	}

	/** 加载时清洗：Y 偏移裁剪到 [-100, 100]。 */
	static Config sanitize(Config instance) {
		instance.yOffset = clamp(instance.yOffset);
		return instance;
	}

	/** 配置面板卡片契约实例，供 {@link FeatureRegistry} 注册使用。 */
	public static final Feature DESCRIPTOR = new Descriptor();

	/** 卡片契约适配：向本类既有静态入口转发开关与控件声明，保持外部静态调用不变。 */
	private static final class Descriptor implements Feature {
		private static final List<Control> CONTROLS = List.of(
				Control.mainToggle(),
				Control.namedToggle(
						"gui.simple-toolbox.content.xpNumber.outline",
						XpNumberFeature::isOutline,
						() -> XpNumberFeature.setOutline(!XpNumberFeature.isOutline())
				),
				Control.input(
						"gui.simple-toolbox.content.input.xpYOffset", 4, false, true,
						Control.Input.Layout.HALF_WITH_SAVE,
						() -> Integer.toString(XpNumberFeature.yOffset()),
						text -> {
							Integer value = text.isEmpty() ? null : Control.parseIntOrNull(text);
							if (value != null) XpNumberFeature.setYOffset(value);
						}
				)
		);

		@Override
		public String id() {
			return "xpNumber";
		}

		@Override
		public boolean isEnabled() {
			return XpNumberFeature.isEnabled();
		}

		@Override
		public void setEnabled(boolean enabled) {
			XpNumberFeature.setEnabled(enabled);
		}

		@Override
		public List<Control> controls() {
			return CONTROLS;
		}
	}
}
