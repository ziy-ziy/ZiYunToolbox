package zy.toolbox.mixin;

import com.mojang.serialization.Lifecycle;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.worldselection.CreateWorldScreen;
import net.minecraft.client.gui.screens.worldselection.WorldOpenFlows;
import net.minecraft.world.level.storage.LevelStorageSource;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import zy.toolbox.feature.ToggleFeature;

/**
 * 无实验性警告：创建或加载使用实验性 / 自定义世界设置、自定义维度或实验性数据包的世界时，
 * 跳过原版的实验性功能确认界面以及实验性 / 自定义世界的备份警告，直接继续创建或加载。
 */
@Mixin(WorldOpenFlows.class)
public class WorldOpenFlowsMixin {
	/**
	 * 创建世界时，自定义维度、自定义世界设置或实验性数据包会让生命周期变为非 stable，
	 * 原版据此弹出实验性功能或已弃用功能的确认界面；开启功能后直接执行创建回调。
	 */
	@Inject(method = "confirmWorldCreation", at = @At("HEAD"), cancellable = true)
	private static void ziyunToolbox$skipExperimentalCreationWarning(
			Minecraft minecraft, CreateWorldScreen screen, Lifecycle lifecycle,
			Runnable onProceed, boolean isStable, CallbackInfo ci
	) {
		if (ToggleFeature.NO_EXPERIMENTAL_WARNING.isEnabled() && lifecycle != Lifecycle.stable()) {
			onProceed.run();
			ci.cancel();
		}
	}

	/**
	 * 加载世界前，{@code openWorldCheckWorldStemCompatibility} 对旧版自定义世界或非 stable 生命周期的世界
	 * 会先弹出备份警告界面；开启功能后直接执行 {@code onProceed} 继续加载，{@code onCancel} 不再使用。
	 * {@code customized} 只决定原版警告文案，这里两种警告一并跳过。
	 */
	@Inject(method = "askForBackup", at = @At("HEAD"), cancellable = true)
	private void ziyunToolbox$skipExperimentalBackupWarning(
			LevelStorageSource.LevelStorageAccess access, boolean customized,
			Runnable onProceed, Runnable onCancel, CallbackInfo ci
	) {
		if (ToggleFeature.NO_EXPERIMENTAL_WARNING.isEnabled()) {
			onProceed.run();
			ci.cancel();
		}
	}
}
