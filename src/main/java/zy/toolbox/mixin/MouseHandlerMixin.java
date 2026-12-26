package zy.toolbox.mixin;

import net.minecraft.client.Minecraft;
import net.minecraft.client.MouseHandler;
import net.minecraft.client.Options;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import zy.toolbox.feature.View360Feature;
import zy.toolbox.feature.ZoomFeature;

/**
 * 鼠标输入：缩放、缩放时的灵敏度调整与 360 度视角。
 *
 * <ul>
 *   <li>缩放：缩放状态下接管鼠标滚轮调整倍率；放大时按倍率降低鼠标灵敏度，避免高倍率下视角转动过快。
 *       在累积的鼠标位移被消耗前按比例缩小，原版随后会把它清零，不会影响其他逻辑。</li>
 *   <li>360 度视角：按住快捷键期间，鼠标移动改为环绕角色的镜头旋转，不再转动角色本身；
 *       灵敏度换算与原版 {@code turnPlayer} 的普通分支一致，方向反转选项同样生效。
 *       此时跳过缩放灵敏度调整，把累积位移交给环绕镜头，无论哪种模式生效，环绕速度都不会被缩放倍率拖慢。</li>
 * </ul>
 */
@Mixin(MouseHandler.class)
public class MouseHandlerMixin {
	@Shadow
	private double accumulatedDX;
	@Shadow
	private double accumulatedDY;

	@Inject(method = "onScroll", at = @At("HEAD"), cancellable = true)
	private void ziyunToolbox$zoomScroll(long window, double xOffset, double yOffset, CallbackInfo ci) {
		if (ZoomFeature.onScroll(yOffset)) {
			ci.cancel();
		}
	}

	@Inject(method = "turnPlayer", at = @At("HEAD"), cancellable = true)
	private void ziyunToolbox$onTurnPlayer(double movementTime, CallbackInfo ci) {
		if (View360Feature.isActive()) {
			// 360 度视角：改为环绕角色的镜头旋转
			Options options = Minecraft.getInstance().options;
			double sensitivity = options.sensitivity().get() * 0.6 + 0.2;
			double scaled = sensitivity * sensitivity * sensitivity * 8.0;
			double dx = accumulatedDX * scaled;
			double dy = accumulatedDY * scaled;
			if (options.invertMouseX().get()) {
				dx = -dx;
			}
			if (options.invertMouseY().get()) {
				dy = -dy;
			}
			View360Feature.turnCamera(dx, dy);
			ci.cancel();
			return;
		}
		double scale = ZoomFeature.sensitivityScale();
		if (scale != 1.0) {
			accumulatedDX *= scale;
			accumulatedDY *= scale;
		}
	}
}
