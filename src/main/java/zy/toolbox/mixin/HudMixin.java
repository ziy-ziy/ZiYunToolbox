package zy.toolbox.mixin;

import java.util.Arrays;
import java.util.Collection;
import java.util.Comparator;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.Hud;
import net.minecraft.client.gui.contextualbar.ContextualBar;
import net.minecraft.core.Holder;
import net.minecraft.network.chat.Component;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import zy.toolbox.feature.ToggleFeature;
import zy.toolbox.feature.XpNumberFeature;

/**
 * 界面 HUD：状态效果倒计时与经验数字调整。
 *
 * <p>效果倒计时：在 {@code Hud.extractEffects} 绘制完所有状态效果图标后，按相同的排布规则在每个图标上绘制剩余时间。
 * 排序复用数组缓冲，时间格式化手写 分:秒 拼接，避免每帧分配排序列表和调用 {@code String.format}。</p>
 * <p>经验数字：接管经验等级数字的绘制，按配置切换四向描边 / 阴影显示，并应用 Y 偏移。</p>
 */
@Mixin(Hud.class)
public abstract class HudMixin {
	/** 倒计时文字颜色（白色，带阴影） */
	private static final int TIMER_TEXT_COLOR = 0xFFFFFFFF;
	/** 原版经验数字主文字颜色 */
	private static final int XP_TEXT_COLOR = 0xFF80FF20;
	/** 描边 / 阴影颜色 */
	private static final int XP_SHADOW_COLOR = 0xFF000000;

	/** 状态效果排序缓冲，跨帧复用（按当前效果数量使用前 n 项） */
	@Unique
	private MobEffectInstance[] ziyunToolbox$effectBuffer = new MobEffectInstance[0];

	@Inject(method = "extractEffects", at = @At("TAIL"))
	private void ziyunToolbox$drawEffectTimers(GuiGraphicsExtractor graphics, CallbackInfo ci) {
		if (!ToggleFeature.EFFECT_TIMER.isEnabled()) {
			return;
		}
		Minecraft minecraft = Minecraft.getInstance();
		if (minecraft.player == null) {
			return;
		}
		Collection<MobEffectInstance> effects = minecraft.player.getActiveEffects();
		if (effects.isEmpty()) {
			return;
		}
		Font font = minecraft.font;
		MobEffectInstance[] sorted = ziyunToolbox$effectBuffer;
		if (sorted.length < effects.size()) {
			sorted = new MobEffectInstance[effects.size()];
			ziyunToolbox$effectBuffer = sorted;
		}
		int count = 0;
		for (MobEffectInstance effect : effects) {
			sorted[count++] = effect;
		}
		// 与原版相同的倒序比较器，仅对有效范围排序，不分配新列表
		Arrays.sort(sorted, 0, count, Comparator.reverseOrder());
		int baseX = graphics.guiWidth();
		int baseY = 1 + (minecraft.isDemo() ? 15 : 0);
		int lineHeight = font.lineHeight;
		int beneficialCount = 0;
		int harmfulCount = 0;
		// 与原版相同的遍历顺序与位置计算
		for (int i = 0; i < count; i++) {
			MobEffectInstance effect = sorted[i];
			Holder<MobEffect> holder = effect.getEffect();
			if (!effect.showIcon()) {
				continue;
			}
			int x = baseX;
			int y = baseY;
			if (holder.value().isBeneficial()) {
				beneficialCount++;
				x -= 25 * beneficialCount;
			} else {
				harmfulCount++;
				x -= 25 * harmfulCount;
				y += 26;
			}
			String text = formatDuration(effect);
			int textX = x + (24 - font.width(text)) / 2;
			int textY = y + 24 - lineHeight - 2;
			graphics.text(font, Component.literal(text), textX, textY, TIMER_TEXT_COLOR, true);
		}
		// 清空已失效的引用，避免缓冲延长旧效果实例的生命周期
		Arrays.fill(sorted, 0, count, null);
	}

	/** 剩余时间格式化为 分:秒；永久效果显示为 **:** */
	private static String formatDuration(MobEffectInstance effect) {
		if (effect.isInfiniteDuration()) {
			return "**:**";
		}
		// 向上取整到秒，避免最后不足一秒时显示 0:00
		int seconds = Math.max(0, (effect.getDuration() + 19) / 20);
		int minutes = seconds / 60;
		int secs = seconds % 60;
		StringBuilder builder = new StringBuilder(8);
		builder.append(minutes).append(':');
		if (secs < 10) {
			builder.append('0');
		}
		builder.append(secs);
		return builder.toString();
	}

	@Redirect(method = "extractHotbarAndDecorations", at = @At(value = "INVOKE",
			target = "Lnet/minecraft/client/gui/contextualbar/ContextualBar;extractExperienceLevel(Lnet/minecraft/client/gui/GuiGraphicsExtractor;Lnet/minecraft/client/gui/Font;I)V"))
	private void ziyunToolbox$extractExperienceLevel(GuiGraphicsExtractor graphics, Font font, int level) {
		if (!XpNumberFeature.isEnabled()) {
			ContextualBar.extractExperienceLevel(graphics, font, level);
			return;
		}
		Component text = Component.translatable("gui.experience.level", level);
		int x = (graphics.guiWidth() - font.width(text)) / 2;
		int y = graphics.guiHeight() - 24 - 9 - 2 + XpNumberFeature.yOffset();
		if (XpNumberFeature.isOutline()) {
			graphics.text(font, text, x + 1, y, XP_SHADOW_COLOR, false);
			graphics.text(font, text, x - 1, y, XP_SHADOW_COLOR, false);
			graphics.text(font, text, x, y + 1, XP_SHADOW_COLOR, false);
			graphics.text(font, text, x, y - 1, XP_SHADOW_COLOR, false);
			graphics.text(font, text, x, y, XP_TEXT_COLOR, false);
		} else {
			// 阴影由原版文字渲染器自动绘制在右下 1 像素处
			graphics.text(font, text, x, y, XP_TEXT_COLOR, true);
		}
	}
}
