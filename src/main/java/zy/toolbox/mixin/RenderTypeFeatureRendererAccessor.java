package zy.toolbox.mixin;

import com.mojang.blaze3d.vertex.VertexConsumer;

import net.minecraft.client.renderer.feature.RenderTypeFeatureRenderer;
import net.minecraft.client.renderer.rendertype.RenderType;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

/**
 * 暴露 {@link RenderTypeFeatureRenderer#getVertexBuilder(RenderType)} 供自定义描边渲染使用。
 */
@Mixin(RenderTypeFeatureRenderer.class)
public interface RenderTypeFeatureRendererAccessor {
	@Invoker("getVertexBuilder")
	VertexConsumer ziyuntoolbox$getVertexBuilder(RenderType renderType);
}
