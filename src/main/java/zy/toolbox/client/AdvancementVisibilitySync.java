package zy.toolbox.client;

import java.util.Set;

import net.minecraft.advancements.AdvancementNode;
import net.minecraft.advancements.AdvancementTree;
import net.minecraft.client.Minecraft;
import net.minecraft.client.server.IntegratedServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.players.PlayerList;

import zy.toolbox.mixin.PlayerAdvancementsAccessor;

/**
 * 「显示所有进度」切换后，让本地单人世界服务端立即重算并重新同步进度树，
 * 无需重进世界即可让隐藏进度与未解锁分类页出现/消失。
 */
public final class AdvancementVisibilitySync {
	private AdvancementVisibilitySync() {
	}

	public static void resyncSingleplayer() {
		IntegratedServer server = Minecraft.getInstance().getSingleplayerServer();
		if (server == null || server.isStopped()) {
			return;
		}
		server.executeIfPossible(() -> {
			PlayerList playerList = server.getPlayerList();
			for (ServerPlayer player : playerList.getPlayers()) {
				PlayerAdvancementsAccessor advancements = (PlayerAdvancementsAccessor) player.getAdvancements();
				AdvancementTree tree = advancements.ziyunToolbox$tree();
				if (tree == null) {
					continue;
				}
				Set<AdvancementNode> rootsToUpdate = advancements.ziyunToolbox$rootsToUpdate();
				for (AdvancementNode root : tree.roots()) {
					rootsToUpdate.add(root);
				}
			}
		});
	}
}
