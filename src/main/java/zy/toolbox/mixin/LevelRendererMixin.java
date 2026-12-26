package zy.toolbox.mixin;

import com.mojang.blaze3d.vertex.PoseStack;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.level.BlockOutlineRenderState;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.state.level.LevelRenderState;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.Vec3;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import zy.toolbox.feature.CustomOutlineFeature;

/**
 * 方块描边：自定义描边开启时接管原版选中方块轮廓的提交。
 *
 * <p>仍通过 {@link SubmitNodeCollector#submitShapeOutline} 提交，
 * 继续使用原版的形状轮廓渲染管线，颜色与渐变由
 * {@link ShapeOutlineFeatureRendererMixin} 在渲染阶段按顶点计算。</p>
 *
 * <p>始终使用半透明折线渲染类型（开启改进透明度时使用不写深度的变体），
 * 即使原版开启了高对比度方块描边，也不会切到无混合的深度偏移管线，
 * 从而保证顶点 alpha（描边不透明度）始终生效。</p>
 *
 * <p>注入点选在 {@code pushPose()} 调用处而不是方法开头：Fabric API 在更早的
 * {@code cameraRenderState.pos} 字段读取处触发 {@code LevelRenderEvents.BEFORE_BLOCK_OUTLINE}
 * 事件，其他模组（例如连锁采集）会借该事件提交自己的世界描边并在事件返回 false 时取消原版描边。
 * 若在方法开头直接取消，该事件不会触发，其他模组的描边就会一起消失；
 * 放在 {@code pushPose()} 处则事件先执行、未被取消时再接管原版描边。</p>
 */
@Mixin(LevelRenderer.class)
public abstract class LevelRendererMixin {
	@Inject(method = "submitBlockOutline",
			at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/vertex/PoseStack;pushPose()V"),
			cancellable = true)
	private void ziyuntoolbox$customBlockOutline(PoseStack poseStack, SubmitNodeCollector collector,
			LevelRenderState state, CallbackInfo ci) {
		if (!CustomOutlineFeature.isEnabled()) {
			return;
		}
		CameraRenderState camera = state.cameraRenderState;
		if (camera == null || camera.pos == null) {
			return;
		}
		ci.cancel();

		BlockOutlineRenderState outline = state.blockOutlineRenderState;
		if (outline == null) {
			return;
		}
		RenderType renderType = Minecraft.getInstance().gameRenderer.useImprovedTransparency()
				? RenderTypes.linesTranslucentNoDepthWrite()
				: RenderTypes.linesTranslucent();
		int color = CustomOutlineFeature.submitColor();
		float width = CustomOutlineFeature.width();
		Vec3 cameraPos = camera.pos;
		BlockPos pos = outline.pos();
		poseStack.pushPose();
		poseStack.translate(pos.getX() - cameraPos.x, pos.getY() - cameraPos.y, pos.getZ() - cameraPos.z);
		collector.submitShapeOutline(poseStack, outline.shape(), renderType, color, width, outline.isTranslucent());
		poseStack.popPose();
	}
}
