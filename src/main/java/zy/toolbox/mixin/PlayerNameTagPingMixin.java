package zy.toolbox.mixin;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import zy.toolbox.feature.PingNumberFeature;

/**
 * 数字 Ping「在头顶名称后显示」：在玩家头顶名称末尾追加带颜色的延迟数字。
 *
 * <p>玩家头顶名称由 {@code EntityRenderer.getNameTag} 取得（默认返回实体的显示名称），
 * 这里只处理玩家实体，其他生物的名称不受影响。延迟数据来自玩家列表中的 {@link PlayerInfo}。</p>
 */
@Mixin(EntityRenderer.class)
public abstract class PlayerNameTagPingMixin {
	@Inject(method = "getNameTag", at = @At("RETURN"), cancellable = true)
	private void ziyunToolbox$appendPingToNameTag(Entity entity, CallbackInfoReturnable<Component> cir) {
		if (!PingNumberFeature.isEnabled() || !PingNumberFeature.showAfterName() || !(entity instanceof Player)) {
			return;
		}
		ClientPacketListener connection = Minecraft.getInstance().getConnection();
		if (connection == null) {
			return;
		}
		PlayerInfo info = connection.getPlayerInfo(entity.getUUID());
		if (info == null) {
			return;
		}
		int latency = info.getLatency();
		Component suffix = PingNumberFeature.pingSuffix(latency);
		cir.setReturnValue(Component.empty().append(cir.getReturnValue()).append(suffix));
	}
}
