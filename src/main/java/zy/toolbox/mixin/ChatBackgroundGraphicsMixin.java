package zy.toolbox.mixin;

import net.minecraft.client.gui.GuiGraphicsExtractor;

import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;

import zy.toolbox.client.ChatGraphicsHolder;

/**
 * 让聊天栏未打开时的绘制访问类（后台绘制）暴露底层 {@link GuiGraphicsExtractor}。
 */
@Mixin(targets = "net.minecraft.client.gui.components.ChatComponent$DrawingBackgroundGraphicsAccess")
public abstract class ChatBackgroundGraphicsMixin implements ChatGraphicsHolder {
	@Shadow
	@Final
	private GuiGraphicsExtractor graphics;

	@Override
	public GuiGraphicsExtractor ziyunToolbox$graphics() {
		return graphics;
	}
}
