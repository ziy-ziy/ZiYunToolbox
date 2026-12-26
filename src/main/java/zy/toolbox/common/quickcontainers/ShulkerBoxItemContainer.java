package zy.toolbox.common.quickcontainers;

import net.minecraft.core.NonNullList;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.Container;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemContainerContents;

/**
 * 以物品形式存在的潜影盒内容容器：读写都直接落到物品的
 * {@link DataComponents#CONTAINER} 组件上，无需真正放下潜影盒。
 *
 * <p>每次修改都会立刻把内容写回物品，因此即使界面被意外关闭或玩家下线，
 * 已放入的物品也不会丢失。</p>
 */
public final class ShulkerBoxItemContainer implements Container {
	private static final int SIZE = 27;

	private final ItemStack stack;
	private final NonNullList<ItemStack> items = NonNullList.withSize(SIZE, ItemStack.EMPTY);

	public ShulkerBoxItemContainer(ItemStack stack) {
		this.stack = stack;
		stack.getOrDefault(DataComponents.CONTAINER, ItemContainerContents.EMPTY).copyInto(this.items);
	}

	@Override
	public int getContainerSize() {
		return SIZE;
	}

	@Override
	public boolean isEmpty() {
		for (int i = 0; i < SIZE; i++) {
			if (!this.items.get(i).isEmpty()) {
				return false;
			}
		}
		return true;
	}

	@Override
	public ItemStack getItem(int slot) {
		return this.items.get(slot);
	}

	@Override
	public ItemStack removeItem(int slot, int amount) {
		ItemStack stack = this.items.get(slot);
		if (stack.isEmpty()) {
			return ItemStack.EMPTY;
		}
		ItemStack removed = stack.split(amount);
		if (!removed.isEmpty()) {
			this.items.set(slot, stack.isEmpty() ? ItemStack.EMPTY : stack);
			this.setChanged();
		}
		return removed;
	}

	@Override
	public ItemStack removeItemNoUpdate(int slot) {
		ItemStack stack = this.items.get(slot);
		this.items.set(slot, ItemStack.EMPTY);
		this.setChanged();
		return stack;
	}

	@Override
	public void setItem(int slot, ItemStack stack) {
		this.items.set(slot, stack);
		this.setChanged();
	}

	@Override
	public void setChanged() {
		if (this.isEmpty()) {
			this.stack.remove(DataComponents.CONTAINER);
		} else {
			this.stack.set(DataComponents.CONTAINER, ItemContainerContents.fromItems(this.items));
		}
	}

	@Override
	public boolean stillValid(Player player) {
		return true;
	}

	@Override
	public void clearContent() {
		this.items.clear();
		this.setChanged();
	}
}
