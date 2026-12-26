package zy.toolbox.mixin;

import java.util.List;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;

import net.minecraft.client.renderer.feature.FeatureFrameContext;
import net.minecraft.client.renderer.feature.ShapeOutlineFeatureRenderer;

import org.joml.Vector3f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import zy.toolbox.feature.CustomOutlineFeature;

/**
 * 形状轮廓渲染：自定义描边开启时接管轮廓的顶点生成。
 *
 * <p>与原版逻辑相同（沿 VoxelShape 每条边绘制两个顶点并设置法线与线宽），
 * 但颜色改为按顶点位置计算：普通模式在自定义色板的多个颜色之间渐变，
 * 彩虹模式随时间与顶点位置生成动态彩虹渐变。仅作用于选中方块的形状轮廓，
 * 不新增纹理、缓冲或额外顶点（每条边仍为 2 个顶点）。</p>
 *
 * <p>每帧在循环外只读取一次描边状态（彩虹开关、速度、色板与透明度），
 * 顶点颜色直接用快照状态计算，避免每个顶点重复查配置；法线向量复用同一实例。</p>
 */
@Mixin(ShapeOutlineFeatureRenderer.class)
public abstract class ShapeOutlineFeatureRendererMixin {
	/** 复用的法线向量，避免每次绘制分配 */
	@Unique
	private final Vector3f ziyunToolbox$normal = new Vector3f();

	@Inject(method = "buildGroup", at = @At("HEAD"), cancellable = true)
	private void ziyuntoolbox$customOutlineColor(FeatureFrameContext context,
			List<ShapeOutlineFeatureRenderer.Submit> submits, CallbackInfo ci) {
		if (!CustomOutlineFeature.isEnabled()) {
			return;
		}
		ci.cancel();
		Vector3f normal = ziyunToolbox$normal;
		long nanos = System.nanoTime();
		int alpha = CustomOutlineFeature.alpha();
		boolean rainbow = CustomOutlineFeature.isRainbow();
		float speed = CustomOutlineFeature.rainbowSpeed();
		int[] palette = CustomOutlineFeature.paletteSnapshot();
		RenderTypeFeatureRendererAccessor accessor = (RenderTypeFeatureRendererAccessor)(Object)this;
		for (ShapeOutlineFeatureRenderer.Submit submit : submits) {
			PoseStack.Pose pose = submit.pose();
			float width = submit.width();
			VertexConsumer consumer = accessor.ziyuntoolbox$getVertexBuilder(submit.renderType());
			submit.shape().forAllEdges((x1, y1, z1, x2, y2, z2) -> {
				normal.set((float)(x2 - x1), (float)(y2 - y1), (float)(z2 - z1));
				if (normal.lengthSquared() > 1.0E-12f) {
					normal.normalize();
				}
				consumer.addVertex(pose, (float)x1, (float)y1, (float)z1)
						.setColor(CustomOutlineFeature.vertexColor(nanos, x1, y1, z1, alpha, rainbow, speed, palette))
						.setNormal(pose, normal)
						.setLineWidth(width);
				consumer.addVertex(pose, (float)x2, (float)y2, (float)z2)
						.setColor(CustomOutlineFeature.vertexColor(nanos, x2, y2, z2, alpha, rainbow, speed, palette))
						.setNormal(pose, normal)
						.setLineWidth(width);
			});
		}
	}
}
