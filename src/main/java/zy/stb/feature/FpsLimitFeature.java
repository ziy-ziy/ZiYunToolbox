package zy.stb.feature;

import java.util.List;

import net.minecraft.client.Minecraft;

import zy.stb.config.ConfigSchema;
import zy.stb.config.ConfigSection;
import zy.stb.config.FeatureConfig;
import zy.stb.feature.api.Control;
import zy.stb.feature.api.Feature;

/**
 * 修改帧率上限：自定义最大帧率，配置保存在 {@code config/simple-toolbox.json} 的 {@code fpsLimit} 节，
 * 通过界面修改后自动保存并立即生效。
 *
 * <p>原版渲染循环只会把小于 {@code Options.UNLIMITED_FRAMERATE_CUTOFF}（260）的上限交给帧率限制器，
 * 更大的值视为无限制。因此这里把任意数值写入 {@code FramerateLimitTracker}，超过原版阈值时再由
 * {@code MinecraftFramerateMixin} 补充执行限制，实现真正的自定义上限。</p>
 */
public final class FpsLimitFeature {
	private static final String SECTION = ConfigSchema.FPS_LIMIT;
	private static final int DEFAULT_MAX_FPS = 250;

	/** 配置文件结构：enabled 是否开启，maxFps 自定义最大帧率 */
	static final class Config {
		boolean enabled = false;
		int maxFps = DEFAULT_MAX_FPS;
	}

	private static final ConfigSection<Config> CONFIG = new ConfigSection<>(
			FeatureConfig.store(), SECTION, Config.class, Config::new, FpsLimitFeature::sanitize);
	/** 上次同步时功能是否处于开启状态，用于关闭时恢复原版设置 */
	private static boolean applied;
	/** 上次写入帧率限制器的数值；未变化时跳过重复写入 */
	private static int lastAppliedLimit = -1;

	private FpsLimitFeature() {
	}

	/** 每个客户端 tick 同步一次，保证设置持续生效；数值未变化时不重复写入 */
	public static void tick() {
		Minecraft minecraft = Minecraft.getInstance();
		Config config = config();
		if (config.enabled) {
			int limit = Math.max(1, config.maxFps);
			if (applied && lastAppliedLimit == limit) {
				return;
			}
			minecraft.getFramerateLimitTracker().setFramerateLimit(limit);
			lastAppliedLimit = limit;
		} else if (applied) {
			// 关闭功能：恢复原版设置中的帧率上限
			minecraft.getFramerateLimitTracker().setFramerateLimit(minecraft.options.framerateLimit().get());
			lastAppliedLimit = -1;
		}
		applied = config.enabled;
	}

	/** 功能是否已开启 */
	public static boolean isEnabled() {
		return config().enabled;
	}

	/** 配置的自定义最大帧率（至少 1） */
	public static int maxFps() {
		return Math.max(1, config().maxFps);
	}

	/** 切换开关：自动保存并立即生效 */
	public static void setEnabled(boolean enabled) {
		Config config = config();
		if (config.enabled == enabled) {
			return;
		}
		config.enabled = enabled;
		saveAndApply();
	}

	/** 修改最大帧率（至少 1）：自动保存并立即生效 */
	public static void setMaxFps(int maxFps) {
		int value = Math.max(1, maxFps);
		Config config = config();
		if (config.maxFps == value) {
			return;
		}
		config.maxFps = value;
		saveAndApply();
	}

	/** 当前生效的自定义上限；功能关闭时返回 0（供 mixin 使用） */
	public static int customLimit() {
		Config config = config();
		return config.enabled ? Math.max(1, config.maxFps) : 0;
	}

	private static void saveAndApply() {
		FeatureConfig.save(SECTION, config());
		tick();
	}

	private static Config config() {
		return CONFIG.get();
	}

	/** 加载时清洗：最大帧率至少为 1。 */
	static Config sanitize(Config instance) {
		instance.maxFps = Math.max(1, instance.maxFps);
		return instance;
	}

	/** 配置面板卡片契约实例，供 {@link FeatureRegistry} 注册使用。 */
	public static final Feature DESCRIPTOR = new Descriptor();

	/** 卡片契约适配：向本类既有静态入口转发开关与控件声明，保持外部静态调用不变。 */
	private static final class Descriptor implements Feature {
		private static final List<Control> CONTROLS = List.of(
				Control.mainToggle(),
					Control.input(
						"gui.simple-toolbox.content.input.maxFps", 4, false, false, Control.Input.Layout.HALF_WITH_SAVE,
						() -> Integer.toString(FpsLimitFeature.maxFps()),
						text -> {
							Integer value = text.isEmpty() ? null : Control.parseIntOrNull(text);
							if (value != null && value > 0) FpsLimitFeature.setMaxFps(value);
						}
				)
		);

		@Override
		public String id() {
			return "fpsLimit";
		}

		@Override
		public boolean isEnabled() {
			return FpsLimitFeature.isEnabled();
		}

		@Override
		public void setEnabled(boolean enabled) {
			FpsLimitFeature.setEnabled(enabled);
		}

		@Override
		public List<Control> controls() {
			return CONTROLS;
		}
	}
}
