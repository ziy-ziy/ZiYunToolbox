package zy.stb.mixin;

import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.feature.RenderTypeFeatureRenderer;
import net.minecraft.client.renderer.rendertype.RenderType;
import org.spongepowered.asm.mixin.gen.Invoker;
import org.spongepowered.asm.mixin.Mixin;

/**
 * 暴露 {@link RenderTypeFeatureRenderer#getVertexBuilder(RenderType)} 供自定义描边渲染使用。
 */
@Mixin(RenderTypeFeatureRenderer.class)
public interface RenderTypeFeatureRendererAccessor {
	@Invoker("getVertexBuilder")
	VertexConsumer simpleToolbox$getVertexBuilder(RenderType renderType);
}
