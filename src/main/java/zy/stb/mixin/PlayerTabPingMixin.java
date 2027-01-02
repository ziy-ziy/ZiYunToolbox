package zy.stb.mixin;

import net.minecraft.client.gui.components.PlayerTabOverlay;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.PlayerInfo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyConstant;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

import zy.stb.feature.PingNumberFeature;

/**
 * 数字 Ping：把玩家列表右侧的延迟信号图标替换成带单位的毫秒数字。
 *
 * <p>原版图标为 10×8 像素，绘制在行右边缘向左 11 像素处；
 * 这里在同一位置右对齐绘制延迟数值（如 {@code 42ms}），并按延迟高低着色：
 * 低于 100ms 绿色，100ms 到 200ms 黄色，200ms 及以上红色，未知延迟显示灰色 {@code ?}。</p>
 *
 * <p>数字加单位比原图标宽，原版每列只为图标预留 13 像素，直接绘制会压到玩家名。
 * 因此给每列额外预留一段宽度（按 {@code 9999ms} 的最宽情况计算），
 * 保证数字右对齐后仍与名字、计分板之间留有间距。</p>
 */
@Mixin(PlayerTabOverlay.class)
public abstract class PlayerTabPingMixin {
	/** 原版每列给 10 像素宽图标预留的宽度。 */
	private static final int VANILLA_PING_RESERVE = 13;
	/** 图标本身的宽度。 */
	private static final int ICON_WIDTH = 10;
	/** 预留宽度之外多留的空隙。 */
	private static final int EXTRA_GAP = 2;
	/** 「9999ms」宽度按字体对象缓存，字体资源重载后自动重新测量 */
	@Unique
	private static Font simpleToolbox$cachedFont;
	@Unique
	private static int simpleToolbox$cachedWidthExtra = -1;

	@Inject(method = "extractPingIcon", at = @At("HEAD"), cancellable = true)
	private void simpleToolbox$numericPing(GuiGraphicsExtractor g, int columnWidth, int x, int y,
			PlayerInfo info, CallbackInfo ci) {
		if (!PingNumberFeature.isEnabled()) {
			return;
		}
		Minecraft minecraft = Minecraft.getInstance();
		Font font = minecraft.font;
		int latency = info.getLatency();
		String text = PingNumberFeature.pingText(latency);
		// 图标右边缘在 columnWidth + x - 1，数字右对齐到同一位置
		int right = columnWidth + x;
		g.text(font, text, right - font.width(text) - 1, y, PingNumberFeature.pingColor(latency));
		ci.cancel();
	}

	/** 数字比图标宽，加宽每列，避免和玩家名、计分板重合。 */
	@ModifyConstant(method = "extractContents", constant = @Constant(intValue = VANILLA_PING_RESERVE))
	private int simpleToolbox$widenColumnForPingText(int reserve) {
		if (!PingNumberFeature.isEnabled()) {
			return reserve;
		}
		Font font = Minecraft.getInstance().font;
		if (font != simpleToolbox$cachedFont || simpleToolbox$cachedWidthExtra < 0) {
			int widestText = font.width("9999ms");
			simpleToolbox$cachedFont = font;
			simpleToolbox$cachedWidthExtra = Math.max(0, widestText - ICON_WIDTH) + EXTRA_GAP;
		}
		return reserve + simpleToolbox$cachedWidthExtra;
	}
}
