package zy.toolbox.common.quickcontainers;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.level.Level;

import java.util.Optional;
import java.util.function.BiConsumer;
import java.util.function.BiFunction;

/**
 * 以物品形式打开工作台时使用的容器位置访问器。
 *
 * <p>26.4 的 {@code CraftingMenu} 在 {@code slotsChanged} 与 {@code removed} 里
 * 都通过 {@link ContainerLevelAccess#execute} 计算配方、返还合成格物品；
 * 而 {@link ContainerLevelAccess#NULL} 的 {@code execute} 是空操作，
 * 使用 {@code CraftingMenu(int, Inventory)} 两参构造会导致无法合成，且关闭时合成格物品丢失。
 * 这里的实现让 {@code execute} 用玩家所在的服务端世界执行，
 * {@link #evaluate} 返回空则让 {@code stillValid} 采用默认的 {@code true}，无需真实方块位置。</p>
 */
public final class CraftingTableItemAccess implements ContainerLevelAccess {
	private final Player player;

	public CraftingTableItemAccess(Player player) {
		this.player = player;
	}

	@Override
	public <T> Optional<T> evaluate(BiFunction<Level, BlockPos, T> function) {
		return Optional.empty();
	}

	@Override
	public void execute(BiConsumer<Level, BlockPos> consumer) {
		if (this.player.level() instanceof ServerLevel level) {
			consumer.accept(level, this.player.blockPosition());
		}
	}
}
