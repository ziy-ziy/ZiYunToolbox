package zy.toolbox.mixin;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.packs.PackSelectionModel;
import net.minecraft.client.gui.screens.packs.TransferableSelectionList;

import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import zy.toolbox.feature.ToggleFeature;

/**
 * 无资源包警告：资源包 / 数据包选择界面里，去掉不兼容（过时）资源包图标周围的红色边框，
 * 并在点击选择它们时直接选中，跳过原版的「不兼容」确认弹窗。
 */
@Mixin(TransferableSelectionList.PackEntry.class)
public class PackSelectionWarningMixin {
	@Shadow
	@Final
	private PackSelectionModel.Entry pack;

	/** 隐藏不兼容资源包图标外的红色边框（extractContent 中的第一个 fill 调用）。 */
	@Redirect(
			method = "extractContent",
			at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/GuiGraphicsExtractor;fill(IIIII)V", ordinal = 0)
	)
	private void ziyunToolbox$hideOutdatedBorder(GuiGraphicsExtractor graphics, int x1, int y1, int x2, int y2, int color) {
		if (!ToggleFeature.NO_PACK_WARNING.isEnabled()) {
			graphics.fill(x1, y1, x2, y2, color);
		}
	}

	/** 选择不兼容资源包时跳过确认弹窗，直接应用。 */
	@Inject(method = "handlePackSelection", at = @At("HEAD"), cancellable = true)
	private void ziyunToolbox$skipWarning(CallbackInfo ci) {
		if (ToggleFeature.NO_PACK_WARNING.isEnabled() && !pack.getCompatibility().isCompatible()) {
			pack.select();
			ci.cancel();
		}
	}
}
