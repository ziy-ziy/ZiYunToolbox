package zy.toolbox.feature;

import net.minecraft.network.chat.Component;

/**
 * 数字 Ping：把玩家列表（Tab）里的延迟信号图标改成毫秒数字（如 42ms），并按延迟高低着色。
 * 可选择同时在玩家头顶的名称后追加同样的数字。
 *
 * <p>配置保存在 {@code config/ziyuntoolbox.json} 的 {@code pingNumber} 节，在工具箱界面切换后自动保存。</p>
 */
public final class PingNumberFeature {
	private static final String SECTION = "pingNumber";

	private static final int LATENCY_MEDIUM_MS = 100;
	private static final int LATENCY_BAD_MS = 200;
	/** 常见延迟文本 / 头顶后缀的缓存上限（毫秒）；超出范围时回退为即时构建 */
	private static final int CACHE_LIMIT_MS = 1000;

	private static final int COLOR_UNKNOWN = 0xFFAAAAAA;
	private static final int COLOR_GOOD = 0xFF55FF55;
	private static final int COLOR_MEDIUM = 0xFFFFFF55;
	private static final int COLOR_BAD = 0xFFFF5555;

	private static final String UNKNOWN_TEXT = "?";
	private static final Component UNKNOWN_SUFFIX = Component.literal(" " + UNKNOWN_TEXT).withColor(COLOR_UNKNOWN);
	/** 延迟（毫秒）-> 显示文本 / 头顶后缀，避免玩家列表与名称标签每帧重复拼接 */
	private static final String[] PING_TEXT_CACHE = new String[CACHE_LIMIT_MS];
	private static final Component[] PING_SUFFIX_CACHE = new Component[CACHE_LIMIT_MS];

	/** 配置文件结构：enabled 是否开启数字 Ping，showAfterName 是否在玩家头顶名称后显示 */
	private static final class Config {
		boolean enabled = false;
		boolean showAfterName = false;
	}

	private static Config instance;

	private PingNumberFeature() {
	}

	/** 功能是否已开启（mixin 据此决定是否用数字代替延迟信号图标） */
	public static boolean isEnabled() {
		return config().enabled;
	}

	/** 切换开关：自动保存 */
	public static void setEnabled(boolean value) {
		Config config = config();
		if (config.enabled == value) {
			return;
		}
		config.enabled = value;
		FeatureConfig.save(SECTION, config);
	}

	/** 是否在玩家头顶名称后显示延迟数字 */
	public static boolean showAfterName() {
		return config().showAfterName;
	}

	/** 切换「在头顶名称后显示」：自动保存 */
	public static void setShowAfterName(boolean value) {
		Config config = config();
		if (config.showAfterName == value) {
			return;
		}
		config.showAfterName = value;
		FeatureConfig.save(SECTION, config);
	}

	/** 延迟的显示文本：未知延迟显示 {@code ?}，否则为带单位的毫秒数 */
	public static String pingText(int latency) {
		if (latency < 0) {
			return UNKNOWN_TEXT;
		}
		if (latency < CACHE_LIMIT_MS) {
			String cached = PING_TEXT_CACHE[latency];
			if (cached == null) {
				cached = latency + "ms";
				PING_TEXT_CACHE[latency] = cached;
			}
			return cached;
		}
		return latency + "ms";
	}

	/** 玩家头顶名称后的带颜色延迟后缀（按延迟缓存，避免每帧为每个玩家重复构建 Component） */
	public static Component pingSuffix(int latency) {
		if (latency < 0) {
			return UNKNOWN_SUFFIX;
		}
		if (latency < CACHE_LIMIT_MS) {
			Component cached = PING_SUFFIX_CACHE[latency];
			if (cached == null) {
				cached = Component.literal(" " + pingText(latency)).withColor(pingColor(latency));
				PING_SUFFIX_CACHE[latency] = cached;
			}
			return cached;
		}
		return Component.literal(" " + pingText(latency)).withColor(pingColor(latency));
	}

	/** 按延迟返回显示颜色：越低越绿，200ms 及以上红色 */
	public static int pingColor(int latency) {
		if (latency < 0) {
			return COLOR_UNKNOWN;
		}
		if (latency >= LATENCY_BAD_MS) {
			return COLOR_BAD;
		}
		if (latency >= LATENCY_MEDIUM_MS) {
			return COLOR_MEDIUM;
		}
		return COLOR_GOOD;
	}

	private static Config config() {
		if (instance == null) {
			Config loaded = FeatureConfig.load(SECTION, Config.class);
			instance = loaded != null ? loaded : new Config();
		}
		return instance;
	}
}
