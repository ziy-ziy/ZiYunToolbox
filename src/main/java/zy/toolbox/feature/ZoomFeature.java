package zy.toolbox.feature;

import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;

/**
 * 缩放：按住快捷键放大，松开恢复，缩放状态下用鼠标滚轮调整倍率。
 *
 * <p>配置保存在 {@code config/ziyuntoolbox.json} 的 {@code zoom} 节，在工具箱界面修改后自动保存。</p>
 *
 * <p>倍率通过替换玩家视场角修正实现（见 {@code PlayerFovModifierMixin}），
 * 并放宽原版 10 倍的视场角下限（见 {@code CameraMixin}）。
 * 激活时从「默认倍率」开始，滚轮可在 {@code 1} 到「最大倍率」之间调整；
 * 视场角直接切到目标倍率、不做缓动（缓动缩放容易让人眩晕）；
 * 放大时鼠标灵敏度同步降低（见 {@code MouseHandlerMixin}）。</p>
 */
public final class ZoomFeature {
	private static final String SECTION = "zoom";
	/** 最小倍率：1 表示不放大。 */
	private static final double MIN_ZOOM = 1.0;
	/** 滚轮每一格的倍率缩放比例：等比变化，高倍率下也保持同样的视觉速度。 */
	private static final double SCROLL_FACTOR = 1.2;
	/** 原版望远镜视角分支自带 8 倍灵敏度衰减，换算灵敏度时需要抵消。 */
	private static final double VANILLA_SCOPING_SENSITIVITY = 8.0;

	/** 配置文件结构 */
	private static final class Config {
		boolean enabled = false;
		String key = "key.keyboard.z";
		double defaultZoom = 10.0;
		double maxZoom = 64.0;
	}

	private static Config instance;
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
			double limit = maxZoom(config);
			if (!active || keyPressed) {
				// 每次按下快捷键都从「默认倍率」开始
				currentZoom = clamp(defaultZoom(config), MIN_ZOOM, limit);
				active = true;
				fovSnapPending = true;
			} else {
				// 最大倍率可能在界面中被调小
				double limited = clamp(currentZoom, MIN_ZOOM, limit);
				if (limited != currentZoom) {
					currentZoom = limited;
					fovSnapPending = true;
				}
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
		double limit = maxZoom(config);
		// 每个滚轮事件最多变化一格，避免不同设备返回的滚动量过大导致直接跳到上限
		double step = Math.max(-1.0, Math.min(1.0, delta));
		currentZoom = clamp(currentZoom * Math.pow(SCROLL_FACTOR, step), MIN_ZOOM, limit);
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
		return vanilla / Math.max(MIN_ZOOM, currentZoom);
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

	private static double maxZoom(Config config) {
		return Math.max(MIN_ZOOM, config.maxZoom);
	}

	/** 默认倍率，限制在 [1, 最大倍率] 内，避免旧配置保存了非法值。 */
	private static double defaultZoom(Config config) {
		double value = config.defaultZoom > 0 ? config.defaultZoom : MIN_ZOOM;
		return clamp(value, MIN_ZOOM, maxZoom(config));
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

	/** 当前配置的最大倍率（至少为 1）。 */
	public static double maxZoom() {
		return maxZoom(config());
	}

	/** 修改默认倍率与最大倍率：自动保存，并保证默认倍率不超过最大倍率。 */
	public static void setZoom(double newDefaultZoom, double newMaxZoom) {
		Config config = config();
		double max = Double.isFinite(newMaxZoom) ? Math.max(MIN_ZOOM, newMaxZoom) : config.maxZoom;
		double def = Double.isFinite(newDefaultZoom) ? newDefaultZoom : config.defaultZoom;
		def = clamp(def, MIN_ZOOM, max);
		if (config.defaultZoom == def && config.maxZoom == max) {
			return;
		}
		config.defaultZoom = def;
		config.maxZoom = max;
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
		if (instance == null) {
			Config loaded = FeatureConfig.load(SECTION, Config.class);
			instance = loaded != null ? loaded : new Config();
			if (instance.key == null || instance.key.isBlank()) {
				instance.key = new Config().key;
			}
			if (instance.maxZoom <= 0) {
				instance.maxZoom = new Config().maxZoom;
			}
			if (instance.defaultZoom <= 0) {
				instance.defaultZoom = new Config().defaultZoom;
			}
			instance.defaultZoom = clamp(instance.defaultZoom, MIN_ZOOM, Math.max(MIN_ZOOM, instance.maxZoom));
		}
		return instance;
	}
}
