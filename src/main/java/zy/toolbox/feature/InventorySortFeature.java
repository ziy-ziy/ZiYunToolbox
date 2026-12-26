package zy.toolbox.feature;

import com.mojang.blaze3d.platform.InputConstants;

import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen;
import net.minecraft.client.multiplayer.MultiPlayerGameMode;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.DispenserMenu;
import net.minecraft.world.inventory.HopperMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.BundleItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.PotionItem;
import net.minecraft.world.item.TippedArrowItem;
import net.minecraft.world.item.alchemy.Potion;
import net.minecraft.world.item.alchemy.PotionContents;

import zy.toolbox.ZiYunToolbox;
import zy.toolbox.mixin.ContainerScreenAccessor;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 一键整理：在可整理区域上方显示一个小图标按钮，点击按钮或按快捷键整理当前界面。
 *
 * <p>整理目标按槽位分区（{@link Slot.Section}）决定：</p>
 * <ul>
 *   <li>打开箱子、木桶、潜影盒等存储容器时，整理该容器自己的槽位；</li>
 *   <li>玩家物品栏界面（包括创造模式的「生存物品栏」页签）整理主背包 27 格，快捷栏保持不动；</li>
 *   <li>熔炉、工作台、铁砧等没有自己存储槽位的界面，以及漏斗、发射器、投掷器界面，整理玩家主背包；</li>
 *   <li>创造模式的其他物品选择页签不提供整理，只有「生存物品栏」页签可用。</li>
 * </ul>
 *
 * <p>整理通过正常的拾取点击（先合并同类堆叠，再逐个交换到目标位置）完成，
 * 不依赖任何服务端模组。排序方式（按名称 / 按类型 / 按数量）取自配置。
 * 同一种药水效果的普通药水、喷溅型药水、滞留型药水和药箭视为一组排在一起，
 * 组内按普通 → 喷溅 → 滞留 → 药箭、普通 → 延长型 → 强化型的顺序排列。
 * 其他同族变体物品（染色方块、同种树种的木制品、花草植物、铜的氧化与涂蜡形态、不同材质的工具与盔甲、
 * 矿石、刷怪蛋、陶片、锻造模板、旗帜图案、音乐唱片等）也按族分组排在一起，组内按材质、颜色、树种等固定顺序排列。</p>
 *
 * <p>鼠标上拿着的物品不参与整理：整理前临时放进一个不影响排序结果的空槽位，
 * 整理结束后再原样拿回鼠标上。</p>
 */
public final class InventorySortFeature {

	/** 按钮纹理：宽 3 像素，高 6 像素，上半是常态图标，下半是悬停图标。 */
	private static final Identifier BUTTON_TEXTURE = ZiYunToolbox.id("textures/gui/sort_button.png");

	/** 排序方式数量，与工具箱详情页的按钮顺序一致。 */
	private static final int SORT_MODE_COUNT = 3;

	private static final String SECTION = "inventorySort";

	/** 配置文件结构：一键整理开关与键位、排序方式、「移动整组物品」开关与键位。 */
	private static final class Config {
		boolean enabled = false;
		String key = "key.keyboard.r";
		int sortMode = 0;
		boolean quickMoveEnabled = false;
		String quickMoveKey = "key.keyboard.left.shift";
	}

	private static Config instance;

	/** 原版按键绑定中的一键整理键，同时用于原版控制界面的改键与冲突提示。 */
	private static KeyMapping keyMapping;

	private InventorySortFeature() {
	}

	/** 功能是否开启。 */
	public static boolean isEnabled() {
		return config().enabled;
	}

	/** 切换开关：自动保存。 */
	public static void setEnabled(boolean enabled) {
		Config config = config();
		if (config.enabled == enabled) {
			return;
		}
		config.enabled = enabled;
		FeatureConfig.save(SECTION, config);
	}

	/** 当前排序方式序号（0 按名称、1 按类型、2 按数量）。 */
	public static int sortMode() {
		return Math.floorMod(config().sortMode, SORT_MODE_COUNT);
	}

	/** 设置排序方式序号：自动保存。 */
	public static void setSortMode(int mode) {
		int value = Math.floorMod(mode, SORT_MODE_COUNT);
		Config config = config();
		if (config.sortMode == value) {
			return;
		}
		config.sortMode = value;
		FeatureConfig.save(SECTION, config);
	}

	/** 「移动整组物品」是否开启。 */
	public static boolean isQuickMoveEnabled() {
		return config().quickMoveEnabled;
	}

	/** 切换「移动整组物品」开关：自动保存。 */
	public static void setQuickMoveEnabled(boolean enabled) {
		Config config = config();
		if (config.quickMoveEnabled == enabled) {
			return;
		}
		config.quickMoveEnabled = enabled;
		FeatureConfig.save(SECTION, config);
	}

	/** 「移动整组物品」当前键位名。 */
	public static String quickMoveKeyName() {
		return config().quickMoveKey;
	}

	/** 修改「移动整组物品」键位：自动保存。 */
	public static void setQuickMoveKey(String name) {
		Config config = config();
		if (name == null || name.isBlank() || name.equals(config.quickMoveKey)) {
			return;
		}
		config.quickMoveKey = name;
		FeatureConfig.save(SECTION, config);
	}

	/** 一键整理当前键位名（原版按键绑定为准）。 */
	public static String keyName() {
		if (keyMapping != null) {
			return keyMapping.saveString();
		}
		return config().key;
	}

	/** 快捷键；未绑定或键位名非法时返回 {@code null}。 */
	public static InputConstants.Key configuredKey() {
		if (keyMapping != null) {
			if (keyMapping.isUnbound()) {
				return null;
			}
			try {
				return InputConstants.getKey(keyMapping.saveString());
			} catch (IllegalArgumentException ignored) {
				// 落到配置值兜底
			}
		}
		try {
			return InputConstants.getKey(config().key);
		} catch (IllegalArgumentException e) {
			return null;
		}
	}

	/** 由客户端入口注册原版按键绑定后调用。 */
	public static void attachKeyMapping(KeyMapping mapping) {
		keyMapping = mapping;
	}

	/** 工具箱一键整理页改键：同步到原版按键绑定并写入配置。 */
	public static void setKey(String name) {
		Config config = config();
		String actual = KeyMappingSupport.rebindAndGetName(keyMapping, name);
		if (!actual.equals(config.key)) {
			config.key = actual;
			FeatureConfig.save(SECTION, config);
		}
	}

	/** 每个客户端 tick 把原版按键绑定中的改键写回配置，保证工具箱界面显示的是同一个键。 */
	public static void tick() {
		Config config = config();
		String name = KeyMappingSupport.changedKeyName(keyMapping, config.key);
		if (name != null) {
			config.key = name;
			FeatureConfig.save(SECTION, config);
		}
	}

	private static Config config() {
		if (instance == null) {
			Config loaded = FeatureConfig.load(SECTION, Config.class);
			instance = loaded != null ? loaded : new Config();
			if (instance.key == null || instance.key.isBlank()) {
				instance.key = new Config().key;
			}
			if (instance.quickMoveKey == null || instance.quickMoveKey.isBlank()) {
				instance.quickMoveKey = new Config().quickMoveKey;
			}
			instance.sortMode = Math.floorMod(instance.sortMode, SORT_MODE_COUNT);
		}
		return instance;
	}

	/** 创造模式的「生存物品栏」页签：菜单是客户端自建的，点击要走原版创造模式的同步流程。 */
	private static boolean isCreativeInventory(AbstractContainerScreen<?> screen) {
		return screen instanceof CreativeModeInventoryScreen creative && creative.isInventoryOpen();
	}

	/**
	 * 真正要操作的菜单。
	 *
	 * <p>创造模式物品栏界面的 {@code screen.getMenu()} 是客户端自建的物品选择菜单，
	 * 真正的背包由 {@code player.inventoryMenu} 管理，必须对它点击才能正确同步。</p>
	 */
	private static AbstractContainerMenu sortMenu(AbstractContainerScreen<?> screen) {
		if (isCreativeInventory(screen)) {
			LocalPlayer player = Minecraft.getInstance().player;
			return player != null ? player.inventoryMenu : null;
		}
		return screen.getMenu();
	}

	/**
	 * 当前界面可整理的槽位（菜单槽位下标）。
	 *
	 * <p>有存储容器的槽位时优先整理容器本身；没有容器的界面
	 * （熔炉、工作台、铁砧等）以及漏斗、发射器、投掷器界面整理玩家主背包。
	 * 找不到可整理目标时返回 {@code null}，此时不显示按钮。</p>
	 */
	private static List<Integer> targetSlotIds(AbstractContainerScreen<?> screen) {
		// 创造模式只有「生存物品栏」页签需要整理，其他物品选择页签不处理
		if (screen instanceof CreativeModeInventoryScreen creative && !creative.isInventoryOpen()) {
			return null;
		}
		AbstractContainerMenu menu = sortMenu(screen);
		if (menu == null) {
			return null;
		}
		if (!sortsPlayerInventory(menu)) {
			List<Integer> containerSlots = slotsInSection(menu, Slot.Section.CONTAINER);
			if (containerSlots.size() >= 2) {
				return containerSlots;
			}
		}
		// 没有自己的存储槽位（熔炉、工作台、铁砧等），或漏斗、发射器、投掷器界面时整理玩家主背包
		List<Integer> inventorySlots = slotsInSection(menu, Slot.Section.INVENTORY);
		if (inventorySlots.size() >= 2) {
			return inventorySlots;
		}
		return null;
	}

	/**
	 * 是否固定整理玩家主背包。
	 *
	 * <p>漏斗、发射器、投掷器虽然自带存储槽位，但打开它们通常是为了整理背包，
	 * 因此按熔炉等界面的习惯处理，不整理容器本身。</p>
	 */
	private static boolean sortsPlayerInventory(AbstractContainerMenu menu) {
		return menu instanceof HopperMenu || menu instanceof DispenserMenu;
	}

	private static List<Integer> slotsInSection(AbstractContainerMenu menu, Slot.Section section) {
		List<Integer> ids = new ArrayList<>();
		for (int i = 0; i < menu.slots.size(); i++) {
			if (menu.slots.get(i).getSection() == section) {
				ids.add(i);
			}
		}
		return ids;
	}

	/**
	 * 按钮位置的几何缓存：槽位布局只与界面、菜单对象及创造模式是否打开生存物品栏页签有关，
	 * 按这些身份缓存相对 {@code leftPos/topPos} 的偏移，避免每帧遍历槽位、分配槽位列表和坐标数组。
	 */
	private static AbstractContainerScreen<?> cachedButtonScreen;
	private static AbstractContainerMenu cachedButtonMenu;
	private static boolean cachedCreativeOpen;
	private static boolean cachedButtonValid;
	private static int cachedButtonOffsetX;
	private static int cachedButtonOffsetY;

	/**
	 * 更新按钮位置缓存：紧贴当前可整理区域的右上角。
	 *
	 * <p>按钮贴它实际整理的槽位分区（容器槽位或玩家主背包）；
	 * 这样按钮所在的区域就是它将要整理的区域，不会被误认成整理玩家背包。</p>
	 *
	 * @return 当前界面是否有可整理目标
	 */
	private static boolean locateButton(AbstractContainerScreen<?> screen) {
		boolean creativeOpen = screen instanceof CreativeModeInventoryScreen creative && creative.isInventoryOpen();
		AbstractContainerMenu menu = sortMenu(screen);
		if (screen == cachedButtonScreen && menu == cachedButtonMenu && creativeOpen == cachedCreativeOpen) {
			return cachedButtonValid;
		}
		cachedButtonScreen = screen;
		cachedButtonMenu = menu;
		cachedCreativeOpen = creativeOpen;
		cachedButtonValid = false;
		List<Integer> target = targetSlotIds(screen);
		if (target == null || menu == null) {
			return false;
		}
		// 按钮跟随实际整理的槽位分区：容器是 CONTAINER，玩家背包是 INVENTORY（含快捷栏）
		Slot.Section anchor = menu.getSlot(target.get(0)).getSection();
		int rightEdge = Integer.MIN_VALUE;
		int topEdge = Integer.MAX_VALUE;
		for (Slot slot : screen.getMenu().slots) {
			Slot.Section section = slot.getSection();
			if (section != anchor && !(anchor == Slot.Section.INVENTORY && section == Slot.Section.HOTBAR)) {
				continue;
			}
			rightEdge = Math.max(rightEdge, slot.x + ContainerButton.SLOT_SIZE);
			topEdge = Math.min(topEdge, slot.y);
		}
		if (rightEdge == Integer.MIN_VALUE) {
			return false;
		}
		cachedButtonOffsetX = rightEdge - ContainerButton.SIZE;
		cachedButtonOffsetY = topEdge - ContainerButton.SIZE - ContainerButton.GAP;
		cachedButtonValid = true;
		return true;
	}

	/** 鼠标（GUI 坐标）是否落在整理按钮上。 */
	public static boolean isOverButton(AbstractContainerScreen<?> screen, double mouseX, double mouseY) {
		if (!locateButton(screen)) {
			return false;
		}
		ContainerScreenAccessor accessor = (ContainerScreenAccessor) screen;
		return ContainerButton.isOver(accessor.ziyunToolbox$leftPos() + cachedButtonOffsetX,
				accessor.ziyunToolbox$topPos() + cachedButtonOffsetY, mouseX, mouseY);
	}

	/** 在可整理区域上方绘制整理按钮。 */
	public static void extractSortButton(GuiGraphicsExtractor g, AbstractContainerScreen<?> screen) {
		if (!isEnabled()) {
			return;
		}
		if (!locateButton(screen)) {
			return;
		}
		ContainerScreenAccessor accessor = (ContainerScreenAccessor) screen;
		ContainerButton.draw(g, BUTTON_TEXTURE, accessor.ziyunToolbox$leftPos() + cachedButtonOffsetX,
				accessor.ziyunToolbox$topPos() + cachedButtonOffsetY);
	}

	/**
	 * 整理当前界面：先把鼠标上的物品临时寄放，合并同类堆叠，按排序方式排好，
	 * 最后再把物品拿回鼠标上。
	 *
	 * <p>任何一步与预期不符时立即停止，已经完成的交换保留，避免物品错位或丢失。</p>
	 */
	public static void sortOpenContainer(Minecraft minecraft, AbstractContainerScreen<?> screen) {
		LocalPlayer player = minecraft.player;
		MultiPlayerGameMode gameMode = minecraft.gameMode;
		if (player == null || gameMode == null || screen == null || !isEnabled()) {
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
			sortStacks(gameMode, menu, player, creativeInventory, order);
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

	/**
	 * 选一个临时寄放鼠标物品的槽位。
	 *
	 * <p>优先选在“排好后的物品序列”之后的位置，这样拿回物品后只是序列末尾多一个空格，
	 * 不会在排好的物品中间留洞；实在没有合适位置就退回最后一个空位。</p>
	 */
	private static int findHoldSlot(AbstractContainerMenu menu, List<Integer> order, ItemStack held) {
		int itemCount = 0;
		for (int id : order) {
			if (!menu.getSlot(id).getItem().isEmpty()) {
				itemCount++;
			}
		}
		int fallback = -1;
		for (int i = 0; i < order.size(); i++) {
			int id = order.get(i);
			Slot slot = menu.getSlot(id);
			if (!slot.getItem().isEmpty() || !slot.mayPlace(held)) {
				continue;
			}
			fallback = id;
			if (i >= itemCount) {
				return id;
			}
		}
		return fallback;
	}

	/** 槽位是否适合参与整理：可取出、可放入普通物品。 */
	private static boolean isSortableSlot(Slot slot, Player player) {
		if (!slot.isActive() || !slot.mayPickup(player) || slot.getMaxStackSize() <= 0) {
			return false;
		}
		ItemStack stack = slot.getItem();
		return slot.mayPlace(stack.isEmpty() ? new ItemStack(Items.STONE) : stack);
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
					int sourceMax = Math.min(sourceSlot.getMaxStackSize(sourceStack), sourceStack.getMaxStackSize());
					if (sourceStack.getCount() >= sourceMax || !targetSlot.mayPlace(sourceStack)) {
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

	/** 排序键快照：每个物品只预先计算一次，排序比较时不再重复计算分组名、变体信息或翻译文本。 */
	private record SortKeys(String name, String type, PotionSortInfo potion, VariantInfo variant, int variantOrder,
			String itemId, int count) {
	}

	/** 带排序键的待排序条目 */
	private record SortEntry(ItemStack stack, SortKeys keys) {
	}

	/** 按排序结果逐个把需要的物品交换到目标位置。 */
	private static void sortStacks(MultiPlayerGameMode gameMode, AbstractContainerMenu menu, LocalPlayer player,
			boolean creativeInventory, List<Integer> order) {
		List<SortEntry> desired = new ArrayList<>(order.size());
		for (int id : order) {
			ItemStack stack = menu.getSlot(id).getItem();
			if (!stack.isEmpty()) {
				ItemStack copy = stack.copy();
				desired.add(new SortEntry(copy, sortKeys(copy)));
			}
		}
		if (desired.isEmpty()) {
			return;
		}
		desired.sort(entryComparator(sortMode()));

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

	/** 为单个物品计算全部排序键（药水信息与变体信息只查询一次） */
	private static SortKeys sortKeys(ItemStack stack) {
		PotionSortInfo potion = potionInfo(stack);
		VariantInfo variant = variantInfo(stack);
		String itemId = itemId(stack);
		String name;
		if (potion != null) {
			name = potion.group();
		} else if (variant != null) {
			name = variant.group();
		} else {
			name = stack.getHoverName().getString();
		}
		String type;
		if (potion != null) {
			type = "minecraft:potion_group";
		} else if (variant != null) {
			type = "minecraft:group:" + variant.group();
		} else {
			type = itemId;
		}
		return new SortKeys(name, type, potion, variant, variant != null ? variant.order() : 0, itemId, stack.getCount());
	}

	/** 基于预计算排序键的比较器（与原比较器排序结果一致） */
	private static Comparator<SortEntry> entryComparator(int mode) {
		Comparator<SortEntry> byPotion = Comparator
				.comparingInt((SortEntry entry) -> entry.keys().potion() != null ? entry.keys().potion().form() : 0)
				.thenComparingInt(entry -> entry.keys().potion() != null ? entry.keys().potion().variant() : 0);
		Comparator<SortEntry> byVariant = Comparator
				.comparingInt((SortEntry entry) -> entry.keys().variantOrder())
				.thenComparing(entry -> entry.keys().itemId());
		Comparator<SortEntry> byName = Comparator
				.comparing((SortEntry entry) -> entry.keys().name(), String.CASE_INSENSITIVE_ORDER)
				.thenComparing(byPotion)
				.thenComparing(byVariant);
		return switch (mode) {
			case 1 -> Comparator.<SortEntry, String>comparing(entry -> entry.keys().type())
					.thenComparing(entry -> entry.keys().name(), String.CASE_INSENSITIVE_ORDER)
					.thenComparing(byPotion)
					.thenComparing(byVariant);
			case 2 -> Comparator.comparingInt((SortEntry entry) -> entry.keys().count())
					.reversed()
					.thenComparing(byName);
			default -> byName;
		};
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

	private static String itemId(ItemStack stack) {
		return BuiltInRegistries.ITEM.getKey(stack.getItem()).toString();
	}

	/**
	 * 同族变体物品的排序信息。
	 *
	 * @param group 同族物品共用的内部标识（如 {@code wood:oak}、{@code group:flowers}），仅用于排序，不显示给玩家
	 * @param order 组内顺序；序号相同时按物品注册名排
	 */
	private record VariantInfo(String group, int order) {
	}

	/** 原版染料颜色前缀，顺序与染料颜色 ID 一致（白 → 橙 → … → 黑）。 */
	private static final List<String> COLOR_PREFIXES = List.of(
			"white", "orange", "magenta", "light_blue", "yellow", "lime", "pink", "gray",
			"light_gray", "cyan", "purple", "blue", "brown", "green", "red", "black");

	/** 所有染色变体：去掉颜色前缀后的物品名。 */
	private static final Set<String> COLOR_BASES = Set.of(
			"wool", "wool_slab", "wool_stairs", "carpet", "concrete", "concrete_powder", "concrete_slab",
			"concrete_stairs", "terracotta", "glazed_terracotta", "stained_glass", "stained_glass_pane",
			"shulker_box", "candle", "banner", "bed", "bundle", "harness", "cushion", "dye");

	private static final List<String> WOODS = List.of(
			"oak", "spruce", "birch", "jungle", "acacia", "dark_oak", "cherry", "pale_oak", "poplar",
			"mangrove", "bamboo", "crimson", "warped");

	/** 木制品后缀 → 组内顺序：同一树种内按原木/木头/去皮木、木板、楼梯……船、树叶、树苗等排列。 */
	private static final Map<String, Integer> WOOD_KINDS = Map.ofEntries(
			Map.entry("log", 0), Map.entry("stem", 0), Map.entry("block", 0),
			Map.entry("wood", 1), Map.entry("hyphae", 1),
			Map.entry("planks", 4), Map.entry("stairs", 5), Map.entry("slab", 6),
			Map.entry("fence", 7), Map.entry("fence_gate", 8), Map.entry("door", 9), Map.entry("trapdoor", 10),
			Map.entry("pressure_plate", 11), Map.entry("button", 12), Map.entry("sign", 13),
			Map.entry("hanging_sign", 14), Map.entry("shelf", 15),
			Map.entry("boat", 16), Map.entry("raft", 16), Map.entry("chest_boat", 17), Map.entry("chest_raft", 17),
			Map.entry("leaves", 18), Map.entry("sapling", 19), Map.entry("propagule", 19),
			Map.entry("roots", 20), Map.entry("nylium", 21), Map.entry("fungus", 22), Map.entry("wart_block", 23),
			Map.entry("mosaic", 24), Map.entry("mosaic_stairs", 25), Map.entry("mosaic_slab", 26));

	/** 去皮木制品的后缀 → 组内顺序。 */
	private static final Map<String, Integer> STRIPPED_WOOD_KINDS = Map.of(
			"log", 2, "stem", 2, "block", 2, "wood", 3, "hyphae", 3);

	/** 铜的所有可氧化形态：去掉氧化前缀与 waxed_ 前缀后的物品名。 */
	private static final Set<String> COPPER_BASES = Set.of(
			"copper_block", "cut_copper", "cut_copper_stairs", "cut_copper_slab", "chiseled_copper",
			"copper_grate", "copper_bulb", "copper_bars", "copper_chain", "copper_door", "copper_trapdoor",
			"copper_lantern", "copper_chest", "copper_golem_statue", "lightning_rod");

	/** 铜的氧化程度前缀，顺序即组内顺序：未氧化 → 斑驳 → 锈蚀 → 氧化。 */
	private static final List<String> COPPER_OXIDATION = List.of("", "exposed_", "weathered_", "oxidized_");

	private static final List<String> TOOL_KINDS = List.of("sword", "pickaxe", "axe", "shovel", "hoe", "spear");
	private static final List<String> TOOL_TIERS = List.of(
			"wooden", "stone", "copper", "iron", "golden", "diamond", "netherite");
	private static final List<String> ARMOR_KINDS = List.of("helmet", "chestplate", "leggings", "boots");
	private static final List<String> ARMOR_TIERS = List.of(
			"leather", "copper", "chainmail", "iron", "golden", "diamond", "netherite");
	private static final List<String> HORSE_ARMOR_TIERS = List.of(
			"leather", "copper", "iron", "golden", "diamond", "netherite");
	private static final List<String> NAUTILUS_ARMOR_TIERS = List.of(
			"copper", "iron", "golden", "diamond", "netherite");

	/**
	 * 显式列出的同族物品：物品路径 → 分组信息。
	 * group 是供排序使用的内部标识（不会显示给玩家），仅用于把同族物品归到一起。
	 */
	private static final Map<String, VariantInfo> EXPLICIT = new HashMap<>();

	static {
		// 工具按种类分组、盔甲按部位分组，组内按材质从低到高
		for (int kind = 0; kind < TOOL_KINDS.size(); kind++) {
			for (int tier = 0; tier < TOOL_TIERS.size(); tier++) {
				EXPLICIT.put(TOOL_TIERS.get(tier) + "_" + TOOL_KINDS.get(kind),
						new VariantInfo("tool:" + TOOL_KINDS.get(kind), tier));
			}
		}
		for (int kind = 0; kind < ARMOR_KINDS.size(); kind++) {
			for (int tier = 0; tier < ARMOR_TIERS.size(); tier++) {
				EXPLICIT.put(ARMOR_TIERS.get(tier) + "_" + ARMOR_KINDS.get(kind),
						new VariantInfo("armor:" + ARMOR_KINDS.get(kind), tier));
			}
		}
		EXPLICIT.put("turtle_helmet", new VariantInfo("armor:helmet", 7));
		EXPLICIT.put("wolf_armor", new VariantInfo("armor:wolf", 0));
		EXPLICIT.put("elytra", new VariantInfo("armor:elytra", 0));
		for (int i = 0; i < HORSE_ARMOR_TIERS.size(); i++) {
			EXPLICIT.put(HORSE_ARMOR_TIERS.get(i) + "_horse_armor", new VariantInfo("horse_armor", i));
		}
		for (int i = 0; i < NAUTILUS_ARMOR_TIERS.size(); i++) {
			EXPLICIT.put(NAUTILUS_ARMOR_TIERS.get(i) + "_nautilus_armor", new VariantInfo("nautilus_armor", i));
		}

		// 花草：各色郁金香、蒲公英与金蒲公英、开合的眼眸花等按固定顺序排在一起
		family("group:flowers",
				"dandelion", "golden_dandelion", "poppy", "blue_orchid", "allium", "azure_bluet",
				"red_tulip", "orange_tulip", "white_tulip", "pink_tulip", "oxeye_daisy", "cornflower",
				"lily_of_the_valley", "wither_rose", "torchflower", "pitcher_plant",
				"open_eyeblossom", "closed_eyeblossom",
				"sunflower", "lilac", "peony", "rose_bush", "pink_petals", "wildflowers",
				"spore_blossom", "cactus_flower", "chorus_flower");
		// 植物：草、蕨、灌木、苔藓、藤蔓、水生植物、杜鹃、浆果、珊瑚
		family("group:plants",
				"short_grass", "tall_grass", "short_dry_grass", "tall_dry_grass", "fern", "large_fern",
				"dead_bush", "bush", "firefly_bush", "red_shrub", "hanging_roots",
				"small_dripleaf", "big_dripleaf",
				"moss_block", "moss_carpet", "pale_moss_block", "pale_moss_carpet", "pale_hanging_moss",
				"glow_lichen", "vine", "weeping_vines", "twisting_vines", "nether_sprouts",
				"seagrass", "kelp", "dried_kelp", "dried_kelp_block", "sea_pickle", "lily_pad",
				"sugar_cane", "cactus", "chorus_plant", "leaf_litter",
				"azalea", "flowering_azalea", "azalea_leaves", "flowering_azalea_leaves",
				"sweet_berries", "glow_berries",
				"brain_coral", "brain_coral_block", "brain_coral_fan",
				"dead_brain_coral", "dead_brain_coral_block", "dead_brain_coral_fan",
				"bubble_coral", "bubble_coral_block", "bubble_coral_fan",
				"dead_bubble_coral", "dead_bubble_coral_block", "dead_bubble_coral_fan",
				"fire_coral", "fire_coral_block", "fire_coral_fan",
				"dead_fire_coral", "dead_fire_coral_block", "dead_fire_coral_fan",
				"horn_coral", "horn_coral_block", "horn_coral_fan",
				"dead_horn_coral", "dead_horn_coral_block", "dead_horn_coral_fan",
				"tube_coral", "tube_coral_block", "tube_coral_fan",
				"dead_tube_coral", "dead_tube_coral_block", "dead_tube_coral_fan");
		family("group:mushrooms",
				"brown_mushroom", "red_mushroom", "brown_mushroom_block", "red_mushroom_block",
				"mushroom_stem", "shelf_mushroom");
		family("group:eggs", "egg", "brown_egg", "blue_egg");
		family("group:ores",
				"coal_ore", "deepslate_coal_ore", "copper_ore", "deepslate_copper_ore",
				"iron_ore", "deepslate_iron_ore", "gold_ore", "deepslate_gold_ore",
				"redstone_ore", "deepslate_redstone_ore", "emerald_ore", "deepslate_emerald_ore",
				"lapis_ore", "deepslate_lapis_ore", "diamond_ore", "deepslate_diamond_ore",
				"nether_gold_ore", "nether_quartz_ore", "ancient_debris");
		family("group:buckets",
				"bucket", "water_bucket", "lava_bucket", "milk_bucket", "powder_snow_bucket",
				"axolotl_bucket", "cod_bucket", "salmon_bucket", "pufferfish_bucket",
				"tropical_fish_bucket", "tadpole_bucket", "sulfur_cube_bucket");
		family("group:rails", "rail", "powered_rail", "detector_rail", "activator_rail");
		family("group:minecarts",
				"minecart", "chest_minecart", "hopper_minecart", "furnace_minecart",
				"tnt_minecart", "command_block_minecart");

		// 各树种的木制品（含去皮、树苗、树叶、船、绯红/诡异的菌类等）
		for (String wood : WOODS) {
			String group = "wood:" + wood;
			for (Map.Entry<String, Integer> kind : WOOD_KINDS.entrySet()) {
				EXPLICIT.put(wood + "_" + kind.getKey(), new VariantInfo(group, kind.getValue()));
			}
			for (Map.Entry<String, Integer> kind : STRIPPED_WOOD_KINDS.entrySet()) {
				EXPLICIT.put("stripped_" + wood + "_" + kind.getKey(), new VariantInfo(group, kind.getValue()));
			}
		}
		EXPLICIT.put("bamboo", new VariantInfo("wood:bamboo", 0));
		for (String leaf : List.of("red_poplar_leaves", "orange_poplar_leaves", "yellow_poplar_leaves")) {
			EXPLICIT.put(leaf, new VariantInfo("wood:poplar", 18));
		}
		EXPLICIT.put("muddy_mangrove_roots", new VariantInfo("wood:mangrove", 20));
		EXPLICIT.put("nether_wart_block", new VariantInfo("wood:crimson", 23));
		family("torch", "torch", "soul_torch", "redstone_torch", "copper_torch");
		family("furnace", "furnace", "blast_furnace", "smoker");
	}

	private static void family(String group, String... ids) {
		for (int i = 0; i < ids.length; i++) {
			EXPLICIT.put(ids[i], new VariantInfo(group, i));
		}
	}

	/** 返回物品所属同族变体的排序信息；不属于任何家族、玩家改名或非原版物品返回 {@code null}。 */
	private static VariantInfo variantInfo(ItemStack stack) {
		if (stack.get(DataComponents.CUSTOM_NAME) != null) {
			// 玩家改名的物品按改名后的显示名称排序，不并入同族组
			return null;
		}
		Identifier key = BuiltInRegistries.ITEM.getKey(stack.getItem());
		if (!"minecraft".equals(key.getNamespace())) {
			return null;
		}
		VariantInfo info = rawVariantInfo(key.getPath());
		if (info == null) {
			return null;
		}
		return info;
	}

	private static VariantInfo rawVariantInfo(String path) {
		VariantInfo explicit = EXPLICIT.get(path);
		if (explicit != null) {
			return explicit;
		}
		// 染色变体：同一类物品（如全部羊毛）按染料颜色排在一起
		for (int color = 0; color < COLOR_PREFIXES.size(); color++) {
			String prefix = COLOR_PREFIXES.get(color) + "_";
			if (path.startsWith(prefix)) {
				String base = path.substring(prefix.length());
				if (COLOR_BASES.contains(base)) {
					return new VariantInfo(coloredGroup(base), color);
				}
			}
		}
		// 铜的氧化与涂蜡变体：同一种铜制品按未氧化 → 斑驳 → 锈蚀 → 氧化、未涂蜡 → 涂蜡排在一起
		boolean waxed = path.startsWith("waxed_");
		String rest = waxed ? path.substring("waxed_".length()) : path;
		for (int level = 0; level < COPPER_OXIDATION.size(); level++) {
			String prefix = COPPER_OXIDATION.get(level);
			if (!rest.startsWith(prefix)) {
				continue;
			}
			String base = rest.substring(prefix.length());
			if (base.equals("copper")) {
				base = "copper_block";
			}
			if (COPPER_BASES.contains(base)) {
				return new VariantInfo("copper:" + base, level + (waxed ? COPPER_OXIDATION.size() : 0));
			}
		}
		// 同类物品：刷怪蛋、陶片、旗帜图案、音乐唱片、锻造模板
		if (path.endsWith("_spawn_egg")) {
			return new VariantInfo("spawn_eggs", 0);
		}
		if (path.endsWith("_pottery_sherd")) {
			return new VariantInfo("pottery_sherds", 0);
		}
		if (path.endsWith("_banner_pattern")) {
			return new VariantInfo("banner_patterns", 0);
		}
		if (path.startsWith("music_disc_")) {
			return new VariantInfo("music_discs", 0);
		}
		if (path.endsWith("_smithing_template")) {
			return new VariantInfo("smithing_templates", 0);
		}
		return null;
	}

	/** 染色物品的分组键：同一类物品（如全部 16 种羊毛）共用一个分组，按颜色排序。 */
	private static String coloredGroup(String base) {
		return "colored:" + base;
	}

	/**
	 * 药水类物品的排序信息。
	 *
	 * @param group          同一种效果的普通、喷溅、滞留药水和药箭共用的分组键（基础药水的显示名称）
	 * @param form           剂型：普通 0、喷溅 1、滞留 2、药箭 3
	 * @param variant        强度：普通 0、延长型 1、强化型 2
	 */
	private record PotionSortInfo(String group, int form, int variant) {
	}

	/** 药水类物品返回排序信息，其他物品返回 {@code null}；没有内容组件或自定义药水的按普通物品处理。 */
	private static PotionSortInfo potionInfo(ItemStack stack) {
		Item item = stack.getItem();
		boolean arrow = item instanceof TippedArrowItem;
		if (!arrow && !(item instanceof PotionItem)) {
			return null;
		}
		PotionContents contents = stack.get(DataComponents.POTION_CONTENTS);
		if (contents == null) {
			return null;
		}
		if (stack.get(DataComponents.CUSTOM_NAME) != null) {
			// 玩家改名的药水按改名后的显示名称排序，不并入同效果药水组
			return null;
		}
		Holder<Potion> potion = contents.potion().orElse(null);
		if (potion == null) {
			return null;
		}
		Potion value = potion.value();
		// 剂型：普通 0、喷溅 1、滞留 2、药箭 3；其他模组的药水类物品只按物品分组
		int form;
		if (arrow) {
			form = 3;
		} else if (item == Items.SPLASH_POTION) {
			form = 1;
		} else if (item == Items.LINGERING_POTION) {
			form = 2;
		} else if (item == Items.POTION) {
			form = 0;
		} else {
			return new PotionSortInfo("custom:" + itemId(stack), 0, 0);
		}
		String base = potion.unwrapKey().map(key -> key.identifier().getPath()).orElseGet(value::name);
		// 强度：普通 0、延长型 1、强化型 2。"long_"/"strong_" 前缀去掉后即基础药水名
		// （如 long_swiftness → swiftness、strong_turtle_master → turtle_master）
		String variantKey;
		int variant;
		if (base.startsWith("long_")) {
			variantKey = base.substring("long_".length());
			variant = 1;
		} else if (base.startsWith("strong_")) {
			variantKey = base.substring("strong_".length());
			variant = 2;
		} else {
			variantKey = base;
			variant = 0;
		}
		// 统一用去掉 long_/strong_ 前缀的基础药水名作为分组名：普通、喷溅、滞留、药箭（以及延长/强化版）
		// 全部落在同一组，组在整体排序中的位置也跟随基础药水名（如「治疗药水」按「治」排、
		// "Potion of Healing" 按 P 排），不受「喷溅型 / Splash」等剂型前缀影响。
		// 玩家改名的药水前面已按普通物品处理，到这里 customName 只可能是数据包内置的名称
		String nameSuffix = contents.customName().filter(suffix -> !suffix.isEmpty()).orElse(variantKey);
		String groupName = Component.translatable("item.minecraft.potion.effect." + nameSuffix).getString();
		// 药水自身带自定义效果时附上效果列表，避免不同配方的药水混进同一组
		if (!contents.customEffects().isEmpty()) {
			StringBuilder effects = new StringBuilder(groupName);
			for (MobEffectInstance effect : contents.customEffects()) {
				effects.append('|').append(effect.getDescriptionId()).append(':').append(effect.getAmplifier());
			}
			groupName = effects.toString();
		}
		return new PotionSortInfo(groupName, form, variant);
	}
}
