package zy.stb.config;

/**
 * 统一配置文件 {@code config/simple-toolbox.json} 的结构常量：文件名、顶层版本号与各功能节名。
 *
 * <p>节名与既有配置文件完全一致（兼容旧配置）；顶层只允许新增 {@code schemaVersion} 字段，
 * 不改变任何节内字段的名称、类型与默认值。</p>
 */
public final class ConfigSchema {
	/** 配置文件文件名（位于游戏 config 目录下） */
	public static final String FILE_NAME = "simple-toolbox.json";
	/** 顶层结构版本号（写入根对象时保证存在） */
	public static final int SCHEMA_VERSION = 1;
	/** 顶层版本号字段名 */
	public static final String SCHEMA_VERSION_KEY = "schemaVersion";

	/** 功能配置节名（与既有配置文件完全一致，兼容已有存档配置）。 */
	public static final String ZOOM = "zoom";
	public static final String VIEW360 = "view360";
	public static final String INVENTORY_SORT = "inventorySort";
	public static final String AUTO_FISHING = "autoFishing";
	public static final String PING_NUMBER = "pingNumber";
	public static final String CHAT_LOCATOR_AVATAR = "chatLocatorAvatar";
	public static final String XP_NUMBER = "xpNumber";
	public static final String ADVANCEMENT_SCALE = "advancementScale";
	public static final String CUSTOM_OUTLINE = "customOutline";
	public static final String CUSTOM_CROSSHAIR = "customCrosshair";
	public static final String FPS_LIMIT = "fpsLimit";
	public static final String QUICK_CONTAINERS = "quickContainers";

	public static final String EFFECT_TIMER = "effectTimer";
	public static final String HIDE_ITEM_FRAMES = "hideItemFrames";
	public static final String INVENTORY_BLUR = "inventoryBlur";
	public static final String NO_LOADING_SCREEN = "noLoadingScreen";
	public static final String NO_PACK_WARNING = "noPackWarning";
	public static final String NO_EXPERIMENTAL_WARNING = "noExperimentalWarning";
	public static final String SHOW_ALL_ADVANCEMENTS = "showAllAdvancements";

private ConfigSchema() {
	}
}
