package zy.toolbox.mixin;

import com.mojang.blaze3d.platform.Window;

import net.minecraft.advancements.DisplayInfo;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.advancements.AdvancementWidget;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.ModifyConstant;
import org.spongepowered.asm.mixin.injection.Redirect;

import zy.toolbox.feature.AdvancementScaleFeature;
import zy.toolbox.feature.ToggleFeature;

/**
 * 进度节点：进度界面调整（悬浮详情框翻转判定）与显示所有进度（忽略 hidden 标记）。
 *
 * <p>悬浮详情框的上下翻转判定改用放大后的内容区高度，避免详情框在放大后的进度树底部超出内容区或过早翻到上方。</p>
 * <p>显示所有进度：忽略进度的 {@code hidden} 标记，使隐藏进度也参与绘制并响应鼠标悬停（可查看名称与描述）。</p>
 */
@Mixin(AdvancementWidget.class)
public abstract class AdvancementWidgetMixin {
	@ModifyConstant(method = "extractHover", constant = @Constant(intValue = 113))
	private int ziyunToolbox$hoverHeight(int original) {
		Window window = Minecraft.getInstance().getWindow();
		return AdvancementScaleFeature.insideHeight(window.getGuiScaledWidth(), window.getGuiScaledHeight());
	}

	/** 绘制进度节点时不再跳过隐藏且未完成的进度 */
	@Redirect(
			method = "extractRenderState",
			at = @At(value = "INVOKE", target = "Lnet/minecraft/advancements/DisplayInfo;hidden()Z")
	)
	private boolean ziyunToolbox$showHiddenNode(DisplayInfo display) {
		return !ToggleFeature.SHOW_ALL_ADVANCEMENTS.isEnabled() && display.hidden();
	}

	/** 悬停判定同样忽略隐藏标记，使隐藏进度可被悬浮查看详情 */
	@Redirect(
			method = "isMouseOver",
			at = @At(value = "INVOKE", target = "Lnet/minecraft/advancements/DisplayInfo;hidden()Z")
	)
	private boolean ziyunToolbox$hoverHiddenNode(DisplayInfo display) {
		return !ToggleFeature.SHOW_ALL_ADVANCEMENTS.isEnabled() && display.hidden();
	}
}
