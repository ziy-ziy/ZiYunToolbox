package zy.stb.common.quickcontainers;

import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.ShulkerBoxMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

/**
 * 直接以背包里的潜影盒物品为数据源的潜影盒界面。
 *
 * <p>菜单布局与 {@link ShulkerBoxMenu} 完全一致，客户端仍使用原版界面，
 * 只是把内容容器换成了写回物品组件的 {@link ShulkerBoxItemContainer}。</p>
 *
 * <p>潜影盒本身所在的背包槽位被锁定：不能取出、放入、拖动、快捷移动，
 * 也不能用数字键与快捷栏交换，避免在界面打开期间物品被移走或放进自己里面。</p>
 */
public final class ShulkerBoxItemMenu extends ShulkerBoxMenu {
	/** 潜影盒内容槽位数量，菜单槽位 0~26。 */
	private static final int CONTAINER_SIZE = 27;

	/** 被打开的潜影盒在玩家背包中的槽位下标。 */
	private final int lockedInventorySlot;
	/** 被打开的潜影盒在菜单中的槽位下标。 */
	private final int lockedMenuSlot;

	public ShulkerBoxItemMenu(int containerId, Inventory inventory, ItemStack stack, int inventoryIndex) {
		super(containerId, inventory, new ShulkerBoxItemContainer(stack));
		this.lockedInventorySlot = inventoryIndex;
		this.lockedMenuSlot = lockedMenuSlot(inventoryIndex);
	}

	/**
	 * 玩家背包下标 → 对应菜单槽位下标。
	 *
	 * <p>菜单槽位：0~26 为潜影盒内容，27~53 为主背包（背包 9~35），54~62 为快捷栏（背包 0~8）。</p>
	 */
	public static int lockedMenuSlot(int inventoryIndex) {
		return inventoryIndex < 9 ? 54 + inventoryIndex : 27 + (inventoryIndex - 9);
	}

	/** 本次点击是否会动到被锁定的潜影盒（纯判定：槽位命中或数字键交换到被锁定的背包下标）。 */
	public static boolean isLockedClick(int lockedMenuSlot, int lockedInventorySlot, int slotId, int button,
			ContainerInput input) {
		if (slotId == lockedMenuSlot) {
			return true;
		}
		// 数字键交换直接把 button 当作玩家背包下标
		return input == ContainerInput.SWAP && button == lockedInventorySlot;
	}

	@Override
	public void clicked(int slotId, int button, ContainerInput input, Player player) {
		if (isLockedClick(slotId, button, input)) {
			// 客户端会先本地预测点击结果，被拒绝后需要把完整状态同步回去，避免两侧不一致
			this.sendAllDataToRemote();
			return;
		}
		super.clicked(slotId, button, input, player);
	}

	/** 本次点击是否会动到被锁定的潜影盒。 */
	private boolean isLockedClick(int slotId, int button, ContainerInput input) {
		return isLockedClick(this.lockedMenuSlot, this.lockedInventorySlot, slotId, button, input);
	}

	@Override
	public boolean canTakeItemForPickAll(ItemStack stack, Slot slot) {
		return slot.index != this.lockedMenuSlot && super.canTakeItemForPickAll(stack, slot);
	}

	@Override
	public boolean canDragTo(Slot slot) {
		return slot.index != this.lockedMenuSlot && super.canDragTo(slot);
	}

	/**
	 * 与原版 {@link ShulkerBoxMenu#quickMoveStack} 一致，但从容器 Shift 点击移入玩家背包时
	 * 跳过被锁定的槽位，避免同款潜影盒等物品合并进正在使用的那个堆叠。
	 */
	@Override
	public ItemStack quickMoveStack(Player player, int index) {
		if (index == this.lockedMenuSlot) {
			return ItemStack.EMPTY;
		}
		ItemStack moved = ItemStack.EMPTY;
		Slot slot = this.slots.get(index);
		if (slot != null && slot.hasItem()) {
			ItemStack stack = slot.getItem();
			moved = stack.copy();
			if (index < CONTAINER_SIZE) {
				if (!this.moveToPlayerInventory(stack)) {
					return ItemStack.EMPTY;
				}
			} else if (!this.moveItemStackTo(stack, 0, CONTAINER_SIZE, false)) {
				return ItemStack.EMPTY;
			}
			if (stack.isEmpty()) {
				slot.setByPlayer(ItemStack.EMPTY);
			} else {
				slot.setChanged();
			}
		}
		return moved;
	}

	/**
	 * 把物品移入玩家背包（菜单槽位 27 到最后），跳过被锁定的槽位。
	 *
	 * <p>合并与放入空槽两轮遍历的细节与原版 {@code moveItemStackTo} 保持一致，
	 * 只是额外排除 {@link #lockedMenuSlot}。</p>
	 */
	private boolean moveToPlayerInventory(ItemStack stack) {
		boolean moved = false;
		int start = CONTAINER_SIZE;
		int end = this.slots.size();
		if (stack.isStackable() && !stack.isEmpty()) {
			for (int i = end - 1; i >= start && !stack.isEmpty(); i--) {
				if (i == this.lockedMenuSlot) {
					continue;
				}
				Slot slot = this.slots.get(i);
				ItemStack target = slot.getItem();
				if (!target.isEmpty() && ItemStack.isSameItemSameComponents(stack, target)) {
					int total = target.getCount() + stack.getCount();
					int max = slot.getMaxStackSize(target);
					if (total <= max) {
						stack.setCount(0);
						target.setCount(total);
						slot.setChanged();
						moved = true;
					} else if (target.getCount() < max) {
						stack.shrink(max - target.getCount());
						target.setCount(max);
						slot.setChanged();
						moved = true;
					}
				}
			}
		}
		if (!stack.isEmpty()) {
			for (int i = end - 1; i >= start; i--) {
				if (i == this.lockedMenuSlot) {
					continue;
				}
				Slot slot = this.slots.get(i);
				if (slot.getItem().isEmpty() && slot.mayPlace(stack)) {
					int max = slot.getMaxStackSize(stack);
					slot.setByPlayer(stack.split(Math.min(stack.getCount(), max)));
					slot.setChanged();
					moved = true;
					break;
				}
			}
		}
		return moved;
	}
}
