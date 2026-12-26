package zy.toolbox.mixin;

import com.mojang.blaze3d.platform.Window;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.advancements.AdvancementTabType;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import zy.toolbox.feature.AdvancementScaleFeature;

/**
 * 进度界面调整：页签仍挂在窗口四边。{@code getX} / {@code getY} 返回相对窗口左上角的偏移，
 * 这里加上放大后窗口的偏移，右侧 / 下侧页签再分别加上多出的宽 / 高；
 * 调用方仍按原版方式叠加 leftPos / topPos，绘制、悬停判定与图标位置因此保持一致。
 */
@Mixin(AdvancementTabType.class)
public abstract class AdvancementTabTypeScaleMixin {
	@Inject(method = "getX", at = @At("RETURN"), cancellable = true)
	private void ziyunToolbox$getX(int index, CallbackInfoReturnable<Integer> cir) {
		Window window = Minecraft.getInstance().getWindow();
		int screenWidth = window.getGuiScaledWidth();
		int screenHeight = window.getGuiScaledHeight();
		int x = cir.getReturnValue() + AdvancementScaleFeature.windowOffsetX(screenWidth, screenHeight);
		if ((Object)this == AdvancementTabType.RIGHT) {
			x += AdvancementScaleFeature.extraWidth(screenWidth, screenHeight);
		}
		cir.setReturnValue(x);
	}

	@Inject(method = "getY", at = @At("RETURN"), cancellable = true)
	private void ziyunToolbox$getY(int index, CallbackInfoReturnable<Integer> cir) {
		Window window = Minecraft.getInstance().getWindow();
		int screenWidth = window.getGuiScaledWidth();
		int screenHeight = window.getGuiScaledHeight();
		int y = cir.getReturnValue() + AdvancementScaleFeature.windowOffsetY(screenWidth, screenHeight);
		if ((Object)this == AdvancementTabType.BELOW) {
			y += AdvancementScaleFeature.extraHeight(screenWidth, screenHeight);
		}
		cir.setReturnValue(y);
	}
}
