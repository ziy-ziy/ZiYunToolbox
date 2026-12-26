package zy.toolbox.mixin;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.LoadingOverlay;
import net.minecraft.util.Mth;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import zy.toolbox.feature.ToggleFeature;

/**
 * 删除加载界面：资源重载覆盖层（启动、重载资源包等）只保留进度条，
 * 去掉标志、背景等其余内容。
 */
@Mixin(LoadingOverlay.class)
public class LoadingOverlayMixin {
	@Shadow
	private float currentProgress;

	/** 跳过原版背景与标志，只绘制进度条。 */
	@Inject(method = "extractRenderState", at = @At("HEAD"), cancellable = true)
	private void ziyunToolbox$hideLoadingScreen(GuiGraphicsExtractor graphics, CallbackInfo ci) {
		if (!ToggleFeature.NO_LOADING_SCREEN.isEnabled()) {
			return;
		}
		int guiWidth = graphics.guiWidth();
		int guiHeight = graphics.guiHeight();

		// 与原版进度条相同的位置和尺寸（半宽 = logoScale * 4 / 2）
		double logoScale = Math.min(guiWidth * 0.75, guiHeight) * 0.25;
		int halfWidth = (int) (logoScale * 2.0);
		int centerX = (int) (guiWidth * 0.5);
		int barY = (int) (guiHeight * 0.8325);
		int x1 = centerX - halfWidth;
		int x2 = centerX + halfWidth;
		int y1 = barY - 5;
		int y2 = barY + 5;

		int color = 0xFFFFFFFF;
		graphics.fill(x1, y1, x2, y1 + 1, color);
		graphics.fill(x1, y2 - 1, x2, y2, color);
		graphics.fill(x1, y1 + 1, x1 + 1, y2 - 1, color);
		graphics.fill(x2 - 1, y1 + 1, x2, y2 - 1, color);
		int filled = Mth.ceil((x2 - x1 - 4) * currentProgress);
		if (filled > 0) {
			graphics.fill(x1 + 2, y1 + 2, x1 + 2 + filled, y2 - 2, color);
		}
		ci.cancel();
	}
}
