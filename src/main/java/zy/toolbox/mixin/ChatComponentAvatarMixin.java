package zy.toolbox.mixin;

import java.util.List;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.components.ChatComponent;
import net.minecraft.client.multiplayer.chat.GuiMessage;
import net.minecraft.client.multiplayer.chat.GuiMessageTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MessageSignature;
import net.minecraft.util.FormattedCharSequence;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import zy.toolbox.feature.ChatLocatorAvatarFeature;

/**
 * 聊天栏头像：记录玩家聊天消息的发送者，并在自动换行时为头像预留左侧缩进宽度。
 */
@Mixin(ChatComponent.class)
public abstract class ChatComponentAvatarMixin {
	/** 文字缩进宽度（像素），与 ChatAvatarLineMixin 中的头像缩进保持一致 */
	private static final int AVATAR_INDENT = 12;

	@Inject(method = "addPlayerMessage", at = @At("HEAD"))
	private void ziyunToolbox$trackSender(Component content, MessageSignature signature, GuiMessageTag tag, CallbackInfo ci) {
		ChatLocatorAvatarFeature.trackMessage(content);
	}

	/** 有头像的消息换行时减去头像缩进宽度，避免首行文字超出聊天栏背景。 */
	@Redirect(method = "addMessageToDisplayQueue", at = @At(value = "INVOKE",
			target = "Lnet/minecraft/client/multiplayer/chat/GuiMessage;splitLines(Lnet/minecraft/client/gui/Font;I)Ljava/util/List;"))
	private List<FormattedCharSequence> ziyunToolbox$reserveAvatarIndent(GuiMessage message, Font font, int width) {
		if (ChatLocatorAvatarFeature.chatAvatar(message.content()) != null) {
			width = Math.max(1, width - AVATAR_INDENT);
		}
		return message.splitLines(font, width);
	}
}
