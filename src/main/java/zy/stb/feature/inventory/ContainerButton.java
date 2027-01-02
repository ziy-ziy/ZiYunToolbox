package zy.stb.feature.inventory;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.resources.Identifier;

/**
 * 容器界面上的小图标按钮：一键整理与一键上移共用同一套尺寸、命中测试与悬停绘制。
 */
public final class ContainerButton {
	/** 按钮的点击热区边长，可见图标只有 3×3，热区大一些方便点击。 */
	public static final int SIZE = 9;
	/** 按钮与物品栏顶部的间距。 */
	public static final int GAP = 2;
	/** 可见图标的边长。 */
	public static final int ICON_SIZE = 3;
	/** 物品槽位的边长，用于计算物品栏区域的右边界。 */
	public static final int SLOT_SIZE = 16;

	private ContainerButton() {
	}

	/** 鼠标（GUI 坐标）是否落在按钮的点击热区内。 */
	public static boolean isOver(int x, int y, double mouseX, double mouseY) {
		return mouseX >= x && mouseX < x + SIZE && mouseY >= y && mouseY < y + SIZE;
	}

	/** 绘制按钮：鼠标悬停时切换到纹理下半部分的高亮图标。 */
	public static void draw(GuiGraphicsExtractor g, Identifier texture, int x, int y) {
		// 纹理上半（v 0~0.5）是常态图标，下半（v 0.5~1）是悬停图标
		int iconX = x + (SIZE - ICON_SIZE) / 2;
		int iconY = y + (SIZE - ICON_SIZE) / 2;
		float v0 = isOver(x, y, g.mouseX(), g.mouseY()) ? 0.5f : 0.0f;
		g.blit(texture, iconX, iconY, iconX + ICON_SIZE, iconY + ICON_SIZE, 0.0f, 1.0f, v0, v0 + 0.5f);
	}
}
