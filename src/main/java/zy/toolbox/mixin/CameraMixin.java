package zy.toolbox.mixin;

import net.minecraft.client.Camera;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyConstant;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import zy.toolbox.feature.View360Feature;
import zy.toolbox.feature.ZoomFeature;

/**
 * 相机：缩放时的视场角处理与 360 度视角的朝向替换。
 *
 * <p>缩放：原版 {@code Camera.tickFov} 把视场角修正按每 tick 一半的速度缓动，
 * 并钳制在 [0.1, 1.5]。缩放激活时放宽下限，让「最大倍率」超过 10 也能真正生效；
 * 把缓动系数改为 1，本 tick 直接跳到目标修正，并同步 {@code oldFovModifier} 去掉渲染时的帧间插值，
 * 这样按下缩放键立即放大、松开立即恢复，不保留原版的平滑过渡。</p>
 *
 * <p>360 度视角：第三人称背面下用环绕角度替换相机朝向，角色朝向保持不变。</p>
 */
@Mixin(Camera.class)
public class CameraMixin {
	/** 当前 tick 的视场角修正。 */
	@Shadow
	private float fovModifier;

	/** 上一 tick 的视场角修正，渲染时与 {@link #fovModifier} 做帧间插值。 */
	@Shadow
	private float oldFovModifier;

	@Redirect(method = "tickFov", at = @At(value = "INVOKE", target = "java/lang/Math.clamp(FFF)F"))
	private float ziyunToolbox$relaxFovClamp(float value, float min, float max) {
		if (ZoomFeature.isActive()) {
			// 放宽下限，与 PlayerFovModifierMixin 的目标 1/倍率 一致
			min = Math.min(min, 1.0f / ZoomFeature.fovMultiplier());
		}
		return Math.clamp(value, min, max);
	}

	@ModifyConstant(method = "tickFov", constant = @Constant(floatValue = 0.5f))
	private float ziyunToolbox$snapFovLerp(float factor) {
		// 系数为 1 时 fovModifier 直接等于本 tick 的目标修正
		return ZoomFeature.shouldSnapFov() ? 1.0f : factor;
	}

	@Inject(method = "tickFov", at = @At("TAIL"))
	private void ziyunToolbox$snapOldFovModifier(CallbackInfo ci) {
		if (ZoomFeature.shouldSnapFov()) {
			// 否则本 tick 内仍会从旧值插值到新值，看起来还是平滑放大
			this.oldFovModifier = this.fovModifier;
			ZoomFeature.markFovSnapped();
		}
	}

	@ModifyVariable(method = "setRotation", at = @At("HEAD"), argsOnly = true, ordinal = 0)
	private float ziyunToolbox$orbitYaw(float yRot) {
		return ziyunToolbox$shouldOrbit() ? View360Feature.cameraYaw() : yRot;
	}

	@ModifyVariable(method = "setRotation", at = @At("HEAD"), argsOnly = true, ordinal = 1)
	private float ziyunToolbox$orbitPitch(float xRot) {
		return ziyunToolbox$shouldOrbit() ? View360Feature.cameraPitch() : xRot;
	}

	private static boolean ziyunToolbox$shouldOrbit() {
		return View360Feature.isActive()
				&& Minecraft.getInstance().options.getCameraType() == CameraType.THIRD_PERSON_BACK;
	}
}
