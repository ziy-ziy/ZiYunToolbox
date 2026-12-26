package zy.toolbox.mixin;

import java.util.function.Predicate;

import net.minecraft.advancements.AdvancementNode;
import net.minecraft.server.advancements.AdvancementVisibilityEvaluator;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

import zy.toolbox.feature.ToggleFeature;

/**
 * 显示所有进度：服务端同步进度时只发送「可见」的进度节点，隐藏进度与未解锁的分类根节点
 * 默认不会发送给客户端。开启功能后把带显示信息的节点都视为「已完成」参与可见性计算
 * （规则为显示节点→SHOW、无显示信息→HIDE），使所有进度与分类页都被同步到客户端。
 */
@Mixin(AdvancementVisibilityEvaluator.class)
public abstract class AdvancementVisibilityEvaluatorMixin {
	@Redirect(
			method = "evaluateVisibility(Lnet/minecraft/advancements/AdvancementNode;Lit/unimi/dsi/fastutil/Stack;Ljava/util/function/Predicate;Lnet/minecraft/server/advancements/AdvancementVisibilityEvaluator$Output;)Z",
			at = @At(value = "INVOKE", target = "Ljava/util/function/Predicate;test(Ljava/lang/Object;)Z")
	)
	private static boolean ziyunToolbox$showAllNodes(Predicate<AdvancementNode> donePredicate, Object node) {
		if (ToggleFeature.SHOW_ALL_ADVANCEMENTS.isEnabled() && node instanceof AdvancementNode advancementNode
				&& advancementNode.advancement().display().isPresent()) {
			return true;
		}
		return donePredicate.test((AdvancementNode) node);
	}
}
