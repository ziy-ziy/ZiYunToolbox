package zy.stb.feature.inventory;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.MultiPlayerGameMode;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.DispenserMenu;
import net.minecraft.world.inventory.HopperMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.BundleItem;
import net.minecraft.world.item.ItemStack;

import zy.stb.feature.inventory.ItemClassifier.SortKeys;

/**
 * 排序执行器：通过正常的拾取点击同步完成整理，不依赖任何服务端模组，也不跨 tick 排队。
 *
 * <p>流程：先把鼠标上的物品临时寄放到一个不影响排序结果的空槽位 → 反复合并同类堆叠 →
 * 按排序方式逐个把需要的物品交换到目标位置 → 最后把寄放的物品原样拿回鼠标上。
 * 任何一步与预期不符时立即停止（保守停手），已经完成的交换保留、不回滚；
 * {@code finally} 中清理鼠标上残留的物品并把寄放的物品拿回。</p>
 */
public final class SortExecutor {

	private SortExecutor() {
	}

	/** 创造模式的「生存物品栏」页签：菜单是客户端自建的，点击要走原版创造模式的同步流程。 */
	public static boolean isCreativeInventory(AbstractContainerScreen<?> screen) {
		return screen instanceof CreativeModeInventoryScreen creative && creative.isInventoryOpen();
	}

	/**
	 * 真正要操作的菜单。
	 *
	 * <p>创造模式物品栏界面的 {@code screen.getMenu()} 是客户端自建的物品选择菜单，
	 * 真正的背包由 {@code player.inventoryMenu} 管理，必须对它点击才能正确同步。</p>
	 */
	public static AbstractContainerMenu sortMenu(AbstractContainerScreen<?> screen) {
		if (isCreativeInventory(screen)) {
			LocalPlayer player = Minecraft.getInstance().player;
			return player != null ? player.inventoryMenu : null;
		}
		return screen.getMenu();
	}

	/** 漏斗、发射器、投掷器界面固定整理玩家主背包。 */
	public static boolean sortsPlayerInventory(AbstractContainerMenu menu) {
		return menu instanceof HopperMenu || menu instanceof DispenserMenu;
	}

	/** 当前界面可整理的槽位（菜单槽位下标）；没有可整理目标时返回 {@code null}。 */
	public static List<Integer> targetSlotIds(AbstractContainerScreen<?> screen) {
		boolean creativeScreen = screen instanceof CreativeModeInventoryScreen;
		AbstractContainerMenu menu = sortMenu(screen);
		List<Slot.Section> sections = null;
		boolean sortsPlayer = false;
		if (menu != null) {
			sections = new ArrayList<>(menu.slots.size());
			for (Slot slot : menu.slots) {
				sections.add(slot.getSection());
			}
			sortsPlayer = sortsPlayerInventory(menu);
		}
		return ContainerSlotPolicy.targetSlotIds(creativeScreen, isCreativeInventory(screen), sections, sortsPlayer);
	}

	/** 整理当前界面。 */
	public static void sortOpenContainer(Minecraft minecraft, AbstractContainerScreen<?> screen, boolean enabled,
			int sortMode) {
		LocalPlayer player = minecraft.player;
		MultiPlayerGameMode gameMode = minecraft.gameMode;
		if (player == null || gameMode == null || screen == null || !enabled) {
			return;
		}
		boolean creativeInventory = isCreativeInventory(screen);
		AbstractContainerMenu menu = sortMenu(screen);
		if (menu == null || (!creativeInventory && menu != player.containerMenu)) {
			return;
		}
		List<Integer> target = targetSlotIds(screen);
		if (target == null) {
			return;
		}

		List<Integer> order = new ArrayList<>(target.size());
		for (int id : target) {
			Slot slot = menu.getSlot(id);
			if (!isSortableSlot(slot, player)) {
				continue;
			}
			// 收纳袋会把点击放入的物品吸进去，和普通交换逻辑冲突，保持不动
			if (slot.getItem().getItem() instanceof BundleItem) {
				continue;
			}
			order.add(id);
		}
		if (order.size() < 2) {
			return;
		}

		// 鼠标上的物品不参与整理：先临时寄放在一个不影响排序结果的空槽位，
		// 整理结束后再原样拿回鼠标上，避免手里拿着的东西被“整理”进容器。
		ItemStack held = menu.getCarried().copy();
		int holdId = -1;
		if (!held.isEmpty()) {
			holdId = findHoldSlot(menu, order, held);
			if (holdId < 0) {
				// 没有能临时放下手里物品的空位，保持原样，避免把物品挤乱
				return;
			}
			click(gameMode, menu, player, creativeInventory, holdId);
			if (!menu.getCarried().isEmpty() || !sameStack(menu.getSlot(holdId).getItem(), held)) {
				// 寄放结果与预期不符，把物品拿回手里并放弃整理
				click(gameMode, menu, player, creativeInventory, holdId);
				return;
			}
			// 寄放槽位不参与排序，排序结果不会把它卷进去
			order.remove(Integer.valueOf(holdId));
		}

		try {
			if (!combineLikeStacks(gameMode, menu, player, creativeInventory, order)) {
				return;
			}
			sortStacks(gameMode, menu, player, creativeInventory, order, sortMode);
		} finally {
			if (holdId >= 0) {
				// 异常中断时手里可能还残留物品，先放回空位，再把寄放的物品拿回鼠标上
				if (!menu.getCarried().isEmpty()) {
					clearCarried(gameMode, menu, player, creativeInventory, order);
				}
				click(gameMode, menu, player, creativeInventory, holdId);
			} else if (!menu.getCarried().isEmpty()) {
				// 正常不会剩下物品；万一还有，尽量放回可整理的空位，避免一直挂在鼠标上
				clearCarried(gameMode, menu, player, creativeInventory, order);
			}
		}
	}

	/** 选一个临时寄放鼠标物品的槽位（委托 {@link ContainerSlotPolicy#findHoldSlot}）。 */
	private static int findHoldSlot(AbstractContainerMenu menu, List<Integer> order, ItemStack held) {
		return ContainerSlotPolicy.findHoldSlot(order,
				id -> menu.getSlot(id).getItem().isEmpty(),
				id -> menu.getSlot(id).mayPlace(held));
	}

	/** 槽位是否适合参与整理：可取出、可放入普通物品。 */
	private static boolean isSortableSlot(Slot slot, LocalPlayer player) {
		ItemStack stack = slot.getItem();
		boolean empty = stack.isEmpty();
		return ContainerSlotPolicy.isSortableSlot(slot.isActive(), slot.mayPickup(player), slot.getMaxStackSize(),
				empty,
				slot.mayPlace(empty ? new ItemStack(net.minecraft.world.item.Items.STONE) : stack),
				empty ? false : slot.mayPlace(stack));
	}

	/** 发送一次拾取点击：普通容器走服务端点击，创造模式物品栏按原版方式本地点击并同步。 */
	private static void click(MultiPlayerGameMode gameMode, AbstractContainerMenu menu, LocalPlayer player,
			boolean creativeInventory, int slotId) {
		if (creativeInventory) {
			menu.clicked(slotId, 0, ContainerInput.PICKUP, player);
			menu.broadcastChanges();
		} else {
			gameMode.handleContainerInput(menu.containerId, slotId, 0, ContainerInput.PICKUP, player);
		}
	}

	/** 把鼠标上拿着的物品放进一个可用的空槽位；成功（手里已空）返回 {@code true}。 */
	private static boolean clearCarried(MultiPlayerGameMode gameMode, AbstractContainerMenu menu, LocalPlayer player,
			boolean creativeInventory, List<Integer> order) {
		if (menu.getCarried().isEmpty()) {
			return true;
		}
		for (int id : order) {
			Slot slot = menu.getSlot(id);
			if (!slot.getItem().isEmpty() || !slot.mayPlace(menu.getCarried())) {
				continue;
			}
			click(gameMode, menu, player, creativeInventory, id);
			if (menu.getCarried().isEmpty()) {
				return true;
			}
		}
		return menu.getCarried().isEmpty();
	}

	/** 反复合并同种物品的堆叠，直到没有可合并的为止；出现异常时返回 {@code false}。 */
	private static boolean combineLikeStacks(MultiPlayerGameMode gameMode, AbstractContainerMenu menu,
			LocalPlayer player, boolean creativeInventory, List<Integer> order) {
		boolean merged = true;
		while (merged) {
			merged = false;
			for (int i = 0; i < order.size() && !merged; i++) {
				Slot targetSlot = menu.getSlot(order.get(i));
				ItemStack targetStack = targetSlot.getItem();
				if (targetStack.isEmpty()) {
					continue;
				}
				int targetMax = Math.min(targetSlot.getMaxStackSize(targetStack), targetStack.getMaxStackSize());
				if (targetStack.getCount() >= targetMax || !targetSlot.mayPlace(targetStack)) {
					continue;
				}
				for (int j = i + 1; j < order.size(); j++) {
					Slot sourceSlot = menu.getSlot(order.get(j));
					ItemStack sourceStack = sourceSlot.getItem();
					if (sourceStack.isEmpty() || !ItemStack.isSameItemSameComponents(sourceStack, targetStack)) {
						continue;
					}
					// 满堆也可以作为来源：拾取满堆点击未满目标时，目标补满、剩余部分留在来源槽，
					// 这样「32 个、64 个」会整理成「64 个、32 个」，不会因为满堆被跳过而保持原样。
					if (!targetSlot.mayPlace(sourceStack)) {
						continue;
					}
					int before = targetStack.getCount();
					if (!merge(gameMode, menu, player, creativeInventory, order.get(j), order.get(i))) {
						return false;
					}
					if (targetSlot.getItem().getCount() > before) {
						merged = true;
						break;
					}
				}
			}
		}
		return true;
	}

	/**
	 * 把 {@code fromId} 的整堆物品合并到 {@code toId}。
	 *
	 * <p>拾取来源堆 → 点击目标堆合并 → 剩余的放回来源槽。点击后验证手里已清空。</p>
	 */
	private static boolean merge(MultiPlayerGameMode gameMode, AbstractContainerMenu menu, LocalPlayer player,
			boolean creativeInventory, int fromId, int toId) {
		if (!menu.getCarried().isEmpty()) {
			return false;
		}
		click(gameMode, menu, player, creativeInventory, fromId);
		if (menu.getCarried().isEmpty()) {
			return false;
		}
		click(gameMode, menu, player, creativeInventory, toId);
		if (!menu.getCarried().isEmpty()) {
			click(gameMode, menu, player, creativeInventory, fromId);
		}
		return menu.getCarried().isEmpty();
	}

	/** 带排序键的待排序条目。 */
	private record SortEntry(ItemStack stack, SortKeys keys) {
	}

	/** 按排序结果逐个把需要的物品交换到目标位置。 */
	private static void sortStacks(MultiPlayerGameMode gameMode, AbstractContainerMenu menu, LocalPlayer player,
			boolean creativeInventory, List<Integer> order, int sortMode) {
		List<SortEntry> desired = new ArrayList<>(order.size());
		for (int id : order) {
			ItemStack stack = menu.getSlot(id).getItem();
			if (!stack.isEmpty()) {
				ItemStack copy = stack.copy();
				desired.add(new SortEntry(copy, ItemClassifier.sortKeys(copy)));
			}
		}
		if (desired.isEmpty()) {
			return;
		}
		var comparator = SortComparator.entryComparator(SortComparator.normalizeMode(sortMode));
		desired.sort((a, b) -> comparator.compare(a.keys(), b.keys()));

		for (int i = 0; i < desired.size(); i++) {
			ItemStack want = desired.get(i).stack();
			if (sameStack(menu.getSlot(order.get(i)).getItem(), want)) {
				continue;
			}
			int source = -1;
			for (int j = i + 1; j < order.size(); j++) {
				if (sameStack(menu.getSlot(order.get(j)).getItem(), want)) {
					source = j;
					break;
				}
			}
			if (source < 0) {
				// 状态与预期不符；保守停止，避免继续乱动物品
				return;
			}
			if (!swap(gameMode, menu, player, creativeInventory, order.get(i), order.get(source))) {
				return;
			}
		}
	}

	/** 用两次拾取点击交换两个槽位；目标槽位有物品时第三次点击把旧物品放回来源槽。 */
	private static boolean swap(MultiPlayerGameMode gameMode, AbstractContainerMenu menu, LocalPlayer player,
			boolean creativeInventory, int firstId, int secondId) {
		if (!menu.getCarried().isEmpty()) {
			return false;
		}
		Slot first = menu.getSlot(firstId);
		Slot second = menu.getSlot(secondId);
		ItemStack firstStack = first.getItem().copy();
		ItemStack secondStack = second.getItem().copy();

		click(gameMode, menu, player, creativeInventory, secondId);
		ItemStack carried = menu.getCarried();
		if (carried.isEmpty() || !ItemStack.isSameItemSameComponents(carried, secondStack)
				|| carried.getCount() != secondStack.getCount()) {
			return false;
		}
		// 点击 first：空槽则放下，有物品则交换
		click(gameMode, menu, player, creativeInventory, firstId);
		if (!menu.getCarried().isEmpty()) {
			// 手里剩下 first 原来的物品，放回已经空出来的 second
			click(gameMode, menu, player, creativeInventory, secondId);
		}
		return menu.getCarried().isEmpty()
				&& sameStack(first.getItem(), secondStack)
				&& sameStack(second.getItem(), firstStack);
	}

	private static boolean sameStack(ItemStack a, ItemStack b) {
		if (a.isEmpty() || b.isEmpty()) {
			return a.isEmpty() && b.isEmpty();
		}
		return ItemStack.isSameItemSameComponents(a, b) && a.getCount() == b.getCount();
	}
}
