package zy.stb.feature;

import java.util.List;

import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;

import zy.stb.common.KeyMappingSupport;
import zy.stb.config.ConfigSchema;
import zy.stb.config.ConfigSection;
import zy.stb.config.FeatureConfig;
import zy.stb.feature.api.Control;
import zy.stb.feature.api.Feature;

/**
 * 缩放：按住快捷键放大，松开恢复，缩放状态下用鼠标滚轮调整倍率。
 *
 * <p>配置保存在 {@code config/simple-toolbox.json} 的 {@code zoom} 节，在工具箱界面修改后自动保存。</p>
 *
 * <p>倍率通过替换玩家视场角修正实现（见 {@code PlayerFovModifierMixin}），
 * 并放宽原版 10 倍的视场角下限（见 {@code CameraMixin}）。
 * 激活时从「默认倍率」开始，滚轮可继续放大，没有可配置的最大倍率，可以一直滚到接近无限；
 * 视场角直接切到目标倍率、不做缓动（缓动缩放容易让人眩晕）；
 * 放大时鼠标灵敏度同步降低（见 {@code MouseHandlerMixin}）。</p>
 *
 * <p>倍率只受一个数值安全上限 {@link #SAFETY_MAX_ZOOM} 约束：视场角随倍率趋近 0，
 * 超过该上限后浮点精度会让投影矩阵退化为 0 / NaN（画面黑屏）。该上限不是可配置项，
 * 对应的最小视场角远小于人眼可分辨范围，实际使用等同于无限放大。</p>
 */
public final class ZoomFeature {
	private static final String SECTION = ConfigSchema.ZOOM;
	/** 最小倍率：1 表示不放大。 */
	private static final double MIN_ZOOM = 1.0;
	/**
	 * 数值安全上限：倍率再大时视场角趋近 0，{@code Matrix4f.setPerspective} 会因浮点倒数溢出得到 0 / NaN。
	 * 默认视场角 70° 时对应约 7e-19°，投影矩阵系数约 1e20，仍在 float 范围内可正常投影；
	 * 实际使用中远达不到该上限，等同于无限放大。
	 */
	private static final double SAFETY_MAX_ZOOM = 1.0e20;
	/** 滚轮每一格的倍率缩放比例：等比变化，高倍率下也保持同样的视觉速度。 */
	private static final double SCROLL_FACTOR = 1.2;
	/** 原版望远镜视角分支自带 8 倍灵敏度衰减，换算灵敏度时需要抵消。 */
	private static final double VANILLA_SCOPING_SENSITIVITY = 8.0;
	/**
	 * 灵敏度换算所用的倍率上限：倍率再大时鼠标灵敏度不再继续降低。
	 *
	 * <p>灵敏度按 {@code 1 / 倍率} 缩小，而倍率可以一直滚到 {@link #SAFETY_MAX_ZOOM}；
	 * 缩放极端时每帧的视角增量会被缩到小于 float 精度，{@code Entity.turn} 里
	 * {@code yRot + delta} 舍入后不变，表现为「放大到一定程度后鼠标完全转不动视角」。
	 * 封顶后高倍率下仍保持最低限度的可控转动，不会再因浮点精度丢失而卡死。</p>
	 */
	private static final double SENSITIVITY_MAX_ZOOM = 100.0;

	/** 配置文件结构 */
	static final class Config {
		boolean enabled = false;
		String key = "key.keyboard.z";
		double defaultZoom = 10.0;
	}

	private static final ConfigSection<Config> CONFIG = new ConfigSection<>(
			FeatureConfig.store(), SECTION, Config.class, Config::new, ZoomFeature::sanitize);
	private static boolean active;
	/** 上一 tick 快捷键是否按住，用于识别「刚按下」的瞬间。 */
	private static boolean keyWasDown;
	private static double currentZoom = MIN_ZOOM;
	/** 倍率刚变化（按下、松开、滚轮调整）时为 true，让相机视场角直接到位而不是缓动。 */
	private static boolean fovSnapPending;
	/** 原版按键绑定中的缩放键，同时用于原版控制界面的改键与冲突提示。 */
	private static KeyMapping keyMapping;

	private ZoomFeature() {
	}

	/** 每个客户端 tick 检测快捷键状态。 */
	public static void tick() {
		Minecraft minecraft = Minecraft.getInstance();
		Config config = config();
		syncKeyFromMapping(config);

		if (minecraft.player == null || minecraft.level == null
				|| minecraft.gui.screen() != null || !config.enabled) {
			deactivate();
			keyWasDown = false;
			return;
		}

		boolean keyDown = KeyMappingSupport.isKeyDown(keyMapping);
		boolean keyPressed = keyDown && !keyWasDown;
		keyWasDown = keyDown;

		if (keyDown) {
			if (!active || keyPressed) {
				// 每次按下快捷键都从「默认倍率」开始
				currentZoom = defaultZoom(config);
				active = true;
				fovSnapPending = true;
			}
		} else {
			deactivate();
		}
	}

	/** 鼠标滚轮：缩放中调整倍率并吞掉事件，避免切换快捷栏。 */
	public static boolean onScroll(double delta) {
		Minecraft minecraft = Minecraft.getInstance();
		if (minecraft.gui.screen() != null || minecraft.player == null) {
			return false;
		}
		Config config = config();
		if (!config.enabled || !active) {
			return false;
		}
		// 每个滚轮事件最多变化一格，避免不同设备返回的滚动量过大导致直接跳到上限
		double step = Math.max(-1.0, Math.min(1.0, delta));
		currentZoom = clamp(currentZoom * Math.pow(SCROLL_FACTOR, step), MIN_ZOOM, SAFETY_MAX_ZOOM);
		fovSnapPending = true;
		return true;
	}

	/** 当前应使用的视场角倍率；未激活时为 1。 */
	public static float fovMultiplier() {
		return active ? (float) currentZoom : 1.0f;
	}

	/**
	 * 鼠标灵敏度缩放系数：倍率越大转得越慢。
	 *
	 * <p>望远镜分支原版已经把灵敏度除以 8，因此此处按「绝对倍率」换算，
	 * 保证默认倍率下与正常望远镜手感一致。</p>
	 */
	public static double sensitivityScale() {
		if (!active) {
			return 1.0;
		}
		Minecraft minecraft = Minecraft.getInstance();
		if (minecraft.player == null) {
			return 1.0;
		}
		boolean scoping = minecraft.options.getCameraType().isFirstPerson()
				&& minecraft.player.isScoping();
		double vanilla = scoping ? VANILLA_SCOPING_SENSITIVITY : 1.0;
		return vanilla * sensitivityFactor(currentZoom);
	}

	/**
	 * 单倍望远镜基准下的灵敏度缩放系数：倍率越大转得越慢，但不低于 {@code 1 / SENSITIVITY_MAX_ZOOM}。
	 * 倍率封顶避免极端放大时鼠标位移被浮点精度吞掉，导致视角完全无法转动。
	 */
	static double sensitivityFactor(double zoom) {
		double divisor = clamp(zoom, MIN_ZOOM, SENSITIVITY_MAX_ZOOM);
		return 1.0 / divisor;
	}

	/** 功能是否处于缩放状态。 */
	public static boolean isActive() {
		return active;
	}

	/**
	 * 相机视场角是否应当直接跳到目标，而不是逐 tick 缓动。
	 *
	 * <p>缩放激活期间和倍率刚变化的那一 tick 都直接到位；松开快捷键时也一步恢复，
	 * 否则视场角会慢慢拉开，同样是平滑过渡带来的眩晕感。</p>
	 */
	public static boolean shouldSnapFov() {
		return active || fovSnapPending;
	}

	/** 相机本 tick 已应用直接跳转，清除一次性的倍率变化标记。 */
	public static void markFovSnapped() {
		fovSnapPending = false;
	}

	private static void deactivate() {
		if (active) {
			active = false;
			fovSnapPending = true;
		}
		currentZoom = MIN_ZOOM;
	}

	/** 默认倍率，限制在 [1, 数值安全上限] 内，避免旧配置保存了非法值。 */
	private static double defaultZoom(Config config) {
		double value = config.defaultZoom > 0 ? config.defaultZoom : MIN_ZOOM;
		if (!Double.isFinite(value)) {
			value = MIN_ZOOM;
		}
		return clamp(value, MIN_ZOOM, SAFETY_MAX_ZOOM);
	}

	private static double clamp(double value, double min, double max) {
		return Math.max(min, Math.min(max, value));
	}

	/** 功能是否已开启。 */
	public static boolean isEnabled() {
		return config().enabled;
	}

	/** 切换开关：自动保存。 */
	public static void setEnabled(boolean enabled) {
		Config config = config();
		if (config.enabled == enabled) {
			return;
		}
		config.enabled = enabled;
		FeatureConfig.save(SECTION, config);
	}

	/** 当前配置的默认倍率（已限制到合法范围）。 */
	public static double defaultZoom() {
		return defaultZoom(config());
	}

	/** 修改默认倍率：自动保存。倍率没有可配置的最大值，滚轮可持续放大。 */
	public static void setDefaultZoom(double newDefaultZoom) {
		Config config = config();
		double def = Double.isFinite(newDefaultZoom) ? newDefaultZoom : config.defaultZoom;
		def = clamp(def, MIN_ZOOM, SAFETY_MAX_ZOOM);
		if (config.defaultZoom == def) {
			return;
		}
		config.defaultZoom = def;
		FeatureConfig.save(SECTION, config);
	}

	/** 当前配置的键位名（原版键位名，例如 {@code key.keyboard.z}）。 */
	public static String keyName() {
		if (keyMapping != null) {
			return keyMapping.saveString();
		}
		return config().key;
	}

	/** 由客户端入口注册原版按键绑定后调用。 */
	public static void attachKeyMapping(KeyMapping mapping) {
		keyMapping = mapping;
	}

	/** 工具箱缩放页改键：同步到原版按键绑定并写入配置。 */
	public static void setKey(String name) {
		Config config = config();
		String actual = KeyMappingSupport.rebindAndGetName(keyMapping, name);
		if (!actual.equals(config.key)) {
			config.key = actual;
			FeatureConfig.save(SECTION, config);
		}
	}

	/** 原版按键绑定中改键后，把新键位写回配置。 */
	private static void syncKeyFromMapping(Config config) {
		String name = KeyMappingSupport.changedKeyName(keyMapping, config.key);
		if (name != null) {
			config.key = name;
			FeatureConfig.save(SECTION, config);
		}
	}

	private static Config config() {
		return CONFIG.get();
	}

	/** 加载时清洗：键位空白回默认，默认倍率非正或非有限值回默认，再钳到 [1, 数值安全上限]。 */
	static Config sanitize(Config instance) {
		if (instance.key == null || instance.key.isBlank()) {
			instance.key = new Config().key;
		}
		if (instance.defaultZoom <= 0 || !Double.isFinite(instance.defaultZoom)) {
			instance.defaultZoom = new Config().defaultZoom;
		}
		instance.defaultZoom = clamp(instance.defaultZoom, MIN_ZOOM, SAFETY_MAX_ZOOM);
		return instance;
	}

	/** 配置面板卡片契约实例，供 {@link FeatureRegistry} 注册使用。 */
	public static final Feature DESCRIPTOR = new Descriptor();

	/** 卡片契约适配：向本类既有静态入口转发开关与控件声明，保持外部静态调用不变。 */
	private static final class Descriptor implements Feature {
		private static final List<Control> CONTROLS = List.of(
				Control.mainToggle(),
				Control.keyBind("gui.simple-toolbox.content.keybind.zoom", ZoomFeature::keyName, ZoomFeature::setKey),
				Control.input(
						"gui.simple-toolbox.content.input.defaultZoom", 6, true, false, Control.Input.Layout.HALF_WITH_SAVE,
						() -> Control.formatNumber(ZoomFeature.defaultZoom()),
						text -> ZoomFeature.setDefaultZoom(
								Control.parsePositiveDouble(text, ZoomFeature.defaultZoom()))
				)
		);

		@Override
		public String id() {
			return "zoom";
		}

		@Override
		public boolean isEnabled() {
			return ZoomFeature.isEnabled();
		}

		@Override
		public void setEnabled(boolean enabled) {
			ZoomFeature.setEnabled(enabled);
		}

		@Override
		public List<Control> controls() {
			return CONTROLS;
		}
	}
}
