package zy.toolbox.mixin;

import com.mojang.blaze3d.platform.FramerateLimitTracker;

import net.minecraft.client.FramerateLimiter;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Options;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import zy.toolbox.feature.FpsLimitFeature;

/**
 * 原版渲染循环只会对小于 {@link Options#UNLIMITED_FRAMERATE_CUTOFF} 的帧率上限做限制，
 * 达到该数值即视为无限制。这里在原版跳过限制时补上一次调用，让任意自定义数值真正生效。
 */
@Mixin(Minecraft.class)
public abstract class MinecraftFramerateMixin {
	@Inject(method = "renderFrame", at = @At("TAIL"))
	private void ziyunToolbox$applyHighFramerateLimit(boolean renderLevel, CallbackInfo ci) {
		int limit = FpsLimitFeature.customLimit();
		if (limit < Options.UNLIMITED_FRAMERATE_CUTOFF) {
			// 小于阈值时原版已经处理过，重复调用会叠加等待时间
			return;
		}
		Minecraft minecraft = Minecraft.getInstance();
		// 窗口最小化、挂机、菜单等场景由原版限制，不覆盖
		if (minecraft.getFramerateLimitTracker().getThrottleReason()
				!= FramerateLimitTracker.FramerateThrottleReason.NONE) {
			return;
		}
		FramerateLimiter.limitDisplayFPS(limit);
	}
}
