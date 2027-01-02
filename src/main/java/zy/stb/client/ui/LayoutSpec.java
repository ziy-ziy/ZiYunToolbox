package zy.stb.client.ui;

/**
 * 界面设计常量与配色集中管理：面板尺寸比例、布局尺寸、动画时长以及暗黑主题与强调色派生配色。
 * 全局直角绘制，不包含任何圆角参数。
 */
public final class LayoutSpec {
	private LayoutSpec() {
	}

	public static final float PANEL_RATIO = 0.8f;
	public static final float DESIGN_WIDTH = 1384f;
	public static final float DESIGN_HEIGHT = 864f;

	public static final float LEFT = 264f;
	public static final float RIGHT = 1382f;
	public static final float TOP = 2f;
	public static final float BOTTOM = 862f;
	public static final float PADDING = 32f;
	public static final float INNER_LEFT = LEFT + PADDING;
	public static final float INNER_RIGHT = RIGHT - PADDING;
	public static final float INNER_TOP = TOP + PADDING;
	public static final float INNER_BOTTOM = BOTTOM - PADDING;

	public static final float TITLE_SUMMARY_GAP = 12f;
	public static final float SUMMARY_DIVIDER_GAP = 24f;
	public static final float DIVIDER_HEIGHT = 1f;
	public static final float DIVIDER_CARDS_GAP = 24f;
	public static final float CARD_GAP = 24f;
	public static final float CARD_HEIGHT = 150f;
	public static final int CARD_COLUMNS = 3;
	public static final float CARD_PADDING = 16f;
	public static final float CARD_TITLE_DESC_GAP = 12f;
	public static final float CARD_DESC_LINE_GAP = 4f;
	public static final float TITLE_DESC_GAP = 16f;
	public static final float DESC_LINE_GAP = 6f;
	public static final float CONTROL_HEIGHT = 40f;
	public static final float CONTROL_GAP = 24f;

	public static final int FAVORITES_TAB = 0;
	public static final int ALL_TAB = 1;
	public static final int SETTINGS_TAB = 2;

	public static final float FAV_MARK_SIZE = 16f;
	public static final float FAV_HIT_PADDING = 8f;
	public static final float LIST_SCROLL_STEP = 96f;

	/** 页签/详情切换过渡：内容区淡入并轻微上浮归位，侧边栏与外框固定不动 */
	public static final long PAGE_ANIM_MS = 160L;
	public static final float PAGE_ANIM_OFFSET = 12f;
	public static final float PAGE_ANIM_START_ALPHA = 0.35f;

	public static final float SLIDER_TEXT_PADDING = 16f;
	public static final float INPUT_LABEL_GAP = 10f;
	public static final float INPUT_PADDING = 12f;
	public static final float SAVE_BUTTON_WIDTH = 120f;
	public static final int CROSSHAIR_TILE_COLUMNS = 4;
	public static final float CROSSHAIR_TILE_LABEL_GAP = 8f;
	public static final float SLIDER_TRACK_HEIGHT = 6f;
	public static final float SLIDER_KNOB_SIZE = 12f;

	/** 设置页强调色色块尺寸参数（色块边长与滑条手柄一致，均按严格物理像素正方形绘制） */
	public static final float ACCENT_ROW_HEIGHT = CONTROL_HEIGHT;
	public static final float ACCENT_SWATCH_SIZE = SLIDER_KNOB_SIZE;
	public static final float ACCENT_SWATCH_GAP = 18f;
	public static final float SIDEBAR_ACCENT_BAR_WIDTH = 3f;

	public static final float SIDEBAR_WIDTH = 260f;
	public static final float SIDEBAR_PADDING = 32f;
	public static final float SIDEBAR_ITEM_SPACING = 80f;
	public static final float SIDEBAR_ITEM_HEIGHT = 56f;
	public static final float SIDEBAR_ITEM_MARGIN_X = 12f;
	public static final float SIDEBAR_HINT_BOTTOM_PADDING = 10f;
	public static final float SIDEBAR_DIVIDER_GAP = 12f;
	public static final float SIDEBAR_ITEM_DIVIDER_GAP = 10f;
	public static final float SIDEBAR_LEFT = 2f;
	public static final float SIDEBAR_RIGHT = SIDEBAR_LEFT + SIDEBAR_WIDTH;
	public static final float SIDEBAR_INNER_TOP = 34f;

	/**
	 * 强调色预设（8 色）：包含暗黑主题实底色（base）、高亮细线色（strong）与实底上的可读文字色（onAccent）。
	 */
	public record AccentColor(String key, int base, int strong, int onAccent) {
		public static final String DEFAULT_KEY = "purple";

		public static final AccentColor PURPLE = new AccentColor("purple", 0xFF6D5AE6, 0xFFA493FF, 0xFFFFFFFF);
		public static final AccentColor BLUE = new AccentColor("blue", 0xFF2D8CF0, 0xFF63B3FF, 0xFFFFFFFF);
		public static final AccentColor CYAN = new AccentColor("cyan", 0xFF14B8A6, 0xFF5EEAD4, 0xFF0B2422);
		public static final AccentColor GREEN = new AccentColor("green", 0xFF10B981, 0xFF6EE7B7, 0xFF08241A);
		public static final AccentColor ORANGE = new AccentColor("orange", 0xFFF97316, 0xFFFDBA74, 0xFF241304);
		public static final AccentColor PINK = new AccentColor("pink", 0xFFEC4899, 0xFFF9A8D4, 0xFFFFFFFF);
		public static final AccentColor RED = new AccentColor("red", 0xFFEF4444, 0xFFFCA5A5, 0xFFFFFFFF);
		public static final AccentColor YELLOW = new AccentColor("yellow", 0xFFEAB308, 0xFFFDE047, 0xFF241D02);

		public static final AccentColor[] ALL = {
				PURPLE, BLUE, CYAN, GREEN, ORANGE, PINK, RED, YELLOW
		};

		public static AccentColor byKey(String key) {
			if (key != null) {
				for (AccentColor color : ALL) {
					if (color.key.equals(key)) return color;
				}
			}
			return PURPLE;
		}

		/** 色板展示用的纯色代表色。 */
		public int swatch() {
			return base;
		}
	}

	/**
	 * 暗黑界面配色：基础暗色 + 按所选强调色自动派生的实底色（accent）、实底文字色（accentText）、
	 * 高亮细线/竖条色（accentStrong）、侧栏选中浅底（selectedBackground）与开启卡片淡底（accentCardSoft）。
	 */
	public record Palette(
			int panelBorder, int panelBackground, int sidebarBackground, int sidebarDivider, int hintText,
			int hoverBackground, int selectedBackground,
			int textPrimary, int textMuted, int contentDivider, int cardBackground, int cardBorder,
			int cardHoverBackground, int cardHoverBorder, int accentCardSoft, int trackBackground,
			int accent, int accentStrong, int accentText, int toggleOffBackground, int toggleOffBorder,
			int inputBackground, int inputBorder, int previewBackground, int previewHoverBackground,
			int buttonBackground, int buttonText) {

		private static final int PANEL_BG = 0xFF10121D;
		private static final int SIDEBAR_BG = 0xFF0B0D16;
		private static final int CARD_BG = 0xFF151928;

		/** 按所选强调色构造暗黑主题完整配色。 */
		public static Palette create(AccentColor ac) {
			int accentBase = ac.base();
			int accentStrong = ac.strong();
			return new Palette(
					/* panelBorder */ 0xFF262B45,
					/* panelBackground */ PANEL_BG,
					/* sidebarBackground */ SIDEBAR_BG,
					/* sidebarDivider */ 0x10FFFFFF,
					/* hintText */ 0xFF6E7690,
					/* hoverBackground */ 0xFF1B1F2E,
					/* selectedBackground */ mix(SIDEBAR_BG, accentBase, 0.24f),
					/* textPrimary */ 0xFFEDEFF7,
					/* textMuted */ 0xFFA4ADC2,
					/* contentDivider */ 0xFF262B45,
					/* cardBackground */ CARD_BG,
					/* cardBorder */ 0xFF232840,
					/* cardHoverBackground */ mix(CARD_BG, 0xFFFFFFFF, 0.045f),
					/* cardHoverBorder */ mix(0xFF3A405C, accentStrong, 0.45f),
					/* accentCardSoft */ mix(CARD_BG, accentBase, 0.15f),
					/* trackBackground */ 0xFF272C42,
					/* accent */ accentBase,
					/* accentStrong */ accentStrong,
					/* accentText */ ac.onAccent(),
					/* toggleOffBackground */ 0xFF1A1E2C,
					/* toggleOffBorder */ 0xFF262B45,
					/* inputBackground */ 0xFF0B0D16,
					/* inputBorder */ 0xFF262B45,
					/* previewBackground */ 0xFF0B0D16,
					/* previewHoverBackground */ 0xFF1A1C36,
					/* buttonBackground */ 0xFF1C2030,
					/* buttonText */ 0xFFEDEFF7
			);
		}

		/** 当前强调色对应的暗黑主题配色。 */
		public static Palette current() {
			return create(AccentColor.byKey(UiState.accentKey()));
		}

		/** 两个不透明颜色按系数线性混合（用于派生随面板透明度统一缩放的柔和浅底色）。 */
		public static int mix(int fromArgb, int toArgb, float ratio) {
			float t = Math.max(0f, Math.min(1f, ratio));
			int r = Math.round(((fromArgb >>> 16) & 0xFF) * (1f - t) + ((toArgb >>> 16) & 0xFF) * t);
			int g = Math.round(((fromArgb >>> 8) & 0xFF) * (1f - t) + ((toArgb >>> 8) & 0xFF) * t);
			int b = Math.round((fromArgb & 0xFF) * (1f - t) + (toArgb & 0xFF) * t);
			return 0xFF000000 | (r << 16) | (g << 8) | b;
		}

		/** 按乘数缩放颜色 alpha，返回 ARGB 整数。 */
		public static int withAlpha(int argb, float mul) {
			int a = Math.round(((argb >>> 24) & 0xFF) * Math.max(0f, Math.min(1f, mul)));
			return (a << 24) | (argb & 0x00FFFFFF);
		}
	}
}
