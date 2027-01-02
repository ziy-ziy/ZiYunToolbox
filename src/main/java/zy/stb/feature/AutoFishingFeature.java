package zy.stb.feature;

import java.util.List;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.projectile.FishingHook;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.component.SwingAnimation;
import net.minecraft.world.item.FishingRodItem;

import zy.stb.config.ConfigSchema;
import zy.stb.config.ConfigSection;
import zy.stb.config.FeatureConfig;
import zy.stb.feature.api.Control;
import zy.stb.feature.api.Feature;
import zy.stb.mixin.FishingHookAccessor;

/**
 * 自动钓鱼：玩家手动抛竿后持续自动钓鱼（鱼上钩自动收竿并自动重新抛出），
 * 直到玩家手动收竿或把钓鱼竿切换出双手才停止。
 *
 * <p>只通过正常的「使用物品」操作触发，等价于玩家自己右键，不依赖服务端模组。</p>
 */
public final class AutoFishingFeature {
	private static final String SECTION = ConfigSchema.AUTO_FISHING;
	/** 自动收竿后等待服务端移除旧鱼漂、再重新抛竿的 tick 数。 */
	private static final int RECAST_DELAY = 10;
	/** 重新抛竿后等待鱼漂出现的 tick 数；超时仍未出现则再次抛竿。 */
	private static final int CAST_TIMEOUT = 40;

	/** 配置文件结构：enabled 是否开启自动钓鱼，afkHint 是否在准星下方显示挂机提示 */
	private static final class Config {
		boolean enabled;
		boolean afkHint;
	}

	private static final ConfigSection<Config> CONFIG = new ConfigSection<>(
			FeatureConfig.store(), SECTION, Config.class, Config::new);

	private enum State {
		/** 未在自动钓鱼：等待玩家手动抛竿。 */
		INACTIVE,
		/** 鱼漂在水里，等待鱼上钩。 */
		FISHING,
		/** 已自动收竿，等待旧鱼漂移除后重新抛竿。 */
		WAITING_TO_RECAST,
		/** 已重新抛竿，等待新鱼漂出现。 */
		WAITING_FOR_HOOK
	}

	private static State state = State.INACTIVE;
	/** 本次自动收竿的鱼漂实体 id，用于区分旧鱼漂与玩家新抛出的鱼漂。 */
	private static int reeledHookId = -1;
	private static int timer;

	private AutoFishingFeature() {
	}

	/** 功能是否已开启。 */
	public static boolean isEnabled() {
		return config().enabled;
	}

	/** 切换开关：自动保存。 */
	public static void setEnabled(boolean value) {
		Config config = config();
		if (config.enabled == value) {
			return;
		}
		config.enabled = value;
		FeatureConfig.save(SECTION, config);
	}

	/** 是否开启挂机提示（自动钓鱼期间在准星下方显示提示文字） */
	public static boolean isAfkHint() {
		return config().afkHint;
	}

	/** 切换挂机提示：自动保存 */
	public static void setAfkHint(boolean value) {
		Config config = config();
		if (config.afkHint == value) {
			return;
		}
		config.afkHint = value;
		FeatureConfig.save(SECTION, config);
	}

	/** 当前是否处于自动钓鱼进行中（已手动抛竿且未手动收竿结束） */
	public static boolean isActive() {
		return state != State.INACTIVE;
	}

	private static Config config() {
		return CONFIG.get();
	}

	/** 每个客户端 tick 调用。 */
	public static void tick() {
		if (!isEnabled()) {
			reset();
			return;
		}
		Minecraft client = Minecraft.getInstance();
		LocalPlayer player = client.player;
		if (player == null || client.gameMode == null) {
			reset();
			return;
		}
		// 打开界面、死亡或旁观时暂停，不改变当前自动钓鱼状态
		if (client.gui.screen() != null || !player.isAlive() || player.isSpectator()) {
			return;
		}
		InteractionHand hand = findRodHand(player);
		if (hand == null) {
			// 钓鱼竿不在手上：结束自动钓鱼，等玩家重新手动抛竿
			endSession();
			return;
		}
		FishingHook hook = player.fishing;
		switch (state) {
			case INACTIVE -> {
				// 手动抛竿后鱼漂出现：开始自动钓鱼
				if (hook != null) {
					state = State.FISHING;
				}
			}
			case FISHING -> {
				if (hook == null) {
					// 鱼漂消失但不是自动收竿造成的：玩家手动收竿，结束自动钓鱼
					endSession();
					return;
				}
				if (((FishingHookAccessor) hook).simpleToolbox$isBiting() && useRod(client, player, hand)) {
					reeledHookId = hook.getId();
					timer = RECAST_DELAY;
					state = State.WAITING_TO_RECAST;
				}
			}
			case WAITING_TO_RECAST -> {
				if (hook != null && hook.getId() != reeledHookId) {
					// 等待期间出现了新的鱼漂（例如玩家自己重新抛竿），直接继续
					state = State.FISHING;
					reeledHookId = -1;
					return;
				}
				if (timer > 0) {
					timer--;
					return;
				}
				// 旧鱼漂还没被服务端移除时先等一等，避免重复操作
				if (hook != null) {
					return;
				}
				if (useRod(client, player, hand)) {
					timer = CAST_TIMEOUT;
					state = State.WAITING_FOR_HOOK;
				}
			}
			case WAITING_FOR_HOOK -> {
				if (hook != null) {
					state = State.FISHING;
					reeledHookId = -1;
					return;
				}
				if (timer > 0) {
					timer--;
					return;
				}
				if (useRod(client, player, hand)) {
					timer = CAST_TIMEOUT;
				}
			}
		}
	}

	private static void reset() {
		state = State.INACTIVE;
		reeledHookId = -1;
		timer = 0;
	}

	/** 结束本轮自动钓鱼，等待玩家重新手动抛竿。 */
	private static void endSession() {
		state = State.INACTIVE;
		reeledHookId = -1;
	}

	/** 优先主手，其次副手；两只手都没有钓鱼竿时返回 {@code null}。 */
	private static InteractionHand findRodHand(LocalPlayer player) {
		if (player.getMainHandItem().getItem() instanceof FishingRodItem) {
			return InteractionHand.MAIN_HAND;
		}
		if (player.getOffhandItem().getItem() instanceof FishingRodItem) {
			return InteractionHand.OFF_HAND;
		}
		return null;
	}

	/** 模拟一次右键使用钓鱼竿（抛竿或收竿）。 */
	private static boolean useRod(Minecraft client, LocalPlayer player, InteractionHand hand) {
		InteractionResult result = client.gameMode.useItem(player, hand);
		if (result instanceof InteractionResult.Success success) {
			if (success.shouldSwing()) {
				player.swing(hand, SwingAnimation.DEFAULT, false);
			}
			return true;
		}
		return false;
	}

	/** 配置面板卡片契约实例，供 {@link FeatureRegistry} 注册使用。 */
	public static final Feature DESCRIPTOR = new Descriptor();

	/** 卡片契约适配：向本类既有静态入口转发开关与控件声明，保持外部静态调用不变。 */
	private static final class Descriptor implements Feature {
		private static final List<Control> CONTROLS = List.of(
				Control.mainToggle(),
				Control.namedToggle(
						"gui.simple-toolbox.content.autoFishing.afkHint",
						AutoFishingFeature::isAfkHint,
						() -> AutoFishingFeature.setAfkHint(!AutoFishingFeature.isAfkHint())
				)
		);

@Override
		public String id() {
			return "autoFishing";
		}

		@Override
		public boolean isEnabled() {
			return AutoFishingFeature.isEnabled();
		}

		@Override
		public void setEnabled(boolean enabled) {
			AutoFishingFeature.setEnabled(enabled);
		}

		@Override
		public List<Control> controls() {
			return CONTROLS;
		}
	}
}
