package zy.stb.client;

import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;

import zy.stb.SimpleToolbox;
import zy.stb.client.ui.ToolboxScreen;
import zy.stb.client.ui.UiState;
import zy.stb.config.FeatureConfig;
import zy.stb.feature.AutoFishingFeature;
import zy.stb.feature.FpsLimitFeature;
import zy.stb.feature.InventorySortFeature;
import zy.stb.feature.View360Feature;
import zy.stb.feature.ZoomFeature;

/**
 * 客户端入口：注册工具箱与功能快捷键、驱动各功能的 tick 更新。
 */
public final class SimpleToolboxClient implements ClientModInitializer {
	/** 自定义按键分类，显示在原版「按键绑定」界面中。 */
	private static final KeyMapping.Category CATEGORY = KeyMapping.Category.register(SimpleToolbox.id("general"));
	public static final KeyMapping OPEN_TOOLBOX = KeyMappingHelper.registerKeyMapping(new KeyMapping(
			"key.simple-toolbox.open",
			InputConstants.Type.KEYBOARD,
			InputConstants.KEY_F7,
			CATEGORY
	));

	@Override
	public void onInitializeClient() {
		// 功能按键注册为原版按键绑定，可在原版控制界面改键并看到冲突提示
		ZoomFeature.attachKeyMapping(registerFeatureKey(
				"key.simple-toolbox.zoom", ZoomFeature.keyName(), "key.keyboard.z"));
		View360Feature.attachKeyMapping(registerFeatureKey(
				"key.simple-toolbox.view360", View360Feature.keyName(), "key.keyboard.v"));
		InventorySortFeature.attachKeyMapping(registerFeatureKey(
				"key.simple-toolbox.sortInventory", InventorySortFeature.keyName(), "key.keyboard.r"));

		// 缩放与视角状态在 tick 开头更新，相机在本 tick 的 GameRenderer.tick() 里立即插值生效
		ClientTickEvents.START_CLIENT_TICK.register(client -> {
			ZoomFeature.tick();
			View360Feature.tick();
		});
		ClientTickEvents.END_CLIENT_TICK.register(this::onEndTick);
	}

	private void onEndTick(Minecraft client) {
		FeatureConfig.flushPending();
		UiState.flushPending();
		FpsLimitFeature.tick();
		InventorySortFeature.tick();
		AutoFishingFeature.tick();

		while (OPEN_TOOLBOX.consumeClick()) {
			if (client.gui.screen() == null && client.player != null) {
				client.gui.setScreen(new ToolboxScreen());
			}
		}
	}

	/** 按配置键位注册功能按键；配置中的键位名非法或为空时退回默认键位。 */
	private static KeyMapping registerFeatureKey(String translationKey, String configuredKey, String defaultKey) {
		InputConstants.Key key;
		try {
			key = InputConstants.getKey(configuredKey == null || configuredKey.isBlank() ? defaultKey : configuredKey);
		} catch (IllegalArgumentException e) {
			key = InputConstants.getKey(defaultKey);
		}
		return KeyMappingHelper.registerKeyMapping(new KeyMapping(
				translationKey,
				key.getType(),
				key.getValue(),
				CATEGORY
		));
	}
}