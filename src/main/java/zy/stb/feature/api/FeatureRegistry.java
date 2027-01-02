package zy.stb.feature.api;

import java.util.List;

import zy.stb.feature.AdvancementScaleFeature;
import zy.stb.feature.AutoFishingFeature;
import zy.stb.feature.ChatLocatorAvatarFeature;
import zy.stb.feature.CustomCrosshairFeature;
import zy.stb.feature.CustomOutlineFeature;
import zy.stb.feature.FpsLimitFeature;
import zy.stb.feature.InventorySortFeature;
import zy.stb.feature.PingNumberFeature;
import zy.stb.feature.QuickContainersFeature;
import zy.stb.feature.ToggleFeature;
import zy.stb.feature.View360Feature;
import zy.stb.feature.XpNumberFeature;
import zy.stb.feature.ZoomFeature;

/**
 * 18 张功能卡片的注册表。
 *
 * <p>顺序严格等于界面「全部」页签的卡片顺序（固定顺序）：
 * 整理、缩放、快捷潜影盒、360 视角、自定义描边、自动钓鱼、数字 Ping、效果计时、聊天/定位条头像、
 * 自定义准星、物品栏模糊、经验数字、帧率上限、进度放大、隐藏展示框、资源包警告、实验性警告、跳过加载界面。</p>
 *
 * <p>纯开关功能直接注册 {@link ToggleFeature} 的 6 个卡片实例；
 * 其余 12 个功能直接通过各功能主类内置的 {@code DESCRIPTOR} 契约实例实现 {@link Feature}。
 * {@link ToggleFeature#SHOW_ALL_ADVANCEMENTS} 位于进度放大详情页内，不属于 18 张卡片。</p>
 */
public final class FeatureRegistry {
	private static final List<Feature> ALL = List.of(
			InventorySortFeature.DESCRIPTOR,
			ZoomFeature.DESCRIPTOR,
			QuickContainersFeature.DESCRIPTOR,
			View360Feature.DESCRIPTOR,
			CustomOutlineFeature.DESCRIPTOR,
			AutoFishingFeature.DESCRIPTOR,
			PingNumberFeature.DESCRIPTOR,
			ToggleFeature.EFFECT_TIMER,
			ChatLocatorAvatarFeature.DESCRIPTOR,
			CustomCrosshairFeature.DESCRIPTOR,
			ToggleFeature.INVENTORY_BLUR,
			XpNumberFeature.DESCRIPTOR,
			FpsLimitFeature.DESCRIPTOR,
			AdvancementScaleFeature.DESCRIPTOR,
			ToggleFeature.HIDE_ITEM_FRAMES,
			ToggleFeature.NO_PACK_WARNING,
			ToggleFeature.NO_EXPERIMENTAL_WARNING,
			ToggleFeature.NO_LOADING_SCREEN
	);

	private FeatureRegistry() {
	}

	/** 全部 18 个功能（固定顺序，不可修改）。 */
	public static List<Feature> all() {
		return ALL;
	}
}
