package zy.stb.feature.inventory;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.MultiPlayerGameMode;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.resources.Identifier;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.Slot;

import zy.stb.mixin.ContainerScreenAccessor;
import zy.stb.SimpleToolbox;

/**
 * 一键上移：在箱子、木桶、潜影盒等存储容器界面中，于玩家背包上方显示一个小图标按钮；
 * 点击把玩家主背包里的物品逐个整组移入容器，快捷栏保持不动。
 *
 * <p>移动使用原版的整组快速移动点击（与 Shift + 左键相同），只依赖服务端原本就支持的点击，
 * 不需要服务端安装模组。容器放不下时能移多少移多少。</p>
 */
public final class InventoryTransferFeature {

	/** 按钮纹理：宽 3 像素，高 6 像素，上半是常态图标，下半是悬停图标。 */
	private static final Identifier BUTTON_TEXTURE = SimpleToolbox.id("textures/gui/transfer_button.png");

	private InventoryTransferFeature() {
	}

	/**
	 * 按钮位置的几何缓存：槽位布局只与界面和菜单对象有关，按对象身份缓存相对 {@code leftPos/topPos} 的偏移，
	 * 避免每帧遍历槽位并分配数组（窗口缩放只改变 leftPos/topPos，偏移不变）。
	 */
	private static AbstractContainerScreen<?> cachedScreen;
	private static AbstractContainerMenu cachedMenu;
	private static boolean cachedValid;
	private static int cachedOffsetX;
	private static int cachedOffsetY;

	/** 是否是支持整组上移的存储容器；漏斗、发射器、投掷器、玩家背包等界面不显示按钮。 */
	private static boolean isSupported(AbstractContainerMenu menu) {
		return TransferButtonPolicy.isSupportedMenu(menu);
	}

	/** 更新按钮位置缓存；当前界面不支持或没有玩家背包槽位时返回 {@code false}。 */
	private static boolean locateButton(AbstractContainerScreen<?> screen) {
		AbstractContainerMenu menu = screen.getMenu();
		if (screen == cachedScreen && menu == cachedMenu) {
			return cachedValid;
		}
		cachedScreen = screen;
		cachedMenu = menu;
		cachedValid = false;
		if (menu == null || !isSupported(menu)) {
			return false;
		}
		int rightEdge = Integer.MIN_VALUE;
		int topEdge = Integer.MAX_VALUE;
		for (Slot slot : menu.slots) {
			if (slot.getSection() != Slot.Section.INVENTORY) {
				continue;
			}
			rightEdge = Math.max(rightEdge, slot.x + ContainerButton.SLOT_SIZE);
			topEdge = Math.min(topEdge, slot.y);
		}
		if (rightEdge == Integer.MIN_VALUE) {
			return false;
		}
		cachedOffsetX = rightEdge - ContainerButton.SIZE;
		cachedOffsetY = topEdge - ContainerButton.SIZE - ContainerButton.GAP;
		cachedValid = true;
		return true;
	}

	/** 鼠标（GUI 坐标）是否落在上移按钮上。 */
	public static boolean isOverButton(AbstractContainerScreen<?> screen, double mouseX, double mouseY) {
		if (!locateButton(screen)) {
			return false;
		}
		ContainerScreenAccessor accessor = (ContainerScreenAccessor) screen;
		return ContainerButton.isOver(accessor.simpleToolbox$leftPos() + cachedOffsetX,
				accessor.simpleToolbox$topPos() + cachedOffsetY, mouseX, mouseY);
	}

	/** 在玩家背包上方绘制上移按钮。 */
	public static void extractTransferButton(GuiGraphicsExtractor g, AbstractContainerScreen<?> screen) {
		if (!locateButton(screen)) {
			return;
		}
		ContainerScreenAccessor accessor = (ContainerScreenAccessor) screen;
		ContainerButton.draw(g, BUTTON_TEXTURE, accessor.simpleToolbox$leftPos() + cachedOffsetX,
				accessor.simpleToolbox$topPos() + cachedOffsetY);
	}

	/**
	 * 把玩家主背包里的物品逐个整组移入当前容器：对每个有物品的主背包槽位
	 * 发送一次原版快速移动点击；快捷栏保持不动，容器放不下的物品留在原位。
	 */
	public static void transferInventoryToContainer(Minecraft minecraft, AbstractContainerScreen<?> screen) {
		LocalPlayer player = minecraft.player;
		MultiPlayerGameMode gameMode = minecraft.gameMode;
		if (player == null || gameMode == null) {
			return;
		}
		AbstractContainerMenu menu = screen.getMenu();
		if (menu == null || !isSupported(menu) || menu != player.containerMenu) {
			return;
		}
		for (int i = 0; i < menu.slots.size(); i++) {
			Slot slot = menu.slots.get(i);
			if (slot.getSection() != Slot.Section.INVENTORY || !slot.isActive() || slot.getItem().isEmpty()) {
				continue;
			}
			gameMode.handleContainerInput(menu.containerId, i, 0, ContainerInput.QUICK_MOVE, player);
		}
	}
}
