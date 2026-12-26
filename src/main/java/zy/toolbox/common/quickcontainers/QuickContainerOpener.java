package zy.toolbox.common.quickcontainers;

import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.CraftingMenu;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.ShulkerBoxBlock;

/**
 * 服务端逻辑：根据客户端上报的背包槽位，直接为玩家打开对应的容器界面。
 *
 * <p>所有校验都在服务端完成：只有光标为空，并且该槽位里确实是潜影盒、
 * 末影箱或工作台时才会打开。打开其他容器界面期间也允许切换，
 * 服务端会先关闭当前界面再打开新界面。</p>
 */
public final class QuickContainerOpener {
	/** 主背包与快捷栏的槽位数量（不含装备栏与副手）。 */
	private static final int PLAYER_INVENTORY_SIZE = 36;

	private QuickContainerOpener() {
	}

	public static void open(ServerPlayer player, int inventoryIndex) {
		if (player.isSpectator()) {
			return;
		}
		// 光标上有物品时不做切换，避免物品在界面切换过程中错乱
		if (!player.containerMenu.getCarried().isEmpty()) {
			return;
		}
		// 只接受主背包与快捷栏的槽位
		if (inventoryIndex < 0 || inventoryIndex >= PLAYER_INVENTORY_SIZE) {
			return;
		}
		// 36 已小于物品栏容器大小（含装备栏与副手共 41 格），无需再检查上界
		Inventory inventory = player.getInventory();
		ItemStack stack = inventory.getItem(inventoryIndex);
		if (stack.isEmpty()) {
			return;
		}

		if (isShulkerBox(stack)) {
			player.openMenu(new SimpleMenuProvider(
					(containerId, inv, p) -> new ShulkerBoxItemMenu(containerId, inv, stack, inventoryIndex),
					stack.getHoverName()));
		} else if (stack.getItem() == Items.ENDER_CHEST) {
			player.openMenu(new SimpleMenuProvider(
					(containerId, inv, p) -> ChestMenu.threeRows(containerId, inv, player.getEnderChestInventory()),
					Component.translatable("container.enderchest")));
		} else if (stack.getItem() == Items.CRAFTING_TABLE) {
			player.openMenu(new SimpleMenuProvider(
					(containerId, inv, p) -> new CraftingMenu(containerId, inv, new CraftingTableItemAccess(p)),
					Component.translatable("container.crafting")));
		}
	}

	/** 是否是潜影盒物品（包括模组添加的潜影盒方块）。 */
	public static boolean isShulkerBox(ItemStack stack) {
		return stack.getItem() instanceof BlockItem blockItem && blockItem.getBlock() instanceof ShulkerBoxBlock;
	}

	/** 是否是支持快捷打开的三种物品之一。 */
	public static boolean isQuickContainer(ItemStack stack) {
		return isShulkerBox(stack) || stack.getItem() == Items.ENDER_CHEST || stack.getItem() == Items.CRAFTING_TABLE;
	}
}
