package zy.toolbox.mixin;

import net.minecraft.client.gui.screens.worldselection.CreateWorldScreen;
import net.minecraft.world.flag.FeatureFlagSet;
import net.minecraft.world.flag.FeatureFlags;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

import zy.toolbox.feature.ToggleFeature;

/**
 * 无实验性警告：创建世界时选中带实验性功能的数据包（包括添加自定义维度或世界设置的数据包）后，
 * 原版会先弹出「实验性功能警告」确认界面；开启功能后视为直接确认，不显示该界面并继续应用数据包配置。
 */
@Mixin(CreateWorldScreen.class)
public class CreateWorldScreenMixin {
	/**
	 * 在 {@code tryApplyNewDataPacks} 中，只有请求的实验性功能标志为真时才弹出确认界面。
	 * 开启功能后让该判断返回 false，方法会走与确认后相同的 {@code applyNewPackConfig} 分支。
	 */
	@Redirect(
			method = "tryApplyNewDataPacks",
			at = @At(
					value = "INVOKE",
					target = "Lnet/minecraft/world/flag/FeatureFlags;isExperimental(Lnet/minecraft/world/flag/FeatureFlagSet;)Z"
			)
	)
	private boolean ziyunToolbox$skipExperimentalDataPackWarning(FeatureFlagSet flags) {
		return !ToggleFeature.NO_EXPERIMENTAL_WARNING.isEnabled() && FeatureFlags.isExperimental(flags);
	}
}
