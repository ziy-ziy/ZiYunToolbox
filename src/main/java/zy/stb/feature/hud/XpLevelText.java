package zy.stb.feature.hud;

/**
 * 经验等级数字的绘制参数：四种描边偏移（±1 像素）、文字颜色与阴影颜色，以及相对原版位置的 Y 偏移。
 */
public final class XpLevelText {
	/** 原版经验数字主文字颜色 */
	public static final int TEXT_COLOR = 0xFF80FF20;
	/** 描边 / 阴影颜色 */
	public static final int SHADOW_COLOR = 0xFF000000;

	private XpLevelText() {
	}

	/** 原版经验数字基准纵坐标：屏幕高度 - 24 - 9 - 2，再加上用户配置的 Y 偏移。 */
	public static int y(int guiHeight, int yOffset) {
		return guiHeight - 24 - 9 - 2 + yOffset;
	}

	/** 水平居中位置。 */
	public static int x(int guiWidth, int textWidth) {
		return (guiWidth - textWidth) / 2;
	}

	/** 是否使用四向描边（关闭时由原版文字渲染器在右下 1 像素处绘制阴影）。 */
	public static boolean useOutline(boolean outline) {
		return outline;
	}
}
