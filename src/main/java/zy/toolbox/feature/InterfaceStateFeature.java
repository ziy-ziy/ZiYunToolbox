package zy.toolbox.feature;

import java.util.Objects;

/**
 * 配置界面状态记忆：开启后，关闭工具箱时记录退出前所在的页签、打开的详情页与列表滚动位置，
 * 下次打开工具箱时恢复退出时的界面。
 *
 * <p>保存在 {@code config/ziyuntoolbox.json} 的 {@code interfaceState} 节。</p>
 */
public final class InterfaceStateFeature {
	private static final String SECTION = "interfaceState";

	/** 配置文件结构：enabled 为开关，其余字段为上一次退出时保存的界面状态 */
	private static final class Config {
		Boolean enabled;
		Integer tab;
		String feature;
		Float scroll;
	}

	private static Config instance;

	private InterfaceStateFeature() {
	}

	/** 是否开启「保存界面」 */
	public static boolean isEnabled() {
		return Boolean.TRUE.equals(config().enabled);
	}

	/** 切换「保存界面」开关并立即保存 */
	public static void toggle() {
		Config config = config();
		config.enabled = !Boolean.TRUE.equals(config.enabled);
		FeatureConfig.save(SECTION, config);
	}

	/** 上次保存的页签索引；尚未保存时返回 -1 */
	public static int savedTab() {
		Integer tab = config().tab;
		return tab == null ? -1 : tab;
	}

	/** 上次保存的详情页功能标识；未打开详情页时为 {@code null} */
	public static String savedFeature() {
		return config().feature;
	}

	/** 上次保存的列表滚动偏移；尚未保存时返回 0 */
	public static float savedScroll() {
		Float scroll = config().scroll;
		return scroll == null ? 0f : scroll;
	}

	/**
	 * 记录退出时的界面状态。仅在「保存界面」开启时写入配置；状态未变化时不重复写盘。
	 *
	 * @param tab       侧边栏页签索引（收藏 / 全部 / 设置）
	 * @param featureId 打开详情的功能标识，未打开时为 {@code null}
	 * @param scroll    卡片列表的滚动偏移
	 */
	public static void saveState(int tab, String featureId, float scroll) {
		Config config = config();
		if (!Boolean.TRUE.equals(config.enabled)) {
			return;
		}
		if (config.tab != null && config.tab == tab
				&& Objects.equals(config.feature, featureId)
				&& config.scroll != null && config.scroll == scroll) {
			return;
		}
		config.tab = tab;
		config.feature = featureId;
		config.scroll = scroll;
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
