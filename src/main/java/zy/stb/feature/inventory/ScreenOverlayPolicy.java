package zy.stb.feature.inventory;

import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.PauseScreen;
import net.minecraft.client.gui.screens.Screen;

/**
 * 界面绘制层的纯判定：一键整理 / 一键上移按钮的显示对象类型，以及物品栏背景模糊的跳过条件。
 * 实际绘制与取消（CallbackInfo）仍留在 {@code ScreenMixin} 的注入点。
 */
public final class ScreenOverlayPolicy {
	private ScreenOverlayPolicy() {
	}

	/** 任意界面对象是否是容器界面（一键整理按钮的绘制对象）。 */
	public static boolean isContainerScreen(Object screen) {
		return screen instanceof AbstractContainerScreen;
	}

	/** 任意界面对象是否是暂停菜单。 */
	public static boolean isPauseScreen(Object screen) {
		return screen instanceof PauseScreen;
	}

	/** 容器界面是否跳过原版深色渐变遮罩，仅标记模糊（开启物品栏背景模糊时）。 */
	public static boolean shouldBlurWithoutOverlay(boolean containerScreen, boolean blurEnabled) {
		return containerScreen && blurEnabled;
	}

	/** 暂停菜单是否跳过 25% 黑色菜单背景（开启物品栏背景模糊时）。 */
	public static boolean shouldSkipPauseMenuBackground(boolean pauseScreen, boolean blurEnabled) {
		return pauseScreen && blurEnabled;
	}

	/** 一键整理按钮的绘制目标类型转换（非容器界面返回 null）。 */
	@SuppressWarnings("unchecked")
	public static <T extends AbstractContainerScreen<?>> T asContainer(Screen screen) {
		return screen instanceof AbstractContainerScreen<?> container ? (T) container : null;
	}
}
