package zy.stb.mixin;

import java.util.Arrays;
import java.util.Collection;
import java.util.Comparator;

import net.minecraft.client.gui.contextualbar.ContextualBar;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.Hud;
import net.minecraft.client.Minecraft;
import net.minecraft.core.Holder;
import net.minecraft.network.chat.Component;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

import zy.stb.feature.hud.EffectTimerLayout;
import zy.stb.feature.hud.EffectTimerText;
import zy.stb.feature.hud.XpLevelText;
import zy.stb.feature.ToggleFeature;
import zy.stb.feature.XpNumberFeature;

/**
 * 界面 HUD：状态效果倒计时与经验数字调整。
 *
 * <p>效果倒计时：在 {@code Hud.extractEffects} 绘制完所有状态效果图标后，按相同的排布规则在每个图标上绘制剩余时间。
 * 排序复用数组缓冲，时间格式化手写 分:秒 拼接，避免每帧分配排序列表和调用 {@code String.format}。</p>
 * <p>经验数字：接管经验等级数字的绘制，按配置切换四向描边 / 阴影显示，并应用 Y 偏移。</p>
 */
@Mixin(Hud.class)
public abstract class HudMixin {
	/** 状态效果排序缓冲，跨帧复用（按当前效果数量使用前 n 项） */
	@Unique
	private MobEffectInstance[] simpleToolbox$effectBuffer = new MobEffectInstance[0];

	@Inject(method = "extractEffects", at = @At("TAIL"))
	private void simpleToolbox$drawEffectTimers(GuiGraphicsExtractor graphics, CallbackInfo ci) {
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
		MobEffectInstance[] sorted = simpleToolbox$effectBuffer;
		if (sorted.length < effects.size()) {
			sorted = new MobEffectInstance[effects.size()];
			simpleToolbox$effectBuffer = sorted;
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
		EffectTimerLayout.Cursor cursor = new EffectTimerLayout.Cursor(baseX, baseY);
		// 与原版相同的遍历顺序与位置计算
		for (int i = 0; i < count; i++) {
			MobEffectInstance effect = sorted[i];
			Holder<MobEffect> holder = effect.getEffect();
			if (!effect.showIcon()) {
				continue;
			}
			EffectTimerText.Slot slot = cursor.next(holder.value().isBeneficial());
			int x = slot.x();
			int y = slot.y();
			String text = EffectTimerText.formatDuration(effect.getDuration(), effect.isInfiniteDuration());
			int textX = EffectTimerText.textX(x, font.width(text));
			int textY = EffectTimerText.textY(y, lineHeight);
			graphics.text(font, Component.literal(text), textX, textY, EffectTimerText.TEXT_COLOR, true);
		}
		// 清空已失效的引用，避免缓冲延长旧效果实例的生命周期
		Arrays.fill(sorted, 0, count, null);
	}

	@Redirect(method = "extractHotbarAndDecorations", at = @At(value = "INVOKE",
			target = "Lnet/minecraft/client/gui/contextualbar/ContextualBar;extractExperienceLevel(Lnet/minecraft/client/gui/GuiGraphicsExtractor;Lnet/minecraft/client/gui/Font;I)V"))
	private void simpleToolbox$extractExperienceLevel(GuiGraphicsExtractor graphics, Font font, int level) {
		if (!XpNumberFeature.isEnabled()) {
			ContextualBar.extractExperienceLevel(graphics, font, level);
			return;
		}
		Component text = Component.translatable("gui.experience.level", level);
		int x = XpLevelText.x(graphics.guiWidth(), font.width(text));
		int y = XpLevelText.y(graphics.guiHeight(), XpNumberFeature.yOffset());
		if (XpLevelText.useOutline(XpNumberFeature.isOutline())) {
			graphics.text(font, text, x + 1, y, XpLevelText.SHADOW_COLOR, false);
			graphics.text(font, text, x - 1, y, XpLevelText.SHADOW_COLOR, false);
			graphics.text(font, text, x, y + 1, XpLevelText.SHADOW_COLOR, false);
			graphics.text(font, text, x, y - 1, XpLevelText.SHADOW_COLOR, false);
			graphics.text(font, text, x, y, XpLevelText.TEXT_COLOR, false);
		} else {
			// 阴影由原版文字渲染器自动绘制在右下 1 像素处
			graphics.text(font, text, x, y, XpLevelText.TEXT_COLOR, true);
		}
	}
}
