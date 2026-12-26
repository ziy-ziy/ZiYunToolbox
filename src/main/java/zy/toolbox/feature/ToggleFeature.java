package zy.toolbox.feature;

/**
 * 只有开 / 关状态的简单功能开关，统一管理各自配置段的读取与保存。
 *
 * <p>各实例的配置段名保持不变，兼容已有配置文件。</p>
 */
public final class ToggleFeature {
	/** 状态效果显示剩余时间。 */
	public static final ToggleFeature EFFECT_TIMER = new ToggleFeature("effectTimer");
	/** 隐藏物品展示框（含发光展示框）中的物品。 */
	public static final ToggleFeature HIDE_ITEM_FRAMES = new ToggleFeature("hideItemFrames");
	/** 物品栏背景模糊。 */
	public static final ToggleFeature INVENTORY_BLUR = new ToggleFeature("inventoryBlur");
	/** 跳过加载界面（仅保留进度条）。 */
	public static final ToggleFeature NO_LOADING_SCREEN = new ToggleFeature("noLoadingScreen");
	/** 不再提示资源包不兼容 / 版本过旧。 */
	public static final ToggleFeature NO_PACK_WARNING = new ToggleFeature("noPackWarning");
	/** 跳过创建 / 加载自定义或实验性世界时的实验性功能警告与确认界面。 */
	public static final ToggleFeature NO_EXPERIMENTAL_WARNING = new ToggleFeature("noExperimentalWarning");
	/** 显示所有进度（包括隐藏进度）。 */
	public static final ToggleFeature SHOW_ALL_ADVANCEMENTS = new ToggleFeature("showAllAdvancements");

	private final String section;
	private Boolean enabled;

	private ToggleFeature(String section) {
		this.section = section;
	}

	public boolean isEnabled() {
		if (enabled == null) {
			enabled = FeatureConfig.loadEnabled(section);
		}
		return enabled;
	}

	public void setEnabled(boolean value) {
		if (isEnabled() == value) {
			return;
		}
		enabled = value;
		FeatureConfig.saveEnabled(section, value);
	}
}
