package zy.toolbox.mixin;

import java.util.UUID;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.PlayerFaceExtractor;
import net.minecraft.client.gui.contextualbar.LocatorBar;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.client.resources.WaypointStyle;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.waypoints.PartialTickSupplier;
import net.minecraft.world.waypoints.TrackedWaypoint;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import zy.toolbox.feature.ChatLocatorAvatarFeature;

/**
 * 定位条头像：开启后，在定位条的玩家标记绘制完成后用该玩家的头像覆盖原来的圆点。
 * 非玩家标记（自定义路径点）保持原样，位于头像上方的上下方向箭头仍由原版绘制。
 */
@Mixin(LocatorBar.class)
public abstract class LocatorBarAvatarMixin {
	/** 圆点贴图 → 头像可见区域的尺寸 / 内缩缓存（贴图对象固定不变，按引用比较） */
	@Unique
	private static Identifier ziyunToolbox$cachedDotSprite;
	@Unique
	private static int ziyunToolbox$cachedDotSize;
	@Unique
	private static int ziyunToolbox$cachedDotInset;

	@Inject(method = "lambda$extractRenderState$1", at = @At(value = "INVOKE",
			target = "Lnet/minecraft/client/gui/GuiGraphicsExtractor;blitSprite(Lnet/minecraft/client/gui/GuiPipeline;Lnet/minecraft/resources/Identifier;IIIII)V",
			ordinal = 0, shift = At.Shift.AFTER))
	private void ziyunToolbox$drawAvatar(Entity cameraEntity, Level level, PartialTickSupplier partialTick,
			GuiGraphicsExtractor graphics, int top, TrackedWaypoint waypoint, CallbackInfo ci) {
		if (!ChatLocatorAvatarFeature.isLocatorEnabled()) {
			return;
		}
		UUID uuid = waypoint.id().left().orElse(null);
		if (uuid == null || uuid.equals(cameraEntity.getUUID())) {
			return;
		}
		Minecraft minecraft = Minecraft.getInstance();
		ClientPacketListener connection = minecraft.getConnection();
		if (connection == null) {
			return;
		}
		PlayerInfo info = connection.getPlayerInfo(uuid);
		if (info == null) {
			return;
		}
		double angle = waypoint.yawAngleToCamera(level, minecraft.gameRenderer.mainCamera(), partialTick);
		int offset = Mth.floor(angle * 173.0 / 2.0 / 60.0);
		int x = Mth.ceil((graphics.guiWidth() - 9) / 2.0f);
		int y = top - 2;

		// 与原版圆点一致：按距离选择同款圆点贴图，并取该圆点实际可见像素区域绘制头像，使其随距离一起缩放
		WaypointStyle style = minecraft.gui.hud.getWaypointStyles().get(waypoint.icon().style);
		float distance = Mth.sqrt((float) waypoint.distanceSquared(cameraEntity));
		Identifier sprite = style.sprite(distance);
		if (sprite != ziyunToolbox$cachedDotSprite) {
			int size = 9;
			int inset = 0;
			String path = sprite.getPath();
			if ("hud/locator_bar_dot/default_0".equals(path) || "hud/locator_bar_dot/default_1".equals(path)) {
				size = 7;
				inset = 1;
			} else if ("hud/locator_bar_dot/default_2".equals(path)) {
				size = 5;
				inset = 2;
			} else if ("hud/locator_bar_dot/default_3".equals(path)) {
				size = 3;
				inset = 3;
			}
			ziyunToolbox$cachedDotSprite = sprite;
			ziyunToolbox$cachedDotSize = size;
			ziyunToolbox$cachedDotInset = inset;
		}
		int size = ziyunToolbox$cachedDotSize;
		int inset = ziyunToolbox$cachedDotInset;
		PlayerFaceExtractor.extractRenderState(graphics, info.getSkin().body().texturePath(), x + offset + inset,
				y + inset, size, info.showHat(), false, -1);
	}
}
