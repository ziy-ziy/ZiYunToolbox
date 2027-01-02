package zy.stb.feature;

import java.util.List;

import zy.stb.client.AdvancementVisibilitySync;
import zy.stb.config.ConfigSchema;
import zy.stb.config.ConfigSection;
import zy.stb.config.FeatureConfig;
import zy.stb.feature.api.Control;
import zy.stb.feature.api.Feature;
import zy.stb.feature.ToggleFeature;
import net.minecraft.client.resources.language.I18n;

/**
 * 进度界面调整：放大原版进度界面的窗口边框、页签位置与内部背景可视区域，
 * 进度树、图标与文字等内容保持原版 1:1 大小，不随窗口放大。
 *
 * <p>窗口大小会按当前屏幕尺寸自动收缩，保证边框、页签与底部按钮不会被屏幕裁掉。</p>
 * <p>配置保存在 {@code config/simple-toolbox.json} 的 {@code advancementScale} 节，在工具箱界面切换后自动写入。</p>
 * <p>窗口、页签、内容区与鼠标坐标的调整由 {@code AdvancementsScreenScaleMixin}、
 * {@code AdvancementTabScaleMixin}、{@code AdvancementTabTypeScaleMixin} 与 {@code AdvancementWidgetMixin} 完成。</p>
 */
public final class AdvancementScaleFeature {
	private static final String SECTION = ConfigSchema.ADVANCEMENT_SCALE;

	/** 原版进度窗口宽度 */
	public static final int WINDOW_WIDTH = 252;
	/** 原版进度窗口高度 */
	public static final int WINDOW_HEIGHT = 140;
	/** 内容区相对窗口左边缘的内缩 */
	public static final int INSIDE_LEFT = 9;
	/** 内容区相对窗口上边缘的内缩 */
	public static final int INSIDE_TOP = 18;
	/** 内容区相对窗口右边缘的内缩 */
	private static final int INSIDE_RIGHT = 9;
	/** 内容区相对窗口下边缘的内缩 */
	private static final int INSIDE_BOTTOM = 9;
	/** 原版内容区宽度（窗口宽度去掉左右内缩，即 234） */
	public static final int VANILLA_INSIDE_WIDTH = WINDOW_WIDTH - INSIDE_LEFT - INSIDE_RIGHT;
	/** 原版内容区高度（窗口高度去掉上下内缩，即 113） */
	public static final int VANILLA_INSIDE_HEIGHT = WINDOW_HEIGHT - INSIDE_TOP - INSIDE_BOTTOM;

	/** 可选的窗口大小百分比（依次循环切换） */
	private static final int[] SCALE_PERCENTS = {125, 150};
	/** 默认窗口大小百分比 */
	private static final int DEFAULT_PERCENT = 150;
	/** 窗口外留给悬浮页签与顶栏 / 底栏按钮的最小边距 */
	private static final int SCREEN_MARGIN = 28;

	/** 配置文件结构：enabled 是否开启，percent 窗口大小百分比（125 / 150） */
	static final class Config {
		boolean enabled = false;
		int percent = DEFAULT_PERCENT;
	}

	private static final ConfigSection<Config> CONFIG = new ConfigSection<>(
			FeatureConfig.store(), SECTION, Config.class, Config::new, AdvancementScaleFeature::sanitize);
	/** 生效倍率的单条目缓存：同一帧内各混入方法反复调用时直接复用 */
	private static int cachedScreenWidth = -1;
	private static int cachedScreenHeight = -1;
	private static boolean cachedEnabled;
	private static int cachedPercent = -1;
	private static double cachedFactor = 1.0;

	private AdvancementScaleFeature() {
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

	/** 当前选中的窗口大小百分比（加载时已校验，只会是 125 或 150），不受开关影响 */
	private static int selectedPercent() {
		return config().percent;
	}

	/** 详情页显示的倍率文字："1.25" 或 "1.5" */
	public static String selectedScaleLabel() {
		return selectedPercent() == 125 ? "1.25" : "1.5";
	}

	/** 在可选大小之间循环切换（1.25 倍 ↔ 1.5 倍）：自动保存 */
	public static void cycleScale() {
		Config config = config();
		config.percent = selectedPercent() == SCALE_PERCENTS[0] ? SCALE_PERCENTS[1] : SCALE_PERCENTS[0];
		FeatureConfig.save(SECTION, config);
	}

	/**
	 * 当前屏幕下实际生效的窗口宽度（已按屏幕可用空间收缩）。
	 * 功能关闭时为原版宽度 252。
	 */
	public static int windowWidth(int screenWidth, int screenHeight) {
		return (int) Math.floor(WINDOW_WIDTH * effectiveFactor(screenWidth, screenHeight));
	}

	/** 当前屏幕下实际生效的窗口高度；功能关闭时为原版高度 140 */
	public static int windowHeight(int screenWidth, int screenHeight) {
		return (int) Math.floor(WINDOW_HEIGHT * effectiveFactor(screenWidth, screenHeight));
	}

	/** 窗口比原版多出的宽度（关闭时为 0） */
	public static int extraWidth(int screenWidth, int screenHeight) {
		return windowWidth(screenWidth, screenHeight) - WINDOW_WIDTH;
	}

	/** 窗口比原版多出的高度（关闭时为 0） */
	public static int extraHeight(int screenWidth, int screenHeight) {
		return windowHeight(screenWidth, screenHeight) - WINDOW_HEIGHT;
	}

	/** 放大后的窗口左边缘相对原版 leftPos 的偏移（关闭时为 0，放大时为负） */
	public static int windowOffsetX(int screenWidth, int screenHeight) {
		return -(extraWidth(screenWidth, screenHeight) / 2);
	}

	/** 放大后的窗口上边缘相对原版 topPos 的偏移（关闭时为 0，放大时为负） */
	public static int windowOffsetY(int screenWidth, int screenHeight) {
		return -(extraHeight(screenWidth, screenHeight) / 2);
	}

	/** 内容区（进度树与平铺背景）宽度（关闭时为原版 234） */
	public static int insideWidth(int screenWidth, int screenHeight) {
		return VANILLA_INSIDE_WIDTH + extraWidth(screenWidth, screenHeight);
	}

	/** 内容区（进度树与平铺背景）高度（关闭时为原版 113） */
	public static int insideHeight(int screenWidth, int screenHeight) {
		return VANILLA_INSIDE_HEIGHT + extraHeight(screenWidth, screenHeight);
	}

	/**
	 * 计算生效倍率：关闭时为 1；开启时取所选倍率，并按屏幕可用空间等比收缩，
	 * 避免放大后的窗口与页签超出屏幕。
	 *
	 * <p>结果只取决于开关、所选百分比与屏幕宽高，按这四个值缓存，避免一帧内被多个混入方法重复计算。</p>
	 */
	private static double effectiveFactor(int screenWidth, int screenHeight) {
		Config config = config();
		if (config.enabled == cachedEnabled && config.percent == cachedPercent
				&& screenWidth == cachedScreenWidth && screenHeight == cachedScreenHeight) {
			return cachedFactor;
		}
		double factor;
		if (!config.enabled) {
			factor = 1.0;
		} else {
			double desired = config.percent / 100.0;
			double availableWidth = Math.max(WINDOW_WIDTH, screenWidth - 2 * SCREEN_MARGIN);
			double availableHeight = Math.max(WINDOW_HEIGHT, screenHeight - 2 * SCREEN_MARGIN);
			double maxWidthFactor = availableWidth / WINDOW_WIDTH;
			double maxHeightFactor = availableHeight / WINDOW_HEIGHT;
			factor = Math.min(desired, Math.min(maxWidthFactor, maxHeightFactor));
		}
		cachedEnabled = config.enabled;
		cachedPercent = config.percent;
		cachedScreenWidth = screenWidth;
		cachedScreenHeight = screenHeight;
		cachedFactor = factor;
		return factor;
	}

	private static boolean isSupportedPercent(int percent) {
		for (int option : SCALE_PERCENTS) {
			if (option == percent) {
				return true;
			}
		}
		return false;
	}

	private static Config config() {
		return CONFIG.get();
	}

	/** 加载时清洗：百分比不在 125 / 150 中时回退默认 150。 */
	static Config sanitize(Config instance) {
		if (!isSupportedPercent(instance.percent)) {
			instance.percent = DEFAULT_PERCENT;
		}
		return instance;
	}

	/** 配置面板卡片契约实例，供 {@link FeatureRegistry} 注册使用。 */
	public static final Feature DESCRIPTOR = new Descriptor();

	/** 卡片契约适配：向本类既有静态入口转发开关与控件声明，保持外部静态调用不变。 */
	private static final class Descriptor implements Feature {
		private static final List<Control> CONTROLS = List.of(
				Control.mainToggle(),
				Control.choice(
						() -> I18n.get(
								"gui.simple-toolbox.content.advancementScale",
								AdvancementScaleFeature.selectedScaleLabel()
						),
						AdvancementScaleFeature::cycleScale
				),
				Control.namedToggle(
						"gui.simple-toolbox.content.showAllAdvancements.toggle",
						() -> ToggleFeature.SHOW_ALL_ADVANCEMENTS.isEnabled(),
						() -> {
							ToggleFeature.SHOW_ALL_ADVANCEMENTS.setEnabled(!ToggleFeature.SHOW_ALL_ADVANCEMENTS.isEnabled());
							AdvancementVisibilitySync.resyncSingleplayer();
						}
				)
		);

@Override
		public String id() {
			return "advancementScale";
		}

		@Override
		public boolean isEnabled() {
			return AdvancementScaleFeature.isEnabled();
		}

		@Override
		public void setEnabled(boolean enabled) {
			AdvancementScaleFeature.setEnabled(enabled);
		}

		@Override
		public List<Control> controls() {
			return CONTROLS;
		}
	}
}
