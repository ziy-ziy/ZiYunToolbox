package zy.toolbox.gui;

import java.io.InputStream;
import java.util.OptionalDouble;

import cn.enaium.fabric.imgui.TextureBindings;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.GpuFormat;
import com.mojang.renderpearl.api.textures.AddressMode;
import com.mojang.renderpearl.api.textures.FilterMode;
import com.mojang.renderpearl.api.textures.GpuSampler;
import com.mojang.renderpearl.api.textures.GpuTexture;
import com.mojang.renderpearl.api.textures.GpuTextureView;

import zy.toolbox.ZiYunToolbox;

/**
 * 把 12 张准星预览 PNG 加载为 GPU 纹理并注册到 ImGui 的 {@link TextureBindings}，
 * 返回供 {@link imgui.ImDrawList#addImage} 使用的 ImGui 纹理 id。纹理在渲染线程上按需懒加载创建。
 */
final class CrosshairTextures {
	private static final int COUNT = 12;
	private static final long[] IDS = new long[COUNT + 1];
	private static final GpuTexture[] TEXTURES = new GpuTexture[COUNT + 1];
	private static final GpuTextureView[] VIEWS = new GpuTextureView[COUNT + 1];
	private static final GpuSampler[] SAMPLERS = new GpuSampler[COUNT + 1];
	private static boolean attempted;

	private CrosshairTextures() {
	}

	/** 返回样式 {@code style}（1..12）对应的 ImGui 纹理 id，不可用时返回 0。 */
	static long id(int style) {
		if (style < 1 || style > COUNT) return 0L;
		if (!attempted) loadAll();
		return IDS[style];
	}

	private static void loadAll() {
		attempted = true;
		for (int style = 1; style <= COUNT; style++) {
			try {
				String path = "/assets/ziyuntoolbox/textures/crosshair/style_" + style + ".png";
				InputStream stream = CrosshairTextures.class.getResourceAsStream(path);
				if (stream == null) continue;
				try (stream) {
					NativeImage image = NativeImage.read(stream);
					try {
						int w = image.getWidth();
						int h = image.getHeight();
						if (w <= 0 || h <= 0) continue;
						String label = "ZiYun Toolbox Crosshair " + style;
						var device = RenderSystem.getDevice();
						GpuTexture texture = device.createTexture(
								() -> label,
								GpuTexture.USAGE_TEXTURE_BINDING | GpuTexture.USAGE_COPY_DST,
								GpuFormat.RGBA8_UNORM, w, h, 1, 1
						);
						GpuTextureView view = device.createTextureView(texture);
						GpuSampler sampler = device.createSampler(
								AddressMode.CLAMP_TO_EDGE, AddressMode.CLAMP_TO_EDGE,
								FilterMode.LINEAR, FilterMode.LINEAR,
								1, OptionalDouble.empty()
						);
						var encoder = device.createCommandEncoder();
						encoder.writeToTexture(texture, image.getPixelBytes(), 0, 0, 0, 0, w, h);
						encoder.submit();
						long texId = TextureBindings.INSTANCE.textureId(view, sampler);
						TEXTURES[style] = texture;
						VIEWS[style] = view;
						SAMPLERS[style] = sampler;
						IDS[style] = texId;
					} finally {
						image.close();
					}
				}
			} catch (Throwable t) {
				ZiYunToolbox.LOGGER.warn("Failed to load crosshair preview texture {}", style, t);
			}
		}
	}
}
