package zy.stb.client.ui;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashSet;
import java.util.Set;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import net.fabricmc.loader.api.FabricLoader;

import zy.stb.SimpleToolbox;

/**
 * 界面外观与收藏状态（不透明度、强调色、收藏列表）及 JSON 持久化，不涉及具体功能逻辑。
 * 修改内存立即生效；高频修改采用延迟合并落盘，关闭界面时立即落盘，避免每帧写磁盘。
 */
public final class UiState {
	public static final float MIN_OPACITY = 0.25f;
	public static final float MAX_OPACITY = 1.0f;
	public static final float DEFAULT_OPACITY = 0.55f;

	private static final long DEFERRED_SAVE_NANOS = 400_000_000L;
	private static final Path FILE = FabricLoader.getInstance().getConfigDir().resolve("simple-toolbox-ui.json");
	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
	private static final Config CONFIG = new Config();
	private static boolean loaded;
	private static boolean dirty;
	private static long flushAtNanos;

	private static final class Config {
		float opacity = DEFAULT_OPACITY;
		String accent = LayoutSpec.AccentColor.DEFAULT_KEY;
		Set<String> favorites = new LinkedHashSet<>();
	}

	private UiState() {
	}

	public static float opacity() {
		ensureLoaded();
		return CONFIG.opacity;
	}

	public static void setOpacity(float value) {
		ensureLoaded();
		float clamped = Math.max(MIN_OPACITY, Math.min(MAX_OPACITY, value));
		clamped = Math.round(clamped * 100f) / 100f;
		if (clamped != CONFIG.opacity) {
			CONFIG.opacity = clamped;
			saveLater();
		}
	}

	public static String accentKey() {
		ensureLoaded();
		return CONFIG.accent;
	}

	public static void setAccent(String key) {
		ensureLoaded();
		String valid = LayoutSpec.AccentColor.byKey(key).key();
		if (!valid.equals(CONFIG.accent)) {
			CONFIG.accent = valid;
			saveLater();
		}
	}

	public static boolean isFavorite(String id) {
		ensureLoaded();
		return CONFIG.favorites.contains(id);
	}

	public static void toggleFavorite(String id) {
		ensureLoaded();
		if (!CONFIG.favorites.add(id)) {
			CONFIG.favorites.remove(id);
		}
		saveLater();
	}

	/** 记录待写入状态并推迟约 400ms 合并落盘，窗口内多次修改只写一次文件。 */
	private static void saveLater() {
		dirty = true;
		flushAtNanos = System.nanoTime() + DEFERRED_SAVE_NANOS;
	}

	/** 客户端 tick 调用：延迟窗口到期后落盘。 */
	public static void flushPending() {
		if (!dirty || System.nanoTime() - flushAtNanos < 0L) return;
		save();
	}

	/** 立即把当前状态写入磁盘（关闭界面或退出时调用）。 */
	public static void save() {
		ensureLoaded();
		dirty = false;
		try {
			Files.createDirectories(FILE.getParent());
			try (Writer writer = Files.newBufferedWriter(FILE)) {
				GSON.toJson(CONFIG, writer);
			}
		} catch (IOException e) {
			SimpleToolbox.LOGGER.warn("Failed to save UI state to {}", FILE, e);
		}
	}

	private static void ensureLoaded() {
		if (loaded) return;
		loaded = true;
		if (!Files.exists(FILE)) {
			migrateLegacy();
			return;
		}
		try (Reader reader = Files.newBufferedReader(FILE)) {
			applyRead(GSON.fromJson(reader, Config.class));
		} catch (Exception e) {
			SimpleToolbox.LOGGER.warn("Failed to load UI state from {}, using defaults", FILE, e);
		}
	}

	private static void applyRead(Config read) {
		if (read == null) return;
		CONFIG.opacity = read.opacity < 0f ? DEFAULT_OPACITY
				: Math.max(MIN_OPACITY, Math.min(MAX_OPACITY, read.opacity));
		CONFIG.accent = LayoutSpec.AccentColor.byKey(read.accent).key();
		CONFIG.favorites = read.favorites != null ? new LinkedHashSet<>(read.favorites) : new LinkedHashSet<>();
	}

	/** 读取旧版同文件中的界面字段（若存在），避免功能配置接管 simple-toolbox.json 后丢失外观设置。 */
	private static void migrateLegacy() {
		Path legacy = FILE.resolveSibling("simple-toolbox.json");
		if (!Files.exists(legacy)) return;
		try {
			String content = Files.readString(legacy);
			com.google.gson.JsonObject obj = com.google.gson.JsonParser.parseString(content).getAsJsonObject();
			Config migrated = new Config();
			if (obj.has("opacity")) migrated.opacity = obj.get("opacity").getAsFloat();
			if (obj.has("favorites") && obj.get("favorites").isJsonArray()) {
				migrated.favorites = new LinkedHashSet<>();
				for (var el : obj.getAsJsonArray("favorites")) {
					migrated.favorites.add(el.getAsString());
				}
			}
			applyRead(migrated);
			save();
		} catch (Exception e) {
			SimpleToolbox.LOGGER.warn("Failed to migrate legacy UI fields from {}", legacy, e);
		}
	}
}