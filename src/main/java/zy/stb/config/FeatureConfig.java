package zy.stb.config;

import net.fabricmc.loader.api.FabricLoader;

import zy.stb.config.ConfigSchema;
import zy.stb.config.ConfigStore;

/**
 * 统一配置文件 {@code config/simple-toolbox.json} 的门面：所有功能的配置按功能名分节保存在同一个 JSON 对象里，
 * 例如 {@code "zoom": { "enabled": true, ... }}。
 *
 * <p>实际的读写、延迟合并与原子落盘由 {@link ConfigStore} 完成，这里只保留原有的静态入口，
 * 使功能类与客户端入口的调用方式保持不变。各节的清洗规则（加载即钳制 / 预设覆盖等）位于各功能类注册的
 * {@link zy.stb.config.ConfigSection} 清洗钩子中。</p>
 *
 * <p>开关等离散修改调用 {@link #save} 立即落盘；滑条拖动等高频修改调用 {@link #saveLater}
 * 延迟合并写入（约 400ms），避免每帧同步重写整份文件。</p>
 */
public final class FeatureConfig {
	/** 进程内默认配置仓库（路径在首次读写时才解析为游戏 config 目录下的 simple-toolbox.json） */
	private static final ConfigStore STORE = ConfigStore.createLazy(
			() -> FabricLoader.getInstance().getConfigDir().resolve(ConfigSchema.FILE_NAME));

	private FeatureConfig() {
	}

	/** 默认配置仓库；各功能类注册 {@link zy.stb.config.ConfigSection} 时使用。 */
	public static ConfigStore store() {
		return STORE;
	}

	/** 读取指定功能节的配置并转换为指定类型；节不存在或解析失败时返回 {@code null}。 */
	static <T> T load(String section, Class<T> type) {
		return STORE.load(section, type);
	}

	/** 把指定功能的配置写入统一配置文件的对应节，并立即保存整份文件。 */
	public static void save(String section, Object config) {
		STORE.save(section, config);
	}

	/**
	 * 延迟保存：只记录节名和配置对象引用，合并窗口结束后由 {@link #flushPending} 统一写入磁盘。
	 * 用于滑条拖动等每帧都会触发的修改。
	 */
	public static void saveLater(String section, Object config) {
		STORE.saveLater(section, config);
	}

	/** 客户端 tick 调用：合并窗口到期后把所有延迟修改写入磁盘。 */
	public static void flushPending() {
		STORE.flushPending();
	}

	/** 立即把所有延迟修改写入磁盘（关闭界面 / 退出时调用，保证不丢最后一次修改）。 */
	public static void flushNow() {
		STORE.flushNow();
	}

	/** 显式重新读取配置文件（丢弃延迟修改与缓存，各配置节下次访问时重新加载并清洗）。 */
	public static void reload() {
		STORE.reload();
	}

	/** 读取只有开关的功能节；节不存在或解析失败时视为关闭。 */
	public static boolean loadEnabled(String section) {
		return STORE.loadEnabled(section);
	}

	/** 写入只有开关的功能节。 */
	public static void saveEnabled(String section, boolean enabled) {
		STORE.saveEnabled(section, enabled);
	}
}
