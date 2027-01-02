package zy.stb.feature;

import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.gui.components.inventory.SlotWidget;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.Minecraft;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

import zy.stb.common.quickcontainers.QuickContainerOpener;
import zy.stb.config.ConfigSchema;
import zy.stb.config.FeatureConfig;
import zy.stb.feature.api.Feature;
import zy.stb.mixin.ContainerScreenAccessor;
import zy.stb.network.OpenQuickContainerPayload;

/**
 * 快捷潜影盒与工作台：右键玩家背包（或任意已打开界面中的背包区域）里的
 * 潜影盒、末影箱或工作台，直接打开对应界面，不需要把方块放下来。
 *
 * <p>客户端只负责上报被右键的背包槽位；真正打开界面的是服务端，
 * 因此需要服务器也安装本模组（单人游戏自带集成服务端，可直接使用）。</p>
 */
public final class QuickContainersFeature {
	private static final String SECTION = ConfigSchema.QUICK_CONTAINERS;
	/** 等待服务端关闭旧容器并打开新容器的最长时间；超过后放弃跳过，保持原版行为。 */
	private static final long PENDING_SWITCH_TIMEOUT_MS = 2000L;

	private static Boolean enabled;

	/** 即将发生「关闭旧容器」的时间戳（毫秒）；0 表示没有待处理的快捷容器切换。 */
	private static long pendingSwitchAt;

	private QuickContainersFeature() {
	}

	/**
	 * 记录一次即将发生的容器切换：从其他容器打开快捷容器时，
	 * 服务端会先关闭旧容器再打开新容器。
	 */
	private static void armMenuSwitch() {
		pendingSwitchAt = System.currentTimeMillis();
	}

	/**
	 * 判断本次「关闭界面」是否来自刚才的快捷容器切换。
	 * 是则消耗标记并返回 {@code true}，用于跳过中间那次关闭界面，
	 * 避免 26.4 的 grabMouse/releaseMouse 把鼠标指针强制移到窗口中央。
	 */
	public static boolean consumePendingSwitch() {
		long armedAt = pendingSwitchAt;
		pendingSwitchAt = 0L;
		return armedAt != 0L && System.currentTimeMillis() - armedAt <= PENDING_SWITCH_TIMEOUT_MS;
	}

	/** 功能是否已开启。 */
	public static boolean isEnabled() {
		if (enabled == null) {
			enabled = FeatureConfig.loadEnabled(SECTION);
		}
		return enabled;
	}

	/** 切换开关：自动保存。 */
	public static void setEnabled(boolean value) {
		if (isEnabled() == value) {
			return;
		}
		enabled = value;
		FeatureConfig.saveEnabled(SECTION, value);
	}

	/**
	 * 尝试从任意容器界面的玩家背包区域打开快捷容器。
	 * 这样在合成台等界面里也可以直接切换到潜影盒，无需重新打开背包。
	 *
	 * @return 是否拦截了本次右键点击
	 */
	public static boolean tryOpenFromInventory(AbstractContainerScreen<?> screen) {
		if (!isEnabled()) {
			return false;
		}
		Minecraft minecraft = Minecraft.getInstance();
		if (minecraft.player == null || minecraft.gameMode == null) {
			return false;
		}
		AbstractContainerMenu menu = screen.getMenu();
		if (menu == null || menu != minecraft.player.containerMenu) {
			return false;
		}
		// 光标上有物品时不做处理，避免切换界面前后光标物品状态错乱
		if (!menu.getCarried().isEmpty()) {
			return false;
		}
		// 服务端没有本模组时不拦截，保持原版右键行为
		if (!ClientPlayNetworking.canSend(OpenQuickContainerPayload.TYPE)) {
			return false;
		}

		SlotWidget widget = ((ContainerScreenAccessor) screen).simpleToolbox$hoveredSlotWidget();
		if (widget == null) {
			return false;
		}
		Slot slot = widget.slot();
		if (slot == null || !slot.isActive() || slot.getItem().isEmpty()) {
			return false;
		}
		if (slot.getSection() != Slot.Section.INVENTORY && slot.getSection() != Slot.Section.HOTBAR) {
			return false;
		}
		ItemStack stack = slot.getItem();
		if (!QuickContainerOpener.isQuickContainer(stack)) {
			return false;
		}

		// 从其他容器切换时服务端会先关闭旧容器：记录切换，跳过随之而来的中间关闭界面
		if (menu != minecraft.player.inventoryMenu) {
			armMenuSwitch();
		}
		ClientPlayNetworking.send(new OpenQuickContainerPayload(slot.getContainerSlot()));
		return true;
	}

	/** 配置面板卡片契约实例，供 {@link FeatureRegistry} 注册使用。 */
	public static final Feature DESCRIPTOR = new Descriptor();

	/** 卡片契约适配：向本类既有静态入口转发开关与控件声明，保持外部静态调用不变。 */
	private static final class Descriptor implements Feature {

		@Override
		public String id() {
			return "quickContainers";
		}

		@Override
		public boolean isEnabled() {
			return QuickContainersFeature.isEnabled();
		}

		@Override
		public void setEnabled(boolean enabled) {
			QuickContainersFeature.setEnabled(enabled);
		}
	}
}
