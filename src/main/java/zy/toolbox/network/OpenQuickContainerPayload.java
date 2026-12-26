package zy.toolbox.network;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

import zy.toolbox.ZiYunToolbox;

/**
 * 客户端 → 服务端：请求从玩家背包中直接打开快捷容器。
 *
 * <p>服务端收到后自行校验背包槽位与物品类型，客户端只负责上报槽位下标，
 * 因此即使客户端伪造请求也只会打开自己背包里本来就有的容器。</p>
 *
 * @param inventoryIndex 玩家背包中的槽位下标（{@code Inventory#getItem} 的下标）
 */
public record OpenQuickContainerPayload(int inventoryIndex) implements CustomPacketPayload {
	public static final CustomPacketPayload.Type<OpenQuickContainerPayload> TYPE =
			new CustomPacketPayload.Type<>(ZiYunToolbox.id("open_quick_container"));

	public static final StreamCodec<RegistryFriendlyByteBuf, OpenQuickContainerPayload> CODEC =
			StreamCodec.composite(
					ByteBufCodecs.VAR_INT,
					OpenQuickContainerPayload::inventoryIndex,
					OpenQuickContainerPayload::new
			);

	@Override
	public CustomPacketPayload.Type<? extends CustomPacketPayload> type() {
		return TYPE;
	}
}
