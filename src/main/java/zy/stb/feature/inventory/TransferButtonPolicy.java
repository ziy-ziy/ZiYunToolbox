package zy.stb.feature.inventory;

import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.ShulkerBoxMenu;

/**
 * 一键上移的纯判定：哪些容器界面显示上移按钮。
 * 按钮位置的几何缓存与绘制由 {@link InventoryTransferFeature} 负责。
 */
public final class TransferButtonPolicy {
	private TransferButtonPolicy() {
	}

	/** 是否是支持整组上移的存储容器；漏斗、发射器、投掷器、玩家背包等界面不显示按钮。 */
	public static boolean isSupportedMenu(AbstractContainerMenu menu) {
		return menu instanceof ChestMenu || menu instanceof ShulkerBoxMenu;
	}
}