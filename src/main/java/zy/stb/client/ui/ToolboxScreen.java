package zy.stb.client.ui;

import java.util.List;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.input.PreeditEvent;
import net.minecraft.network.chat.Component;

import zy.stb.client.SimpleToolboxClient;
import zy.stb.client.ui.LayoutSpec.Palette;
import zy.stb.client.ui.ToolboxPages.DetailPage;
import zy.stb.client.ui.ToolboxPages.ListPage;
import zy.stb.client.ui.ToolboxPages.SettingsPage;
import zy.stb.client.ui.ToolboxPages.Sidebar;
import zy.stb.client.ui.ToolboxCanvas.Bounds;
import zy.stb.config.FeatureConfig;
import zy.stb.feature.ToggleFeature;
import zy.stb.feature.api.Feature;

/**
 * Simple-Toolbox 主界面与内容区协调（纯代码绘制、全局直角）：
 * 左侧边栏（收藏 / 全部 / 设置）+ 右侧内容区（卡片列表 / 功能详情页 / 外观设置）。
 *
 * <ul>
 *   <li>面板占窗口宽高各 80% 居中，在物理像素矩阵内按设计稿 1384×864 映射，窗口缩放时自适应。</li>
 *   <li>切换页签、进出详情页时内容区播放约 160ms 淡入上浮过渡；侧边栏与外框固定不动避免闪空。</li>
 *   <li>F7 直接关闭整个界面；Esc 在详情页先取消改键/输入焦点，否则返回列表或关闭界面。</li>
 * </ul>
 */
public final class ToolboxScreen extends Screen {
	private static final float BACKGROUND_DIM_ALPHA = 0.5f;

	private final Sidebar sidebar = new Sidebar();
	private final ListPage listPage = new ListPage();
	private final DetailPage detailPage = new DetailPage();
	private final SettingsPage settingsPage = new SettingsPage();
	private final ToolboxCanvas canvas = new ToolboxCanvas();

	private Feature openFeature;
	private long pageAnimStartMs = System.currentTimeMillis();
	private boolean textInputActive;

	public ToolboxScreen() {
		super(Component.translatable("screen.simple-toolbox.config"));
	}

	@Override
	public void onClose() {
		settingsPage.endDrag();
		detailPage.endDrag();
		if (openFeature != null) {
			if (detailPage.hasBinding()) {
				detailPage.cancelBinding();
				return;
			}
			if (detailPage.hasFocus()) {
				detailPage.clearInputFocus(openFeature);
				syncTextInput();
				return;
			}
			closeDetail();
			return;
		}
		closeNow();
	}

	/** 从详情页返回列表，并触发内容区过渡动画。 */
	private void closeDetail() {
		detailPage.clearInputFocus(openFeature);
		detailPage.reset();
		openFeature = null;
		syncTextInput();
		startPageTransition();
	}

	/** 立即落盘并关闭整个界面（F7 触发）。 */
	private void closeNow() {
		settingsPage.endDrag();
		detailPage.endDrag();
		detailPage.clearAllInputFocus();
		detailPage.cancelBinding();
		UiState.save();
		FeatureConfig.flushNow();
		stopTextInput();
		super.onClose();
	}

	@Override
	public void removed() {
		stopTextInput();
		FeatureConfig.flushNow();
		UiState.save();
		super.removed();
	}

	private void stopTextInput() {
		Minecraft mc = minecraft != null ? minecraft : Minecraft.getInstance();
		if (textInputActive && mc != null) {
			mc.textInputManager().stopTextInput(this);
			textInputActive = false;
		}
		detailPage.setPreedit(null);
	}

	@Override
	public boolean isPauseScreen() {
		return true;
	}

	@Override
	public void extractBackground(GuiGraphicsExtractor g) {
		// 开启「背景模糊」功能时，工具箱界面本身也使用原版菜单背景模糊
		if (ToggleFeature.INVENTORY_BLUR.isEnabled()) {
			extractBlurredBackground(g);
			g.fill(0, 0, 1, 1, 0);
			return;
		}
		g.fill(0, 0, width, height, Palette.withAlpha(0xFF000000, BACKGROUND_DIM_ALPHA));
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor g) {
		Minecraft mc = Minecraft.getInstance();
		float guiScale = guiScale(mc);
		float physicalW = width * guiScale;
		float physicalH = height * guiScale;

		// 抵消原版 GUI 缩放，切换到物理像素坐标系
		g.pose().pushMatrix();
		g.pose().scale(1f / guiScale, 1f / guiScale);
		try {
			canvas.begin(g, font, physicalW, physicalH, Palette.current(), UiState.opacity());
			canvas.drawAlphaMul = 1f;
			canvas.contentOffsetPx = 0f;

			float dx = canvas.toDesignX((float) (mc.mouseHandler.getScaledXPos(mc.getWindow()) * guiScale));
			float dy = canvas.toDesignY((float) (mc.mouseHandler.getScaledYPos(mc.getWindow()) * guiScale));
			if (settingsPage.isDraggingOpacity()) settingsPage.drag(dx);
			if (detailPage.isDragging()) detailPage.drag(dx);

			Palette t = canvas.palette;
			canvas.rect(0f, 0f, LayoutSpec.DESIGN_WIDTH, LayoutSpec.DESIGN_HEIGHT, t.panelBackground(), 0);
			sidebar.draw(canvas, dx, dy);

			// 内容区页签过渡：easeOutCubic 上浮归位 + 淡入，侧边栏与外框保持固定
			float progress = Math.min(1f, (System.currentTimeMillis() - pageAnimStartMs) / (float) LayoutSpec.PAGE_ANIM_MS);
			float ease = 1f - (float) Math.pow(1f - progress, 3);
			float offsetPx = (1f - ease) * LayoutSpec.PAGE_ANIM_OFFSET * canvas.sy;
			float alphaMul = LayoutSpec.PAGE_ANIM_START_ALPHA + (1f - LayoutSpec.PAGE_ANIM_START_ALPHA) * ease;
			canvas.contentOffsetPx = offsetPx;
			g.pose().pushMatrix();
			g.pose().translate(0f, offsetPx);
			try {
				canvas.drawAlphaMul = alphaMul;
				drawContent(canvas, sidebar.selectedItem(), sidebar.selectedLabel(), dx, dy);
			} finally {
				g.pose().popMatrix();
				canvas.drawAlphaMul = 1f;
				canvas.contentOffsetPx = 0f;
			}

			canvas.rect(0f, 0f, LayoutSpec.DESIGN_WIDTH, LayoutSpec.DESIGN_HEIGHT, 0, t.panelBorder());
		} finally {
			g.pose().popMatrix();
		}
		syncTextInput();
	}

	/** 聚焦数字输入框时开启系统文本输入，并把候选框区域对齐到输入框位置。 */
	private void syncTextInput() {
		Minecraft mc = minecraft;
		if (mc == null) return;
		boolean focused = openFeature != null && detailPage.focusedBounds() != null;
		if (focused && !textInputActive) {
			mc.textInputManager().startTextInput(this);
			textInputActive = true;
		} else if (!focused && textInputActive) {
			stopTextInput();
		}
		if (focused) {
			Bounds bounds = detailPage.focusedBounds();
			float guiScale = guiScale(mc);
			int left = Math.round((canvas.ox + bounds.x * canvas.sx) / guiScale);
			int top = Math.round((canvas.oy + bounds.y * canvas.sy) / guiScale);
			int right = Math.round((canvas.ox + (bounds.x + bounds.w) * canvas.sx) / guiScale);
			int bottom = Math.round((canvas.oy + (bounds.y + bounds.h) * canvas.sy) / guiScale);
			mc.textInputManager().setTextInputArea(left, top, right, bottom);
		}
	}

	private void drawContent(ToolboxCanvas c, int tab, String title, float mx, float my) {
		if (tab == LayoutSpec.SETTINGS_TAB) {
			listPage.clearViewport();
			settingsPage.draw(c, title, mx, my);
			return;
		}
		if (openFeature != null) {
			listPage.clearViewport();
			detailPage.draw(c, openFeature, mx, my);
			return;
		}
		List<Feature> features = ListPage.featuresForTab(tab);
		listPage.draw(c, features, title, tab, mx, my);
	}

	private void handleContentClick(int tab, float dx, float dy) {
		if (tab == LayoutSpec.SETTINGS_TAB) {
			if (settingsPage.click(dx, dy)) playClickSound();
			return;
		}
		if (openFeature != null) {
			if (detailPage.click(openFeature, dx, dy)) playClickSound();
			return;
		}
		Feature picked = listPage.click(tab, dx, dy);
		if (picked != null) {
			openFeature = picked;
			detailPage.reset();
			startPageTransition();
			playClickSound();
		}
	}

	@Override
	public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
		if (!event.isLeftMouse()) return true;
		updateCanvasTransform();
		float guiScale = guiScale(Minecraft.getInstance());
		float dx = canvas.toDesignX((float) event.x() * guiScale);
		float dy = canvas.toDesignY((float) event.y() * guiScale);
		if (sidebar.click(dx, dy)) {
			if (openFeature != null) {
				detailPage.clearInputFocus(openFeature);
				detailPage.reset();
				openFeature = null;
				syncTextInput();
			}
			settingsPage.endDrag();
			startPageTransition();
			playClickSound();
			return true;
		}
		// 改键等待中点击非快捷键按钮区域时仅取消改键（点击其它快捷键按钮则通过取消后本轮忽略，避免误改）
		if (openFeature != null && detailPage.hasBinding()) {
			detailPage.cancelBinding();
			return true;
		}
		handleContentClick(sidebar.selectedItem(), dx, dy);
		return true;
	}

	@Override
	public boolean mouseReleased(MouseButtonEvent event) {
		settingsPage.endDrag();
		detailPage.endDrag();
		return super.mouseReleased(event);
	}

	@Override
	public boolean mouseDragged(MouseButtonEvent event, double dx, double dy) {
		if (settingsPage.isDraggingOpacity() || detailPage.isDragging()) {
			updateCanvasTransform();
			float guiScale = guiScale(Minecraft.getInstance());
			float designX = canvas.toDesignX((float) event.x() * guiScale);
			settingsPage.drag(designX);
			detailPage.drag(designX);
			return true;
		}
		return super.mouseDragged(event, dx, dy);
	}

	@Override
	public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
		updateCanvasTransform();
		float guiScale = guiScale(Minecraft.getInstance());
		float dx = canvas.toDesignX((float) mouseX * guiScale);
		float dy = canvas.toDesignY((float) mouseY * guiScale);
		int tab = sidebar.selectedItem();
		if (tab != LayoutSpec.SETTINGS_TAB && openFeature != null) {
			detailPage.scroll(dx, dy, (float) scrollY);
			return true;
		}
		if (tab != LayoutSpec.SETTINGS_TAB) {
			listPage.scroll(dx, dy, (float) scrollY);
		}
		return true;
	}

	@Override
	public boolean keyPressed(KeyEvent event) {
		// 先交给详情页：改键录制时任何按键（含 F7）都被录制，Esc 取消改键；其次处理输入框退格
		if (openFeature != null && detailPage.keyPressed(event)) return true;
		if (!event.repeat() && SimpleToolboxClient.OPEN_TOOLBOX.matches(event)) {
			closeNow();
			return true;
		}
		return super.keyPressed(event);
	}

	@Override
	public boolean charTyped(CharacterEvent event) {
		if (openFeature != null && detailPage.charTyped(event)) return true;
		return super.charTyped(event);
	}

	@Override
	public boolean preeditUpdated(PreeditEvent event) {
		if (openFeature != null && detailPage.hasFocus()) {
			detailPage.setPreedit(event != null ? event.fullText() : null);
			return true;
		}
		return false;
	}

	private void updateCanvasTransform() {
		float guiScale = guiScale(Minecraft.getInstance());
		canvas.updateTransform(width * guiScale, height * guiScale);
	}

	private void startPageTransition() {
		pageAnimStartMs = System.currentTimeMillis();
	}

	private static float guiScale(Minecraft mc) {
		return Math.max(1, mc.getWindow().getGuiScale());
	}

	private static void playClickSound() {
		AbstractWidget.playButtonClickSound(Minecraft.getInstance().getSoundManager());
	}
}
