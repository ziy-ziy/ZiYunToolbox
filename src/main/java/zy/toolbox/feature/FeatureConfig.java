package zy.toolbox.feature;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;

import net.fabricmc.loader.api.FabricLoader;

import zy.toolbox.ZiYunToolbox;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 统一配置文件 {@code config/ziyuntoolbox.json} 的读写工具：
 * 所有功能的配置按功能名分节保存在同一个 JSON 对象里，例如 {@code "zoom": { "enabled": true, ... }}。
 *
 * <p>开关等离散修改调用 {@link #save} 立即落盘；滑条拖动等高频修改调用 {@link #saveLater}
 * 延迟合并写入，避免每帧同步重写整份文件。</p>
 */
public final class FeatureConfig {
	private static final String FILE_NAME = "ziyuntoolbox.json";
	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
	/** 延迟写入的合并窗口（纳秒）：最后一次修改后约 400ms 落盘 */
	private static final long DEFERRED_SAVE_NANOS = 400_000_000L;

	/** 只含 {@code enabled} 一个开关的简单配置结构 */
	private static final class EnabledConfig {
		boolean enabled;
	}

	/** 配置文件根对象（整份文件的内容），首次访问时读取 */
	private static JsonObject root;
	/** 等待延迟写入的节：节名 -> 对应配置对象（保存的是引用，写入时再取最新值） */
	private static final Map<String, Object> pending = new LinkedHashMap<>();
	/** 延迟写入的到期时间（{@link System#nanoTime()}） */
	private static long flushAtNanos;

	private FeatureConfig() {
	}

	/** 读取指定功能节的配置并转换为指定类型；节不存在或解析失败时返回 {@code null}。 */
	static <T> T load(String section, Class<T> type) {
		JsonElement element = root().get(section);
		if (element == null || !element.isJsonObject()) {
			return null;
		}
		try {
			return GSON.fromJson(element, type);
		} catch (JsonParseException e) {
			ZiYunToolbox.LOGGER.warn("Failed to read section '{}' in {}", section, configPath(), e);
			return null;
		}
	}

	/** 把指定功能的配置写入统一配置文件的对应节，并立即保存整份文件。 */
	static void save(String section, Object config) {
		// 先把之前延迟修改的节合入内存根对象，避免立即保存时把尚未落盘的内容覆盖掉
		applyPending();
		root().add(section, GSON.toJsonTree(config));
		writeRoot();
	}

	/**
	 * 延迟保存：只记录节名和配置对象引用，合并窗口结束后由 {@link #flushPending} 统一写入磁盘。
	 * 用于滑条拖动等每帧都会触发的修改。
	 */
	static void saveLater(String section, Object config) {
		// 替换同一节的待写引用，重复拖动只保留最后一次状态
		pending.put(section, config);
		flushAtNanos = System.nanoTime() + DEFERRED_SAVE_NANOS;
	}

	/** 客户端 tick 调用：合并窗口到期后把所有延迟修改写入磁盘。 */
	public static void flushPending() {
		if (pending.isEmpty()) {
			return;
		}
		if (System.nanoTime() - flushAtNanos < 0L) {
			return;
		}
		flushNow();
	}

	/** 立即把所有延迟修改写入磁盘（关闭界面 / 退出时调用，保证不丢最后一次修改）。 */
	public static void flushNow() {
		if (pending.isEmpty()) {
			return;
		}
		applyPending();
		writeRoot();
	}

	private static void applyPending() {
		if (pending.isEmpty()) {
			return;
		}
		for (Map.Entry<String, Object> entry : pending.entrySet()) {
			root().add(entry.getKey(), GSON.toJsonTree(entry.getValue()));
		}
		pending.clear();
	}

	private static void writeRoot() {
		Path path = configPath();
		try {
			Files.createDirectories(path.getParent());
			Files.writeString(path, GSON.toJson(root), StandardCharsets.UTF_8);
		} catch (IOException e) {
			ZiYunToolbox.LOGGER.warn("Failed to write {}", path, e);
		}
	}

	/** 读取只有开关的功能节；节不存在或解析失败时视为关闭。 */
	static boolean loadEnabled(String section) {
		EnabledConfig config = load(section, EnabledConfig.class);
		return config != null && config.enabled;
	}

	/** 写入只有开关的功能节。 */
	static void saveEnabled(String section, boolean enabled) {
		EnabledConfig config = new EnabledConfig();
		config.enabled = enabled;
		save(section, config);
	}

	private static Path configPath() {
		return FabricLoader.getInstance().getConfigDir().resolve(FILE_NAME);
	}

	private static JsonObject root() {
		if (root == null) {
			root = read();
		}
		return root;
	}

	private static JsonObject read() {
		Path path = configPath();
		if (!Files.exists(path)) {
			return new JsonObject();
		}
		try {
			JsonElement element = GSON.fromJson(Files.readString(path, StandardCharsets.UTF_8), JsonElement.class);
			if (element != null && element.isJsonObject()) {
				return element.getAsJsonObject();
			}
		} catch (Exception e) {
			ZiYunToolbox.LOGGER.warn("Failed to read {}", path, e);
		}
		return new JsonObject();
	}
}
