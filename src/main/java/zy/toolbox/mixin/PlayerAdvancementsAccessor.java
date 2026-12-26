package zy.toolbox.mixin;

import java.util.Set;

import net.minecraft.advancements.AdvancementNode;
import net.minecraft.advancements.AdvancementTree;
import net.minecraft.server.PlayerAdvancements;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/**
 * 读取服务端玩家进度数据，供「显示所有进度」切换开关后立即重新同步全部进度树使用。
 */
@Mixin(PlayerAdvancements.class)
public interface PlayerAdvancementsAccessor {
	@Accessor("tree")
	AdvancementTree ziyunToolbox$tree();

	@Accessor("rootsToUpdate")
	Set<AdvancementNode> ziyunToolbox$rootsToUpdate();
}
