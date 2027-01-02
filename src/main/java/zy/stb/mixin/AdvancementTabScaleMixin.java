package zy.stb.mixin;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.GuiPipeline;
import net.minecraft.client.gui.screens.advancements.AdvancementsScreen;
import net.minecraft.client.gui.screens.advancements.AdvancementTab;
import net.minecraft.client.gui.screens.advancements.AdvancementWidget;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import org.joml.Matrix3x2fStack;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyConstant;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;

import zy.stb.feature.AdvancementScaleFeature;

/**
 * 进度界面调整：把页签内容区的平铺背景与进度树可视范围扩大到放大后的内容区，
 * 内容本身保持原版 1:1 大小（不平铺缩放），滚动、悬停判定与居中位置都按新尺寸计算。
 */
@Mixin(AdvancementTab.class)
public abstract class AdvancementTabScaleMixin {
	@Shadow
	@Final
	private AdvancementsScreen screen;
	@Shadow
	@Final
	private Identifier background;
	@Shadow
	@Final
	private AdvancementWidget root;
	@Shadow
	private double scrollX;
	@Shadow
	private double scrollY;

	@Unique
	private int simpleToolbox$insideWidth() {
		return AdvancementScaleFeature.insideWidth(screen.width, screen.height);
	}

	@Unique
	private int simpleToolbox$insideHeight() {
		return AdvancementScaleFeature.insideHeight(screen.width, screen.height);
	}

	/**
	 * 内容区绘制：裁剪框与平铺背景覆盖放大后的内容区，进度树保持原尺寸直接绘制。
	 * {@code x}/{@code y} 由 {@code AdvancementsScreenScaleMixin} 传入放大后的内容区起点。
	 */
	@Inject(method = "extractContents", at = @At("HEAD"), cancellable = true)
	private void simpleToolbox$extractContents(GuiGraphicsExtractor graphics, int x, int y, CallbackInfo ci) {
		if (!AdvancementScaleFeature.isEnabled()) {
			return;
		}
		int insideWidth = simpleToolbox$insideWidth();
		int insideHeight = simpleToolbox$insideHeight();
		graphics.enableScissor(x, y, x + insideWidth, y + insideHeight);
		Matrix3x2fStack pose = graphics.pose();
		pose.pushMatrix();
		pose.translate(x, y);
		int tileX = Mth.floor(scrollX);
		int tileY = Mth.floor(scrollY);
		int offsetX = tileX % 16;
		int offsetY = tileY % 16;
		int maxI = (insideWidth + 15) / 16;
		int maxJ = (insideHeight + 15) / 16;
		for (int i = -1; i <= maxI; i++) {
			for (int j = -1; j <= maxJ; j++) {
				graphics.blit(GuiPipeline.TEXTURED, background, offsetX + 16 * i, offsetY + 16 * j,
						0.0f, 0.0f, 16, 16, 16, 16);
			}
		}
		root.extractConnectivity(graphics, tileX, tileY, true);
		root.extractConnectivity(graphics, tileX, tileY, false);
		root.extractRenderState(graphics, tileX, tileY);
		pose.popMatrix();
		graphics.disableScissor();
		ci.cancel();
	}

	/** 居中滚动位置：按放大后的内容区宽高居中 */
	@ModifyConstant(method = "centerIfNeeded", constant = @Constant(intValue = 117))
	private int simpleToolbox$centerX(int original) {
		return simpleToolbox$insideWidth() / 2;
	}

	@ModifyConstant(method = "centerIfNeeded", constant = @Constant(intValue = 56))
	private int simpleToolbox$centerY(int original) {
		return simpleToolbox$insideHeight() / 2;
	}

	/** 悬停判定范围：鼠标需位于放大后的内容区内 */
	@ModifyConstant(method = "tick", constant = @Constant(intValue = 234))
	private int simpleToolbox$tickWidth(int original) {
		return simpleToolbox$insideWidth();
	}

	@ModifyConstant(method = "tick", constant = @Constant(intValue = 113))
	private int simpleToolbox$tickHeight(int original) {
		return simpleToolbox$insideHeight();
	}

	/** 悬停遮罩覆盖放大后的整个内容区 */
	@ModifyConstant(method = "extractTooltips", constant = @Constant(intValue = 234))
	private int simpleToolbox$tooltipWidth(int original) {
		return simpleToolbox$insideWidth();
	}

	@ModifyConstant(method = "extractTooltips", constant = @Constant(intValue = 113))
	private int simpleToolbox$tooltipHeight(int original) {
		return simpleToolbox$insideHeight();
	}

	/** 滚动范围上限：内容可滚动的可视尺寸 */
	@ModifyConstant(method = "scroll", constant = @Constant(intValue = 234))
	private int simpleToolbox$scrollWidth(int original) {
		return simpleToolbox$insideWidth();
	}

	@ModifyConstant(method = "scroll", constant = @Constant(intValue = 113))
	private int simpleToolbox$scrollHeight(int original) {
		return simpleToolbox$insideHeight();
	}

	/** 内容超出放大后的内容区宽度时才允许水平滚动 */
	@ModifyConstant(method = "canScrollHorizontally", constant = @Constant(intValue = 234))
	private int simpleToolbox$canScrollWidth(int original) {
		return simpleToolbox$insideWidth();
	}

	/** 内容超出放大后的内容区高度时才允许垂直滚动 */
	@ModifyConstant(method = "canScrollVertically", constant = @Constant(intValue = 113))
	private int simpleToolbox$canScrollHeight(int original) {
		return simpleToolbox$insideHeight();
	}
}
