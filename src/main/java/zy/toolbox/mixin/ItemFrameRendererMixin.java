package zy.toolbox.mixin;

import net.minecraft.client.renderer.block.BlockModelRenderState;
import net.minecraft.client.renderer.entity.ItemFrameRenderer;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

import zy.toolbox.feature.ToggleFeature;

/**
 * 隐藏展示框：跳过展示框框体（含荧光展示框）的渲染，只保留框内物品与地图。
 *
 * <p>只让框体模型按「空」处理，不取消整个 {@code submit}，也不移除实体：
 * 物品照常显示，展示框的碰撞箱与交互也都还在，只是框体本身看不见。</p>
 */
@Mixin(ItemFrameRenderer.class)
public class ItemFrameRendererMixin {
	@Redirect(
			method = "submit(Lnet/minecraft/client/renderer/entity/state/ItemFrameRenderState;Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;Lnet/minecraft/client/renderer/state/level/CameraRenderState;)V",
			at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/block/BlockModelRenderState;isEmpty()Z")
	)
	private boolean ziyunToolbox$hideFrameModel(BlockModelRenderState frameModel) {
		// 框体按空模型处理，submit 会跳过框体绘制，后续物品渲染保持不变
		return ToggleFeature.HIDE_ITEM_FRAMES.isEnabled() || frameModel.isEmpty();
	}
}
