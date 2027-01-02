package zy.stb.feature.inventory;

import java.util.ArrayList;
import java.util.function.Function;
import java.util.function.Supplier;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import net.minecraft.core.component.DataComponents;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.item.alchemy.Potion;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.PotionItem;
import net.minecraft.world.item.TippedArrowItem;

/**
 * 物品分类：把物品归入同族变体（染色方块、木制品、花草植物、铜的氧化与涂蜡形态、工具与盔甲、
 * 矿石、刷怪蛋、陶片、锻造模板、旗帜图案、音乐唱片等）或药水效果组，并生成排序键。
 *
 * <p>纯分类逻辑（{@link #rawVariantInfo(String)}、{@link #resolvePotion} 等）不依赖世界或注册表状态，
 * 可直接用字符串路径做单元测试；读取 {@link ItemStack} 的方法只负责从物品堆叠中取出这些输入。</p>
 */
public final class ItemClassifier {

	/** 同族变体物品的排序信息。 */
	public record VariantInfo(String group, int order) {
	}

	/** 药水类物品的排序信息。 */
	public record PotionSortInfo(String group, int form, int variant) {
	}

	/** 排序键快照：每个物品只预先计算一次，排序比较时不再重复计算分组名、变体信息或翻译文本。 */
	public record SortKeys(String name, String type, PotionSortInfo potion, VariantInfo variant, int variantOrder,
			String itemId, int count) {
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

	private ItemClassifier() {
	}

	private static void family(String group, String... ids) {
		for (int i = 0; i < ids.length; i++) {
			EXPLICIT.put(ids[i], new VariantInfo(group, i));
		}
	}

	/** 返回物品所属同族变体的排序信息；不属于任何家族、玩家改名或非原版物品返回 {@code null}。 */
	public static VariantInfo variantInfo(ItemStack stack) {
		Identifier key = BuiltInRegistries.ITEM.getKey(stack.getItem());
		return variantInfo(stack.get(DataComponents.CUSTOM_NAME) != null, key.getNamespace(), key.getPath());
	}

	/** 纯判定：玩家改名的物品按改名后的显示名称排序，不并入同族组；非原版物品同样不分组。 */
	public static VariantInfo variantInfo(boolean hasCustomName, String namespace, String path) {
		if (hasCustomName) {
			return null;
		}
		if (!"minecraft".equals(namespace)) {
			return null;
		}
		return rawVariantInfo(path);
	}

	/** 按原版物品路径查询同族变体信息（不检查命名空间与自定义名称）。 */
	public static VariantInfo rawVariantInfo(String path) {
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
	 * 纯药水分类：把剂型、基础药水名、数据包内置名称与自定义效果整理成排序信息。
	 *
	 * @param itemId        物品注册名（仅用于其他模组药水类物品的自定义分组键）
	 * @param form          剂型：普通 0、喷溅 1、滞留 2、药箭 3；其他药水类物品传负数，按物品单独分组
	 * @param base          药水名（如 {@code long_swiftness}、{@code strong_turtle_master}、{@code healing}）
	 * @param customName    数据包内置的药水名称（空或 {@code null} 表示没有）
	 * @param effectKeys    自定义效果的 {@code 描述键:等级} 列表，按原顺序附加到分组名后
	 * @param groupTranslator 把翻译键（如 {@code item.minecraft.potion.effect.healing}）解析为显示文本
	 */
	public static PotionSortInfo resolvePotion(String itemId, int form, String base, String customName,
			List<String> effectKeys, Function<String, String> groupTranslator) {
		if (form < 0) {
			return new PotionSortInfo("custom:" + itemId, 0, 0);
		}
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
		String nameSuffix = customName != null && !customName.isEmpty() ? customName : variantKey;
		String groupName = groupTranslator.apply("item.minecraft.potion.effect." + nameSuffix);
		// 药水自身带自定义效果时附上效果列表，避免不同配方的药水混进同一组
		if (effectKeys != null && !effectKeys.isEmpty()) {
			StringBuilder effects = new StringBuilder(groupName);
			for (String key : effectKeys) {
				effects.append('|').append(key);
			}
			groupName = effects.toString();
		}
		return new PotionSortInfo(groupName, form, variant);
	}

	/** 药水类物品返回排序信息，其他物品返回 {@code null}；没有内容组件或自定义药水的按普通物品处理。 */
	public static PotionSortInfo potionInfo(ItemStack stack) {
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
			form = -1;
		}
		String base = potion.unwrapKey().map(key -> key.identifier().getPath()).orElseGet(value::name);
		String customName = contents.customName().filter(suffix -> !suffix.isEmpty()).orElse(null);
		List<String> effectKeys = new ArrayList<>();
		for (MobEffectInstance effect : contents.customEffects()) {
			effectKeys.add(effect.getDescriptionId() + ":" + effect.getAmplifier());
		}
		return resolvePotion(BuiltInRegistries.ITEM.getKey(item).toString(), form, base, customName, effectKeys,
				suffix -> Component.translatable(suffix).getString());
	}

	/** 为单个物品计算全部排序键（药水信息与变体信息只查询一次）。 */
	public static SortKeys sortKeys(ItemStack stack) {
		PotionSortInfo potion = potionInfo(stack);
		Identifier key = BuiltInRegistries.ITEM.getKey(stack.getItem());
		return classify(key.toString(), stack.getCount(), stack.get(DataComponents.CUSTOM_NAME) != null,
				key.getNamespace(), key.getPath(), potion, () -> stack.getHoverName().getString());
	}

	/** 纯排序键计算：按药水组 / 同族变体组 / 物品显示名称的优先级决定排序名称与类型。 */
	public static SortKeys classify(String itemId, int count, boolean hasCustomName, String namespace, String path,
			PotionSortInfo potion, Supplier<String> hoverName) {
		VariantInfo variant = variantInfo(hasCustomName, namespace, path);
		String name;
		if (potion != null) {
			name = potion.group();
		} else if (variant != null) {
			name = variant.group();
		} else {
			name = hoverName.get();
		}
		String type;
		if (potion != null) {
			type = "minecraft:potion_group";
		} else if (variant != null) {
			type = "minecraft:group:" + variant.group();
		} else {
			type = itemId;
		}
		return new SortKeys(name, type, potion, variant, variant != null ? variant.order() : 0, itemId, count);
	}
}
