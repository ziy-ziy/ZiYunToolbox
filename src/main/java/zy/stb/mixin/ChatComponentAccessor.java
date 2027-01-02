package zy.stb.mixin;

import java.util.List;

import net.minecraft.client.gui.components.ChatComponent;
import net.minecraft.client.multiplayer.chat.GuiMessage;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.Mixin;

/**
 * 读取聊天栏当前显示的行列表与滚动位置，供聊天头像判断消息的第一行。
 */
@Mixin(ChatComponent.class)
public interface ChatComponentAccessor {
	@Accessor("trimmedMessages")
	List<GuiMessage.Line> simpleToolbox$trimmedMessages();

	@Accessor("chatScrollbarPos")
	int simpleToolbox$chatScrollbarPos();
}
