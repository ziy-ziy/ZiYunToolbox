package zy.toolbox.feature;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * 配置界面「收藏」类目：记录用户收藏的功能标识（与语言键中的卡片标识一致，例如 {@code zoom}）。
 *
 * <p>保存在 {@code config/ziyuntoolbox.json} 的 {@code favorites} 节：
 * {@code { "ids": ["zoom", "inventorySort"] }}。修改后立即保存。</p>
 */
public final class FavoriteFeature {
	private static final String SECTION = "favorites";

	/** 配置文件结构：收藏的功能标识列表 */
	private static final class Config {
		List<String> ids = new ArrayList<>();
	}

	/** 默认收藏的功能标识：首次运行（配置中没有 favorites 节）时使用 */
	private static final List<String> DEFAULT_IDS = List.of(
			"inventorySort", "zoom", "quickContainers", "view360", "customOutline", "customCrosshair"
	);

	private static Config instance;

	private FavoriteFeature() {
	}

	public static boolean isFavorite(String id) {
		return config().ids.contains(id);
	}

	/** 切换收藏状态并立即保存，返回切换后是否为已收藏 */
	public static boolean toggle(String id) {
		Config config = config();
		boolean added;
		if (config.ids.contains(id)) {
			config.ids.remove(id);
			added = false;
		} else {
			config.ids.add(id);
			added = true;
		}
		FeatureConfig.save(SECTION, config);
		return added;
	}

	/** 当前收藏的标识集合（去重，保持收藏顺序） */
	public static Set<String> ids() {
		return new LinkedHashSet<>(config().ids);
	}

	private static Config config() {
		if (instance == null) {
			Config loaded = FeatureConfig.load(SECTION, Config.class);
			if (loaded == null) {
				loaded = new Config();
				loaded.ids = new ArrayList<>(DEFAULT_IDS);
			}
			if (loaded.ids == null) {
				loaded.ids = new ArrayList<>();
			}
			instance = loaded;
		}
		return instance;
	}
}
