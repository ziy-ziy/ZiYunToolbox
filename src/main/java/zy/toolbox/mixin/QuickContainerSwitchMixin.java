package zy.toolbox.mixin;

import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.player.LocalPlayer;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

import zy.toolbox.feature.QuickContainersFeature;

/**
 * 快捷潜影盒与工作台：从一个已打开的容器切换到另一个快捷容器时，
 * 服务端会先关闭旧容器再打开新容器。原版在这两包之间会执行
 * {@code setScreen(null)}，而 26.4 的 {@code MouseHandler.releaseMouse()/grabMouse()}
 * 会把鼠标指针强制移动到窗口正中央，表现为右键后鼠标跳到背包第一排中间格子。
 *
 * <p>这里跳过这次中间的关闭界面：旧界面会直接被新界面替换，鼠标保持原位。</p>
 */
@Mixin(LocalPlayer.class)
public abstract class QuickContainerSwitchMixin {
	@Redirect(method = "clientSideCloseContainer",
			at = @At(value = "INVOKE",
					target = "Lnet/minecraft/client/gui/Gui;setScreen(Lnet/minecraft/client/gui/screens/Screen;)V"))
	private void ziyunToolbox$keepScreenWhileSwitching(Gui gui, Screen screen) {
		if (screen == null
				&& gui.screen() instanceof AbstractContainerScreen<?>
				&& QuickContainersFeature.consumePendingSwitch()) {
			return;
		}
		gui.setScreen(screen);
	}
}
