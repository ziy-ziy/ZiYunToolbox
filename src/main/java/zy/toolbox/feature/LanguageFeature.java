package zy.toolbox.feature;

import net.minecraft.client.Minecraft;

/**
 * 配置界面语言：独立于游戏语言，在简体中文（zh_cn）、繁体中文（zh_tw / zh_hk）、日语（ja_jp）与英文（en_us）
 * 之间循环切换，切换后立即生效。
 *
 * <p>未设置时跟随游戏当前语言：游戏语言为上述语言之一时使用对应语言，否则用英文（与语言文件回退一致）。
 * 保存在 {@code config/ziyuntoolbox.json} 的 {@code language} 节。</p>
 */
public final class LanguageFeature {
	private static final String SECTION = "language";

	/** 可选语言代码（界面语言按钮按此顺序循环切换） */
	private static final String[] CODES = {"zh_cn", "zh_tw", "zh_hk", "ja_jp", "en_us"};
	/** 各语言的自称，与 {@link #CODES} 一一对应，不随界面语言变化 */
	private static final String[] NAMES = {"简体中文", "繁體中文（台灣）", "繁體中文（香港）", "日本語", "English"};

	/** 配置文件结构：code 为手动选定的语言代码，空字符串表示跟随游戏语言 */
	private static final class Config {
		String code = "";
	}

	private static Config instance;
	/** 跟随游戏语言时的解析缓存：记录上次游戏语言与解析结果，避免每帧反复查询 */
	private static String cachedSelected;
	private static String cachedResolved = "en_us";

	private LanguageFeature() {
	}

	/** 当前配置界面语言代码（{@link #CODES} 之一） */
	public static String code() {
		String code = config().code;
		for (String candidate : CODES) {
			if (candidate.equals(code)) {
				return code;
			}
		}
		String selected = Minecraft.getInstance().getLanguageManager().getSelected();
		if (selected.equals(cachedSelected)) {
			return cachedResolved;
		}
		String resolved;
		if ("zh_cn".equals(selected)) resolved = "zh_cn";
		else if ("zh_tw".equals(selected)) resolved = "zh_tw";
		else if ("zh_hk".equals(selected) || "zh_mo".equals(selected)) resolved = "zh_hk";
		else if ("ja_jp".equals(selected)) resolved = "ja_jp";
		else resolved = "en_us";
		cachedSelected = selected;
		cachedResolved = resolved;
		return resolved;
	}

	/** 当前语言的自称（简体中文 / 繁體中文（台灣）/ 繁體中文（香港）/ 日本語 / English） */
	public static String displayName() {
		String code = code();
		for (int i = 0; i < CODES.length; i++) {
			if (CODES[i].equals(code)) return NAMES[i];
		}
		return NAMES[NAMES.length - 1];
	}

	/** 切换到下一种语言并保存 */
	public static void toggle() {
		Config config = config();
		String current = code();
		int index = 0;
		for (int i = 0; i < CODES.length; i++) {
			if (CODES[i].equals(current)) {
				index = i;
				break;
			}
		}
		config.code = CODES[(index + 1) % CODES.length];
		FeatureConfig.save(SECTION, config);
	}

	private static Config config() {
		if (instance == null) {
			Config loaded = FeatureConfig.load(SECTION, Config.class);
			instance = loaded != null ? loaded : new Config();
			if (instance.code == null) {
				instance.code = "";
			}
		}
		return instance;
	}
}
