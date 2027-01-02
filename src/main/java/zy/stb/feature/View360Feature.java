package zy.stb.feature;

import java.util.List;

import net.minecraft.client.CameraType;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;

import zy.stb.common.KeyMappingSupport;
import zy.stb.config.ConfigSchema;
import zy.stb.config.ConfigSection;
import zy.stb.config.FeatureConfig;
import zy.stb.feature.api.Control;
import zy.stb.feature.api.Feature;

/**
 * 360 度视角：按住快捷键切换到第三人称并环绕角色自由旋转视角，松开后恢复原来的视角
 * （默认即第一人称）。
 *
 * <p>配置保存在 {@code config/simple-toolbox.json} 的 {@code view360} 节，在工具箱界面修改后自动保存。</p>
 *
 * <p>按住期间视角固定为第三人称背面，鼠标移动改为调整环绕角色的镜头角度
 * （见 {@code MouseHandlerMixin}），由 {@code CameraMixin} 替换到相机上，
 * 角色自身的朝向保持不变。</p>
 */
public final class View360Feature {
	private static final String SECTION = ConfigSchema.VIEW360;

	/** 配置文件结构 */
	static final class Config {
		boolean enabled = false;
		String key = "key.keyboard.v";
	}

	private static final ConfigSection<Config> CONFIG = new ConfigSection<>(
			FeatureConfig.store(), SECTION, Config.class, Config::new, View360Feature::sanitize);
	/** 激活前保存的视角类型，松开快捷键或关闭功能时恢复。 */
	private static CameraType savedCameraType;
	private static float orbitYaw;
	private static float orbitPitch;
	private static boolean active;
	/** 原版按键绑定中的 360 度视角键，同时用于原版控制界面的改键与冲突提示。 */
	private static KeyMapping keyMapping;

	private View360Feature() {
	}

	/** 每个客户端 tick 检测快捷键状态。 */
	public static void tick() {
		Minecraft minecraft = Minecraft.getInstance();
		Config config = config();
		syncKeyFromMapping(config);

		if (minecraft.player == null || minecraft.level == null
				|| minecraft.gui.screen() != null || !config.enabled) {
			deactivate(minecraft);
			return;
		}
		if (!KeyMappingSupport.isKeyDown(keyMapping)) {
			deactivate(minecraft);
			return;
		}
		if (!active) {
			active = true;
			savedCameraType = minecraft.options.getCameraType();
			orbitYaw = minecraft.player.getYRot();
			orbitPitch = minecraft.player.getXRot();
		}
		// 按住期间固定为第三人称背面：按 F5 也不会切走导致镜头方向错乱
		if (minecraft.options.getCameraType() != CameraType.THIRD_PERSON_BACK) {
			minecraft.options.setCameraType(CameraType.THIRD_PERSON_BACK);
		}
	}

	private static void deactivate(Minecraft minecraft) {
		if (!active) {
			return;
		}
		active = false;
		if (savedCameraType != null) {
			minecraft.options.setCameraType(savedCameraType);
			savedCameraType = null;
		}
	}

	/** 是否正处于 360 度视角状态。 */
	public static boolean isActive() {
		return active;
	}

	/** 环绕镜头的水平朝向（度）。 */
	public static float cameraYaw() {
		return orbitYaw;
	}

	/** 环绕镜头的俯仰角（度），限制在 [-90, 90]。 */
	public static float cameraPitch() {
		return orbitPitch;
	}

	/** 处理鼠标移动：沿用原版 {@code Entity.turn} 的 0.15 倍换算，灵敏度换算由调用方完成。 */
	public static void turnCamera(double yawDelta, double pitchDelta) {
		orbitYaw += (float) (yawDelta * 0.15);
		orbitPitch = Math.clamp(orbitPitch + (float) (pitchDelta * 0.15), -90.0f, 90.0f);
	}

	/** 功能是否已开启。 */
	public static boolean isEnabled() {
		return config().enabled;
	}

	/** 切换开关：自动保存。 */
	public static void setEnabled(boolean enabled) {
		Config config = config();
		if (config.enabled == enabled) {
			return;
		}
		config.enabled = enabled;
		FeatureConfig.save(SECTION, config);
	}

	/** 当前配置的键位名（原版键位名，例如 {@code key.keyboard.v}）。 */
	public static String keyName() {
		if (keyMapping != null) {
			return keyMapping.saveString();
		}
		return config().key;
	}

	/** 由客户端入口注册原版按键绑定后调用。 */
	public static void attachKeyMapping(KeyMapping mapping) {
		keyMapping = mapping;
	}

	/** 工具箱 360 度视角页改键：同步到原版按键绑定并写入配置。 */
	public static void setKey(String name) {
		Config config = config();
		String actual = KeyMappingSupport.rebindAndGetName(keyMapping, name);
		if (!actual.equals(config.key)) {
			config.key = actual;
			FeatureConfig.save(SECTION, config);
		}
	}

	/** 原版按键绑定中改键后，把新键位写回配置。 */
	private static void syncKeyFromMapping(Config config) {
		String name = KeyMappingSupport.changedKeyName(keyMapping, config.key);
		if (name != null) {
			config.key = name;
			FeatureConfig.save(SECTION, config);
		}
	}

	private static Config config() {
		return CONFIG.get();
	}

	/** 加载时清洗：空键位回退默认键位 V。 */
	static Config sanitize(Config loaded) {
		if (loaded.key == null || loaded.key.isBlank()) {
			loaded.key = new Config().key;
		}
		return loaded;
	}

	/** 配置面板卡片契约实例，供 {@link FeatureRegistry} 注册使用。 */
	public static final Feature DESCRIPTOR = new Descriptor();

	/** 卡片契约适配：向本类既有静态入口转发开关与控件声明，保持外部静态调用不变。 */
	private static final class Descriptor implements Feature {
		private static final List<Control> CONTROLS = List.of(
				Control.mainToggle(),
				Control.keyBind(
						"gui.simple-toolbox.content.keybind.view360",
						View360Feature::keyName,
						View360Feature::setKey
				)
		);

@Override
		public String id() {
			return "view360";
		}

		@Override
		public boolean isEnabled() {
			return View360Feature.isEnabled();
		}

		@Override
		public void setEnabled(boolean enabled) {
			View360Feature.setEnabled(enabled);
		}

		@Override
		public List<Control> controls() {
			return CONTROLS;
		}
	}
}
