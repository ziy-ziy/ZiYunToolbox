package zy.toolbox.client;

import net.minecraft.client.gui.GuiGraphicsExtractor;

/**
 * 由聊天栏的绘制访问类实现，用于取得底层 {@link GuiGraphicsExtractor} 来绘制头像。
 * 放在 mixin 包之外，避免混入类直接引用混入包内非混入类。
 */
public interface ChatGraphicsHolder {
	GuiGraphicsExtractor ziyunToolbox$graphics();
}
