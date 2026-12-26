package zy.toolbox.client;

import com.mojang.blaze3d.platform.InputConstants;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;

import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;

import zy.toolbox.ZiYunToolbox;
import zy.toolbox.feature.AutoFishingFeature;
import zy.toolbox.feature.FeatureConfig;
import zy.toolbox.feature.FpsLimitFeature;
import zy.toolbox.feature.InventorySortFeature;
import zy.toolbox.feature.View360Feature;
import zy.toolbox.feature.ZoomFeature;
import zy.toolbox.gui.ToolboxImGuiService;

/**
 * 客户端入口：注册快捷键并处理各功能每个 tick 的更新。
 */
public final class ZiYunToolboxClient implements ClientModInitializer {
	/** 自定义按键分类，显示在原版「按键绑定」界面中。 */
	private static final KeyMapping.Category CATEGORY = KeyMapping.Category.register(ZiYunToolbox.id("toolbox"));
	public static final KeyMapping OPEN_TOOLBOX = KeyMappingHelper.registerKeyMapping(new KeyMapping(
			"key.ziyuntoolbox.open",
			InputConstants.Type.KEYBOARD,
			InputConstants.KEY_F7,
			CATEGORY
	));

	@Override
	public void onInitializeClient() {
		// 功能按键都注册为原版按键绑定：可在原版控制界面改键并看到冲突提示
		ZoomFeature.attachKeyMapping(registerFeatureKey(
				"key.ziyuntoolbox.zoom", ZoomFeature.keyName(), "key.keyboard.z"));
		View360Feature.attachKeyMapping(registerFeatureKey(
				"key.ziyuntoolbox.view360", View360Feature.keyName(), "key.keyboard.v"));
		InventorySortFeature.attachKeyMapping(registerFeatureKey(
				"key.ziyuntoolbox.sortInventory", InventorySortFeature.keyName(), "key.keyboard.r"));

		// 缩放状态必须在 tick 开头更新：相机在本 tick 的 GameRenderer.tick() 里插值视场角，
		// 放到 tick 末尾会晚一个 tick 才生效，按下键后看起来会先顿一下再开始放大。
		ClientTickEvents.START_CLIENT_TICK.register(client -> {
			ZoomFeature.tick();
			View360Feature.tick();
		});
		ClientTickEvents.END_CLIENT_TICK.register(this::onEndTick);
	}

	private void onEndTick(Minecraft client) {
		FeatureConfig.flushPending();
		FpsLimitFeature.tick();
		InventorySortFeature.tick();
		AutoFishingFeature.tick();

		while (OPEN_TOOLBOX.consumeClick()) {
			if (client.gui.screen() == null && client.player != null && client.level != null) {
				client.gui.setScreen(ToolboxImGuiService.createScreen());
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
