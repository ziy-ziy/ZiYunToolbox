package zy.toolbox.mixin;

import java.util.Set;

import net.minecraft.advancements.AdvancementNode;
import net.minecraft.advancements.AdvancementTree;
import net.minecraft.server.PlayerAdvancements;
import net.minecraft.server.ServerAdvancementManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import zy.toolbox.feature.ToggleFeature;

/**
 * 显示所有进度：进入世界加载进度数据时，若功能已开启，
 * 把全部进度树根节点标记为待更新，确保未解锁的分类页与隐藏进度也会同步给客户端。
 */
@Mixin(PlayerAdvancements.class)
public abstract class PlayerAdvancementsMixin {
	@Shadow
	private AdvancementTree tree;

	@Shadow
	private Set<AdvancementNode> rootsToUpdate;

	@Inject(method = "load(Lnet/minecraft/server/ServerAdvancementManager;)V", at = @At("TAIL"))
	private void ziyunToolbox$showAllRootsOnLoad(ServerAdvancementManager manager, CallbackInfo ci) {
		if (!ToggleFeature.SHOW_ALL_ADVANCEMENTS.isEnabled() || tree == null) {
			return;
		}
		for (AdvancementNode root : tree.roots()) {
			rootsToUpdate.add(root);
		}
	}
}
