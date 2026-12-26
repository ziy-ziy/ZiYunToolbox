package zy.toolbox.mixin;

import net.minecraft.client.player.AbstractClientPlayer;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import zy.toolbox.feature.ZoomFeature;

/**
 * 缩放功能：用当前倍率直接替换玩家的视场角修正。
 *
 * <p>原版望远镜的 10 倍视野同样来自这个方法，替换而非叠加可以避免双重放大。</p>
 */
@Mixin(AbstractClientPlayer.class)
public class PlayerFovModifierMixin {
	@Inject(method = "getFieldOfViewModifier", at = @At("RETURN"), cancellable = true)
	private void ziyunToolbox$applyZoom(boolean firstPerson, float fovEffectScale,
			CallbackInfoReturnable<Float> cir) {
		// 激活时无条件替换：倍率降到 1 也要覆盖原版望远镜的 10 倍修正
		if (ZoomFeature.isActive()) {
			cir.setReturnValue(1.0f / ZoomFeature.fovMultiplier());
		}
	}
}
