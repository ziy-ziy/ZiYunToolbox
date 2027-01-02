package zy.stb.feature;

import java.util.List;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;

import zy.stb.common.KeyMappingSupport;
import zy.stb.config.ConfigSchema;
import zy.stb.config.ConfigSection;
import zy.stb.config.FeatureConfig;
import zy.stb.feature.api.Control;
import zy.stb.feature.api.Feature;
import zy.stb.feature.inventory.SortButtonRenderer;
import zy.stb.feature.inventory.SortComparator;
import zy.stb.feature.inventory.SortExecutor;
import net.minecraft.client.resources.language.I18n;

/**
 * 一键整理：在可整理区域上方显示一个小图标按钮，点击按钮或按快捷键整理当前界面。
 *
 * <p>整理目标按槽位分区（{@link net.minecraft.world.inventory.Slot.Section}）决定：</p>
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
 *
 * <p>本类保留原有公开静态入口；分类、比较器、槽位策略、执行器、整组移动判定与按钮渲染
 * 分别位于 {@code zy.stb.feature.inventory} 包。</p>
 */
public final class InventorySortFeature {

	private static final String SECTION = ConfigSchema.INVENTORY_SORT;

	/** 配置文件结构：一键整理开关与键位、排序方式、「移动整组物品」开关与键位。 */
	static final class Config {
		boolean enabled = false;
		String key = "key.keyboard.r";
		int sortMode = 0;
		boolean quickMoveEnabled = false;
		String quickMoveKey = "key.keyboard.left.shift";
	}

	private static final ConfigSection<Config> CONFIG = new ConfigSection<>(
			FeatureConfig.store(), SECTION, Config.class, Config::new, InventorySortFeature::sanitize);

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
		return SortComparator.normalizeMode(config().sortMode);
	}

	/** 设置排序方式序号：自动保存。 */
	public static void setSortMode(int mode) {
		int value = SortComparator.normalizeMode(mode);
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
		return CONFIG.get();
	}

	/** 加载时清洗：空键位回退默认键位，排序方式按 3 取模（负数如 -1 归一为 2）。 */
	static Config sanitize(Config loaded) {
		if (loaded.key == null || loaded.key.isBlank()) {
			loaded.key = new Config().key;
		}
		if (loaded.quickMoveKey == null || loaded.quickMoveKey.isBlank()) {
			loaded.quickMoveKey = new Config().quickMoveKey;
		}
		loaded.sortMode = SortComparator.normalizeMode(loaded.sortMode);
		return loaded;
	}

	/** 鼠标（GUI 坐标）是否落在整理按钮上。 */
	public static boolean isOverButton(AbstractContainerScreen<?> screen, double mouseX, double mouseY) {
		return SortButtonRenderer.isOverButton(screen, mouseX, mouseY);
	}

	/** 在可整理区域上方绘制整理按钮。 */
	public static void extractSortButton(GuiGraphicsExtractor g, AbstractContainerScreen<?> screen) {
		if (!isEnabled()) {
			return;
		}
		SortButtonRenderer.draw(g, screen);
	}

	/**
	 * 整理当前界面：先把鼠标上的物品临时寄放，合并同类堆叠，按排序方式排好，
	 * 最后再把物品拿回鼠标上。
	 *
	 * <p>任何一步与预期不符时立即停止，已经完成的交换保留，避免物品错位或丢失。</p>
	 */
	public static void sortOpenContainer(Minecraft minecraft, AbstractContainerScreen<?> screen) {
		SortExecutor.sortOpenContainer(minecraft, screen, isEnabled(), sortMode());
	}

	/** 配置面板卡片契约实例，供 {@link FeatureRegistry} 注册使用。 */
	public static final Feature DESCRIPTOR = new Descriptor();

	/** 卡片契约适配：向本类既有静态入口转发开关与控件声明，保持外部静态调用不变。 */
	private static final class Descriptor implements Feature {
		private static final String[] SORT_MODE_KEYS = {
				"gui.simple-toolbox.content.sortMode.name",
				"gui.simple-toolbox.content.sortMode.type",
				"gui.simple-toolbox.content.sortMode.quantity"
		};

		private static final List<Control> CONTROLS = List.of(
				Control.mainToggle(),
				Control.keyBind(
						"gui.simple-toolbox.content.keybind.sort",
						InventorySortFeature::keyName,
						InventorySortFeature::setKey
				),
				Control.choice(
						() -> {
							int mode = InventorySortFeature.sortMode();
							String modeKey = SORT_MODE_KEYS[Math.floorMod(mode, SORT_MODE_KEYS.length)];
							return I18n.get("gui.simple-toolbox.content.sortMode", I18n.get(modeKey));
						},
						() -> InventorySortFeature.setSortMode(InventorySortFeature.sortMode() + 1)
				),
				Control.namedToggle(
						"gui.simple-toolbox.content.quickMove.toggle",
						InventorySortFeature::isQuickMoveEnabled,
						() -> InventorySortFeature.setQuickMoveEnabled(!InventorySortFeature.isQuickMoveEnabled())
				),
				Control.keyBind(
						"gui.simple-toolbox.content.keybind.quickMove",
						InventorySortFeature::quickMoveKeyName,
						InventorySortFeature::setQuickMoveKey
				)
		);

@Override
		public String id() {
			return "inventorySort";
		}

		@Override
		public boolean isEnabled() {
			return InventorySortFeature.isEnabled();
		}

		@Override
		public void setEnabled(boolean enabled) {
			InventorySortFeature.setEnabled(enabled);
		}

		@Override
		public List<Control> controls() {
			return CONTROLS;
		}
	}
}
