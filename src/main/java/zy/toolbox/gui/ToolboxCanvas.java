package zy.toolbox.gui;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import imgui.ImDrawList;
import imgui.ImFont;
import imgui.flag.ImDrawFlags;

/** 文本宽度测量（按字体与字号缓存，界面重绘时复用，字体或字号变化时清空）。 */
final class TextContext {
	private ImFont font;
	int fontPx;
	private final Map<String, Float> widths = new HashMap<>();

	void update(ImFont font, int fontPx) {
		if (this.font == font && this.fontPx == fontPx) return;
		this.font = font;
		this.fontPx = fontPx;
		widths.clear();
	}

	private static final int WIDTH_CACHE_LIMIT = 4096;

	float width(String text) {
		Float cached = widths.get(text);
		if (cached != null) return cached;
		ImFont f = font;
		float w = f == null ? 0f : f.calcTextSizeAX(fontPx, Float.MAX_VALUE, 0f, text);
		if (widths.size() >= WIDTH_CACHE_LIMIT) {
			widths.clear();
		}
		widths.put(text, w);
		return w;
	}
}

/**
 * 设计稿坐标 (1384x864) 到窗口逻辑像素的映射，并封装 ImDrawList 的绘制操作。
 * 面板占屏幕 80%：sx / sy 把设计稿铺满面板。
 * {@code opacity} 为半透明设置（底色与控件的透明度），{@code radiusScale} 为圆角设置相对基准圆角的缩放。
 */
final class ToolboxCanvas {
	ImDrawList dl;
	ImFont font;
	TextContext tc;
	float ox;
	float oy;
	float sx;
	float sy;
	float opacity;
	private float radiusScale;
	/** 本帧使用的配色（每帧刷新一次，绘制过程中不再反复查询主题） */
	ToolboxArt.Palette palette = ToolboxArt.DARK;

	ToolboxCanvas() {
	}

	/** 复用同一个画布对象，避免每帧分配；返回自身便于链式调用 */
	ToolboxCanvas update(ImDrawList dl, ImFont font, TextContext tc, float ox, float oy, float sx, float sy,
			float opacity, float radiusScale) {
		this.dl = dl;
		this.font = font;
		this.tc = tc;
		this.ox = ox;
		this.oy = oy;
		this.sx = sx;
		this.sy = sy;
		this.opacity = opacity;
		this.radiusScale = Math.max(radiusScale, 0f);
		this.palette = ToolboxArt.current();
		return this;
	}

	int fontPx() {
		return tc.fontPx;
	}

	/** 当前字号在设计稿坐标下的行高。 */
	float lineH() {
		return tc.fontPx / sy;
	}

	float borderPx() {
		return Math.max(1f, Math.min(sx, sy));
	}

	float px(float x) {
		return ox + x * sx;
	}

	float py(float y) {
		return oy + y * sy;
	}

	int col(int argb) {
		return col(argb, 1f);
	}

	int col(int argb, float mul) {
		return imCol(argb, mul);
	}

	void fill(float x0, float y0, float x1, float y1, int color) {
		fill(x0, y0, x1, y1, color, 1f);
	}

	void fill(float x0, float y0, float x1, float y1, int color, float mul) {
		dl.addRectFilled(px(x0), py(y0), px(x1), py(y1), col(color, mul));
	}

	/**
	 * 圆角矩形：{@code fillArgb}/{@code borderArgb} 为 0 表示不绘制对应部分（颜色本身带 alpha，
	 * 不透明颜色不会等于 0），避免使用 {@code Integer} 拆箱/装箱和空值判断。
	 */
	void round(float x, float y, float w, float h, float radius, int fillArgb, int borderArgb) {
		round(x, y, w, h, radius, fillArgb, borderArgb, 1f, 1f);
	}

	void round(float x, float y, float w, float h, float radius, int fillArgb, int borderArgb,
			float fillMul, float strokeMul) {
		float x0 = px(x);
		float y0 = py(y);
		float x1 = px(x + w);
		float y1 = py(y + h);
		float r = radius * radiusScale * Math.min(sx, sy);
		if (fillArgb != 0) dl.addRectFilled(x0, y0, x1, y1, col(fillArgb, fillMul), r, ImDrawFlags.RoundCornersAll);
		if (borderArgb != 0) dl.addRect(x0, y0, x1, y1, col(borderArgb, strokeMul), r, ImDrawFlags.RoundCornersAll, borderPx());
	}

	void text(float x, float y, int color, String str) {
		dl.addText(font, tc.fontPx, px(x), py(y), col(color), str);
	}

	void centeredText(float x, float y, float w, float h, int color, String str) {
		float tw = tc.width(str);
		float tx = px(x) + (w * sx - tw) * 0.5f;
		float ty = py(y) + (h * sy - tc.fontPx) * 0.5f;
		dl.addText(font, tc.fontPx, tx, ty, col(color), str);
	}

	void image(long id, float x, float y, float w, float h) {
		if (id == 0L) return;
		// addImage 的四个坐标是左上/右下角（pMin/pMax），不是宽高
		dl.addImage(id, px(x), py(y), px(x + w), py(y + h), 0f, 0f, 1f, 1f, 0xFFFFFFFF);
	}

	/** 换行结果缓存：界面重绘时文本、宽度与字号通常不变，避免每帧重新逐字符测量（O(n^2) 次 JNI 调用）。 */
	private record WrapKey(ImFont font, int fontPx, float maxWidthPx, String text) {
	}

	private static final int WRAP_CACHE_LIMIT = 256;
	private static final Map<WrapKey, List<String>> WRAP_CACHE = new LinkedHashMap<>(64, 0.75f, true) {
		@Override
		protected boolean removeEldestEntry(Map.Entry<WrapKey, List<String>> eldest) {
			return size() > WRAP_CACHE_LIMIT;
		}
	};

	/** 按像素宽度逐字符换行（中文按字、英文按字符；保留显式换行）。 */
	List<String> wrapText(String text, float maxWidthPx) {
		WrapKey key = new WrapKey(font, tc.fontPx, maxWidthPx, text);
		List<String> cached = WRAP_CACHE.get(key);
		if (cached != null) return cached;
		List<String> lines = new ArrayList<>();
		if (text.isEmpty()) {
			List<String> empty = List.of();
			WRAP_CACHE.put(key, empty);
			return empty;
		}
		int start = 0;
		int i = 0;
		while (i < text.length()) {
			if (text.charAt(i) == '\n') {
				lines.add(text.substring(start, i));
				i++;
				start = i;
				continue;
			}
			int cpLen = Character.charCount(text.codePointAt(i));
			int end = Math.min(i + cpLen, text.length());
			if (i > start && tc.width(text.substring(start, end)) > maxWidthPx) {
				lines.add(text.substring(start, i));
				start = i;
			}
			i = end;
		}
		if (start < text.length()) lines.add(text.substring(start));
		List<String> result = List.copyOf(lines);
		WRAP_CACHE.put(key, result);
		return result;
	}

	/**
	 * 绘制五角星图标（左上角 x,y，边长 size，设计稿坐标）。
	 * {@code filled} 为 true 时用同一颜色填充并描边（实心星），否则只描边（空心星）。
	 */
	void star(float x, float y, float size, boolean filled, int colorArgb, float mul) {
		float cx = px(x) + size * sx * 0.5f;
		float cy = py(y) + size * sy * 0.5f;
		float outer = Math.min(sx, sy) * size * 0.5f;
		float inner = outer * 0.382f;
		int argb = col(colorArgb, mul);
		float thickness = Math.max(1.25f, Math.min(sx, sy) * 1.5f);
		dl.pathClear();
		addStarPoints(dl, cx, cy, outer, inner);
		if (filled) {
			// 五角星是凹多边形，不能用只适用于凸多边形的 pathFillConvex
			dl.pathFillConcave(argb);
			// pathFillConcave 会清空路径，描边前重新添加顶点
			addStarPoints(dl, cx, cy, outer, inner);
		}
		dl.pathStroke(argb, ImDrawFlags.Closed, thickness);
		dl.pathClear();
	}

	/** 按顺时针添加五角星的 10 个顶点（外角与内角交替） */
	private static void addStarPoints(ImDrawList dl, float cx, float cy, float outer, float inner) {
		for (int i = 0; i < 10; i++) {
			double angle = Math.toRadians(-90.0 + i * 36.0);
			float radius = (i % 2 == 0) ? outer : inner;
			dl.pathLineTo(cx + (float) Math.cos(angle) * radius, cy + (float) Math.sin(angle) * radius);
		}
	}

	/** ARGB -> ImGui IM_COL32 (0xAABBGGRR)，并按 mul 缩放透明度。 */
	static int imCol(int argb, float mul) {
		float m = Math.max(0f, Math.min(1f, mul));
		int a = Math.max(0, Math.min(255, Math.round(((argb >>> 24) & 0xFF) * m)));
		int r = (argb >>> 16) & 0xFF;
		int g = (argb >>> 8) & 0xFF;
		int b = argb & 0xFF;
		return (a << 24) | (b << 16) | (g << 8) | r;
	}
}
