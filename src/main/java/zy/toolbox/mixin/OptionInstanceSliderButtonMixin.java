package zy.toolbox.mixin;

import net.minecraft.client.Minecraft;
import net.minecraft.client.OptionInstance;
import net.minecraft.client.Options;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.network.chat.Component;

import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import zy.toolbox.feature.FpsLimitFeature;

/**
 * 帧率上限功能开启后，原版「视频设置 → 最大帧率」显示为「自定义中」，
 * 因为此时实际限制由本模组接管，原版滑块数值已不再生效。
 */
@Mixin(OptionInstance.OptionInstanceSliderButton.class)
public abstract class OptionInstanceSliderButtonMixin {
	@Shadow
	@Final
	private OptionInstance<?> instance;

	@Inject(method = "updateMessage", at = @At("TAIL"))
	private void ziyunToolbox$showCustomFramerate(CallbackInfo ci) {
		if (!FpsLimitFeature.isEnabled()) {
			return;
		}
		if (instance == Minecraft.getInstance().options.framerateLimit()) {
			((AbstractWidget) (Object) this).setMessage(Options.genericValueLabel(
					Component.translatable("options.framerateLimit"),
					Component.translatable("gui.ziyuntoolbox.vanilla.custom")));
		}
	}
}
