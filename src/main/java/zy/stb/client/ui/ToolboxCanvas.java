package zy.stb.client.ui;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;

import zy.stb.client.ui.LayoutSpec.Palette;

/**
 * 纯代码直角画布：封装矩形填充、直角边框、正方形标记与整数倍文字绘制，并管理面板坐标映射与命中矩形。
 * 调用方须在抵消 GUI 缩放后的物理像素矩阵中使用本画布，所有位置参数均为设计稿坐标（1384×864）。
 */
public final class ToolboxCanvas {
	/** 折行结果缓存上限：避免列表页每帧对 18 张卡片简介重复逐字拼接测量字符串 */
	private static final int WRAP_CACHE_LIMIT = 256;

	private final Map<WrapKey, List<String>> wrapCache = new HashMap<>();
	private final WrapKey wrapLookup = new WrapKey();

	private static final class WrapKey {
		String text;
		float maxLogical;
		float scale;

		WrapKey() {
		}

		WrapKey(String text, float maxLogical, float scale) {
			this.text = text;
			this.maxLogical = maxLogical;
			this.scale = scale;
		}

		@Override
		public int hashCode() {
			return (text.hashCode() * 31 + Float.hashCode(maxLogical)) * 31 + Float.hashCode(scale);
		}

		@Override
		public boolean equals(Object o) {
			if (this == o) return true;
			if (!(o instanceof WrapKey k)) return false;
			return Float.compare(maxLogical, k.maxLogical) == 0
					&& Float.compare(scale, k.scale) == 0
					&& text.equals(k.text);
		}
	}

	public float bodyScale = 1f;
	public float headingScale = 1.5f;
	/** 内容区过渡动画的额外透明度乘数与纵向位移（物理像素），默认不影响绘制 */
	public float drawAlphaMul = 1f;
	public float contentOffsetPx = 0f;

	public float ox;
	public float oy;
	public float sx = 1f;
	public float sy = 1f;

	private GuiGraphicsExtractor g;
	private Font font;
	public Palette palette;
	public float opacity;

	public void begin(GuiGraphicsExtractor g, Font font, float physicalW, float physicalH, Palette palette, float opacity) {
		this.g = g;
		this.font = font;
		this.palette = palette;
		this.opacity = opacity;
		updateTransform(physicalW, physicalH);
		// 物理像素单位下取整数倍率（1080p 下正文 2、标题 3），窗口缩小按比例取整，笔画锐利不糊
		this.bodyScale = Math.max(1, Math.min(6, Math.round(2f * sy)));
		this.headingScale = Math.max(1, Math.min(8, Math.round(3f * sy)));
	}

	/** 更新面板物理像素映射参数（鼠标事件等非渲染路径也可安全调用）。 */
	public void updateTransform(float physicalW, float physicalH) {
		float w = physicalW * LayoutSpec.PANEL_RATIO;
		float h = physicalH * LayoutSpec.PANEL_RATIO;
		this.ox = (physicalW - w) * 0.5f;
		this.oy = (physicalH - h) * 0.5f;
		this.sx = w / LayoutSpec.DESIGN_WIDTH;
		this.sy = h / LayoutSpec.DESIGN_HEIGHT;
	}

	public GuiGraphicsExtractor graphics() {
		return g;
	}

	public float toDesignX(float physicalX) {
		return (physicalX - ox) / sx;
	}

	public float toDesignY(float physicalY) {
		return (physicalY - oy) / sy;
	}

	public int toScreenX(float dx) {
		return Math.round(ox + dx * sx);
	}

	public int toScreenY(float dy) {
		return Math.round(oy + dy * sy);
	}

	/**
	 * 视口裁剪矩形（传设计稿坐标）：内部抵消内容区过渡位移，使裁剪框固定在屏幕视口原位。
	 * enableScissor 会经 pose(1/guiScale) 变换并取整为整数 ScreenRectangle，导致边界向内收缩数个物理像素；
	 * 此处将四边向外安全外扩（远小于 32 设计单位内边距，且不越过顶部分割线与右侧滚动条），保证紧贴视口右缘的 1px 边框完整显示。
	 */
	public void enableViewportScissor(float dx0, float dy0, float dx1, float dy1) {
		g.enableScissor(
				Math.round(ox + dx0 * sx) - 4, Math.round(oy + dy0 * sy - contentOffsetPx) - 4,
				Math.round(ox + dx1 * sx) + 16, Math.round(oy + dy1 * sy - contentOffsetPx) + 8);
	}

	/** 绘制设计稿矩形（默认不乘面板不透明度，仅保留颜色自身 alpha 与过渡 alpha，用于分割线等固定线条）。 */
	public void fill(float x, float y, float w, float h, int fillArgb) {
		fillMul(x, y, w, h, fillArgb, 1f);
	}

	/** 绘制设计稿矩形并按指定系数缩放 alpha（需随背景不透明度变化的底色由调用方显式传 opacity）。 */
	public void fillMul(float x, float y, float w, float h, int fillArgb, float alphaMul) {
		if (fillArgb == 0 || w <= 0f || h <= 0f) return;
		g.fill(toScreenX(x), toScreenY(y), toScreenX(x + w), toScreenY(y + h),
				Palette.withAlpha(fillArgb, alphaMul * drawAlphaMul));
	}

	/**
	 * 直角矩形控件底板：填充乘面板不透明度，1 物理像素直角边框默认保持清晰。
	 * 四条边像素互不重叠，保证直角外框干净无叠色。
	 */
	public void rect(float x, float y, float w, float h, int fillArgb, int borderArgb) {
		int x0 = toScreenX(x);
		int y0 = toScreenY(y);
		int x1 = toScreenX(x + w);
		int y1 = toScreenY(y + h);
		if (fillArgb != 0) {
			g.fill(x0, y0, x1, y1, Palette.withAlpha(fillArgb, opacity * drawAlphaMul));
		}
		if (borderArgb != 0 && x1 - x0 >= 2 && y1 - y0 >= 2) {
			int bc = Palette.withAlpha(borderArgb, drawAlphaMul);
			g.fill(x0, y0, x1, y0 + 1, bc);
			g.fill(x0, y1 - 1, x1, y1, bc);
			g.fill(x0, y0 + 1, x0 + 1, y1 - 1, bc);
			g.fill(x1 - 1, y0 + 1, x1, y1 - 1, bc);
		}
	}

	/**
	 * 绘制严格等宽物理像素正方形收藏标记（中心对齐 designX + size/2, designY + size/2）。
	 * 未收藏为 1 物理像素空心边框，已收藏为实心填充，直接复用 g.fill 无多边形计算开销。
	 */
	public void square(float designX, float designY, float sizeDesign, boolean filled, int colorArgb) {
		int side = Math.max(4, Math.round(sizeDesign * Math.min(sx, sy)));
		int cx = toScreenX(designX + sizeDesign * 0.5f);
		int cy = toScreenY(designY + sizeDesign * 0.5f);
		int x0 = cx - side / 2;
		int y0 = cy - side / 2;
		int x1 = x0 + side;
		int y1 = y0 + side;
		int color = Palette.withAlpha(colorArgb, drawAlphaMul);
		if (filled) {
			g.fill(x0, y0, x1, y1, color);
		} else {
			g.fill(x0, y0, x1, y0 + 1, color);
			g.fill(x0, y1 - 1, x1, y1, color);
			g.fill(x0, y0 + 1, x0 + 1, y1 - 1, color);
			g.fill(x1 - 1, y0 + 1, x1, y1 - 1, color);
		}
	}

	/** 绘制与 {@link #square} 完全同心、严格 1:1 物理像素的正方形 1px 外框（不受面板横纵比差异拉伸）。 */
	public void squareOutline(float designX, float designY, float sizeDesign, int colorArgb) {
		squareOutline(designX, designY, sizeDesign, 1, colorArgb);
	}

	/** 绘制指定像素厚度（thicknessPx）的同心物理像素正方形外框；边线从外边界向内绘制，内孔尺寸为边长减 2 倍厚度。 */
	public void squareOutline(float designX, float designY, float sizeDesign, int thicknessPx, int colorArgb) {
		int side = Math.max(4, Math.round(sizeDesign * Math.min(sx, sy)));
		int t = Math.max(1, Math.min(thicknessPx, side / 2));
		int cx = toScreenX(designX + sizeDesign * 0.5f);
		int cy = toScreenY(designY + sizeDesign * 0.5f);
		int x0 = cx - side / 2;
		int y0 = cy - side / 2;
		int x1 = x0 + side;
		int y1 = y0 + side;
		int color = Palette.withAlpha(colorArgb, drawAlphaMul);
		g.fill(x0, y0, x1, y0 + t, color);
		g.fill(x0, y1 - t, x1, y1, color);
		g.fill(x0, y0 + t, x0 + t, y1 - t, color);
		g.fill(x1 - t, y0 + t, x1, y1 - t, color);
	}

	/** 绘制功能贴图（如准星样式缩略图）到指定设计稿矩形区域；纹理自动加载并受当前视口裁剪约束。 */
	public void image(net.minecraft.resources.Identifier id, float dx, float dy, float dw, float dh) {
		g.blit(id, toScreenX(dx), toScreenY(dy), toScreenX(dx + dw), toScreenY(dy + dh), 0f, 1f, 0f, 1f);
	}

	/** 设计稿坐标绘制整串文字（整数倍缩放 + 物理坐标取整，强制 Unicode 下清晰不挤字）。 */
	public void text(float designX, float designY, int colorArgb, String text, float scale) {
		int tx = toScreenX(designX);
		int ty = toScreenY(designY);
		g.pose().pushMatrix();
		g.pose().translate(tx, ty);
		g.pose().scale(scale, scale);
		g.text(font, text, 0, 0, Palette.withAlpha(colorArgb, drawAlphaMul), false);
		g.pose().popMatrix();
	}

	public void textBody(float designX, float designY, int colorArgb, String text) {
		text(designX, designY, colorArgb, text, bodyScale);
	}

	public void textHeading(float designX, float designY, int colorArgb, String text) {
		text(designX, designY, colorArgb, text, headingScale);
	}

	public float textWidthDesign(String text, float scale) {
		return font.width(text) * scale / sx;
	}

	public float lineHeightDesign(float scale) {
		return font.lineHeight * scale / sy;
	}

	public float headingLineH() {
		return lineHeightDesign(headingScale);
	}

	public float bodyLineH() {
		return lineHeightDesign(bodyScale);
	}

	public float centeredTextY(float boxY, float boxH, float scale) {
		return boxY + (boxH - lineHeightDesign(scale)) * 0.5f;
	}

	/** 按最大设计稿宽度对文本折行（带结果缓存，仅在文案、字号或宽度变化时重新计算）。 */
	public List<String> wrapText(String text, float maxDesignWidth, float scale) {
		if (text == null || text.isEmpty()) return List.of();
		float maxLogical = Math.max(8f, maxDesignWidth * sx);
		wrapLookup.text = text;
		wrapLookup.maxLogical = maxLogical;
		wrapLookup.scale = scale;
		List<String> cached = wrapCache.get(wrapLookup);
		if (cached != null) return cached;

		List<String> lines = computeWrap(text, maxLogical, scale);
		if (wrapCache.size() >= WRAP_CACHE_LIMIT) wrapCache.clear();
		wrapCache.put(new WrapKey(text, maxLogical, scale), lines);
		return lines;
	}

	private List<String> computeWrap(String text, float maxLogical, float scale) {
		List<String> lines = new ArrayList<>();
		StringBuilder line = new StringBuilder();
		for (int offset = 0; offset < text.length();) {
			int cp = text.codePointAt(offset);
			int step = Character.charCount(cp);
			if (cp == '\n') {
				lines.add(line.toString());
				line.setLength(0);
				offset += step;
				continue;
			}
			String ch = new String(Character.toChars(cp));
			String candidate = line + ch;
			if (line.length() > 0 && font.width(candidate) * scale > maxLogical) {
				lines.add(line.toString());
				line.setLength(0);
			}
			line.append(ch);
			offset += step;
		}
		lines.add(line.toString());
		return List.copyOf(lines);
	}

	/** 设计稿坐标下的轴对齐矩形（用于控件命中检测，原地更新复用）。 */
	public static final class Bounds {
		public float x;
		public float y;
		public float w;
		public float h;

		public Bounds set(float x, float y, float w, float h) {
			this.x = x;
			this.y = y;
			this.w = w;
			this.h = h;
			return this;
		}

		public boolean contains(float px, float py) {
			return px >= x && px < x + w && py >= y && py < y + h;
		}
	}
}