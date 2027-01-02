package zy.stb.feature.inventory;

import java.util.Comparator;

import zy.stb.feature.inventory.ItemClassifier.SortKeys;

/**
 * 排序比较器：0 按名称（忽略大小写）、1 按类型（类型本身区分大小写）、2 按数量（多在前）。
 *
 * <p>排序方式序号统一用 {@link #normalizeMode(int)} 归一为 0~2（负数如 -1 归一为 2）。</p>
 */
public final class SortComparator {

	/** 排序方式数量，与工具箱详情页的按钮顺序一致。 */
	public static final int MODE_COUNT = 3;

	private SortComparator() {
	}

	/** 排序方式序号按 3 取模（负数如 -1 归一为 2）。 */
	public static int normalizeMode(int mode) {
		return Math.floorMod(mode, MODE_COUNT);
	}

	/** 基于预计算排序键的比较器。 */
	public static Comparator<SortKeys> entryComparator(int mode) {
		Comparator<SortKeys> byPotion = Comparator
				.comparingInt((SortKeys keys) -> keys.potion() != null ? keys.potion().form() : 0)
				.thenComparingInt(keys -> keys.potion() != null ? keys.potion().variant() : 0);
		Comparator<SortKeys> byVariant = Comparator
				.comparingInt(SortKeys::variantOrder)
				.thenComparing(SortKeys::itemId);
		Comparator<SortKeys> byName = Comparator
				.comparing(SortKeys::name, String.CASE_INSENSITIVE_ORDER)
				.thenComparing(byPotion)
				.thenComparing(byVariant);
		return switch (mode) {
			case 1 -> Comparator.comparing(SortKeys::type)
					.thenComparing(SortKeys::name, String.CASE_INSENSITIVE_ORDER)
					.thenComparing(byPotion)
					.thenComparing(byVariant);
			case 2 -> Comparator.comparingInt(SortKeys::count)
					.reversed()
					.thenComparing(byName);
			default -> byName;
		};
	}
}
