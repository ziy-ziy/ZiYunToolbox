package zy.stb.config;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.function.LongSupplier;
import java.util.function.Supplier;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;

import zy.stb.SimpleToolbox;

/**
 * 统一配置文件 {@code config/simple-toolbox.json} 的存储：整份文件是一个 JSON 对象，
 * 各功能配置按节保存在顶层键下，例如 {@code "zoom": { "enabled": true, ... }}。
 *
 * <ul>
 *   <li>{@link #save} 立即落盘：先把之前延迟修改的节合入内存根对象，再写入整份文件；</li>
 *   <li>{@link #saveLater} 延迟合并写入：只记录节名和配置对象引用，合并窗口（约 400ms）结束后由
 *       {@link #flushPending} 统一落盘，窗口内重复修改同一节只保留最后一次状态；</li>
 *   <li>写盘采用原子替换：先写同目录临时文件，再移动到目标文件（不支持原子移动时退化为普通替换）；</li>
 *   <li>读取到损坏的 JSON（解析失败或顶层不是对象）时，把原文件复制为 {@code .bak} 备份并告警，
 *       然后从空对象开始，不抛异常；</li>
 *   <li>根对象只会在进程内首次访问时读取并缓存；运行期间外部修改文件不会自动生效，
 *       需要显式调用 {@link #reload()}。</li>
 * </ul>
 *
 * <p>顶层只新增 {@code schemaVersion} 字段（缺省时补写为 {@link ConfigSchema#SCHEMA_VERSION}），
 * 其余节与字段保持原样。</p>
 */
public final class ConfigStore {
	/** 延迟写入的合并窗口（纳秒）：最后一次修改后约 400ms 落盘 */
	public static final long DEFERRED_SAVE_NANOS = 400_000_000L;
	/** 坏文件备份后缀 */
	public static final String BACKUP_SUFFIX = ".bak";

	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

	/** 只含 {@code enabled} 一个开关的简单配置结构 */
	private static final class EnabledConfig {
		boolean enabled;
	}

	private final Supplier<Path> pathSupplier;
	private final LongSupplier nanoClock;
	private final List<ConfigSection<?>> sections = new ArrayList<>();
	/** 等待延迟写入的节：节名 -> 对应配置对象（保存的是引用，写入时再取最新值） */
	private final Map<String, Object> pending = new LinkedHashMap<>();
	/** 延迟写入的到期时间（{@link System#nanoTime()} 同源时钟） */
	private long flushAtNanos;
	/** 配置文件根对象（整份文件的内容），首次访问时读取 */
	private JsonObject root;
	/** 延迟解析的配置文件路径（默认由 Fabric 配置目录提供） */
	private Path resolvedPath;

	/** 创建绑定到指定文件路径的仓库（时钟使用 {@link System#nanoTime()}）。 */
	public ConfigStore(Path path) {
		this(path, System::nanoTime);
	}

	/** 创建绑定到指定文件路径与指定纳秒时钟的仓库（时钟可注入，便于测试延迟窗口）。 */
	public ConfigStore(Path path, LongSupplier nanoClock) {
		this(() -> Objects.requireNonNull(path, "path"), nanoClock);
	}

	private ConfigStore(Supplier<Path> pathSupplier, LongSupplier nanoClock) {
		this.pathSupplier = Objects.requireNonNull(pathSupplier, "pathSupplier");
		this.nanoClock = Objects.requireNonNull(nanoClock, "nanoClock");
	}

	/**
	 * 创建路径延迟解析的仓库：直到首次读写配置时才调用 {@code pathSupplier} 取得路径。
	 * 用于默认的游戏配置目录（避免在类加载阶段访问 Fabric 环境）。
	 */
	public static ConfigStore createLazy(Supplier<Path> pathSupplier) {
		return new ConfigStore(pathSupplier, System::nanoTime);
	}

	/** 配置文件路径。 */
	public Path path() {
		if (resolvedPath == null) {
			resolvedPath = pathSupplier.get();
		}
		return resolvedPath;
	}

	/** 登记配置节，供 {@link #reload()} 时一并失效缓存。 */
	public void register(ConfigSection<?> section) {
		sections.add(section);
	}

	/** 读取指定功能节的配置并转换为指定类型；节不存在或解析失败时返回 {@code null}。 */
	public <T> T load(String section, Class<T> type) {
		JsonElement element = root().get(section);
		if (element == null || !element.isJsonObject()) {
			return null;
		}
		try {
			return GSON.fromJson(element, type);
		} catch (JsonParseException e) {
			SimpleToolbox.LOGGER.warn("Failed to read section '{}' in {}", section, path(), e);
			return null;
		}
	}

	/** 把指定功能的配置写入统一配置文件的对应节，并立即保存整份文件。 */
	public void save(String section, Object config) {
		// 先把之前延迟修改的节合入内存根对象，避免立即保存时把尚未落盘的内容覆盖掉
		applyPending();
		root().add(section, GSON.toJsonTree(config));
		writeRoot();
	}

	/**
	 * 延迟保存：只记录节名和配置对象引用，合并窗口结束后由 {@link #flushPending} 统一写入磁盘。
	 * 用于滑条拖动等每帧都会触发的修改。
	 */
	public void saveLater(String section, Object config) {
		// 替换同一节的待写引用，重复拖动只保留最后一次状态
		pending.put(section, config);
		flushAtNanos = nanoClock.getAsLong() + DEFERRED_SAVE_NANOS;
	}

	/** 客户端 tick 调用：合并窗口到期后把所有延迟修改写入磁盘。 */
	public void flushPending() {
		if (pending.isEmpty()) {
			return;
		}
		if (nanoClock.getAsLong() - flushAtNanos < 0L) {
			return;
		}
		flushNow();
	}

	/** 立即把所有延迟修改写入磁盘（关闭界面 / 退出时调用，保证不丢最后一次修改）。 */
	public void flushNow() {
		if (pending.isEmpty()) {
			return;
		}
		applyPending();
		writeRoot();
	}

	/**
	 * 显式重新读取配置文件：丢弃尚未落盘的延迟修改与内存缓存，各配置节下次访问时重新从磁盘加载并清洗。
	 * 默认不会自动调用（外部修改文件不会自动生效）。
	 */
	public void reload() {
		pending.clear();
		root = null;
		for (ConfigSection<?> section : sections) {
			section.invalidate();
		}
	}

	private void applyPending() {
		if (pending.isEmpty()) {
			return;
		}
		for (Map.Entry<String, Object> entry : pending.entrySet()) {
			root().add(entry.getKey(), GSON.toJsonTree(entry.getValue()));
		}
		pending.clear();
	}

	private void writeRoot() {
		Path target = path();
		try {
			Path parent = target.toAbsolutePath().getParent();
			if (parent != null) {
				Files.createDirectories(parent);
			}
			Path temp = target.resolveSibling(target.getFileName() + ".tmp");
			Files.writeString(temp, GSON.toJson(root()), StandardCharsets.UTF_8);
			try {
				Files.move(temp, target, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
			} catch (AtomicMoveNotSupportedException e) {
				Files.move(temp, target, StandardCopyOption.REPLACE_EXISTING);
			}
		} catch (IOException e) {
			SimpleToolbox.LOGGER.warn("Failed to write {}", target, e);
		}
	}

	/** 读取只有开关的功能节；节不存在或解析失败时视为关闭。 */
	public boolean loadEnabled(String section) {
		EnabledConfig config = load(section, EnabledConfig.class);
		return config != null && config.enabled;
	}

	/** 写入只有开关的功能节。 */
	public void saveEnabled(String section, boolean enabled) {
		EnabledConfig config = new EnabledConfig();
		config.enabled = enabled;
		save(section, config);
	}

	private JsonObject root() {
		if (root == null) {
			root = read();
			if (!root.has(ConfigSchema.SCHEMA_VERSION_KEY)) {
				root.addProperty(ConfigSchema.SCHEMA_VERSION_KEY, ConfigSchema.SCHEMA_VERSION);
			}
		}
		return root;
	}

	private JsonObject read() {
		Path path = path();
		if (!Files.exists(path)) {
			return new JsonObject();
		}
		try {
			JsonElement element = GSON.fromJson(Files.readString(path, StandardCharsets.UTF_8), JsonElement.class);
			if (element != null && element.isJsonObject()) {
				return element.getAsJsonObject();
			}
			backupCorrupt(path);
		} catch (Exception e) {
			SimpleToolbox.LOGGER.warn("Failed to read {}", path, e);
			backupCorrupt(path);
		}
		return new JsonObject();
	}

	/** 把损坏的配置文件复制为 {@code .bak} 备份，便于用户恢复或排查；备份失败只告警。 */
	private void backupCorrupt(Path path) {
		Path backup = path.resolveSibling(path.getFileName() + BACKUP_SUFFIX);
		try {
			Files.copy(path, backup, StandardCopyOption.REPLACE_EXISTING);
			SimpleToolbox.LOGGER.warn("Backed up unreadable config {} to {}", path, backup);
		} catch (IOException e) {
			SimpleToolbox.LOGGER.warn("Failed to back up unreadable config {}", path, e);
		}
	}
}
