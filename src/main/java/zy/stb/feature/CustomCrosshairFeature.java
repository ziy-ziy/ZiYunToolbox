package zy.stb.feature;

import net.minecraft.resources.Identifier;

import zy.stb.config.ConfigSchema;
import zy.stb.config.ConfigSection;
import zy.stb.config.FeatureConfig;
import zy.stb.feature.api.DetailSection;
import zy.stb.feature.api.Feature;
import zy.stb.SimpleToolbox;

/**
 * 自定义准星：开启后把原版准星替换为所选样式的白色贴图。
 *
 * <p>贴图位于 {@code assets/simple-toolbox/textures/crosshair/style_N.png}（60×60，内容居中）。
 * 游戏内按 {@link #displaySize(int)} 计算的边长居中绘制：样式 6、9、10、12 为 30×30，其余为 15×15（GUI 像素），
 * 使用普通半透明混合（非原版反色），保留贴图中白色像素的半透明度。</p>
 * <p>配置保存在 {@code config/simple-toolbox.json} 的 {@code customCrosshair} 节，在工具箱界面切换后自动写入。</p>
 */
public final class CustomCrosshairFeature {
	private static final String SECTION = ConfigSchema.CUSTOM_CROSSHAIR;

	/** 可选的准星样式数量（对应 style_1.png ~ style_N.png） */
	public static final int STYLE_COUNT = 12;
	/** 贴图边长（像素） */
	public static final int TEXTURE_SIZE = 60;
	/** 默认样式编号（从 1 开始） */
	private static final int DEFAULT_STYLE = 1;

	/** 配置文件结构：enabled 是否开启，style 样式编号（1 到 STYLE_COUNT） */
	static final class Config {
		boolean enabled = false;
		int style = DEFAULT_STYLE;
	}

	private static final ConfigSection<Config> CONFIG = new ConfigSection<>(
			FeatureConfig.store(), SECTION, Config.class, Config::new, CustomCrosshairFeature::sanitize);

	private CustomCrosshairFeature() {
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

	/** 当前选中的样式编号（1 到 STYLE_COUNT，加载时已校验），不受开关影响 */
	public static int style() {
		return config().style;
	}

	/** 选中指定样式编号（1 到 STYLE_COUNT）：自动保存 */
	public static void setStyle(int style) {
		if (style < 1 || style > STYLE_COUNT) {
			return;
		}
		Config config = config();
		if (config.style == style) {
			return;
		}
		config.style = style;
		FeatureConfig.save(SECTION, config);
	}

	/** 指定样式在游戏内的绘制边长（GUI 像素）：样式 6、9、10、12 内容较小，取贴图的一半（30×30）；其余取四分之一（15×15） */
	public static int displaySize(int style) {
		return style == 6 || style == 9 || style == 10 || style == 12 ? TEXTURE_SIZE / 2 : TEXTURE_SIZE / 4;
	}

	/** 指定样式编号（1 到 STYLE_COUNT）对应的贴图路径 */
	public static Identifier texture(int style) {
		return SimpleToolbox.id("textures/crosshair/style_" + style + ".png");
	}

	private static Config config() {
		return CONFIG.get();
	}

	/** 加载时清洗：样式编号不在 1..STYLE_COUNT 范围内时回退默认样式 1。 */
	static Config sanitize(Config instance) {
		if (instance.style < 1 || instance.style > STYLE_COUNT) {
			instance.style = DEFAULT_STYLE;
		}
		return instance;
	}

	/** 配置面板卡片契约实例，供 {@link FeatureRegistry} 注册使用。 */
	public static final Feature DESCRIPTOR = new Descriptor();

	/** 卡片契约适配：向本类既有静态入口转发开关与控件声明，保持外部静态调用不变。 */
	private static final class Descriptor implements Feature {
		private static final DetailSection SECTION = new DetailSection.CrosshairGrid();

@Override
		public String id() {
			return "customCrosshair";
		}

		@Override
		public boolean isEnabled() {
			return CustomCrosshairFeature.isEnabled();
		}

		@Override
		public void setEnabled(boolean enabled) {
			CustomCrosshairFeature.setEnabled(enabled);
		}

		@Override
		public DetailSection detailSection() {
			return SECTION;
		}
	}
}
