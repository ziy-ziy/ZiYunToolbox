package zy.stb.feature.inventory;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.Slot;

import zy.stb.feature.inventory.ContainerButton;
import zy.stb.feature.inventory.ContainerSlotPolicy.SlotBox;
import zy.stb.mixin.ContainerScreenAccessor;
import zy.stb.SimpleToolbox;

/**
 * 整理按钮的位置缓存、命中测试与绘制。
 *
 * <p>按钮紧贴当前可整理区域的右上角：贴它实际整理的槽位分区（容器槽位或玩家主背包），
 * 这样按钮所在的区域就是它将要整理的区域，不会被误认成整理玩家背包。
 * 槽位布局只与界面、菜单对象及创造模式是否打开生存物品栏页签有关，
 * 按这些身份缓存相对 {@code leftPos/topPos} 的偏移，避免每帧遍历槽位、分配槽位列表和坐标数组。</p>
 */
public final class SortButtonRenderer {

	/** 按钮纹理：宽 3 像素，高 6 像素，上半是常态图标，下半是悬停图标。 */
	private static final net.minecraft.resources.Identifier BUTTON_TEXTURE =
			SimpleToolbox.id("textures/gui/sort_button.png");

	private static AbstractContainerScreen<?> cachedScreen;
	private static AbstractContainerMenu cachedMenu;
	private static boolean cachedCreativeOpen;
	private static boolean cachedValid;
	private static int cachedOffsetX;
	private static int cachedOffsetY;

	private SortButtonRenderer() {
	}

	/** 更新按钮位置缓存；当前界面没有可整理目标时返回 {@code false}。 */
	public static boolean locateButton(AbstractContainerScreen<?> screen) {
		boolean creativeOpen = SortExecutor.isCreativeInventory(screen);
		AbstractContainerMenu menu = SortExecutor.sortMenu(screen);
		if (screen == cachedScreen && menu == cachedMenu && creativeOpen == cachedCreativeOpen) {
			return cachedValid;
		}
		cachedScreen = screen;
		cachedMenu = menu;
		cachedCreativeOpen = creativeOpen;
		cachedValid = false;
		List<Integer> target = SortExecutor.targetSlotIds(screen);
		if (target == null || menu == null) {
			return false;
		}
		// 按钮跟随实际整理的槽位分区：容器是 CONTAINER，玩家背包是 INVENTORY（含快捷栏）
		Slot.Section anchor = menu.getSlot(target.get(0)).getSection();
		List<SlotBox> boxes = new ArrayList<>(screen.getMenu().slots.size());
		for (Slot slot : screen.getMenu().slots) {
			boxes.add(new SlotBox(slot.getSection(), slot.x, slot.y));
		}
		int[] offset = ContainerSlotPolicy.buttonOffset(anchor, boxes, ContainerButton.SLOT_SIZE, ContainerButton.SIZE,
				ContainerButton.GAP);
		if (offset == null) {
			return false;
		}
		cachedOffsetX = offset[0];
		cachedOffsetY = offset[1];
		cachedValid = true;
		return true;
	}

	/** 鼠标（GUI 坐标）是否落在整理按钮上。 */
	public static boolean isOverButton(AbstractContainerScreen<?> screen, double mouseX, double mouseY) {
		if (!locateButton(screen)) {
			return false;
		}
		ContainerScreenAccessor accessor = (ContainerScreenAccessor) screen;
		return ContainerButton.isOver(accessor.simpleToolbox$leftPos() + cachedOffsetX,
				accessor.simpleToolbox$topPos() + cachedOffsetY, mouseX, mouseY);
	}

	/** 在可整理区域上方绘制整理按钮。 */
	public static void draw(GuiGraphicsExtractor g, AbstractContainerScreen<?> screen) {
		if (!locateButton(screen)) {
			return;
		}
		ContainerScreenAccessor accessor = (ContainerScreenAccessor) screen;
		ContainerButton.draw(g, BUTTON_TEXTURE, accessor.simpleToolbox$leftPos() + cachedOffsetX,
				accessor.simpleToolbox$topPos() + cachedOffsetY);
	}
}
