package zy.stb.feature;

import zy.stb.config.ConfigSchema;
import zy.stb.config.FeatureConfig;
import zy.stb.feature.api.Feature;

/**
 * 只有开 / 关状态的简单功能开关，统一管理各自配置段的读取与保存。
 *
 * <p>各实例的配置段名保持不变，兼容已有配置文件。前 6 个实例作为纯开关卡片注册到 {@link zy.stb.feature.api.FeatureRegistry}；{@link #SHOW_ALL_ADVANCEMENTS} 为进度放大详情页内的子开关。</p>
 */
public final class ToggleFeature implements Feature {
	/** 状态效果显示剩余时间。 */
	public static final ToggleFeature EFFECT_TIMER = new ToggleFeature("effectTimer", ConfigSchema.EFFECT_TIMER);
	/** 隐藏物品展示框（含发光展示框）中的物品。 */
	public static final ToggleFeature HIDE_ITEM_FRAMES = new ToggleFeature("hideItemFrames", ConfigSchema.HIDE_ITEM_FRAMES);
	/** 物品栏背景模糊。 */
	public static final ToggleFeature INVENTORY_BLUR = new ToggleFeature("inventoryBlur", ConfigSchema.INVENTORY_BLUR);
	/** 跳过加载界面（仅保留进度条）。 */
	public static final ToggleFeature NO_LOADING_SCREEN = new ToggleFeature("noLoadingScreen", ConfigSchema.NO_LOADING_SCREEN);
	/** 不再提示资源包不兼容 / 版本过旧。 */
	public static final ToggleFeature NO_PACK_WARNING = new ToggleFeature("noPackWarning", ConfigSchema.NO_PACK_WARNING);
	/** 跳过创建 / 加载自定义或实验性世界时的实验性功能警告与确认界面。 */
	public static final ToggleFeature NO_EXPERIMENTAL_WARNING = new ToggleFeature("noExperimentalWarning", ConfigSchema.NO_EXPERIMENTAL_WARNING);
	/** 显示所有进度（包括隐藏进度）。 */
	public static final ToggleFeature SHOW_ALL_ADVANCEMENTS = new ToggleFeature("showAllAdvancements", ConfigSchema.SHOW_ALL_ADVANCEMENTS);

	/** 功能标识（卡片文案翻译键与收藏存储键使用；SHOW_ALL_ADVANCEMENTS 不进卡片列表）。 */
	private final String id;
	private final String section;
	private Boolean enabled;

	private ToggleFeature(String id, String section) {
		this.id = id;
		this.section = section;
	}

	@Override
	public String id() {
		return id;
	}

	@Override
	public boolean isEnabled() {
		if (enabled == null) {
			enabled = FeatureConfig.loadEnabled(section);
		}
		return enabled;
	}

	@Override
	public void setEnabled(boolean value) {
		if (isEnabled() == value) {
			return;
		}
		enabled = value;
		FeatureConfig.saveEnabled(section, value);
	}
}
