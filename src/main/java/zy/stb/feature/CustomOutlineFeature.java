package zy.stb.feature;

import java.util.ArrayList;
import java.util.List;

import zy.stb.config.ConfigSchema;
import zy.stb.config.ConfigSection;
import zy.stb.config.FeatureConfig;
import zy.stb.feature.api.DetailSection;
import zy.stb.feature.api.Feature;

/**
 * 自定义描边：替换原版方块选中轮廓的渲染，支持颜色 / 粗细 / 透明度、
 * 默认预设（含彩虹渐变预设）与自定义四色色板（可保存 / 恢复默认）。
 *
 * <p>描边仅作用于原版选中方块轮廓（{@code LevelRenderer.submitBlockOutline}）。
 * 每帧的轮廓提交仍走原版的形状轮廓管线，只在渲染阶段按顶点位置计算渐变色，
 * 不额外创建纹理或缓冲。</p>
 *
 * <p>配置保存在 {@code config/simple-toolbox.json} 的 {@code customOutline} 节；
 * 颜色、粗细等参数修改后立即生效，并通过 {@link FeatureConfig#saveLater} 延迟合并写入，
 * 色板修改先保存在内存工作副本中，点击「保存色板」后写入配置，点击「恢复默认色板」恢复默认色板并写入配置。</p>
 */
public final class CustomOutlineFeature {
	private static final String SECTION = ConfigSchema.CUSTOM_OUTLINE;

	/** 描边宽度范围（原版折线宽度单位）与默认值 */
	public static final float MIN_WIDTH = 1.0f;
	public static final float MAX_WIDTH = 8.0f;
	public static final float DEFAULT_WIDTH = 2.0f;
	/** 描边不透明度范围与默认值 */
	public static final float MIN_OPACITY = 0.1f;
	public static final float MAX_OPACITY = 1.0f;
	public static final float DEFAULT_OPACITY = 0.85f;
	/** 彩虹渐变速度范围（每秒色相循环比例约为该值的 0.4 倍）与默认值 */
	public static final float MIN_SPEED = 0.2f;
	public static final float MAX_SPEED = 3.0f;
	public static final float DEFAULT_SPEED = 1.0f;
	/** 自定义色板颜色数量 */
	public static final int PALETTE_SIZE = 4;
	/** 默认预设编号与预设数量 */
	public static final int DEFAULT_PRESET = 0;
	public static final int PRESET_COUNT = 6;

	/** 颜色选择器中的预设色块（不透明 ARGB） */
	public static final int[] SWATCH_COLORS = {
			0xFFFFFFFF, 0xFF9E9E9E, 0xFF000000, 0xFFFF1744,
			0xFFFF3D00, 0xFFFFAB00, 0xFFFFEA00, 0xFF76FF03,
			0xFF00E676, 0xFF1DE9B6, 0xFF00E5FF, 0xFF2979FF,
			0xFF304FFE, 0xFF7C4DFF, 0xFFD500F9, 0xFFFF4081
	};

	/** 预设：宽度、不透明度、是否彩虹、彩虹速度、四色色板 */
	private record Preset(float width, float opacity, boolean rainbow, float speed, int[] colors) {
	}

	private static final Preset[] PRESETS = {
			new Preset(2.0f, 0.85f, false, 1.0f, new int[]{0xFF000000, 0xFF000000, 0xFF000000, 0xFF000000}),
			new Preset(2.0f, 0.85f, false, 1.0f, new int[]{0xFFFFFFFF, 0xFFE0E0E0, 0xFFBDBDBD, 0xFFFFFFFF}),
			new Preset(2.0f, 0.85f, false, 1.0f, new int[]{0xFF00E5FF, 0xFF18FFFF, 0xFF2979FF, 0xFF00B0FF}),
			new Preset(2.0f, 0.85f, false, 1.0f, new int[]{0xFFFF1744, 0xFFFF3D00, 0xFFFF6D00, 0xFFFFAB00}),
			new Preset(2.0f, 0.85f, false, 1.0f, new int[]{0xFF00E676, 0xFF1DE9B6, 0xFF76FF03, 0xFF00C853}),
			new Preset(2.0f, 0.85f, true, 1.0f, new int[]{0xFFFF0000, 0xFFFFFF00, 0xFF00FF00, 0xFF00FFFF})
	};

	/** 恢复默认色板时使用的四色（与默认预设一致） */
	private static final int[] DEFAULT_PALETTE = PRESETS[DEFAULT_PRESET].colors;

	/** 配置文件结构；使用包装类型区分「未设置」与默认值 */
	static final class Config {
		boolean enabled;
		Integer preset;
		Float width;
		Float opacity;
		Boolean rainbow;
		Float rainbowSpeed;
		List<Integer> palette;
	}

	private static final ConfigSection<Config> CONFIG = new ConfigSection<>(
			FeatureConfig.store(), SECTION, Config.class, Config::new, CustomOutlineFeature::sanitize);
	/** 当前编辑中的色板工作副本，渲染与界面都读取它；点击保存后才写入配置 */
	private static int[] workingPalette;
	private static boolean paletteDirty;

	private CustomOutlineFeature() {
	}

	/** 功能是否已开启 */
	public static boolean isEnabled() {
		return config().enabled;
	}

	/** 切换开关：自动保存 */
	public static void setEnabled(boolean enabled) {
		Config config = config();
		if (config.enabled == enabled) {
			return;
		}
		config.enabled = enabled;
		FeatureConfig.save(SECTION, config);
	}

	/** 当前预设编号：-1 表示自定义（手动修改过参数或色板有未保存修改） */
	public static int preset() {
		return presetOf(config());
	}

	/** 预设编号的纯计算：色板有未保存修改时一律视为自定义（-1），否则取配置中的预设编号。 */
	static int presetOf(Config config) {
		return paletteDirty ? -1 : config.preset;
	}

	/** 循环切换到下一个预设：自动应用并保存该预设的全部参数与色板 */
	public static void cyclePreset() {
		int next = preset() < 0 ? 0 : (preset() + 1) % PRESET_COUNT;
		setPreset(next);
	}

	/** 应用指定预设：自动保存 */
	public static void setPreset(int index) {
		if (index < 0 || index >= PRESET_COUNT) {
			return;
		}
		Config config = config();
		Preset preset = PRESETS[index];
		config.preset = index;
		config.width = preset.width;
		config.opacity = preset.opacity;
		config.rainbow = preset.rainbow;
		config.rainbowSpeed = preset.speed;
		workingPalette = preset.colors.clone();
		config.palette = paletteToList(workingPalette);
		paletteDirty = false;
		FeatureConfig.save(SECTION, config);
	}

	/** 描边宽度（1.0 ~ 8.0） */
	public static float width() {
		return config().width;
	}

	/** 设置描边宽度（按 0.1 取整）：立即生效，延迟写入配置 */
	public static void setWidth(float value) {
		Config config = config();
		float rounded = round(clamp(value, MIN_WIDTH, MAX_WIDTH), 10f);
		if (rounded == config.width) {
			return;
		}
		config.width = rounded;
		config.preset = -1;
		FeatureConfig.saveLater(SECTION, config);
	}

	/** 描边不透明度（0.1 ~ 1.0） */
	public static float opacity() {
		return config().opacity;
	}

	/** 设置描边不透明度（按 1% 取整）：立即生效，延迟写入配置 */
	public static void setOpacity(float value) {
		Config config = config();
		float rounded = round(clamp(value, MIN_OPACITY, MAX_OPACITY), 100f);
		if (rounded == config.opacity) {
			return;
		}
		config.opacity = rounded;
		config.preset = -1;
		FeatureConfig.saveLater(SECTION, config);
	}

	/** 彩虹渐变速度（0.2 ~ 3.0；仅在彩虹渐变预设下生效） */
	public static float rainbowSpeed() {
		return config().rainbowSpeed;
	}

	/** 设置彩虹渐变速度（按 0.1 取整）：立即生效，延迟写入配置 */
	public static void setRainbowSpeed(float value) {
		Config config = config();
		float rounded = round(clamp(value, MIN_SPEED, MAX_SPEED), 10f);
		if (rounded == config.rainbowSpeed) {
			return;
		}
		config.rainbowSpeed = rounded;
		config.preset = -1;
		FeatureConfig.saveLater(SECTION, config);
	}

	/** 当前是否处于彩虹渐变模式 */
	public static boolean isRainbow() {
		return config().rainbow;
	}

	/** 当前生效的四色色板（含未保存的工作副本修改）；供渲染循环一次取出后复用 */
	public static int[] paletteSnapshot() {
		config();
		return workingPalette;
	}

	/** 内存中的色板工作副本（当前生效的四色，不透明 ARGB）。 */
	static int[] workingPalette() {
		return workingPalette;
	}

	/** 指定槽位的颜色（不透明 ARGB，已包含未保存的工作副本修改） */
	public static int paletteColor(int slot) {
		config();
		if (slot < 0 || slot >= PALETTE_SIZE) {
			return 0xFFFFFFFF;
		}
		return workingPalette[slot];
	}

	/** 设置指定槽位的颜色：仅更新工作副本并标记为待保存；自定义色板时退出彩虹预设 */
	public static void setPaletteColor(int slot, int color) {
		setPaletteColor(config(), slot, color);
	}

	/** 设置指定槽位颜色的核心逻辑：只改内存工作副本与配置对象的 rainbow 标记，不写配置中的 palette 列表。 */
	static void setPaletteColor(Config config, int slot, int color) {
		if (slot < 0 || slot >= PALETTE_SIZE) {
			return;
		}
		int opaque = color | 0xFF000000;
		if (workingPalette[slot] == opaque) {
			return;
		}
		workingPalette[slot] = opaque;
		config.rainbow = false;
		paletteDirty = true;
	}

	/** 设置指定槽位颜色的单个通道（channel：0 红 / 1 绿 / 2 蓝，value：0 ~ 255） */
	public static void setPaletteChannel(int slot, int channel, int value) {
		config();
		if (slot < 0 || slot >= PALETTE_SIZE || channel < 0 || channel > 2) {
			return;
		}
		int v = Math.max(0, Math.min(255, value));
		int color = workingPalette[slot] | 0xFF000000;
		int shift = 16 - channel * 8;
		int updated = (color & ~(0xFF << shift)) | (v << shift);
		setPaletteColor(slot, updated);
	}

	/** 指定槽位颜色的单个通道值（0 ~ 255） */
	public static int paletteChannel(int slot, int channel) {
		int color = paletteColor(slot);
		int shift = 16 - channel * 8;
		return (color >> shift) & 0xFF;
	}

	/** 色板是否有未保存的修改（界面用于高亮保存按钮） */
	public static boolean isPaletteDirty() {
		return paletteDirty;
	}

	/** 保存色板：把工作副本写入配置并持久化；保存自定义色板时退出彩虹预设 */
	public static void savePalette() {
		Config config = config();
		savePalette(config);
		FeatureConfig.save(SECTION, config);
	}

	/** 保存色板的核心逻辑：把工作副本写入配置对象并清除未保存标记。 */
	static void savePalette(Config config) {
		config.palette = paletteToList(workingPalette);
		config.rainbow = false;
		config.preset = -1;
		paletteDirty = false;
	}

	/** 恢复默认色板：重置工作副本与配置中的色板并持久化；恢复后退出彩虹预设 */
	public static void restoreDefaultPalette() {
		Config config = config();
		restoreDefaultPalette(config);
		FeatureConfig.save(SECTION, config);
	}

	/** 恢复默认色板的核心逻辑：重置工作副本与配置对象中的色板。 */
	static void restoreDefaultPalette(Config config) {
		workingPalette = DEFAULT_PALETTE.clone();
		config.palette = paletteToList(workingPalette);
		config.rainbow = false;
		config.preset = -1;
		paletteDirty = false;
	}

	/** 提交轮廓时使用的颜色：仅用于把轮廓归入原版的形状轮廓渲染阶段（不透明度满值时避开实心阶段） */
	public static int submitColor() {
		int alpha = Math.min(alpha(), 254);
		return (alpha << 24) | 0x00FFFFFF;
	}

	/** 描边不透明度的 ARGB alpha 分量（0 ~ 255） */
	public static int alpha() {
		return Math.max(0, Math.min(255, Math.round(opacity() * 255f)));
	}

	/**
	 * 计算轮廓顶点颜色：彩虹模式按时间与顶点位置生成动态彩虹渐变，
	 * 其余模式在四色色板之间按顶点位置做静态多色渐变。
	 *
	 * <p>渲染循环每帧在循环外读取一次配置（{@link #isRainbow()}、{@link #rainbowSpeed()}、
	 * {@link #paletteSnapshot()}、{@link #alpha()}），再逐顶点传入本方法，避免每个顶点重复查询状态。</p>
	 *
	 * @param rainbow   是否彩虹模式
	 * @param speed     彩虹模式下的速度（非彩虹模式忽略）
	 * @param palette   当前四色色板引用（非彩虹模式使用）
	 */
	public static int vertexColor(long nanos, double x, double y, double z, int alpha,
			boolean rainbow, float speed, int[] palette) {
		return OutlineColorMath.vertexColor(nanos, x, y, z, alpha, rainbow, speed, palette);
	}

	private static Config config() {
		return CONFIG.get();
	}

	/**
	 * 加载时清洗：
	 * <ol>
	 *   <li>preset 为空→默认预设，否则钳到 [-1, 5]；</li>
	 *   <li>preset>=0 时宽度 / 不透明度 / 彩虹 / 速度一律以该预设值为准（旧版本保存的数值自动对齐到最新预设）；</li>
	 *   <li>preset=-1 时才读自定义值并各自钳制、取整；</li>
	 *   <li>palette 补齐 4 项（缺项用预设色）并统一为不透明色；</li>
	 *   <li>同时重置内存色板工作副本（与配置中的持久化色板一致），清除未保存标记。</li>
	 * </ol>
	 */
	static Config sanitize(Config loaded) {
		Preset defaultPreset = PRESETS[DEFAULT_PRESET];
		loaded.preset = loaded.preset == null ? DEFAULT_PRESET
				: Math.max(-1, Math.min(PRESET_COUNT - 1, loaded.preset));
		// 选中预设（未手动改过参数）时，宽度 / 不透明度 / 彩虹 / 速度一律以当前预设值为准，
		// 旧版本保存的预设数值（例如早期 95% 不透明度）在读取时自动对齐到最新预设。
		Preset activePreset = loaded.preset >= 0 ? PRESETS[loaded.preset] : null;
		if (activePreset != null) {
			loaded.width = activePreset.width;
			loaded.opacity = activePreset.opacity;
			loaded.rainbow = activePreset.rainbow;
			loaded.rainbowSpeed = activePreset.speed;
		} else {
			loaded.width = loaded.width == null ? defaultPreset.width : round(clamp(loaded.width, MIN_WIDTH, MAX_WIDTH), 10f);
			loaded.opacity = loaded.opacity == null ? defaultPreset.opacity : round(clamp(loaded.opacity, MIN_OPACITY, MAX_OPACITY), 100f);
			if (loaded.rainbow == null) loaded.rainbow = defaultPreset.rainbow;
			loaded.rainbowSpeed = loaded.rainbowSpeed == null ? defaultPreset.speed : round(clamp(loaded.rainbowSpeed, MIN_SPEED, MAX_SPEED), 10f);
		}
		int[] fallbackColors = activePreset != null ? activePreset.colors : defaultPreset.colors;
		loaded.palette = normalizedPalette(loaded.palette, fallbackColors);
		workingPalette = toIntArray(loaded.palette);
		paletteDirty = false;
		return loaded;
	}

	private static List<Integer> normalizedPalette(List<Integer> source, int[] fallback) {
		List<Integer> result = new ArrayList<>(PALETTE_SIZE);
		for (int i = 0; i < PALETTE_SIZE; i++) {
			Integer color = source != null && i < source.size() ? source.get(i) : null;
			int value = color == null ? fallback[i] : (color | 0xFF000000);
			result.add(value);
		}
		return result;
	}

	private static int[] toIntArray(List<Integer> list) {
		int[] result = new int[PALETTE_SIZE];
		for (int i = 0; i < PALETTE_SIZE; i++) {
			result[i] = list.get(i) | 0xFF000000;
		}
		return result;
	}

	private static List<Integer> paletteToList(int[] colors) {
		List<Integer> list = new ArrayList<>(PALETTE_SIZE);
		for (int color : colors) {
			list.add(color | 0xFF000000);
		}
		return list;
	}

	private static float clamp(float value, float min, float max) {
		if (Float.isNaN(value)) {
			return min;
		}
		return Math.max(min, Math.min(max, value));
	}

	private static float round(float value, float scale) {
		return Math.round(value * scale) / scale;
	}

	/** 配置面板卡片契约实例，供 {@link FeatureRegistry} 注册使用。 */
	public static final Feature DESCRIPTOR = new Descriptor();

	/** 卡片契约适配：向本类既有静态入口转发开关与控件声明，保持外部静态调用不变。 */
	private static final class Descriptor implements Feature {
		private static final DetailSection SECTION = new DetailSection.CustomOutlinePalette();

@Override
		public String id() {
			return "customOutline";
		}

		@Override
		public boolean isEnabled() {
			return CustomOutlineFeature.isEnabled();
		}

		@Override
		public void setEnabled(boolean enabled) {
			CustomOutlineFeature.setEnabled(enabled);
		}

		@Override
		public DetailSection detailSection() {
			return SECTION;
		}
	}

	/** 自定义描边的颜色亮度与 HSB/RGB 换算工具（仅本功能内部使用）。 */
	public static final class OutlineColorMath {
		private OutlineColorMath() {
		}

		/** 非彩虹模式：在四色色板之间按顶点位置做周期渐变（周期 = 色板长度，见类注释）。 */
		public static int vertexColor(long nanos, double x, double y, double z, int alpha,
				boolean rainbow, float speed, int[] palette) {
			if (rainbow) {
				float hue = (float)(nanos * 1.0E-9 * speed * 0.4)
						+ (float)(x * 0.27 + y * 0.41 + z * 0.33);
				return hsvToArgb(hue, 0.85f, 1.0f, alpha);
			}
			if (palette.length == 1) {
				return withAlpha(palette[0], alpha);
			}
			float sum = (float)(x + y + z);
			float period = palette.length;
			float wrapped = sum - (float)Math.floor(sum / period) * period;
			float t = wrapped * (palette.length - 1) / period;
			if (t <= 0f) {
				return withAlpha(palette[0], alpha);
			}
			int index = (int) t;
			if (index >= palette.length - 1) {
				return withAlpha(palette[palette.length - 1], alpha);
			}
			return lerpColor(palette[index], palette[index + 1], t - index, alpha);
		}

		/** 用 alpha 覆盖颜色（24 位颜色 + 给定不透明度）。 */
		public static int withAlpha(int color, int alpha) {
			return (alpha << 24) | (color & 0xFFFFFF);
		}

		/** 两个不透明颜色按 t（0 ~ 1）线性插值，再叠加 alpha。 */
		public static int lerpColor(int from, int to, float t, int alpha) {
			int r = Math.round(((from >> 16) & 0xFF) + (((to >> 16) & 0xFF) - ((from >> 16) & 0xFF)) * t);
			int g = Math.round(((from >> 8) & 0xFF) + (((to >> 8) & 0xFF) - ((from >> 8) & 0xFF)) * t);
			int b = Math.round((from & 0xFF) + ((to & 0xFF) - (from & 0xFF)) * t);
			return (alpha << 24) | (r << 16) | (g << 8) | b;
		}

		/** 色相 h（0 ~ 1，循环）转 ARGB，s / v 为 0 ~ 1 */
		public static int hsvToArgb(float h, float s, float v, int alpha) {
			float hue = h - (float)Math.floor(h);
			float hh = hue * 6f;
			int sector = (int)hh;
			float f = hh - sector;
			float p = v * (1f - s);
			float q = v * (1f - s * f);
			float t = v * (1f - s * (1f - f));
			float r;
			float g;
			float b;
			switch (sector % 6) {
				case 0 -> {
					r = v;
					g = t;
					b = p;
				}
				case 1 -> {
					r = q;
					g = v;
					b = p;
				}
				case 2 -> {
					r = p;
					g = v;
					b = t;
				}
				case 3 -> {
					r = p;
					g = q;
					b = v;
				}
				case 4 -> {
					r = t;
					g = p;
					b = v;
				}
				default -> {
					r = v;
					g = p;
					b = q;
				}
			}
			return (alpha << 24) | (Math.round(r * 255f) << 16) | (Math.round(g * 255f) << 8) | Math.round(b * 255f);
		}
	}
}
