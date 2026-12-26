package zy.toolbox.mixin;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.GuiPipeline;
import net.minecraft.client.gui.Hud;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import zy.toolbox.feature.AutoFishingFeature;
import zy.toolbox.feature.CustomCrosshairFeature;

/**
 * 自定义准星：开启后把 {@code Hud.extractCrosshair} 中的原版准星绘制替换为所选样式，
 * 其余判断（第一人称、旁观者、调试三维准星）与攻击指示器保持原版逻辑。
 * 同时负责自动钓鱼的挂机提示：自动钓鱼进行中时在准星下方显示提示文字。
 */
@Mixin(Hud.class)
public abstract class CrosshairMixin {
	/** 挂机提示文字颜色（白色，带阴影） */
	private static final int AFK_HINT_COLOR = 0xFFFFFFFF;
	/** 挂机提示文字与屏幕竖直中心线的间距（像素），位于准星下方 */
	private static final int AFK_HINT_OFFSET_Y = 12;

	@Redirect(method = "extractCrosshair", at = @At(value = "INVOKE", ordinal = 0,
			target = "Lnet/minecraft/client/gui/GuiGraphicsExtractor;blitSprite(Lnet/minecraft/client/gui/GuiPipeline;Lnet/minecraft/resources/Identifier;IIII)V"))
	private void ziyunToolbox$drawCustomCrosshair(GuiGraphicsExtractor graphics, GuiPipeline pipeline, Identifier sprite,
			int x, int y, int width, int height) {
		if (!CustomCrosshairFeature.isEnabled()) {
			graphics.blitSprite(pipeline, sprite, x, y, width, height);
			return;
		}
		int style = CustomCrosshairFeature.style();
		int size = CustomCrosshairFeature.displaySize(style);
		int texSize = CustomCrosshairFeature.TEXTURE_SIZE;
		int drawX = graphics.guiWidth() / 2 - size / 2;
		int drawY = graphics.guiHeight() / 2 - size / 2;
		// 用普通半透明混合而非原版反色混合，保留贴图白色像素的半透明度（与配置界面预览一致）
		graphics.blit(GuiPipeline.TEXTURED, CustomCrosshairFeature.texture(style),
				drawX, drawY, 0.0f, 0.0f, size, size, texSize, texSize, texSize, texSize);
	}

	@Inject(method = "extractCrosshair", at = @At("TAIL"))
	private void ziyunToolbox$drawAutoFishingHint(GuiGraphicsExtractor graphics, CallbackInfo ci) {
		if (!AutoFishingFeature.isEnabled() || !AutoFishingFeature.isAfkHint() || !AutoFishingFeature.isActive()) {
			return;
		}
		Minecraft minecraft = Minecraft.getInstance();
		LocalPlayer player = minecraft.player;
		if (player == null || player.isSpectator() || !minecraft.options.getCameraType().isFirstPerson()) {
			return;
		}
		Font font = minecraft.font;
		Component text = Component.translatable("gui.ziyuntoolbox.hud.autoFishing.active");
		int x = (graphics.guiWidth() - font.width(text)) / 2;
		int y = graphics.guiHeight() / 2 + AFK_HINT_OFFSET_Y;
		graphics.text(font, text, x, y, AFK_HINT_COLOR, true);
	}
}
