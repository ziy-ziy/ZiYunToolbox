package zy.toolbox.mixin;

import java.time.Instant;

import com.mojang.authlib.GameProfile;

import net.minecraft.client.multiplayer.chat.ChatListener;
import net.minecraft.network.chat.ChatType;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.PlayerChatMessage;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import zy.toolbox.feature.ChatLocatorAvatarFeature;

/**
 * 聊天栏头像：玩家聊天消息加入聊天栏前记下发送者，供渲染时在玩家名称前绘制头像。
 */
@Mixin(ChatListener.class)
public abstract class ChatListenerAvatarMixin {
	@Inject(method = "showMessageToPlayer", at = @At("HEAD"))
	private void ziyunToolbox$beginPlayerMessage(ChatType.Bound bound, PlayerChatMessage message, Component content,
			GameProfile sender, boolean onlyShowSecure, Instant timestamp, CallbackInfoReturnable<Boolean> cir) {
		ChatLocatorAvatarFeature.setPendingSender(message.sender());
	}

	@Inject(method = "showMessageToPlayer", at = @At("RETURN"))
	private void ziyunToolbox$endPlayerMessage(ChatType.Bound bound, PlayerChatMessage message, Component content,
			GameProfile sender, boolean onlyShowSecure, Instant timestamp, CallbackInfoReturnable<Boolean> cir) {
		ChatLocatorAvatarFeature.clearPendingSender();
	}
}
