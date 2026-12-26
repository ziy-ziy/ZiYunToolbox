package zy.toolbox.mixin;

import java.util.List;

import net.minecraft.client.gui.components.ChatComponent;
import net.minecraft.client.multiplayer.chat.GuiMessage;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/**
 * 读取聊天栏当前显示的行列表与滚动位置，供聊天头像判断消息的第一行。
 */
@Mixin(ChatComponent.class)
public interface ChatComponentAccessor {
	@Accessor("trimmedMessages")
	List<GuiMessage.Line> ziyunToolbox$trimmedMessages();

	@Accessor("chatScrollbarPos")
	int ziyunToolbox$chatScrollbarPos();
}
