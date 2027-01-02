package zy.stb.feature.hud;

/**
 * 数字 Ping 的纯文本 / 颜色计算：未知延迟显示灰色 {@code ?}，其余显示毫秒数并按延迟高低着色
 * （低于 100ms 绿色、100ms 到 200ms 黄色、200ms 及以上红色）。
 */
public final class PingText {
	public static final String UNKNOWN_TEXT = "?";
	public static final int COLOR_UNKNOWN = 0xFFAAAAAA;
	public static final int COLOR_GOOD = 0xFF55FF55;
	public static final int COLOR_MEDIUM = 0xFFFFFF55;
	public static final int COLOR_BAD = 0xFFFF5555;

	private static final int LATENCY_MEDIUM_MS = 100;
	private static final int LATENCY_BAD_MS = 200;

	private PingText() {
	}

	/** 延迟（毫秒）对应的显示文本：未知延迟（负数）为 {@code ?}，否则为带单位的毫秒数。 */
	public static String text(int latency) {
		return latency < 0 ? UNKNOWN_TEXT : latency + "ms";
	}

	/** 延迟（毫秒）对应的颜色。 */
	public static int color(int latency) {
		if (latency < 0) {
			return COLOR_UNKNOWN;
		}
		if (latency >= LATENCY_BAD_MS) {
			return COLOR_BAD;
		}
		if (latency >= LATENCY_MEDIUM_MS) {
			return COLOR_MEDIUM;
		}
		return COLOR_GOOD;
	}
}
