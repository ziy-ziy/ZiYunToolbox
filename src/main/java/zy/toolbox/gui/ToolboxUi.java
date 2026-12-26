package zy.toolbox.gui;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import zy.toolbox.ZiYunToolbox;
import zy.toolbox.client.AdvancementVisibilitySync;
import zy.toolbox.feature.AdvancementScaleFeature;
import zy.toolbox.feature.AutoFishingFeature;
import zy.toolbox.feature.ChatLocatorAvatarFeature;
import zy.toolbox.feature.CustomCrosshairFeature;
import zy.toolbox.feature.CustomOutlineFeature;
import zy.toolbox.feature.FavoriteFeature;
import zy.toolbox.feature.FpsLimitFeature;
import zy.toolbox.feature.InterfaceStateFeature;
import zy.toolbox.feature.InventorySortFeature;
import zy.toolbox.feature.LanguageFeature;
import zy.toolbox.feature.PingNumberFeature;
import zy.toolbox.feature.QuickContainersFeature;
import zy.toolbox.feature.ThemeFeature;
import zy.toolbox.feature.ToggleFeature;
import zy.toolbox.feature.UiStyleFeature;
import zy.toolbox.feature.View360Feature;
import zy.toolbox.feature.XpNumberFeature;
import zy.toolbox.feature.ZoomFeature;
import com.google.gson.Gson;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.mojang.blaze3d.platform.InputConstants;
import imgui.ImDrawList;
import imgui.ImFont;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.network.chat.Component;

/** 界面配色（暗色 / 亮色两套）。 */
final class ToolboxArt {
	private ToolboxArt() {
	}

	/** 一套界面配色，颜色均为 ARGB。 */
	record Palette(
			int panelBorder, int panelBackground, int sidebarBackground, int sidebarDivider, int hintText,
			int hoverBackground, int selectedBackground,
			int textPrimary, int textMuted, int contentDivider, int cardBackground, int cardBorder,
			int cardHoverBackground, int accent, int accentText, int toggleOffBackground, int toggleOffBorder,
			int inputBackground, int inputBorder, int previewBackground, int previewHoverBackground,
			int buttonBackground, int buttonText, int starColor, int starColorHover) {
	}

	static final Palette DARK = new Palette(
			0xFF262B45, 0xFF10121D, 0xFF0B0D16, 0x10FFFFFF, 0xFF3A3E4D,
			0xFF1E2028, 0xFF222045,
			0xFFEDEFF7, 0xFF8E95A8, 0xFF262B45, 0xFF151928, 0xFF232840,
			0xFF1A1C36, 0xFF4A43A0, 0xFFEDEFF7, 0xFF1E2028, 0xFF262B45,
			0xFF0B0D16, 0xFF262B45, 0xFF0B0D16, 0xFF1A1C36,
			0xFF222045, 0xFFEDEFF7,
			0xFFFFC857, 0xFFFFD980
	);

	static final Palette LIGHT = new Palette(
			0xFFD5D9E8, 0xFFF3F4FA, 0xFFFFFFFF, 0x14000000, 0xFFA8AEC2,
			0xFFEDEFF7, 0xFFE6E4FA,
			0xFF1E2235, 0xFF565D70, 0xFFD5D9E8, 0xFFFFFFFF, 0xFFDDE0EE,
			0xFFF0EEFC, 0xFF4A43A0, 0xFFFFFFFF, 0xFFF0F1F7, 0xFFD5D9E8,
			0xFFFFFFFF, 0xFFD5D9E8, 0xFF1E2028, 0xFF2A2D42,
			0xFFF3F2FB, 0xFF4A43A0,
			0xFFE0A020, 0xFFF0B84A
	);

	/** 当前明暗主题对应的配色 */
	static Palette current() {
		return ThemeFeature.isLight() ? LIGHT : DARK;
	}
}

/**
 * 配置界面文本：按 {@link LanguageFeature#code()} 读取模组自带的语言文件
 * （{@code assets/ziyuntoolbox/lang/<code>.json}），使配置界面的语言独立于游戏语言、切换后立即生效。
 * 词条缺失或读取失败时回退到原版翻译。
 */
final class GuiText {
	private static final Gson GSON = new Gson();
	/** 语言代码 -> (语言键 -> 译文)，首次用到时读取 */
	private static final Map<String, Map<String, String>> CACHE = new HashMap<>();
	/** 带参数的格式化结果缓存，避免界面重绘时反复拼接字符串（超过 512 条时整体清空） */
	private static final Map<String, String> FORMAT_CACHE = new HashMap<>();
	/** 单参数格式化缓存：语言代码 -> 译文模板 -> 参数文本 -> 结果，命中时无需拼接缓存键 */
	private static final Map<String, Map<String, Map<String, String>>> SINGLE_ARG_CACHE = new HashMap<>();

	private GuiText() {
	}

	/**
	 * 取当前界面语言下的纯文本译文；{@code args} 依次替换译文中的 {@code %s}（Component 取其纯文本）。
	 * 词条不存在时返回原版可翻译文本；带参数的结果会被缓存，界面重绘时不再重复格式化。
	 */
	static String str(String key, Object... args) {
		String code = LanguageFeature.code();
		String pattern = translations(code).get(key);
		if (pattern == null) {
			return Component.translatable(key, args).getString();
		}
		if (args.length == 0) {
			return pattern;
		}
		if (args.length == 1) {
			Object arg = args[0];
			String argText = arg instanceof Component component ? component.getString() : String.valueOf(arg);
			Map<String, String> byArg = SINGLE_ARG_CACHE.computeIfAbsent(code, k -> new HashMap<>())
					.computeIfAbsent(pattern, k -> new HashMap<>());
			String single = byArg.get(argText);
			if (single != null) {
				return single;
			}
			String value = format(pattern, argText);
			if (byArg.size() >= 256) {
				byArg.clear();
			}
			byArg.put(argText, value);
			return value;
		}
		StringBuilder keyBuilder = new StringBuilder(code).append('\u0001').append(key);
		for (Object arg : args) {
			keyBuilder.append('\u0001').append(arg instanceof Component component ? component.getString() : arg);
		}
		String cacheKey = keyBuilder.toString();
		String cached = FORMAT_CACHE.get(cacheKey);
		if (cached != null) {
			return cached;
		}
		StringBuilder result = new StringBuilder();
		int start = 0;
		for (int i = 0; i < args.length; i++) {
			int placeholder = pattern.indexOf("%s", start);
			if (placeholder < 0) {
				break;
			}
			result.append(pattern, start, placeholder);
			Object arg = args[i];
			result.append(arg instanceof Component component ? component.getString() : arg);
			start = placeholder + 2;
		}
		result.append(pattern, start, pattern.length());
		String value = result.toString();
		if (FORMAT_CACHE.size() >= 512) {
			FORMAT_CACHE.clear();
		}
		FORMAT_CACHE.put(cacheKey, value);
		return value;
	}

	/** 把模板中的第一个 {@code %s} 替换为参数文本 */
	private static String format(String pattern, String argText) {
		int placeholder = pattern.indexOf("%s");
		if (placeholder < 0) {
			return pattern;
		}
		return new StringBuilder(pattern.length() + argText.length())
				.append(pattern, 0, placeholder)
				.append(argText)
				.append(pattern, placeholder + 2, pattern.length())
				.toString();
	}

	private static Map<String, String> translations(String code) {
		return CACHE.computeIfAbsent(code, GuiText::load);
	}

	private static Map<String, String> load(String code) {
		String path = "/assets/ziyuntoolbox/lang/" + code + ".json";
		try (InputStream stream = GuiText.class.getResourceAsStream(path)) {
			if (stream != null) {
				JsonObject json = GSON.fromJson(new InputStreamReader(stream, StandardCharsets.UTF_8), JsonObject.class);
				if (json != null) {
					Map<String, String> map = new HashMap<>();
					for (Map.Entry<String, JsonElement> entry : json.entrySet()) {
						if (entry.getValue().isJsonPrimitive()) {
							map.put(entry.getKey(), entry.getValue().getAsString());
						}
					}
					return map;
				}
			}
		} catch (IOException | RuntimeException e) {
			ZiYunToolbox.LOGGER.warn("Failed to read {}", path, e);
		}
		return Map.of();
	}
}

/** 设计稿坐标下的矩形命中区域。 */
final class Bounds {
	float x;
	float y;
	float width;
	float height;

	Bounds(float x, float y, float width, float height) {
		this.x = x;
		this.y = y;
		this.width = width;
		this.height = height;
	}

	Bounds set(float x, float y, float width, float height) {
		this.x = x;
		this.y = y;
		this.width = width;
		this.height = height;
		return this;
	}

	boolean contains(float px, float py) {
		return px >= x && px < x + width && py >= y && py < y + height;
	}
}

/** 滑条命中区域及轨道几何（设计稿坐标），绘制时原地复用 */
final class Slider {
	Bounds bounds;
	ToolboxContent.SettingsSlider kind;
	float trackX;
	float trackWidth;

	Slider() {
	}
}

/** 按钮/可点击区域（命中区域 + 语义），绘制时原地复用 */
final class Bar {
	Bounds bounds;
	ToolboxContent.BarKind kind;
	int value;

	Bar() {
	}
}

final class InputField {
	final String labelKey;
	final int maxLength;
	final boolean allowDot;
	final boolean allowMinus;
	final StringBuilder text = new StringBuilder();
	Bounds bounds;
	boolean focused;
	String preedit = "";

	InputField(String labelKey, int maxLength, boolean allowDot, boolean allowMinus) {
		this.labelKey = labelKey;
		this.maxLength = maxLength;
		this.allowDot = allowDot;
		this.allowMinus = allowMinus;
	}

	void setText(String value) {
		text.setLength(0);
		text.append(value);
		preedit = "";
	}
}

/**
 * 内容区状态与交互逻辑，以及内容区的绘制：
 * 卡片列表页、设置页与功能详情页（开关 / 滑条 / 输入框 / 保存按钮 / 快捷键栏 / 准星样式网格 / 描边预设与色板）。
 */
final class ToolboxContent {
	// ---- 布局常量（设计稿坐标） ----
	static final float LEFT = 264f;
	static final float RIGHT = 1382f;
	static final float TOP = 2f;
	static final float PADDING = 32f;
	static final float BOTTOM = 862f;
	static final float INNER_LEFT = LEFT + PADDING;          // 296
	static final float INNER_RIGHT = RIGHT - PADDING;        // 1350
	static final float INNER_TOP = TOP + PADDING;            // 34
	static final float INNER_BOTTOM = BOTTOM - PADDING;      // 830

	static final float TITLE_SUMMARY_GAP = 12f;
	static final float SUMMARY_DIVIDER_GAP = 24f;
	static final float DIVIDER_HEIGHT = 2f;
	static final float DIVIDER_CARDS_GAP = 24f;
	static final float CARD_GAP = 24f;
	static final float CARD_HEIGHT = 150f;
	static final int CARD_COLUMNS = 3;
	static final float CARD_PADDING = 16f;
	static final float CARD_TITLE_DESC_GAP = 12f;
	static final float CARD_DESC_LINE_GAP = 4f;
	static final float TITLE_DESC_GAP = 16f;
	static final float DESC_LINE_GAP = 6f;
	static final float CONTROL_HEIGHT = 40f;
	static final float CONTROL_GAP = 24f;
	static final int CROSSHAIR_TILE_COLUMNS = 4;
	static final float CROSSHAIR_TILE_LABEL_GAP = 8f;
	static final float INPUT_PADDING = 12f;
	static final float INPUT_LABEL_GAP = 10f;
	static final float SAVE_BUTTON_WIDTH = 120f;
	static final float SLIDER_TEXT_PADDING = 16f;

	// ---- 圆角半径（设计稿坐标，实际绘制会乘以用户设置的圆角缩放系数） ----
	static final float CARD_RADIUS = 12f;
	static final float CONTROL_RADIUS = 8f;
	static final float TILE_RADIUS = 10f;

	/** 侧边栏页签索引：收藏 / 全部 / 设置 */
	static final int FAVORITES_TAB = 0;
	static final int ALL_TAB = 1;
	static final int SETTINGS_TAB = 2;

	static final Feature[] NO_FEATURES = new Feature[0];

	static final String TOGGLE_ON_KEY = "gui.ziyuntoolbox.content.toggle.on";
	static final String TOGGLE_OFF_KEY = "gui.ziyuntoolbox.content.toggle.off";
	static final String WAITING_KEY = "gui.ziyuntoolbox.content.keybind.waiting";
	static final String SAVE_KEY = "gui.ziyuntoolbox.content.save";
	static final String[] SORT_MODE_KEYS = {
			"gui.ziyuntoolbox.content.sortMode.name",
			"gui.ziyuntoolbox.content.sortMode.type",
			"gui.ziyuntoolbox.content.sortMode.quantity"
	};

	/** 「全部」类目的卡片顺序：按实用性从高到低排列 */
	static final Feature[] ALL_FEATURES = {
			Feature.INVENTORY_SORT, Feature.ZOOM, Feature.QUICK_CONTAINERS, Feature.VIEW360,
			Feature.CUSTOM_OUTLINE, Feature.AUTO_FISHING, Feature.PING_NUMBER, Feature.EFFECT_TIMER,
			Feature.CHAT_LOCATOR_AVATAR, Feature.CUSTOM_CROSSHAIR, Feature.INVENTORY_BLUR, Feature.XP_NUMBER,
			Feature.FPS_LIMIT, Feature.ADVANCEMENT_SCALE, Feature.HIDE_ITEM_FRAMES, Feature.NO_PACK_WARNING,
			Feature.NO_EXPERIMENTAL_WARNING, Feature.NO_LOADING_SCREEN
	};

	/** 卡片右上角收藏星标的边长（设计稿坐标） */
	static final float STAR_SIZE = 22f;
	/** 星标外框到卡片上边与右边的距离（设计稿坐标），使星形视觉上与其他卡片内容对齐 */
	static final float STAR_INSET = 10f;
	/** 星标命中区域相对图标向外扩展的像素，便于点击 */
	static final float STAR_HIT_PADDING = 6f;
	/** 鼠标滚轮每格的滚动距离（设计稿坐标） */
	static final float LIST_SCROLL_STEP = 96f;

	int openCard = -1;
	/** 当前打开详情页的页签：切换页签后详情页仍归属于原页签 */
	int openTab = -1;
	BindTarget binding;

	/** 以下命中区域在每帧绘制时更新（对象原地复用），供点击判断使用 */
	Bounds[] cardBounds = new Bounds[0];
	/** 当前卡片列表对应的功能（收藏页为收藏集合，全部页为 ALL_FEATURES） */
	Feature[] visibleFeatures = NO_FEATURES;
	/** 卡片列表当前纵向滚动偏移（设计稿坐标），0 为顶部 */
	private float listScroll;

	/** 当前卡片列表的滚动偏移（供「保存界面」记录退出时的界面） */
	float listScroll() {
		return listScroll;
	}

	/** 当前打开详情页的功能标识；未打开详情页时返回 {@code null} */
	String openFeatureId() {
		Feature feature = openFeature();
		return feature != null ? feature.id : null;
	}

	/** 恢复上次退出时保存的界面（侧边栏页签、详情页与列表滚动位置），需在首次绘制前调用 */
	void restoreSavedInterface(ToolboxSidebar sidebar) {
		if (!InterfaceStateFeature.isEnabled()) return;
		int tab = InterfaceStateFeature.savedTab();
		if (tab < FAVORITES_TAB || tab > SETTINGS_TAB) return;
		sidebar.select(tab);
		if (isSettingsTab(tab)) return;
		Feature[] features = featuresForTab(tab);
		visibleFeatures = features;
		listTab = tab;
		listScroll = Math.max(0f, InterfaceStateFeature.savedScroll());
		String id = InterfaceStateFeature.savedFeature();
		if (id == null) return;
		for (int i = 0; i < features.length; i++) {
			if (features[i].id.equals(id)) {
				openDetail(tab, i);
				return;
			}
		}
	}
	/** 卡片列表视口上下边界（设计稿坐标）：列表页每帧绘制时更新，供裁剪与命中判断使用 */
	private float listTop;
	private float listBottom;
	/** 上次绘制卡片列表的页签，切换页签时滚动位置回到顶部 */
	private int listTab = -1;
	/** 上次绘制卡片列表时的最大可滚动距离（设计稿坐标），供滚轮滚动判断使用 */
	private float listMaxScroll;
	/** 准星样式网格的列 / 行边界（复用数组，避免每帧分配） */
	private float[] crosshairColX;
	private float[] crosshairRowY;
	/** 命中区域列表与池：每帧只重置计数，按需取用并原地覆盖，避免每帧 new Bounds/Bar/Slider */
	final List<Bar> bars = new ArrayList<>();
	final List<Slider> sliders = new ArrayList<>();
	private final List<Bar> barPool = new ArrayList<>();
	private final List<Slider> sliderPool = new ArrayList<>();
	private int barCount;
	private int sliderCount;
	SettingsSlider activeSlider;
	Bounds saveButtonBounds = new Bounds(0f, 0f, 0f, 0f);
	/** 自定义描边当前正在编辑的色板槽位（0 ~ 3） */
	int outlineSlot;

	final InputField fpsInput = new InputField(null, 4, false, false);
	final InputField zoomDefaultInput = new InputField("gui.ziyuntoolbox.content.input.defaultZoom", 6, true, false);
	final InputField zoomMaxInput = new InputField("gui.ziyuntoolbox.content.input.maxZoom", 6, true, false);
	final InputField xpYOffsetInput = new InputField("gui.ziyuntoolbox.content.input.xpYOffset", 4, false, true);
	final InputField[] allInputs = {fpsInput, zoomDefaultInput, zoomMaxInput, xpYOffsetInput};
	final List<InputField> activeInputs = new ArrayList<>();

	// ---- 功能枚举与判断 ----

	enum BarKind {
		MAIN_TOGGLE, FAVORITE_STAR,
		PING_AFTER_NAME_TOGGLE, CHAT_AVATAR_TOGGLE, LOCATOR_AVATAR_TOGGLE, XP_OUTLINE_TOGGLE,
		ADVANCEMENT_SCALE_MODE, SHOW_ALL_ADVANCEMENTS_TOGGLE, CROSSHAIR_STYLE, KEY_ZOOM, KEY_VIEW360,
		KEY_SORT, SORT_MODE, QUICK_MOVE_TOGGLE, KEY_QUICK_MOVE,
		CUSTOM_OUTLINE_PRESET, CUSTOM_OUTLINE_SLOT, CUSTOM_OUTLINE_SWATCH,
		CUSTOM_OUTLINE_SAVE_PALETTE, CUSTOM_OUTLINE_RESTORE_PALETTE,
		STYLE_LANGUAGE, STYLE_THEME, STYLE_SAVE_INTERFACE, AUTO_FISHING_AFK_HINT_TOGGLE
	}

	enum BindTarget {ZOOM, VIEW360, SORT, QUICK_MOVE}

	/** 可拖动的滑条：设置页外观参数（不透明度 / 圆角大小）与自定义描边参数 / RGB 通道 */
	enum SettingsSlider {
		OPACITY, RADIUS,
		OUTLINE_WIDTH, OUTLINE_OPACITY, OUTLINE_SPEED,
		OUTLINE_RED, OUTLINE_GREEN, OUTLINE_BLUE
	}

	enum Feature {
		INVENTORY_BLUR("inventoryBlur"),
		PING_NUMBER("pingNumber"),
		CHAT_LOCATOR_AVATAR("chatLocatorAvatar"),
		XP_NUMBER("xpNumber"),
		EFFECT_TIMER("effectTimer"),
		ADVANCEMENT_SCALE("advancementScale"),
		ZOOM("zoom"),
		HIDE_ITEM_FRAMES("hideItemFrames"),
		VIEW360("view360"),
		CUSTOM_OUTLINE("customOutline"),
		CUSTOM_CROSSHAIR("customCrosshair"),
		QUICK_CONTAINERS("quickContainers"),
		AUTO_FISHING("autoFishing"),
		INVENTORY_SORT("inventorySort"),
		FPS_LIMIT("fpsLimit"),
		NO_PACK_WARNING("noPackWarning"),
		NO_EXPERIMENTAL_WARNING("noExperimentalWarning"),
		NO_LOADING_SCREEN("noLoadingScreen");

		/** 翻译键中使用的功能标识，同时作为收藏列表的存储键 */
		final String id;
		/** 预拼接的翻译键，避免每帧绘制时重复拼接字符串 */
		final String titleKey;
		final String descriptionKey;
		final String detailKey;

		Feature(String id) {
			this.id = id;
			this.titleKey = "gui.ziyuntoolbox.card." + id + ".title";
			this.descriptionKey = "gui.ziyuntoolbox.card." + id + ".description";
			this.detailKey = "gui.ziyuntoolbox.card." + id + ".detail";
		}

		/** 按存储键查找功能，未找到时返回 {@code null} */
		static Feature byId(String id) {
			for (Feature feature : values()) {
				if (feature.id.equals(id)) return feature;
			}
			return null;
		}

		String titleKey() {
			return titleKey;
		}

		String descriptionKey() {
			return descriptionKey;
		}

		String detailKey() {
			return detailKey;
		}
	}

	// ---- 静态工具 ----

	/** 不透明度设置以百分比整数表示（25 ~ 100） */
	static int opacityPercent() {
		return Math.round(UiStyleFeature.opacity() * 100f);
	}

	/** 圆角大小设置的四舍五入显示值（0 ~ 40） */
	static int radiusValue() {
		return Math.round(UiStyleFeature.cornerRadius());
	}

	static boolean isEnabled(Feature feature) {
		return switch (feature) {
			case INVENTORY_BLUR -> ToggleFeature.INVENTORY_BLUR.isEnabled();
			case PING_NUMBER -> PingNumberFeature.isEnabled();
			case CHAT_LOCATOR_AVATAR -> ChatLocatorAvatarFeature.isEnabled();
			case XP_NUMBER -> XpNumberFeature.isEnabled();
			case EFFECT_TIMER -> ToggleFeature.EFFECT_TIMER.isEnabled();
			case ADVANCEMENT_SCALE -> AdvancementScaleFeature.isEnabled();
			case ZOOM -> ZoomFeature.isEnabled();
			case HIDE_ITEM_FRAMES -> ToggleFeature.HIDE_ITEM_FRAMES.isEnabled();
			case VIEW360 -> View360Feature.isEnabled();
			case CUSTOM_OUTLINE -> CustomOutlineFeature.isEnabled();
			case CUSTOM_CROSSHAIR -> CustomCrosshairFeature.isEnabled();
			case QUICK_CONTAINERS -> QuickContainersFeature.isEnabled();
			case AUTO_FISHING -> AutoFishingFeature.isEnabled();
			case INVENTORY_SORT -> InventorySortFeature.isEnabled();
			case FPS_LIMIT -> FpsLimitFeature.isEnabled();
			case NO_PACK_WARNING -> ToggleFeature.NO_PACK_WARNING.isEnabled();
			case NO_EXPERIMENTAL_WARNING -> ToggleFeature.NO_EXPERIMENTAL_WARNING.isEnabled();
			case NO_LOADING_SCREEN -> ToggleFeature.NO_LOADING_SCREEN.isEnabled();
		};
	}

	static void setEnabled(Feature feature, boolean enabled) {
		switch (feature) {
			case INVENTORY_BLUR -> ToggleFeature.INVENTORY_BLUR.setEnabled(enabled);
			case PING_NUMBER -> PingNumberFeature.setEnabled(enabled);
			case CHAT_LOCATOR_AVATAR -> {
				ChatLocatorAvatarFeature.setChatEnabled(enabled);
				ChatLocatorAvatarFeature.setLocatorEnabled(enabled);
			}
			case XP_NUMBER -> XpNumberFeature.setEnabled(enabled);
			case EFFECT_TIMER -> ToggleFeature.EFFECT_TIMER.setEnabled(enabled);
			case ADVANCEMENT_SCALE -> AdvancementScaleFeature.setEnabled(enabled);
			case ZOOM -> ZoomFeature.setEnabled(enabled);
			case HIDE_ITEM_FRAMES -> ToggleFeature.HIDE_ITEM_FRAMES.setEnabled(enabled);
			case VIEW360 -> View360Feature.setEnabled(enabled);
			case CUSTOM_OUTLINE -> CustomOutlineFeature.setEnabled(enabled);
			case CUSTOM_CROSSHAIR -> CustomCrosshairFeature.setEnabled(enabled);
			case QUICK_CONTAINERS -> QuickContainersFeature.setEnabled(enabled);
			case AUTO_FISHING -> AutoFishingFeature.setEnabled(enabled);
			case INVENTORY_SORT -> InventorySortFeature.setEnabled(enabled);
			case FPS_LIMIT -> FpsLimitFeature.setEnabled(enabled);
			case NO_PACK_WARNING -> ToggleFeature.NO_PACK_WARNING.setEnabled(enabled);
			case NO_EXPERIMENTAL_WARNING -> ToggleFeature.NO_EXPERIMENTAL_WARNING.setEnabled(enabled);
			case NO_LOADING_SCREEN -> ToggleFeature.NO_LOADING_SCREEN.setEnabled(enabled);
		}
	}

	/** 倍率转成输入框文字：整数不带小数点 */
	static String formatNumber(double value) {
		if (value == Math.rint(value) && Math.abs(value) < 1e15) return Long.toString((long) value);
		return Double.toString(value);
	}

	static double parsePositiveDouble(String text, double fallback) {
		try {
			double value = Double.parseDouble(text);
			return Double.isFinite(value) && value > 0 ? value : fallback;
		} catch (NumberFormatException e) {
			return fallback;
		}
	}

	/** 快捷键当前按键的显示名称；键位名非法或未绑定时回退为「?」 */
	static String keyDisplayName(String name) {
		if (name == null || name.isBlank()) return "?";
		try {
			return InputConstants.getKey(name).getDisplayName().getString();
		} catch (RuntimeException e) {
			return "?";
		}
	}

	private static Integer parseIntOrNull(String text) {
		try {
			return Integer.parseInt(text);
		} catch (NumberFormatException e) {
			return null;
		}
	}

	// ---- 状态与交互 ----

	boolean isDetailOpen() {
		return openCard >= 0;
	}

	/** 是否处于设置页（侧边栏最后一项） */
	boolean isSettingsTab(int tab) {
		return tab == SETTINGS_TAB;
	}

	InputField focusedInput() {
		for (InputField field : activeInputs) if (field.focused) return field;
		return null;
	}

	boolean isInputFocused() {
		return focusedInput() != null;
	}

	/** 清空每帧的命中区域列表（对象留在池中复用） */
	private void resetHitRegions() {
		barCount = 0;
		sliderCount = 0;
		bars.clear();
		sliders.clear();
		activeSlider = null;
		saveButtonBounds.set(0f, 0f, 0f, 0f);
	}

	private Bar addBar(float x, float y, float width, float height, BarKind kind) {
		return addBar(x, y, width, height, kind, 0);
	}

	/** 登记卡片收藏星标的命中区域（kind 为 FAVORITE_STAR，value 为 ALL_FEATURES 中的索引） */
	private Bar addStarHit(float sx, float sy, int featureIndex) {
		return addBar(sx - STAR_HIT_PADDING, sy - STAR_HIT_PADDING, STAR_SIZE + STAR_HIT_PADDING * 2f,
				STAR_SIZE + STAR_HIT_PADDING * 2f, BarKind.FAVORITE_STAR, featureIndex);
	}

	private Bar addBar(float x, float y, float width, float height, BarKind kind, int value) {
		Bar bar;
		if (barCount < barPool.size()) {
			bar = barPool.get(barCount);
		} else {
			bar = new Bar();
			bar.bounds = new Bounds(0f, 0f, 0f, 0f);
			barPool.add(bar);
		}
		barCount++;
		bar.bounds.set(x, y, width, height);
		bar.kind = kind;
		bar.value = value;
		bars.add(bar);
		return bar;
	}

	private Slider addSlider(float x, float y, float width, float height, SettingsSlider kind, float trackX, float trackWidth) {
		Slider slider;
		if (sliderCount < sliderPool.size()) {
			slider = sliderPool.get(sliderCount);
		} else {
			slider = new Slider();
			slider.bounds = new Bounds(0f, 0f, 0f, 0f);
			sliderPool.add(slider);
		}
		sliderCount++;
		slider.bounds.set(x, y, width, height);
		slider.kind = kind;
		slider.trackX = trackX;
		slider.trackWidth = trackWidth;
		sliders.add(slider);
		return slider;
	}

	/** 当前打开的详情页对应的功能；未打开时返回 {@code null} */
	private Feature openFeature() {
		return openCard >= 0 && openTab >= 0 && openCard < visibleFeatures.length ? visibleFeatures[openCard] : null;
	}

	/** 退出详情页回到卡片列表（同时取消输入框焦点与改键状态） */
	void closeDetail() {
		clearInputFocus();
		binding = null;
		openCard = -1;
		openTab = -1;
		resetHitRegions();
		activeInputs.clear();
	}

	/** 取消所有输入框焦点并丢弃未保存的修改 */
	void clearInputFocus() {
		for (InputField field : allInputs) {
			field.focused = false;
			field.preedit = "";
		}
		Feature feature = openFeature();
		if (feature != null) {
			resetInputTexts(feature);
		}
	}

	/** 列表页点击：打开卡片详情页，并把输入框内容初始化为功能当前保存的数值 */
	void openDetail(int tab, int index) {
		openTab = tab;
		openCard = index;
		binding = null;
		for (InputField field : allInputs) {
			field.focused = false;
			field.preedit = "";
		}
		if (index >= 0 && index < visibleFeatures.length) {
			resetInputTexts(visibleFeatures[index]);
		}
	}

	/** 当前页签要显示的卡片列表：收藏页为收藏集合，全部页为 ALL_FEATURES，设置页为空 */
	private Feature[] featuresForTab(int tab) {
		if (isSettingsTab(tab)) return NO_FEATURES;
		if (tab == ALL_TAB) return ALL_FEATURES;
		Set<String> favoriteIds = FavoriteFeature.ids();
		Feature[] result = new Feature[favoriteIds.size()];
		int count = 0;
		for (Feature feature : ALL_FEATURES) {
			if (favoriteIds.contains(feature.id)) result[count++] = feature;
		}
		if (count == result.length) return result;
		Feature[] trimmed = new Feature[count];
		System.arraycopy(result, 0, trimmed, 0, count);
		return trimmed;
	}

	/** 内容区点击：返回是否已处理 */
	boolean click(int tab, float designX, float designY) {
		boolean settings = isSettingsTab(tab);
		if (openCard >= 0 && binding != null) {
			binding = null;
			return true;
		}
		if (settings || openCard >= 0) {
			activeSlider = null;
			for (Slider slider : sliders) {
				if (slider.bounds.contains(designX, designY)) {
					activeSlider = slider.kind;
					applySlider(slider, designX);
					return true;
				}
			}
		}
		if (openCard >= 0 || settings) {
			for (Bar bar : bars) {
				if (bar.bounds.contains(designX, designY)) {
					handleBar(bar);
					return true;
				}
			}
			if (openCard >= 0) {
				if (saveButtonBounds.contains(designX, designY)) {
					saveInputs();
					return true;
				}
			}
			for (InputField field : activeInputs) {
				Bounds b = field.bounds;
				if (b != null && b.contains(designX, designY)) {
					focusInput(field);
					return true;
				}
			}
			clearInputFocus();
			return openCard >= 0;
		}
		// 卡片列表：只响应视口范围内的点击（滚出视口的卡片不触发）
		if (designY < listTop || designY >= listBottom) return false;
		// 星标命中区域只登记在视口内可见的卡片上，且优先于卡片点击
		for (Bar bar : bars) {
			if (bar.kind == BarKind.FAVORITE_STAR && bar.bounds.contains(designX, designY)) {
				handleBar(bar);
				return true;
			}
		}
		// 卡片主体：与卡片自身的命中区域一致（已裁剪到视口内）
		for (int i = 0; i < cardBounds.length; i++) {
			if (cardBounds[i].contains(designX, designY)) {
				openDetail(tab, i);
				return true;
			}
		}
		return false;
	}

	/**
	 * 鼠标滚轮滚动卡片列表：鼠标位于内容区内且当前显示的是卡片列表页时，按滚轮方向上下滚动。
	 * 返回是否已处理（在列表页内容区内即使已滚到边界也吞掉事件）。
	 */
	boolean scrollList(float designX, float designY, float wheel) {
		if (wheel == 0f || !(listBottom > listTop)) return false;
		if (designX < LEFT || designX > RIGHT || designY < TOP || designY > BOTTOM) return false;
		if (listMaxScroll > 0f) {
			float next = listScroll - wheel * LIST_SCROLL_STEP;
			if (next < 0f) next = 0f;
			if (next > listMaxScroll) next = listMaxScroll;
			listScroll = next;
		}
		return true;
	}

	/** 按住滑条拖动时更新设置值 */
	void dragSlider(float designX) {
		SettingsSlider kind = activeSlider;
		if (kind == null) return;
		Slider slider = null;
		for (Slider s : sliders) {
			if (s.kind == kind) {
				slider = s;
				break;
			}
		}
		if (slider == null) return;
		applySlider(slider, designX);
	}

	void endSliderDrag() {
		activeSlider = null;
	}

	private void applySlider(Slider slider, float designX) {
		float fraction = Math.max(0f, Math.min(1f, (designX - slider.trackX) / slider.trackWidth));
		switch (slider.kind) {
			case OPACITY -> UiStyleFeature.setOpacity(
					UiStyleFeature.MIN_OPACITY + fraction * (UiStyleFeature.MAX_OPACITY - UiStyleFeature.MIN_OPACITY)
			);
			case RADIUS -> UiStyleFeature.setCornerRadius(fraction * UiStyleFeature.MAX_RADIUS);
			case OUTLINE_WIDTH -> CustomOutlineFeature.setWidth(
					CustomOutlineFeature.MIN_WIDTH + fraction * (CustomOutlineFeature.MAX_WIDTH - CustomOutlineFeature.MIN_WIDTH)
			);
			case OUTLINE_OPACITY -> CustomOutlineFeature.setOpacity(
					CustomOutlineFeature.MIN_OPACITY + fraction * (CustomOutlineFeature.MAX_OPACITY - CustomOutlineFeature.MIN_OPACITY)
			);
			case OUTLINE_SPEED -> CustomOutlineFeature.setRainbowSpeed(
					CustomOutlineFeature.MIN_SPEED + fraction * (CustomOutlineFeature.MAX_SPEED - CustomOutlineFeature.MIN_SPEED)
			);
			case OUTLINE_RED -> CustomOutlineFeature.setPaletteChannel(outlineSlot, 0, Math.round(fraction * 255f));
			case OUTLINE_GREEN -> CustomOutlineFeature.setPaletteChannel(outlineSlot, 1, Math.round(fraction * 255f));
			case OUTLINE_BLUE -> CustomOutlineFeature.setPaletteChannel(outlineSlot, 2, Math.round(fraction * 255f));
		}
	}

	private void handleBar(Bar bar) {
		switch (bar.kind) {
			case STYLE_LANGUAGE -> {
				LanguageFeature.toggle();
				return;
			}
			case STYLE_THEME -> {
				ThemeFeature.toggle();
				return;
			}
			case STYLE_SAVE_INTERFACE -> {
				InterfaceStateFeature.toggle();
				return;
			}
			case FAVORITE_STAR -> {
				Feature target = bar.value >= 0 && bar.value < ALL_FEATURES.length ? ALL_FEATURES[bar.value] : null;
				if (target != null) {
					FavoriteFeature.toggle(target.id);
				}
				return;
			}
			default -> {
			}
		}
		Feature feature = openFeature();
		if (feature == null) return;
		switch (bar.kind) {
			case MAIN_TOGGLE -> setEnabled(feature, !isEnabled(feature));
			case PING_AFTER_NAME_TOGGLE -> PingNumberFeature.setShowAfterName(!PingNumberFeature.showAfterName());
			case CHAT_AVATAR_TOGGLE -> ChatLocatorAvatarFeature.setChatEnabled(!ChatLocatorAvatarFeature.isChatEnabled());
			case LOCATOR_AVATAR_TOGGLE -> ChatLocatorAvatarFeature.setLocatorEnabled(!ChatLocatorAvatarFeature.isLocatorEnabled());
			case XP_OUTLINE_TOGGLE -> XpNumberFeature.setOutline(!XpNumberFeature.isOutline());
			case ADVANCEMENT_SCALE_MODE -> AdvancementScaleFeature.cycleScale();
			case SHOW_ALL_ADVANCEMENTS_TOGGLE -> {
				ToggleFeature.SHOW_ALL_ADVANCEMENTS.setEnabled(!ToggleFeature.SHOW_ALL_ADVANCEMENTS.isEnabled());
				AdvancementVisibilitySync.resyncSingleplayer();
			}
			case CROSSHAIR_STYLE -> CustomCrosshairFeature.setStyle(bar.value);
			case CUSTOM_OUTLINE_PRESET -> CustomOutlineFeature.cyclePreset();
			case CUSTOM_OUTLINE_SLOT -> outlineSlot = bar.value;
			case CUSTOM_OUTLINE_SWATCH -> {
				if (bar.value >= 0 && bar.value < CustomOutlineFeature.SWATCH_COLORS.length) {
					CustomOutlineFeature.setPaletteColor(outlineSlot, CustomOutlineFeature.SWATCH_COLORS[bar.value]);
				}
			}
			case CUSTOM_OUTLINE_SAVE_PALETTE -> CustomOutlineFeature.savePalette();
			case CUSTOM_OUTLINE_RESTORE_PALETTE -> CustomOutlineFeature.restoreDefaultPalette();
			case QUICK_MOVE_TOGGLE -> InventorySortFeature.setQuickMoveEnabled(!InventorySortFeature.isQuickMoveEnabled());
			case SORT_MODE -> InventorySortFeature.setSortMode(InventorySortFeature.sortMode() + 1);
			case KEY_ZOOM -> startBinding(BindTarget.ZOOM);
			case KEY_VIEW360 -> startBinding(BindTarget.VIEW360);
			case KEY_SORT -> startBinding(BindTarget.SORT);
			case KEY_QUICK_MOVE -> startBinding(BindTarget.QUICK_MOVE);
			case AUTO_FISHING_AFK_HINT_TOGGLE -> AutoFishingFeature.setAfkHint(!AutoFishingFeature.isAfkHint());
			default -> {
			}
		}
	}

	void startBinding(BindTarget target) {
		clearInputFocus();
		binding = target;
	}

	private void focusInput(InputField field) {
		for (InputField other : activeInputs) {
			if (other != field) {
				other.focused = false;
				other.preedit = "";
			}
		}
		field.focused = true;
		field.preedit = "";
		binding = null;
	}

	/** 点击保存：把输入框内容写入配置并立即生效；非法内容保持原值，随后恢复显示已保存的数值 */
	void saveInputs() {
		Feature feature = openFeature();
		if (feature == null) return;
		switch (feature) {
			case FPS_LIMIT -> {
				String text = fpsInput.text.toString();
				Integer value = text.isEmpty() ? null : parseIntOrNull(text);
				if (value != null && value > 0) FpsLimitFeature.setMaxFps(value);
			}
			case ZOOM -> {
				double max = parsePositiveDouble(zoomMaxInput.text.toString(), ZoomFeature.maxZoom());
				double def = parsePositiveDouble(zoomDefaultInput.text.toString(), ZoomFeature.defaultZoom());
				ZoomFeature.setZoom(def, max);
			}
			case XP_NUMBER -> {
				String text = xpYOffsetInput.text.toString();
				Integer value = text.isEmpty() ? null : parseIntOrNull(text);
				if (value != null) XpNumberFeature.setYOffset(value);
			}
			default -> {
			}
		}
		resetInputTexts(feature);
		for (InputField field : allInputs) field.preedit = "";
	}

	void resetInputTexts(Feature feature) {
		switch (feature) {
			case FPS_LIMIT -> fpsInput.setText(Integer.toString(FpsLimitFeature.maxFps()));
			case ZOOM -> {
				zoomDefaultInput.setText(formatNumber(ZoomFeature.defaultZoom()));
				zoomMaxInput.setText(formatNumber(ZoomFeature.maxZoom()));
			}
			case XP_NUMBER -> xpYOffsetInput.setText(Integer.toString(XpNumberFeature.yOffset()));
			default -> {
			}
		}
	}

	boolean isDirty(Feature feature) {
		return switch (feature) {
			case FPS_LIMIT -> !fpsInput.text.toString().equals(Integer.toString(FpsLimitFeature.maxFps()));
			case ZOOM -> !zoomDefaultInput.text.toString().equals(formatNumber(ZoomFeature.defaultZoom()))
					|| !zoomMaxInput.text.toString().equals(formatNumber(ZoomFeature.maxZoom()));
			case XP_NUMBER -> !xpYOffsetInput.text.toString().equals(Integer.toString(XpNumberFeature.yOffset()));
			default -> false;
		};
	}

	void setPreeditText(String text) {
		InputField field = focusedInput();
		if (field != null) field.preedit = text == null ? "" : text;
	}

	/** 键盘处理：改键等待时录制新按键；输入框聚焦时退格删除最后一位；返回是否已处理 */
	boolean keyPressed(KeyEvent event) {
		if (openCard >= 0 && binding != null) {
			if (event.repeat()) return true;
			if (event.key() == InputConstants.KEY_ESCAPE) {
				binding = null;
				return true;
			}
			String name = InputConstants.getKey(event).getName();
			switch (binding) {
				case ZOOM -> ZoomFeature.setKey(name);
				case VIEW360 -> View360Feature.setKey(name);
				case SORT -> InventorySortFeature.setKey(name);
				case QUICK_MOVE -> InventorySortFeature.setQuickMoveKey(name);
			}
			binding = null;
			return true;
		}
		InputField field = focusedInput();
		if (field == null) return false;
		if (event.key() == InputConstants.KEY_BACKSPACE) {
			if (!field.text.isEmpty()) field.text.deleteCharAt(field.text.length() - 1);
			return true;
		}
		return false;
	}

	/** 字符输入：输入框聚焦时只接受数字（倍率输入框还接受一个小数点，偏移输入框可在开头输入负号） */
	boolean charTyped(CharacterEvent event) {
		InputField field = focusedInput();
		if (field == null) return false;
		int codepoint = event.codepoint();
		if (codepoint >= '０' && codepoint <= '９') {
			codepoint = '0' + (codepoint - '０');
		} else if (codepoint == '．' || codepoint == '。') {
			codepoint = '.';
		} else if (codepoint == '－' || codepoint == '−' || codepoint == '—') {
			codepoint = '-';
		}
		char c = (char) codepoint;
		if (field.allowDot && c == '.' && field.text.indexOf(".") < 0 && field.text.length() < field.maxLength) {
			field.text.append('.');
		} else if (field.allowMinus && c == '-' && field.text.isEmpty() && field.text.length() < field.maxLength) {
			field.text.append('-');
		} else if (c >= '0' && c <= '9' && field.text.length() < field.maxLength) {
			field.text.append(c);
		}
		return true;
	}

	// ==================== 绘制 ====================

	/** 标题字号（逻辑像素）：基准字号乘以标题放大倍数 */
	private static int headingPx(ToolboxCanvas c) {
		return Math.max(6, Math.round(c.fontPx() * ToolboxImGuiService.HEADING_FONT_SCALE));
	}

	/** 标题行高（设计稿坐标），用于标题下方内容的排版 */
	private static float headingLineH(ToolboxCanvas c) {
		return headingPx(c) / c.sy;
	}

	/** 绘制标题文字：优先使用单独烘焙的标题字体，不可用时用基准字体按放大字号近似 */
	private static void textHeading(ToolboxCanvas c, float x, float y, int color, String label) {
		ImFont font = ToolboxImGuiService.headingFont();
		boolean scaled = font != null && font.isLoaded();
		c.dl.addText(scaled ? font : c.font, headingPx(c), c.px(x), c.py(y), c.col(color), label);
	}

	/** 内容区绘制入口：按页签与详情页状态分派到列表页 / 详情页 / 设置页。 */
	void drawContent(ToolboxCanvas c, int tab, String title, float mx, float my, boolean hover) {
		if (isSettingsTab(tab)) {
			visibleFeatures = NO_FEATURES;
			clearListViewport();
			drawSettings(c, title, mx, my, hover);
			return;
		}
		Feature[] features = featuresForTab(tab);
		visibleFeatures = features;
		if (openCard >= 0 && openCard < features.length) {
			clearListViewport();
			drawDetail(c, features[openCard], mx, my, hover);
			return;
		}
		drawList(c, features, title, tab, mx, my, hover);
	}

	/** 重置卡片列表视口（离开列表页或列表为空时），避免滚轮滚动到不可见的内容 */
	private void clearListViewport() {
		listTop = 0f;
		listBottom = 0f;
		listMaxScroll = 0f;
	}

	private void drawList(ToolboxCanvas c, Feature[] features, String title, int tab, float mx, float my, boolean hover) {
		ToolboxArt.Palette t = c.palette;
		resetHitRegions();
		if (tab != listTab) {
			// 切换类目后回到顶部
			listTab = tab;
			listScroll = 0f;
		}
		textHeading(c, INNER_LEFT, INNER_TOP, t.textPrimary(), title);
		if (features.length == 0) {
			cardBounds = new Bounds[0];
			clearListViewport();
			if (tab == FAVORITES_TAB) {
				float emptyY = INNER_TOP + headingLineH(c) + TITLE_SUMMARY_GAP;
				c.text(INNER_LEFT, emptyY, t.textMuted(), GuiText.str("gui.ziyuntoolbox.content.favorites.empty"));
			}
			return;
		}
		int enabledCount = 0;
		for (Feature feature : features) if (isEnabled(feature)) enabledCount++;
		float summaryY = INNER_TOP + headingLineH(c) + TITLE_SUMMARY_GAP;
		String summary = GuiText.str("gui.ziyuntoolbox.content.summary", features.length, enabledCount);
		c.text(INNER_LEFT, summaryY, t.textMuted(), summary);
		float dividerY = summaryY + c.lineH() + SUMMARY_DIVIDER_GAP;
		c.fill(INNER_LEFT, dividerY, INNER_RIGHT, dividerY + DIVIDER_HEIGHT, t.contentDivider());
		float gridTop = dividerY + DIVIDER_HEIGHT + DIVIDER_CARDS_GAP;
		int rows = (features.length + CARD_COLUMNS - 1) / CARD_COLUMNS;
		float contentHeight = rows * CARD_HEIGHT + (rows - 1) * CARD_GAP;
		float viewportHeight = INNER_BOTTOM - gridTop;
		listTop = gridTop;
		listBottom = INNER_BOTTOM;
		listMaxScroll = Math.max(0f, contentHeight - viewportHeight);
		if (listScroll > listMaxScroll) listScroll = listMaxScroll;
		if (listScroll < 0f) listScroll = 0f;
		drawCards(c, features, gridTop, mx, my, hover);
		drawScrollbar(c, viewportHeight);
	}

	private void drawCards(ToolboxCanvas c, Feature[] features, float gridTop, float mx, float my, boolean hover) {
		ToolboxArt.Palette t = c.palette;
		float gridWidth = INNER_RIGHT - INNER_LEFT;
		float cardWidth = (int) ((gridWidth - CARD_GAP * (CARD_COLUMNS - 1)) / CARD_COLUMNS);
		if (cardBounds.length != features.length) {
			cardBounds = new Bounds[features.length];
			for (int i = 0; i < features.length; i++) cardBounds[i] = new Bounds(0f, 0f, 0f, 0f);
		}
		ImDrawList dl = c.dl;
		// 裁剪到列表视口：滚出视口的部分不可见，也不参与悬停与点击
		float clipPad = 2f;
		dl.pushClipRect(c.px(INNER_LEFT - clipPad), c.py(listTop - clipPad), c.px(INNER_RIGHT + clipPad), c.py(listBottom + clipPad));
		for (int i = 0; i < features.length; i++) {
			float x = INNER_LEFT + (i % CARD_COLUMNS) * (cardWidth + CARD_GAP);
			float y = gridTop + (i / CARD_COLUMNS) * (CARD_HEIGHT + CARD_GAP) - listScroll;
			if (y + CARD_HEIGHT <= listTop || y >= listBottom) {
				cardBounds[i].set(0f, 0f, 0f, 0f);
				continue;
			}
			Bounds bounds = cardBounds[i].set(x, y, cardWidth, CARD_HEIGHT);
			boolean hovered = hover && my >= listTop && my < listBottom && bounds.contains(mx, my);
			boolean enabled = isEnabled(features[i]);
			boolean highlighted = hovered || enabled;
			c.round(
					x, y, cardWidth, CARD_HEIGHT, CARD_RADIUS,
					highlighted ? t.cardHoverBackground() : t.cardBackground(),
					hovered ? 0xFFFFFFFF : (enabled ? t.accent() : t.cardBorder()),
					c.opacity, 1f
			);
			drawCardContent(c, features[i], x, y, cardWidth, t);
			drawFavoriteStar(c, features[i], x, y, cardWidth, mx, my, hover);
		}
		dl.popClipRect();
	}

	private void drawCardContent(ToolboxCanvas c, Feature feature, float x, float y, float cardWidth, ToolboxArt.Palette t) {
		float contentX = x + CARD_PADDING;
		float contentY = y + CARD_PADDING;
		textHeading(c, contentX, contentY, t.textPrimary(), GuiText.str(feature.titleKey()));
		float dy = contentY + headingLineH(c) + CARD_TITLE_DESC_GAP;
		float maxDescWidth = (cardWidth - 2f * CARD_PADDING) * c.sx;
		for (String line : c.wrapText(GuiText.str(feature.descriptionKey()), maxDescWidth)) {
			c.text(contentX, dy, t.textMuted(), line);
			dy += c.lineH() + CARD_DESC_LINE_GAP;
		}
	}

	/** 卡片右上角的收藏星标：未收藏只描边，已收藏填充并描边同一颜色；点击切换收藏 */
	private void drawFavoriteStar(ToolboxCanvas c, Feature feature, float cardX, float cardY, float cardWidth,
			float mx, float my, boolean hover) {
		ToolboxArt.Palette t = c.palette;
		float sx = cardX + cardWidth - STAR_INSET - STAR_SIZE;
		float sy = cardY + STAR_INSET;
		// 星标整体滚出视口时不登记命中区域，避免点击被裁剪掉的图标
		if (sy + STAR_SIZE <= listTop || sy >= listBottom) return;
		int index = 0;
		for (int i = 0; i < ALL_FEATURES.length; i++) {
			if (ALL_FEATURES[i] == feature) {
				index = i;
				break;
			}
		}
		Bounds hit = addStarHit(sx, sy, index).bounds;
		boolean hovered = hover && my >= listTop && my < listBottom && hit.contains(mx, my);
		boolean active = FavoriteFeature.isFavorite(feature.id);
		int color = hovered ? t.starColorHover() : t.starColor();
		c.star(sx, sy, STAR_SIZE, active, color, c.opacity);
	}

	/** 卡片列表可滚动时，在内容区右侧绘制细长的滚动条指示当前位置 */
	private void drawScrollbar(ToolboxCanvas c, float viewportHeight) {
		if (listMaxScroll <= 0f || viewportHeight <= 0f) return;
		ToolboxArt.Palette t = c.palette;
		float width = 4f;
		float thumbHeight = Math.max(32f, viewportHeight * viewportHeight / (viewportHeight + listMaxScroll));
		float travel = Math.max(0f, viewportHeight - thumbHeight);
		float y = listTop + listScroll / listMaxScroll * travel;
		c.round(RIGHT - 18f, y, width, thumbHeight, width * 0.5f, t.accent(), 0, c.opacity, 1f);
	}

	private void drawDetail(ToolboxCanvas c, Feature feature, float mx, float my, boolean hover) {
		ToolboxArt.Palette t = c.palette;
		textHeading(c, INNER_LEFT, INNER_TOP, t.textPrimary(), GuiText.str(feature.titleKey()));
		float y = INNER_TOP + headingLineH(c) + TITLE_DESC_GAP;
		float maxDescWidth = (INNER_RIGHT - INNER_LEFT) * c.sx;
		for (String line : c.wrapText(GuiText.str(feature.detailKey()), maxDescWidth)) {
			c.text(INNER_LEFT, y, t.textMuted(), line);
			y += c.lineH() + DESC_LINE_GAP;
		}
		float dividerY = y - DESC_LINE_GAP + SUMMARY_DIVIDER_GAP;
		c.fill(INNER_LEFT, dividerY, INNER_RIGHT, dividerY + DIVIDER_HEIGHT, t.contentDivider());
		float rowTop = dividerY + DIVIDER_HEIGHT + DIVIDER_CARDS_GAP;
		float controlWidth = (int) ((INNER_RIGHT - INNER_LEFT - CONTROL_GAP) / 2f);
		float leftX = INNER_LEFT;
		float rightX = leftX + controlWidth + CONTROL_GAP;
		float rowStep = CONTROL_HEIGHT + CONTROL_GAP;
		float rightInputWidth = controlWidth - SAVE_BUTTON_WIDTH - CONTROL_GAP;

		resetHitRegions();
		activeInputs.clear();

		switch (feature) {
			case FPS_LIMIT -> {
				addMainToggle(c, feature, leftX, rowTop, controlWidth, mx, my, hover);
				drawInputBar(c, fpsInput, rightX, rowTop, rightInputWidth, isDirty(feature), mx, my, hover);
			}
			case ZOOM -> {
				addMainToggle(c, feature, leftX, rowTop, controlWidth, mx, my, hover);
				addKeyBar(
						c, rightX, rowTop, controlWidth, "gui.ziyuntoolbox.content.keybind.zoom",
						ZoomFeature.keyName(), BindTarget.ZOOM, BarKind.KEY_ZOOM, mx, my, hover
				);
				float row2 = rowTop + rowStep;
				addInput(c, zoomDefaultInput, leftX, row2, controlWidth);
				drawInputBar(c, zoomMaxInput, rightX, row2, rightInputWidth, isDirty(feature), mx, my, hover);
			}
			case PING_NUMBER -> {
				addMainToggle(c, feature, leftX, rowTop, controlWidth, mx, my, hover);
				addNamedToggle(
						c, rightX, rowTop, controlWidth, PingNumberFeature.showAfterName(),
						"gui.ziyuntoolbox.content.pingNumber.showAfterName", BarKind.PING_AFTER_NAME_TOGGLE,
						mx, my, hover
				);
			}
			case CHAT_LOCATOR_AVATAR -> {
				addNamedToggle(
						c, leftX, rowTop, controlWidth, ChatLocatorAvatarFeature.isChatEnabled(),
						"gui.ziyuntoolbox.content.chatLocatorAvatar.chat", BarKind.CHAT_AVATAR_TOGGLE,
						mx, my, hover
				);
				addNamedToggle(
						c, rightX, rowTop, controlWidth, ChatLocatorAvatarFeature.isLocatorEnabled(),
						"gui.ziyuntoolbox.content.chatLocatorAvatar.locator", BarKind.LOCATOR_AVATAR_TOGGLE,
						mx, my, hover
				);
			}
			case XP_NUMBER -> {
				addMainToggle(c, feature, leftX, rowTop, controlWidth, mx, my, hover);
				addNamedToggle(
						c, rightX, rowTop, controlWidth, XpNumberFeature.isOutline(),
						"gui.ziyuntoolbox.content.xpNumber.outline", BarKind.XP_OUTLINE_TOGGLE,
						mx, my, hover
				);
				float row2 = rowTop + rowStep;
				float fullInputWidth = (INNER_RIGHT - INNER_LEFT) - SAVE_BUTTON_WIDTH - CONTROL_GAP;
				drawInputBar(c, xpYOffsetInput, leftX, row2, fullInputWidth, isDirty(feature), mx, my, hover);
			}
			case ADVANCEMENT_SCALE -> {
				addMainToggle(c, feature, leftX, rowTop, controlWidth, mx, my, hover);
				String scaleText = GuiText.str(
						"gui.ziyuntoolbox.content.advancementScale", AdvancementScaleFeature.selectedScaleLabel()
				);
				addBar(rightX, rowTop, controlWidth, CONTROL_HEIGHT, BarKind.ADVANCEMENT_SCALE_MODE);
				drawBar(c, rightX, rowTop, controlWidth, scaleText, false, mx, my, hover);
				float row2 = rowTop + rowStep;
				addNamedToggle(
						c, leftX, row2, controlWidth, ToggleFeature.SHOW_ALL_ADVANCEMENTS.isEnabled(),
						"gui.ziyuntoolbox.content.showAllAdvancements.toggle", BarKind.SHOW_ALL_ADVANCEMENTS_TOGGLE,
						mx, my, hover
				);
			}
			case VIEW360 -> {
				addMainToggle(c, feature, leftX, rowTop, controlWidth, mx, my, hover);
				addKeyBar(
						c, rightX, rowTop, controlWidth, "gui.ziyuntoolbox.content.keybind.view360",
						View360Feature.keyName(), BindTarget.VIEW360, BarKind.KEY_VIEW360, mx, my, hover
				);
			}
			case CUSTOM_OUTLINE -> drawCustomOutlineDetail(
					c, feature, rowTop, leftX, rightX, controlWidth, rowStep, mx, my, hover
			);
			case CUSTOM_CROSSHAIR -> {
				addMainToggle(c, feature, leftX, rowTop, INNER_RIGHT - INNER_LEFT, mx, my, hover);
				drawCrosshairStyles(c, rowTop + rowStep, mx, my, hover);
			}
			case INVENTORY_SORT -> {
				addMainToggle(c, feature, leftX, rowTop, controlWidth, mx, my, hover);
				addKeyBar(
						c, rightX, rowTop, controlWidth, "gui.ziyuntoolbox.content.keybind.sort",
						InventorySortFeature.keyName(), BindTarget.SORT, BarKind.KEY_SORT, mx, my, hover
				);
				float row2 = rowTop + rowStep;
				int mode = InventorySortFeature.sortMode();
				String modeKey = SORT_MODE_KEYS[Math.floorMod(mode, SORT_MODE_KEYS.length)];
				String modeText = GuiText.str("gui.ziyuntoolbox.content.sortMode", GuiText.str(modeKey));
				addBar(leftX, row2, controlWidth, CONTROL_HEIGHT, BarKind.SORT_MODE);
				drawBar(c, leftX, row2, controlWidth, modeText, false, mx, my, hover);
				addNamedToggle(
						c, rightX, row2, controlWidth, InventorySortFeature.isQuickMoveEnabled(),
						"gui.ziyuntoolbox.content.quickMove.toggle", BarKind.QUICK_MOVE_TOGGLE,
						mx, my, hover
				);
				float row3 = rowTop + rowStep * 2;
				addKeyBar(
						c, leftX, row3, controlWidth, "gui.ziyuntoolbox.content.keybind.quickMove",
						InventorySortFeature.quickMoveKeyName(), BindTarget.QUICK_MOVE, BarKind.KEY_QUICK_MOVE, mx, my, hover
				);
			}
			case AUTO_FISHING -> {
				addMainToggle(c, feature, leftX, rowTop, controlWidth, mx, my, hover);
				addNamedToggle(
						c, rightX, rowTop, controlWidth, AutoFishingFeature.isAfkHint(),
						"gui.ziyuntoolbox.content.autoFishing.afkHint", BarKind.AUTO_FISHING_AFK_HINT_TOGGLE,
						mx, my, hover
				);
			}
			default -> addMainToggle(c, feature, leftX, rowTop, INNER_RIGHT - INNER_LEFT, mx, my, hover);
		}
	}

	/**
	 * 自定义描边详情页：开关 / 预设（彩虹渐变由预设提供）/ 宽度 / 不透明度 / 彩虹速度 /
	 * 四色色板槽位 / 颜色选择器色块 / RGB 通道滑条 / 保存与恢复默认色板。
	 */
	private void drawCustomOutlineDetail(ToolboxCanvas c, Feature feature, float rowTop, float leftX, float rightX,
			float controlWidth, float rowStep, float mx, float my, boolean hover) {
		ToolboxArt.Palette t = c.palette;

		// 第 1 行：主开关 / 预设切换
		addMainToggle(c, feature, leftX, rowTop, controlWidth, mx, my, hover);
		int preset = CustomOutlineFeature.preset();
		String presetName = preset < 0
				? GuiText.str("gui.ziyuntoolbox.content.customOutline.preset.custom")
				: GuiText.str("gui.ziyuntoolbox.content.customOutline.preset." + preset);
		String presetText = GuiText.str("gui.ziyuntoolbox.content.customOutline.preset", presetName);
		addBar(rightX, rowTop, controlWidth, CONTROL_HEIGHT, BarKind.CUSTOM_OUTLINE_PRESET);
		drawBar(c, rightX, rowTop, controlWidth, presetText, false, mx, my, hover);

		// 第 2 行：描边宽度 / 描边不透明度
		float row2 = rowTop + rowStep;
		float width = CustomOutlineFeature.width();
		drawSliderBar(c, leftX, row2, controlWidth, SettingsSlider.OUTLINE_WIDTH,
				GuiText.str("gui.ziyuntoolbox.content.customOutline.width"),
				String.format(Locale.ROOT, "%.1f", width),
				Math.round(CustomOutlineFeature.DEFAULT_WIDTH * 10f), Math.round(width * 10f),
				CustomOutlineFeature.MIN_WIDTH * 10f, CustomOutlineFeature.MAX_WIDTH * 10f, mx, my, hover);
		int opacityPercent = Math.round(CustomOutlineFeature.opacity() * 100f);
		drawSliderBar(c, rightX, row2, controlWidth, SettingsSlider.OUTLINE_OPACITY,
				GuiText.str("gui.ziyuntoolbox.content.customOutline.opacity"),
				GuiText.str("gui.ziyuntoolbox.content.percent", opacityPercent),
				Math.round(CustomOutlineFeature.DEFAULT_OPACITY * 100f), opacityPercent,
				Math.round(CustomOutlineFeature.MIN_OPACITY * 100f), Math.round(CustomOutlineFeature.MAX_OPACITY * 100f),
				mx, my, hover);

		// 第 3 行：彩虹速度（选择彩虹渐变预设时生效）
		float row3 = rowTop + rowStep * 2;
		float speed = CustomOutlineFeature.rainbowSpeed();
		drawSliderBar(c, leftX, row3, controlWidth, SettingsSlider.OUTLINE_SPEED,
				GuiText.str("gui.ziyuntoolbox.content.customOutline.speed"),
				String.format(Locale.ROOT, "%.1f", speed),
				Math.round(CustomOutlineFeature.DEFAULT_SPEED * 10f), Math.round(speed * 10f),
				CustomOutlineFeature.MIN_SPEED * 10f, CustomOutlineFeature.MAX_SPEED * 10f, mx, my, hover);

		// 第 4 行：四个色板槽位（点击选择当前编辑的颜色槽）
		float row4 = rowTop + rowStep * 3;
		float totalWidth = INNER_RIGHT - INNER_LEFT;
		float slotGap = 12f;
		float slotWidth = (totalWidth - slotGap * (CustomOutlineFeature.PALETTE_SIZE - 1)) / CustomOutlineFeature.PALETTE_SIZE;
		for (int i = 0; i < CustomOutlineFeature.PALETTE_SIZE; i++) {
			float x = leftX + i * (slotWidth + slotGap);
			Bounds bounds = addBar(x, row4, slotWidth, CONTROL_HEIGHT, BarKind.CUSTOM_OUTLINE_SLOT, i).bounds;
			boolean selected = i == outlineSlot;
			boolean hovered = hover && bounds.contains(mx, my);
			c.round(x, row4, slotWidth, CONTROL_HEIGHT, CONTROL_RADIUS,
					selected ? t.previewHoverBackground() : (hovered ? t.hoverBackground() : t.inputBackground()),
					selected ? t.accent() : (hovered ? t.accent() : t.inputBorder()), c.opacity, 1f);
			float chip = CONTROL_HEIGHT - 16f;
			c.round(x + 8f, row4 + 8f, chip, chip, 5f, CustomOutlineFeature.paletteColor(i), t.inputBorder(), c.opacity, 1f);
			String label = GuiText.str("gui.ziyuntoolbox.content.customOutline.slot", i + 1);
			c.centeredText(x + 12f + chip, row4, slotWidth - 20f - chip, CONTROL_HEIGHT,
					selected ? t.textPrimary() : t.textMuted(), label);
		}

		// 颜色选择器色块（8 列 × 2 行）：点击写入当前槽位
		float swatchTop = row4 + CONTROL_HEIGHT + 16f;
		int columns = 8;
		int swatchCount = CustomOutlineFeature.SWATCH_COLORS.length;
		int swatchRows = (swatchCount + columns - 1) / columns;
		float swatchGap = 8f;
		float swatchWidth = (totalWidth - swatchGap * (columns - 1)) / columns;
		float swatchHeight = 32f;
		int activeColor = CustomOutlineFeature.paletteColor(outlineSlot) | 0xFF000000;
		for (int i = 0; i < swatchCount; i++) {
			int col = i % columns;
			int row = i / columns;
			float x = leftX + col * (swatchWidth + swatchGap);
			float y = swatchTop + row * (swatchHeight + swatchGap);
			Bounds bounds = addBar(x, y, swatchWidth, swatchHeight, BarKind.CUSTOM_OUTLINE_SWATCH, i).bounds;
			int color = CustomOutlineFeature.SWATCH_COLORS[i] | 0xFF000000;
			boolean selected = color == activeColor;
			boolean hovered = hover && bounds.contains(mx, my);
			c.round(x, y, swatchWidth, swatchHeight, CONTROL_RADIUS, color,
					selected ? t.accentText() : (hovered ? t.accent() : t.inputBorder()), c.opacity, 1f);
		}
		float swatchBottom = swatchTop + swatchRows * swatchHeight + (swatchRows - 1) * swatchGap;

		// 第 5 行：当前槽位的 R / G 通道
		float row6 = swatchBottom + 16f;
		drawSliderBar(c, leftX, row6, controlWidth, SettingsSlider.OUTLINE_RED,
				GuiText.str("gui.ziyuntoolbox.content.customOutline.red"),
				Integer.toString(CustomOutlineFeature.paletteChannel(outlineSlot, 0)),
				0f, CustomOutlineFeature.paletteChannel(outlineSlot, 0), 0f, 255f, mx, my, hover);
		drawSliderBar(c, rightX, row6, controlWidth, SettingsSlider.OUTLINE_GREEN,
				GuiText.str("gui.ziyuntoolbox.content.customOutline.green"),
				Integer.toString(CustomOutlineFeature.paletteChannel(outlineSlot, 1)),
				0f, CustomOutlineFeature.paletteChannel(outlineSlot, 1), 0f, 255f, mx, my, hover);

		// 第 6 行：B 通道 / 保存色板与恢复默认色板按钮
		float row7 = row6 + rowStep;
		drawSliderBar(c, leftX, row7, controlWidth, SettingsSlider.OUTLINE_BLUE,
				GuiText.str("gui.ziyuntoolbox.content.customOutline.blue"),
				Integer.toString(CustomOutlineFeature.paletteChannel(outlineSlot, 2)),
				0f, CustomOutlineFeature.paletteChannel(outlineSlot, 2), 0f, 255f, mx, my, hover);
		float buttonGap = 12f;
		float buttonWidth = (controlWidth - buttonGap) * 0.5f;
		addBar(rightX, row7, buttonWidth, CONTROL_HEIGHT, BarKind.CUSTOM_OUTLINE_SAVE_PALETTE);
		drawBar(c, rightX, row7, buttonWidth,
				GuiText.str("gui.ziyuntoolbox.content.customOutline.savePalette"),
				CustomOutlineFeature.isPaletteDirty(), mx, my, hover);
		float restoreX = rightX + buttonWidth + buttonGap;
		addBar(restoreX, row7, buttonWidth, CONTROL_HEIGHT, BarKind.CUSTOM_OUTLINE_RESTORE_PALETTE);
		drawBar(c, restoreX, row7, buttonWidth,
				GuiText.str("gui.ziyuntoolbox.content.customOutline.restorePalette"),
				false, mx, my, hover);
	}

	private void drawCrosshairStyles(ToolboxCanvas c, float gridTop, float mx, float my, boolean hover) {
		ToolboxArt.Palette t = c.palette;
		float gridWidth = INNER_RIGHT - INNER_LEFT;
		float gridHeight = INNER_BOTTOM - gridTop;
		int count = CustomCrosshairFeature.STYLE_COUNT;
		int rows = (count + CROSSHAIR_TILE_COLUMNS - 1) / CROSSHAIR_TILE_COLUMNS;
		if (crosshairColX == null) crosshairColX = new float[CROSSHAIR_TILE_COLUMNS + 1];
		float[] colX = crosshairColX;
		for (int i = 0; i <= CROSSHAIR_TILE_COLUMNS; i++) {
			colX[i] = INNER_LEFT + Math.round(i * (gridWidth + CARD_GAP) / (float) CROSSHAIR_TILE_COLUMNS);
		}
		if (crosshairRowY == null || crosshairRowY.length != rows + 1) crosshairRowY = new float[rows + 1];
		float[] rowY = crosshairRowY;
		for (int i = 0; i <= rows; i++) {
			rowY[i] = gridTop + Math.round(i * (gridHeight + CARD_GAP) / (float) rows);
		}

		float texSize = CustomCrosshairFeature.TEXTURE_SIZE;
		float contentHeight = texSize + CROSSHAIR_TILE_LABEL_GAP + c.lineH();
		int selected = CustomCrosshairFeature.style();
		for (int style = 1; style <= count; style++) {
			int index = style - 1;
			int col = index % CROSSHAIR_TILE_COLUMNS;
			int row = index / CROSSHAIR_TILE_COLUMNS;
			float x = colX[col];
			float y = rowY[row];
			float tileWidth = colX[col + 1] - CARD_GAP - x;
			float tileHeight = rowY[row + 1] - CARD_GAP - y;
			Bounds bounds = addBar(x, y, tileWidth, tileHeight, BarKind.CROSSHAIR_STYLE, style).bounds;

			boolean isSelected = style == selected;
			boolean hovered = hover && bounds.contains(mx, my);
			int fillColor = isSelected ? t.accent() : (hovered ? t.previewHoverBackground() : t.previewBackground());
			int borderColor = isSelected ? t.accentText() : (hovered ? t.accent() : t.inputBorder());
			c.round(x, y, tileWidth, tileHeight, TILE_RADIUS, fillColor, borderColor, c.opacity, 1f);

			float texX = x + (tileWidth - texSize) * 0.5f;
			float texY = y + (tileHeight - contentHeight) * 0.5f;
			c.image(CrosshairTextures.id(style), texX, texY, texSize, texSize);

			String label = GuiText.str("gui.ziyuntoolbox.content.crosshairStyle", style);
			float labelX = x + (tileWidth - c.tc.width(label) / c.sx) * 0.5f;
			float labelY = texY + texSize + CROSSHAIR_TILE_LABEL_GAP;
			c.text(labelX, labelY, isSelected ? t.textPrimary() : t.textMuted(), label);
		}
	}

	// ---- 设置页（外观：不透明度 / 圆角大小 / 界面语言 / 明暗主题） ----

	private void drawSettings(ToolboxCanvas c, String title, float mx, float my, boolean hover) {
		ToolboxArt.Palette t = c.palette;
		resetHitRegions();
		activeInputs.clear();
		cardBounds = new Bounds[0];

		textHeading(c, INNER_LEFT, INNER_TOP, t.textPrimary(), title);
		float summaryY = INNER_TOP + headingLineH(c) + TITLE_SUMMARY_GAP;
		c.text(INNER_LEFT, summaryY, t.textMuted(), GuiText.str("gui.ziyuntoolbox.card.appearance.description"));
		float dividerY = summaryY + c.lineH() + SUMMARY_DIVIDER_GAP;
		c.fill(INNER_LEFT, dividerY, INNER_RIGHT, dividerY + DIVIDER_HEIGHT, t.contentDivider());
		float rowTop = dividerY + DIVIDER_HEIGHT + DIVIDER_CARDS_GAP;

		float controlWidth = (int) ((INNER_RIGHT - INNER_LEFT - CONTROL_GAP) / 2f);
		float leftX = INNER_LEFT;
		float rightX = leftX + controlWidth + CONTROL_GAP;
		float rowStep = CONTROL_HEIGHT + CONTROL_GAP;

		// 第 1 行：不透明度（左滑条） / 界面语言（右按钮）
		String opacityLabel = GuiText.str("gui.ziyuntoolbox.content.opacity");
		String opacityValue = GuiText.str("gui.ziyuntoolbox.content.percent", opacityPercent());
		drawSliderBar(c, leftX, rowTop, controlWidth, SettingsSlider.OPACITY, opacityLabel, opacityValue, 55f, opacityPercent(), 25f, 100f, mx, my, hover);
		String languageText = GuiText.str("gui.ziyuntoolbox.content.language", LanguageFeature.displayName());
		addBar(rightX, rowTop, controlWidth, CONTROL_HEIGHT, BarKind.STYLE_LANGUAGE);
		drawBar(c, rightX, rowTop, controlWidth, languageText, false, mx, my, hover);

		// 第 2 行：圆角大小（左滑条） / 明暗主题（右按钮）
		float row2 = rowTop + rowStep;
		String radiusLabel = GuiText.str("gui.ziyuntoolbox.content.cornerRadius");
		drawSliderBar(c, leftX, row2, controlWidth, SettingsSlider.RADIUS, radiusLabel, Integer.toString(radiusValue()), 18f, radiusValue(), 0f, UiStyleFeature.MAX_RADIUS, mx, my, hover);
		String themeText = GuiText.str(
				"gui.ziyuntoolbox.content.theme",
				GuiText.str(ThemeFeature.isLight() ? "gui.ziyuntoolbox.theme.light" : "gui.ziyuntoolbox.theme.dark")
		);
		addBar(rightX, row2, controlWidth, CONTROL_HEIGHT, BarKind.STYLE_THEME);
		drawBar(c, rightX, row2, controlWidth, themeText, false, mx, my, hover);

		// 第 3 行：保存界面（左开关） / 说明文字（右侧）
		float row3 = row2 + rowStep;
		boolean saveInterface = InterfaceStateFeature.isEnabled();
		String saveLabel = GuiText.str(
				"gui.ziyuntoolbox.content.saveInterface",
				GuiText.str(saveInterface
						? "gui.ziyuntoolbox.content.saveInterface.toggle.on"
						: "gui.ziyuntoolbox.content.saveInterface.toggle.off")
		);
		addToggleBar(c, leftX, row3, controlWidth, saveInterface, saveLabel, BarKind.STYLE_SAVE_INTERFACE, mx, my, hover);
		List<String> descLines = c.wrapText(
				GuiText.str("gui.ziyuntoolbox.content.saveInterface.description"), controlWidth * c.sx
		);
		float descBlockH = descLines.size() * c.lineH() + Math.max(0, descLines.size() - 1) * DESC_LINE_GAP;
		float descY = row3 + Math.max(0f, (CONTROL_HEIGHT - descBlockH) * 0.5f);
		for (String line : descLines) {
			c.text(rightX, descY, t.textMuted(), line);
			descY += c.lineH() + DESC_LINE_GAP;
		}
	}

	/**
	 * 滑条控件：圆角底板内左侧标签、右侧数值，中间为可拖动轨道。
	 * value / min / max 用于计算滑块位置与已填充比例。
	 */
	private void drawSliderBar(ToolboxCanvas c, float x, float y, float w, SettingsSlider kind,
			String label, String valueText, float defaultMarker, int value, float min, float max,
			float mx, float my, boolean hover) {
		ToolboxArt.Palette t = c.palette;
		boolean hovered = hover && mx >= x && mx < x + w && my >= y && my < y + CONTROL_HEIGHT;
		c.round(
				x, y, w, CONTROL_HEIGHT, CONTROL_RADIUS,
				hovered ? t.buttonBackground() : t.inputBackground(),
				hovered ? t.accent() : t.inputBorder(),
				c.opacity, 0.8f
		);

		float ty = c.py(y) + (CONTROL_HEIGHT * c.sy - c.fontPx()) * 0.5f;
		float pad = SLIDER_TEXT_PADDING * c.sx;
		float labelW = c.tc.width(label);
		float valueW = c.tc.width(valueText);
		c.dl.addText(c.font, c.fontPx(), c.px(x) + pad, ty, c.col(t.textMuted()), label);
		c.dl.addText(c.font, c.fontPx(), c.px(x + w) - pad - valueW, ty, c.col(t.textPrimary()), valueText);

		float trackX = x + SLIDER_TEXT_PADDING + labelW / c.sx + INPUT_LABEL_GAP;
		float trackEnd = x + w - SLIDER_TEXT_PADDING - valueW / c.sx - INPUT_LABEL_GAP;
		float trackWidth = Math.max(trackEnd - trackX, 1f);
		addSlider(x, y, w, CONTROL_HEIGHT, kind, trackX, trackWidth);

		float trackH = 8f;
		float trackY = y + (CONTROL_HEIGHT - trackH) * 0.5f;
		c.round(trackX, trackY, trackWidth, trackH, trackH * 0.5f, t.toggleOffBackground(), 0, c.opacity, 1f);

		float fraction = Math.max(0f, Math.min(1f, (value - min) / (max - min)));
		float filledW = trackWidth * fraction;
		if (filledW > 0.01f) {
			c.round(trackX, trackY, Math.max(filledW, trackH), trackH, trackH * 0.5f, t.accent(), 0, c.opacity, 1f);
		}

		// 默认值刻度线
		float markerFrac = Math.max(0f, Math.min(1f, (defaultMarker - min) / (max - min)));
		if (markerFrac > 0f && markerFrac < 1f) {
			float markerX = trackX + trackWidth * markerFrac;
			c.fill(markerX - 1f, trackY - 2f, markerX + 1f, trackY + trackH + 2f, t.textMuted(), 0.7f);
		}

		// 滑块圆点
		float knobX = trackX + trackWidth * fraction;
		float knobY = y + CONTROL_HEIGHT * 0.5f;
		float minScale = Math.min(c.sx, c.sy);
		float knobR = Math.max(10f * minScale, 3f);
		boolean active = activeSlider == kind || hovered;
		int knobColor = active ? t.accentText() : t.accent();
		c.dl.addCircleFilled(c.px(knobX), c.py(knobY), knobR + Math.max(1f, minScale) * 1.5f, c.col(t.inputBackground()));
		c.dl.addCircleFilled(c.px(knobX), c.py(knobY), knobR, c.col(knobColor));
	}

	// ---- 详情页控件 ----

	private void addMainToggle(ToolboxCanvas c, Feature feature, float x, float y, float w,
			float mx, float my, boolean hover) {
		boolean enabled = isEnabled(feature);
		addToggleBar(c, x, y, w, enabled, GuiText.str(enabled ? TOGGLE_ON_KEY : TOGGLE_OFF_KEY), BarKind.MAIN_TOGGLE, mx, my, hover);
	}

	private void addNamedToggle(ToolboxCanvas c, float x, float y, float w, boolean enabled, String labelKey, BarKind kind,
			float mx, float my, boolean hover) {
		String state = GuiText.str(enabled ? TOGGLE_ON_KEY : TOGGLE_OFF_KEY);
		addToggleBar(c, x, y, w, enabled, GuiText.str(labelKey, state), kind, mx, my, hover);
	}

	private void addToggleBar(ToolboxCanvas c, float x, float y, float w, boolean enabled, String label, BarKind kind,
			float mx, float my, boolean hover) {
		addBar(x, y, w, CONTROL_HEIGHT, kind);
		ToolboxArt.Palette t = c.palette;
		boolean hovered = hover && mx >= x && mx < x + w && my >= y && my < y + CONTROL_HEIGHT;
		if (enabled) {
			c.round(x, y, w, CONTROL_HEIGHT, CONTROL_RADIUS, t.accent(), hovered ? 0xFFFFFFFF : 0, c.opacity, 1f);
			c.centeredText(x, y, w, CONTROL_HEIGHT, t.accentText(), label);
		} else {
			int border = hovered ? 0xFFFFFFFF : t.toggleOffBorder();
			c.round(x, y, w, CONTROL_HEIGHT, CONTROL_RADIUS, t.toggleOffBackground(), border, c.opacity, 1f);
			c.centeredText(x, y, w, CONTROL_HEIGHT, t.textMuted(), label);
		}
	}

	private void addKeyBar(ToolboxCanvas c, float x, float y, float w, String labelKey, String keyName,
			BindTarget target, BarKind kind, float mx, float my, boolean hover) {
		addBar(x, y, w, CONTROL_HEIGHT, kind);
		boolean waiting = binding == target;
		String label = waiting ? GuiText.str(WAITING_KEY) : GuiText.str(labelKey, keyDisplayName(keyName));
		drawBar(c, x, y, w, label, waiting, mx, my, hover);
	}

	private void drawInputBar(ToolboxCanvas c, InputField field, float x, float y, float w, boolean dirty,
			float mx, float my, boolean hover) {
		addInput(c, field, x, y, w);
		float saveX = x + w + CONTROL_GAP;
		saveButtonBounds.set(saveX, y, SAVE_BUTTON_WIDTH, CONTROL_HEIGHT);
		drawBar(c, saveX, y, SAVE_BUTTON_WIDTH, GuiText.str(SAVE_KEY), dirty, mx, my, hover);
	}

	private void addInput(ToolboxCanvas c, InputField field, float x, float y, float w) {
		if (field.bounds == null) field.bounds = new Bounds(0f, 0f, 0f, 0f);
		field.bounds.set(x, y, w, CONTROL_HEIGHT);
		activeInputs.add(field);
		drawInput(c, field, x, y, w);
	}

	private void drawBar(ToolboxCanvas c, float x, float y, float w, String label, boolean highlighted, float mx, float my, boolean hover) {
		ToolboxArt.Palette t = c.palette;
		boolean active = highlighted || (hover && mx >= x && mx < x + w && my >= y && my < y + CONTROL_HEIGHT);
		int fill = active ? t.accent() : t.buttonBackground();
		int border = active ? t.accentText() : t.accent();
		c.round(x, y, w, CONTROL_HEIGHT, CONTROL_RADIUS, fill, border, c.opacity, 0.8f);
		c.centeredText(x, y, w, CONTROL_HEIGHT, active ? t.accentText() : t.buttonText(), label);
	}

	private void drawInput(ToolboxCanvas c, InputField field, float x, float y, float w) {
		ToolboxArt.Palette t = c.palette;
		c.round(
				x, y, w, CONTROL_HEIGHT, CONTROL_RADIUS, t.inputBackground(),
				field.focused ? t.accent() : t.inputBorder(), c.opacity, 1f
		);
		float ty = c.py(y) + (CONTROL_HEIGHT * c.sy - c.fontPx()) * 0.5f;
		float valueX = c.px(x) + INPUT_PADDING * c.sx;
		if (field.labelKey != null) {
			String label = GuiText.str(field.labelKey);
			c.dl.addText(c.font, c.fontPx(), valueX, ty, c.col(t.textMuted()), label);
			valueX += c.tc.width(label) + INPUT_LABEL_GAP * c.sx;
		}
		String value = field.text.toString();
		c.dl.addText(c.font, c.fontPx(), valueX, ty, c.col(t.textPrimary()), value);
		float maxTextWidth = Math.max(0f, c.px(x + w) - INPUT_PADDING * c.sx - valueX);
		String preedit = field.preedit;
		while (!preedit.isEmpty() && c.tc.width(value + preedit) > maxTextWidth) {
			preedit = preedit.substring(0, preedit.offsetByCodePoints(preedit.length(), -1));
		}
		float caretX = valueX + c.tc.width(value);
		if (!preedit.isEmpty()) c.dl.addText(c.font, c.fontPx(), caretX, ty, c.col(t.textMuted()), preedit);
		if (field.focused && field.preedit.isEmpty() && (System.currentTimeMillis() / 500) % 2 == 0L) {
			c.dl.addRectFilled(
					caretX + 2f * c.sx, ty + 2f * c.sy,
					caretX + 4f * c.sx, ty + c.fontPx() - 2f * c.sy, c.col(t.textPrimary())
			);
		}
	}
}

/** 设计稿 (1384x864) 与窗口逻辑像素之间的映射，以及面板在屏幕中的位置。 */
final class PanelTransform {
	static final float PANEL_RATIO = 0.8f;
	static final float DESIGN_WIDTH = 1384f;
	static final float DESIGN_HEIGHT = 864f;

	float ox;
	float oy;
	float sx;
	float sy;

	PanelTransform() {
	}

	/** 按窗口逻辑尺寸原地更新映射，避免每帧分配新的 PanelTransform */
	PanelTransform update(float screenW, float screenH) {
		float w = screenW * PANEL_RATIO;
		float h = screenH * PANEL_RATIO;
		ox = (screenW - w) * 0.5f;
		oy = (screenH - h) * 0.5f;
		sx = w / DESIGN_WIDTH;
		sy = h / DESIGN_HEIGHT;
		return this;
	}

	float toDesignX(float guiX) {
		return (guiX - ox) / sx;
	}

	float toDesignY(float guiY) {
		return (guiY - oy) / sy;
	}
}

/**
 * 侧边栏：底色、分隔线、导航项（收藏 / 全部 / 设置）与底部提示。
 * 坐标使用设计稿坐标（面板左上角为 0,0，尺寸 1384x864）。
 */
final class ToolboxSidebar {
	static final float WIDTH = 260f;
	static final float PADDING = 32f;
	static final float ITEM_SPACING = 80f;
	static final float ITEM_HEIGHT = 56f;
	static final float ITEM_MARGIN_X = 12f;
	static final float HINT_BOTTOM_PADDING = 10f;
	static final float DIVIDER_GAP = 12f;
	static final float ITEM_DIVIDER_GAP = 10f;

	static final float TOP = 2f;
	static final float BOTTOM = 862f;
	static final float LEFT = 2f;
	static final float RIGHT = LEFT + WIDTH;
	static final float PANEL_RADIUS = 18f;
	static final float NAV_RADIUS = 12f;

	// 与内容区标题齐平
	static final float INNER_TOP = 34f;

	static final String HINT_KEY = "gui.ziyuntoolbox.sidebar.hint";

	record NavItem(String labelKey) {
	}

	static final NavItem[] ITEMS = {
			new NavItem("gui.ziyuntoolbox.sidebar.favorites"),
			new NavItem("gui.ziyuntoolbox.sidebar.all")
	};
	static final NavItem SETTINGS = new NavItem("gui.ziyuntoolbox.sidebar.settings");

	private int selectedItem;
	/** 导航项的命中区域在每帧绘制时原地更新（只在首次绘制时分配） */
	private final Bounds[] itemBounds = new Bounds[ITEMS.length + 1];

	{
		for (int i = 0; i < itemBounds.length; i++) itemBounds[i] = new Bounds(0f, 0f, 0f, 0f);
	}

	int selectedItem() {
		return selectedItem;
	}

	/** 直接选中指定页签（用于恢复上次退出时的界面） */
	void select(int index) {
		selectedItem = index;
	}

	/** 点击导航项：选中并返回是否命中 */
	boolean click(float designX, float designY) {
		for (int i = 0; i < itemBounds.length; i++) {
			if (itemBounds[i].contains(designX, designY)) {
				selectedItem = i;
				return true;
			}
		}
		return false;
	}

	String selectedLabelKey() {
		return selectedItem < ITEMS.length ? ITEMS[selectedItem].labelKey() : SETTINGS.labelKey();
	}

	String selectedLabel() {
		return GuiText.str(selectedLabelKey());
	}

	void draw(ToolboxCanvas c, float mx, float my, boolean hover) {
		ToolboxArt.Palette t = c.palette;
		// 底色：四角圆角的矩形
		c.round(LEFT, TOP, WIDTH, BOTTOM - TOP, PANEL_RADIUS, t.sidebarBackground(), 0, c.opacity, 1f);
		// 右侧分隔线（面板内容从侧边栏右缘开始）
		c.fill(RIGHT, TOP, RIGHT + 2f, BOTTOM, t.panelBorder(), c.opacity);

		drawItems(c, mx, my, hover);
		drawHintAndDivider(c);
		drawItem(c, SETTINGS, ITEMS.length, settingsCenterY(c), mx, my, hover);
	}

	private void drawItems(ToolboxCanvas c, float mx, float my, boolean hover) {
		for (int i = 0; i < ITEMS.length; i++) {
			// 首项顶边与内容区标题齐平，其余项按固定间距排列
			float centerY = INNER_TOP + ITEM_HEIGHT / 2f + i * ITEM_SPACING;
			drawItem(c, ITEMS[i], i, centerY, mx, my, hover);
		}
	}

	private void drawItem(ToolboxCanvas c, NavItem item, int index, float centerY, float mx, float my, boolean hover) {
		ToolboxArt.Palette t = c.palette;
		float textX = LEFT + PADDING;
		Bounds bounds = itemBounds[index].set(LEFT + ITEM_MARGIN_X, centerY - ITEM_HEIGHT / 2f, WIDTH - ITEM_MARGIN_X * 2f, ITEM_HEIGHT);

		boolean selected = index == selectedItem;
		boolean hovered = hover && bounds.contains(mx, my);
		if (selected || hovered) {
			int bg = selected ? t.selectedBackground() : t.hoverBackground();
			c.round(bounds.x, bounds.y, bounds.width, bounds.height, NAV_RADIUS, bg, 0, c.opacity, 1f);
		}
		int color = (selected || hovered) ? t.textPrimary() : t.textMuted();
		// 导航文字（收藏 / 全部 / 设置）比正文大一号：若有单独烘焙的导航字体则使用，否则按比例放大基准字号
		String label = GuiText.str(item.labelKey());
		ImFont navFont = ToolboxImGuiService.navFont();
		boolean scaled = navFont != null && navFont.isLoaded();
		int navPx = scaled ? Math.max(6, Math.round(c.fontPx() * ToolboxImGuiService.NAV_FONT_SCALE)) : c.fontPx();
		float ty = c.py(centerY) - navPx * 0.5f;
		c.dl.addText(scaled ? navFont : c.font, navPx, c.px(textX), ty, c.col(color), label);
	}

	private void drawHintAndDivider(ToolboxCanvas c) {
		ToolboxArt.Palette t = c.palette;
		String hint = GuiText.str(HINT_KEY);
		float y = hintTopY(c);
		float lineY = y - DIVIDER_GAP;
		c.fill(LEFT, lineY, RIGHT, lineY + 1f, t.sidebarDivider());
		// 在侧边栏宽度内水平居中
		float w = c.tc.width(hint);
		float x = c.px(LEFT) + (WIDTH * c.sx - w) * 0.5f;
		c.dl.addText(c.font, c.fontPx(), Math.round(x), c.py(y), c.col(t.hintText()), hint);
	}

	private float hintTopY(ToolboxCanvas c) {
		return BOTTOM - HINT_BOTTOM_PADDING - c.lineH();
	}

	private float settingsCenterY(ToolboxCanvas c) {
		return (hintTopY(c) - DIVIDER_GAP) - ITEM_DIVIDER_GAP - ITEM_HEIGHT / 2f;
	}
}
