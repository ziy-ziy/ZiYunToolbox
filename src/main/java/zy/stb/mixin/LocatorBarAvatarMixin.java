package zy.stb.mixin;

import java.util.UUID;

import net.minecraft.client.gui.components.PlayerFaceExtractor;
import net.minecraft.client.gui.contextualbar.LocatorBar;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.client.resources.WaypointStyle;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.waypoints.PartialTickSupplier;
import net.minecraft.world.waypoints.TrackedWaypoint;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

import zy.stb.feature.ChatLocatorAvatarFeature;
import zy.stb.feature.ChatLocatorAvatarFeature.AvatarGeometry;

/**
 * 定位条头像：开启后，在定位条的玩家标记绘制完成后用该玩家的头像覆盖原来的圆点。
 * 非玩家标记（自定义路径点）保持原样，位于头像上方的上下方向箭头仍由原版绘制。
 */
@Mixin(LocatorBar.class)
public abstract class LocatorBarAvatarMixin {
	/** 圆点贴图 → 头像可见区域的尺寸 / 内缩缓存（贴图对象固定不变，按引用比较） */
	@Unique
	private static Identifier simpleToolbox$cachedDotSprite;
	@Unique
	private static int simpleToolbox$cachedDotSize;
	@Unique
	private static int simpleToolbox$cachedDotInset;

	@Inject(method = "lambda$extractRenderState$1", at = @At(value = "INVOKE",
			target = "Lnet/minecraft/client/gui/GuiGraphicsExtractor;blitSprite(Lnet/minecraft/client/gui/GuiPipeline;Lnet/minecraft/resources/Identifier;IIIII)V",
			ordinal = 0, shift = At.Shift.AFTER))
	private void simpleToolbox$drawAvatar(Entity cameraEntity, Level level, PartialTickSupplier partialTick,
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
		int x = AvatarGeometry.locatorAvatarX(graphics.guiWidth(), angle);
		int y = AvatarGeometry.locatorAvatarY(top);

		// 与原版圆点一致：按距离选择同款圆点贴图，并取该圆点实际可见像素区域绘制头像，使其随距离一起缩放
		WaypointStyle style = minecraft.gui.hud.getWaypointStyles().get(waypoint.icon().style);
		float distance = Mth.sqrt((float) waypoint.distanceSquared(cameraEntity));
		Identifier sprite = style.sprite(distance);
		int size;
		int inset;
		if (sprite != simpleToolbox$cachedDotSprite) {
			String path = sprite.getPath();
			size = AvatarGeometry.locatorDotSize(path);
			inset = AvatarGeometry.locatorDotInset(path);
			simpleToolbox$cachedDotSprite = sprite;
			simpleToolbox$cachedDotSize = size;
			simpleToolbox$cachedDotInset = inset;
		} else {
			size = simpleToolbox$cachedDotSize;
			inset = simpleToolbox$cachedDotInset;
		}
		PlayerFaceExtractor.extractRenderState(graphics, info.getSkin().body().texturePath(), x + inset,
				y + inset, size, info.showHat(), false, -1);
	}
}
