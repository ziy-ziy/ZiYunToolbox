package zy.stb.mixin;

import java.util.List;

import net.minecraft.client.gui.components.ChatComponent;
import net.minecraft.client.gui.components.PlayerFaceExtractor;
import net.minecraft.client.multiplayer.chat.GuiMessage;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;
import net.minecraft.util.ARGB;
import net.minecraft.util.FormattedCharSequence;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;

import zy.stb.client.ChatGraphicsHolder;
import zy.stb.feature.ChatLocatorAvatarFeature;

/**
 * 聊天栏头像：在玩家聊天消息的首行左侧绘制发送者头像，并把该消息的文字整体右移让出头像位置。
 * 仅在实际绘制（前景/后台）时绘制头像；收集点击区域时不绘制。
 */
@Mixin(targets = "net.minecraft.client.gui.components.ChatComponent$1")
public abstract class ChatAvatarLineMixin {
	/** 头像尺寸（像素） */
	private static final int AVATAR_SIZE = 8;
	/** 文字缩进宽度（像素）：头像 + 间隔 */
	private static final int AVATAR_INDENT = AVATAR_SIZE + 4;
	/** 文字缩进内容（3 个空格 = 12 像素） */
	private static final String INDENT = "   ";

	@Shadow
	@Final
	private int val$chatBottom;

	@Shadow
	@Final
	private int val$entryHeight;

	@Shadow
	@Final
	private int val$entryBottomToMessageY;

	@Shadow
	@Final
	private ChatComponent.ChatGraphicsAccess val$graphics;

	@Shadow
	@Final
	private float val$textOpacity;

	@Shadow
	@Final
	private ChatComponent this$0;

	/** 同一行在同一次 accept 调用内会多次查询头像：缓存本次结果，避免重复查配置和玩家列表 */
	@Unique
	private Component simpleToolbox$cachedAvatarContent;
	@Unique
	private PlayerInfo simpleToolbox$cachedAvatarInfo;
	@Unique
	private boolean simpleToolbox$avatarResolved;

	/** 查询消息内容的发送者头像；同一内容对象直接复用上次结果 */
	@Unique
	private PlayerInfo simpleToolbox$avatarOf(Component content) {
		if (simpleToolbox$avatarResolved && content == simpleToolbox$cachedAvatarContent) {
			return simpleToolbox$cachedAvatarInfo;
		}
		PlayerInfo info = ChatLocatorAvatarFeature.chatAvatar(content);
		simpleToolbox$cachedAvatarContent = content;
		simpleToolbox$cachedAvatarInfo = info;
		simpleToolbox$avatarResolved = true;
		return info;
	}

	@Inject(method = "accept", at = @At("HEAD"))
	private void simpleToolbox$drawAvatar(GuiMessage.Line line, int index, float alpha, CallbackInfo ci) {
		// 每次 accept 重新解析一次，避免玩家信息变化后读到旧缓存
		simpleToolbox$avatarResolved = false;
		PlayerInfo info = simpleToolbox$avatarOf(line.parent().content());
		if (!(val$graphics instanceof ChatGraphicsHolder holder)) {
			return;
		}
		if (info == null || !isFirstLine(line, index)) {
			return;
		}
		float opacity = alpha * val$textOpacity;
		if (opacity <= 1.0E-5f) {
			return;
		}
		int y = val$chatBottom - index * val$entryHeight - val$entryBottomToMessageY;
		int color = ARGB.color((int) (opacity * 255.0f), 255, 255, 255);
		PlayerFaceExtractor.extractRenderState(holder.simpleToolbox$graphics(), info.getSkin().body().texturePath(),
				0, y, AVATAR_SIZE, info.showHat(), false, color);
	}

	@Redirect(method = "accept", at = @At(value = "INVOKE",
			target = "Lnet/minecraft/client/multiplayer/chat/GuiMessage$Line;content()Lnet/minecraft/util/FormattedCharSequence;"))
	private FormattedCharSequence simpleToolbox$indentLine(GuiMessage.Line line) {
		FormattedCharSequence content = line.content();
		if (simpleToolbox$avatarOf(line.parent().content()) == null) {
			return content;
		}
		return FormattedCharSequence.composite(FormattedCharSequence.forward(INDENT, Style.EMPTY), content);
	}

	/** 有头像的消息，其附带标签图标也随文字右移缩进宽度，避免与文字重叠。 */
	@Redirect(method = "accept", at = @At(value = "INVOKE",
			target = "Lnet/minecraft/client/multiplayer/chat/GuiMessage$Line;getTagIconLeft(Lnet/minecraft/client/gui/Font;)I"))
	private int simpleToolbox$indentTagIcon(GuiMessage.Line line, net.minecraft.client.gui.Font font) {
		int x = line.getTagIconLeft(font);
		return simpleToolbox$avatarOf(line.parent().content()) != null ? x + AVATAR_INDENT : x;
	}

	/** 多行消息只有最上方一行绘制头像（行列表中新消息在前，首行位于更大索引处）。 */
	private boolean isFirstLine(GuiMessage.Line line, int index) {
		List<GuiMessage.Line> lines = ((ChatComponentAccessor) this$0).simpleToolbox$trimmedMessages();
		int actualIndex = index + ((ChatComponentAccessor) this$0).simpleToolbox$chatScrollbarPos();
		return actualIndex + 1 >= lines.size() || lines.get(actualIndex + 1).parent() != line.parent();
	}
}
