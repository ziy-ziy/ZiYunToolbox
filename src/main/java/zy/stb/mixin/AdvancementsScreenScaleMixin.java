package zy.stb.mixin;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.GuiPipeline;
import net.minecraft.client.gui.screens.advancements.AdvancementsScreen;
import net.minecraft.client.gui.screens.advancements.AdvancementTab;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import org.joml.Matrix3x2f;
import org.joml.Matrix3x2fStack;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

import zy.stb.feature.AdvancementScaleFeature;

/**
 * 进度界面调整：只放大进度窗口的边框与内部背景 / 进度树的可见区域，内容保持原版 1:1 大小。
 *
 * <p>窗口以原版窗口中心为基准向四周扩大，边框使用九宫格绘制原版 {@code window.png}，
 * 内容区起点、标题、悬浮提示、无进度文字与 tick 鼠标坐标都同步平移到放大后的位置。</p>
 */
@Mixin(AdvancementsScreen.class)
public abstract class AdvancementsScreenScaleMixin {
	/** 原版 window.png 中四角与边框的厚度（源图像素） */
	private static final int FRAME_LEFT = 15;
	private static final int FRAME_RIGHT = 14;
	private static final int FRAME_TOP = 23;
	private static final int FRAME_BOTTOM = 15;
	/** 原版 window.png 中用于拉伸的中间段长度（252×140 使用区域内去掉四角） */
	private static final int FRAME_MID_WIDTH = AdvancementScaleFeature.WINDOW_WIDTH - FRAME_LEFT - FRAME_RIGHT;
	private static final int FRAME_MID_HEIGHT = AdvancementScaleFeature.WINDOW_HEIGHT - FRAME_TOP - FRAME_BOTTOM;

	/** 屏幕宽度（继承自 Screen 的公开字段，不通过 @Shadow 引用以避免继承字段定位失败） */
	@Unique
	private int simpleToolbox$screenWidth() {
		return ((Screen)(Object)this).width;
	}

	/** 屏幕高度 */
	@Unique
	private int simpleToolbox$screenHeight() {
		return ((Screen)(Object)this).height;
	}

	/** 内容区为空的提示背景：改为放大后的内容区矩形与尺寸 */
	@Redirect(
			method = "extractInside",
			at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/GuiGraphicsExtractor;fill(IIIII)V")
	)
	private void simpleToolbox$insideFill(GuiGraphicsExtractor graphics, int x1, int y1, int x2, int y2, int color) {
		int screenWidth = simpleToolbox$screenWidth();
		int screenHeight = simpleToolbox$screenHeight();
		int insideLeft = x1 + AdvancementScaleFeature.windowOffsetX(screenWidth, screenHeight);
		int insideTop = y1 + AdvancementScaleFeature.windowOffsetY(screenWidth, screenHeight);
		graphics.fill(insideLeft, insideTop,
				insideLeft + AdvancementScaleFeature.insideWidth(screenWidth, screenHeight),
				insideTop + AdvancementScaleFeature.insideHeight(screenWidth, screenHeight),
				color);
	}

	/** 无进度提示第一行：随内容区平移，并按放大后的内容区居中 */
	@Redirect(
			method = "extractInside",
			at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/GuiGraphicsExtractor;centeredText(Lnet/minecraft/client/gui/Font;Lnet/minecraft/network/chat/Component;III)V", ordinal = 0)
	)
	private void simpleToolbox$noAdvancementsText(GuiGraphicsExtractor graphics, Font font, Component text, int x, int y, int color) {
		int screenWidth = simpleToolbox$screenWidth();
		int screenHeight = simpleToolbox$screenHeight();
		// 原版传入的 x / y 已是相对原版内容区居中的位置，减去原版偏移后换成放大后的内容区中心
		graphics.centeredText(font, text,
				x + AdvancementScaleFeature.windowOffsetX(screenWidth, screenHeight)
						+ AdvancementScaleFeature.insideWidth(screenWidth, screenHeight) / 2
						- AdvancementScaleFeature.VANILLA_INSIDE_WIDTH / 2,
				y + AdvancementScaleFeature.windowOffsetY(screenWidth, screenHeight)
						+ AdvancementScaleFeature.insideHeight(screenWidth, screenHeight) / 2
						- AdvancementScaleFeature.VANILLA_INSIDE_HEIGHT / 2,
				color);
	}

	/** 无进度提示第二行：随内容区平移，贴到放大后的内容区底部 */
	@Redirect(
			method = "extractInside",
			at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/GuiGraphicsExtractor;centeredText(Lnet/minecraft/client/gui/Font;Lnet/minecraft/network/chat/Component;III)V", ordinal = 1)
	)
	private void simpleToolbox$verySadText(GuiGraphicsExtractor graphics, Font font, Component text, int x, int y, int color) {
		int screenWidth = simpleToolbox$screenWidth();
		int screenHeight = simpleToolbox$screenHeight();
		graphics.centeredText(font, text,
				x + AdvancementScaleFeature.windowOffsetX(screenWidth, screenHeight)
						+ AdvancementScaleFeature.insideWidth(screenWidth, screenHeight) / 2
						- AdvancementScaleFeature.VANILLA_INSIDE_WIDTH / 2,
				y + AdvancementScaleFeature.windowOffsetY(screenWidth, screenHeight)
						+ AdvancementScaleFeature.insideHeight(screenWidth, screenHeight)
						- AdvancementScaleFeature.VANILLA_INSIDE_HEIGHT,
				color);
	}

	/** 页签内容（平铺背景与进度树）的绘制起点改为放大后的内容区左上角 */
	@Redirect(
			method = "extractInside",
			at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/screens/advancements/AdvancementTab;extractContents(Lnet/minecraft/client/gui/GuiGraphicsExtractor;II)V")
	)
	private void simpleToolbox$tabContents(AdvancementTab tab, GuiGraphicsExtractor graphics, int x, int y) {
		int screenWidth = simpleToolbox$screenWidth();
		int screenHeight = simpleToolbox$screenHeight();
		tab.extractContents(graphics,
				x + AdvancementScaleFeature.windowOffsetX(screenWidth, screenHeight),
				y + AdvancementScaleFeature.windowOffsetY(screenWidth, screenHeight));
	}

	/** 进度窗口边框：用九宫格把原版 window.png 拉伸到放大后的窗口矩形，四角保持原样 */
	@Redirect(
			method = "extractWindow",
			at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/GuiGraphicsExtractor;blit(Lnet/minecraft/client/gui/GuiPipeline;Lnet/minecraft/resources/Identifier;IIFFIIII)V")
	)
	private void simpleToolbox$windowFrame(GuiGraphicsExtractor graphics, GuiPipeline pipeline, Identifier texture,
			int x, int y, float u, float v, int w, int h, int texW, int texH) {
		int screenWidth = simpleToolbox$screenWidth();
		int screenHeight = simpleToolbox$screenHeight();
		int winLeft = x + AdvancementScaleFeature.windowOffsetX(screenWidth, screenHeight);
		int winTop = y + AdvancementScaleFeature.windowOffsetY(screenWidth, screenHeight);
		int winWidth = AdvancementScaleFeature.windowWidth(screenWidth, screenHeight);
		int winHeight = AdvancementScaleFeature.windowHeight(screenWidth, screenHeight);
		int midWidth = winWidth - FRAME_LEFT - FRAME_RIGHT;
		int midHeight = winHeight - FRAME_TOP - FRAME_BOTTOM;
		float rightU = u + AdvancementScaleFeature.WINDOW_WIDTH - FRAME_RIGHT;
		float bottomV = v + AdvancementScaleFeature.WINDOW_HEIGHT - FRAME_BOTTOM;

		// 四角按原尺寸 1:1 绘制
		graphics.blit(pipeline, texture, winLeft, winTop, u, v, FRAME_LEFT, FRAME_TOP, FRAME_LEFT, FRAME_TOP, texW, texH);
		graphics.blit(pipeline, texture, winLeft + winWidth - FRAME_RIGHT, winTop, rightU, v, FRAME_RIGHT, FRAME_TOP, FRAME_RIGHT, FRAME_TOP, texW, texH);
		graphics.blit(pipeline, texture, winLeft, winTop + winHeight - FRAME_BOTTOM, u, bottomV, FRAME_LEFT, FRAME_BOTTOM, FRAME_LEFT, FRAME_BOTTOM, texW, texH);
		graphics.blit(pipeline, texture, winLeft + winWidth - FRAME_RIGHT, winTop + winHeight - FRAME_BOTTOM, rightU, bottomV, FRAME_RIGHT, FRAME_BOTTOM, FRAME_RIGHT, FRAME_BOTTOM, texW, texH);
		// 四条边沿拉伸中间段，阴影与描边随之连续延伸
		graphics.blit(pipeline, texture, winLeft + FRAME_LEFT, winTop, u + FRAME_LEFT, v, midWidth, FRAME_TOP, FRAME_MID_WIDTH, FRAME_TOP, texW, texH);
		graphics.blit(pipeline, texture, winLeft + FRAME_LEFT, winTop + winHeight - FRAME_BOTTOM, u + FRAME_LEFT, bottomV, midWidth, FRAME_BOTTOM, FRAME_MID_WIDTH, FRAME_BOTTOM, texW, texH);
		graphics.blit(pipeline, texture, winLeft, winTop + FRAME_TOP, u, v + FRAME_TOP, FRAME_LEFT, midHeight, FRAME_LEFT, FRAME_MID_HEIGHT, texW, texH);
		graphics.blit(pipeline, texture, winLeft + winWidth - FRAME_RIGHT, winTop + FRAME_TOP, rightU, v + FRAME_TOP, FRAME_RIGHT, midHeight, FRAME_RIGHT, FRAME_MID_HEIGHT, texW, texH);
	}

	/** 窗口左上角的页签标题随窗口边框一起平移 */
	@Redirect(
			method = "extractWindow",
			at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/GuiGraphicsExtractor;text(Lnet/minecraft/client/gui/Font;Lnet/minecraft/network/chat/Component;IIIZ)V")
	)
	private void simpleToolbox$windowTitle(GuiGraphicsExtractor graphics, Font font, Component text, int x, int y, int color, boolean shadow) {
		int screenWidth = simpleToolbox$screenWidth();
		int screenHeight = simpleToolbox$screenHeight();
		graphics.text(font, text,
				x + AdvancementScaleFeature.windowOffsetX(screenWidth, screenHeight),
				y + AdvancementScaleFeature.windowOffsetY(screenWidth, screenHeight),
				color, shadow);
	}

	/** 进度树悬浮提示的平移原点改为放大后的内容区左上角 */
	@Redirect(
			method = "extractTooltips",
			at = @At(value = "INVOKE", target = "Lorg/joml/Matrix3x2fStack;translate(FF)Lorg/joml/Matrix3x2f;")
	)
	private Matrix3x2f simpleToolbox$tooltipTranslate(Matrix3x2fStack pose, float x, float y) {
		int screenWidth = simpleToolbox$screenWidth();
		int screenHeight = simpleToolbox$screenHeight();
		return pose.translate(
				x + AdvancementScaleFeature.windowOffsetX(screenWidth, screenHeight),
				y + AdvancementScaleFeature.windowOffsetY(screenWidth, screenHeight));
	}

	/**
	 * 页签悬浮详情：传入放大后的内容区左上角，使悬浮框左右溢出判定与窗口位置保持一致。
	 */
	@Redirect(
			method = "extractTooltips",
			at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/screens/advancements/AdvancementTab;extractTooltips(Lnet/minecraft/client/gui/GuiGraphicsExtractor;II)V")
	)
	private void simpleToolbox$tabTooltips(AdvancementTab tab, GuiGraphicsExtractor graphics, int x, int y) {
		int screenWidth = simpleToolbox$screenWidth();
		int screenHeight = simpleToolbox$screenHeight();
		tab.extractTooltips(graphics,
				x + AdvancementScaleFeature.windowOffsetX(screenWidth, screenHeight),
				y + AdvancementScaleFeature.windowOffsetY(screenWidth, screenHeight));
	}

	/** tick 中传给页签的鼠标坐标换算到放大后的内容区坐标系 */
	@Redirect(
			method = "tick",
			at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/screens/advancements/AdvancementTab;tick(II)V")
	)
	private void simpleToolbox$tabTick(AdvancementTab tab, int mouseX, int mouseY) {
		int screenWidth = simpleToolbox$screenWidth();
		int screenHeight = simpleToolbox$screenHeight();
		tab.tick(
				mouseX - AdvancementScaleFeature.windowOffsetX(screenWidth, screenHeight),
				mouseY - AdvancementScaleFeature.windowOffsetY(screenWidth, screenHeight));
	}
}
