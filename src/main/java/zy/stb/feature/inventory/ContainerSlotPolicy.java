package zy.stb.feature.inventory;

import java.util.ArrayList;
import java.util.function.IntPredicate;
import java.util.List;

import net.minecraft.world.inventory.Slot;

/**
 * 容器槽位策略：决定整理目标区域、哪些槽位可参与整理、鼠标物品临时寄放在哪一格，
 * 以及整理按钮相对界面左上角的偏移。全部为纯函数，不访问界面或菜单对象，便于单元测试。
 */
public final class ContainerSlotPolicy {

	/** 槽位几何：分区、槽位坐标。 */
	public record SlotBox(Slot.Section section, int x, int y) {
	}

	private ContainerSlotPolicy() {
	}

	/**
	 * 当前界面可整理的槽位（菜单槽位下标）。
	 *
	 * <p>有存储容器的槽位时优先整理容器本身；没有容器的界面（熔炉、工作台、铁砧等）
	 * 以及漏斗、发射器、投掷器界面（{@code sortsPlayerInventory} 为 {@code true}）整理玩家主背包。
	 * 找不到可整理目标时返回 {@code null}，此时不显示按钮。</p>
	 *
	 * @param creativeScreen        是否为创造模式物品栏界面
	 * @param creativeInventoryOpen 创造模式物品栏界面是否打开「生存物品栏」页签
	 * @param menuSections          菜单全部槽位的分区（菜单为 {@code null} 时传 {@code null}）
	 * @param sortsPlayerInventory  该菜单是否固定整理玩家主背包（漏斗、发射器、投掷器）
	 */
	public static List<Integer> targetSlotIds(boolean creativeScreen, boolean creativeInventoryOpen,
			List<Slot.Section> menuSections, boolean sortsPlayerInventory) {
		// 创造模式只有「生存物品栏」页签需要整理，其他物品选择页签不处理
		if (creativeScreen && !creativeInventoryOpen) {
			return null;
		}
		if (menuSections == null) {
			return null;
		}
		if (!sortsPlayerInventory) {
			List<Integer> containerSlots = slotsInSection(menuSections, Slot.Section.CONTAINER);
			if (containerSlots.size() >= 2) {
				return containerSlots;
			}
		}
		// 没有自己的存储槽位（熔炉、工作台、铁砧等），或漏斗、发射器、投掷器界面时整理玩家主背包
		List<Integer> inventorySlots = slotsInSection(menuSections, Slot.Section.INVENTORY);
		if (inventorySlots.size() >= 2) {
			return inventorySlots;
		}
		return null;
	}

	/** 指定分区内的全部槽位下标（按菜单顺序）。 */
	public static List<Integer> slotsInSection(List<Slot.Section> menuSections, Slot.Section section) {
		List<Integer> ids = new ArrayList<>();
		for (int i = 0; i < menuSections.size(); i++) {
			if (menuSections.get(i) == section) {
				ids.add(i);
			}
		}
		return ids;
	}

	/**
	 * 槽位是否适合参与整理：可取出、可放入普通物品。
	 *
	 * @param active         槽位是否可用
	 * @param mayPickup      能否取出
	 * @param maxStackSize   槽位最大堆叠数
	 * @param empty          槽位是否为空
	 * @param mayPlaceStone  空槽位时能否放入普通物品（原版用石头做占位判断）
	 * @param mayPlaceSelf   非空时能否放入槽位当前物品
	 */
	public static boolean isSortableSlot(boolean active, boolean mayPickup, int maxStackSize, boolean empty,
			boolean mayPlaceStone, boolean mayPlaceSelf) {
		if (!active || !mayPickup || maxStackSize <= 0) {
			return false;
		}
		return empty ? mayPlaceStone : mayPlaceSelf;
	}

	/**
	 * 选一个临时寄放鼠标物品的槽位。
	 *
	 * <p>优先选在“排好后的物品序列”之后的位置，这样拿回物品后只是序列末尾多一个空格，
	 * 不会在排好的物品中间留洞；实在没有合适位置就退回最后一个空位。</p>
	 *
	 * @param order        参与整理的槽位下标（按整理顺序）
	 * @param isEmpty      该槽位是否为空
	 * @param mayPlaceHeld 该槽位能否放入鼠标上的物品
	 * @return 选中的槽位下标；没有可用空位时返回 -1
	 */
	public static int findHoldSlot(List<Integer> order, IntPredicate isEmpty, IntPredicate mayPlaceHeld) {
		int itemCount = 0;
		for (int id : order) {
			if (!isEmpty.test(id)) {
				itemCount++;
			}
		}
		int fallback = -1;
		for (int i = 0; i < order.size(); i++) {
			int id = order.get(i);
			if (!isEmpty.test(id) || !mayPlaceHeld.test(id)) {
				continue;
			}
			fallback = id;
			if (i >= itemCount) {
				return id;
			}
		}
		return fallback;
	}

	/**
	 * 整理按钮相对界面左上角的偏移：紧贴整理区域右上角，位于最上方槽位之上。
	 *
	 * @param anchor 实际整理的槽位分区（容器为 CONTAINER，玩家背包为 INVENTORY 并包含 HOTBAR）
	 * @param boxes  界面所显示菜单的全部槽位几何
	 * @return {@code [offsetX, offsetY]}；没有匹配槽位时返回 {@code null}
	 */
	public static int[] buttonOffset(Slot.Section anchor, List<SlotBox> boxes, int slotSize, int buttonSize, int gap) {
		int rightEdge = Integer.MIN_VALUE;
		int topEdge = Integer.MAX_VALUE;
		for (SlotBox box : boxes) {
			Slot.Section section = box.section();
			if (section != anchor && !(anchor == Slot.Section.INVENTORY && section == Slot.Section.HOTBAR)) {
				continue;
			}
			rightEdge = Math.max(rightEdge, box.x() + slotSize);
			topEdge = Math.min(topEdge, box.y());
		}
		if (rightEdge == Integer.MIN_VALUE) {
			return null;
		}
		return new int[] { rightEdge - buttonSize, topEdge - buttonSize - gap };
	}

	/** 鼠标（GUI 坐标）是否落在按钮的点击热区内。 */
	public static boolean isOverButton(int x, int y, double mouseX, double mouseY, int size) {
		return mouseX >= x && mouseX < x + size && mouseY >= y && mouseY < y + size;
	}
}
