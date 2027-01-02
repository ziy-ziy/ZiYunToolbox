package zy.stb.mixin;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import zy.stb.feature.InventorySortFeature;
import zy.stb.feature.ToggleFeature;
import zy.stb.feature.inventory.InventoryTransferFeature;
import zy.stb.feature.inventory.ScreenOverlayPolicy;

/**
 * 界面绘制：容器界面的一键整理 / 一键上移按钮，以及物品栏背景模糊。
 *
 * <p>两个按钮都注入 {@code Screen} 的最终提取方法，在屏幕内容之后、延迟元素（物品提示框）之前绘制，
 * 保证按钮位于容器背景与物品之上，又不会盖住提示框。</p>
 *
 * <p>背景模糊：原版容器界面在 {@code extractTransparentBackground} 中铺一层深色渐变，
 * 会盖住模糊效果。开启功能时跳过该遮罩，仅标记模糊已渲染的世界；物品栏面板随后绘制，保持清晰。
 * Esc 暂停菜单的 25% 黑色菜单背景同样跳过。</p>
 */
@Mixin(Screen.class)
public abstract class ScreenMixin {
	@Shadow
	protected abstract void extractBlurredBackground(GuiGraphicsExtractor g);

	/** 一键整理：在容器界面上绘制整理按钮。 */
	@Inject(
			method = "extractRenderStateWithTooltipAndSubtitles",
			at = @At(value = "INVOKE",
					target = "Lnet/minecraft/client/gui/GuiGraphicsExtractor;extractDeferredElements()V")
	)
	private void simpleToolbox$extractSortButton(GuiGraphicsExtractor g, CallbackInfo ci) {
		if (ScreenOverlayPolicy.isContainerScreen((Object) this)) {
			InventorySortFeature.extractSortButton(g, (AbstractContainerScreen<?>) (Object) this);
		}
	}

	/** 一键上移：在存储容器界面的玩家背包上方绘制上移按钮。 */
	@Inject(
			method = "extractRenderStateWithTooltipAndSubtitles",
			at = @At(value = "INVOKE",
					target = "Lnet/minecraft/client/gui/GuiGraphicsExtractor;extractDeferredElements()V")
	)
	private void simpleToolbox$extractTransferButton(GuiGraphicsExtractor g, CallbackInfo ci) {
		if (ScreenOverlayPolicy.isContainerScreen((Object) this)) {
			InventoryTransferFeature.extractTransferButton(g, (AbstractContainerScreen<?>) (Object) this);
		}
	}

	@Inject(method = "extractTransparentBackground", at = @At("HEAD"), cancellable = true)
	private void simpleToolbox$blurWithoutOverlay(GuiGraphicsExtractor g, CallbackInfo ci) {
		if (ScreenOverlayPolicy.shouldBlurWithoutOverlay(
				ScreenOverlayPolicy.isContainerScreen((Object) this),
				ToggleFeature.INVENTORY_BLUR.isEnabled())) {
			this.extractBlurredBackground(g);
			ci.cancel();
		}
	}

	@Inject(
			method = "extractMenuBackground(Lnet/minecraft/client/gui/GuiGraphicsExtractor;)V",
			at = @At("HEAD"),
			cancellable = true
	)
	private void simpleToolbox$blurPauseMenu(GuiGraphicsExtractor g, CallbackInfo ci) {
		if (ScreenOverlayPolicy.shouldSkipPauseMenuBackground(
				ScreenOverlayPolicy.isPauseScreen((Object) this),
				ToggleFeature.INVENTORY_BLUR.isEnabled())) {
			ci.cancel();
		}
	}
}
