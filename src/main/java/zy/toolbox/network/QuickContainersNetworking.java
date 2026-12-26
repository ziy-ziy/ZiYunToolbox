package zy.toolbox.network;

import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;

import zy.toolbox.common.quickcontainers.QuickContainerOpener;

/**
 * 快捷潜影盒与工作台的网络注册。
 *
 * <p>注册在通用入口中完成，因此客户端自身不会主动判断主机是否支持：
 * 客户端发送前用 {@code ClientPlayNetworking.canSend} 检查即可，
 * 单人游戏与安装了本模组的服务器都能正常使用。</p>
 */
public final class QuickContainersNetworking {
	private static boolean initialized;

	private QuickContainersNetworking() {
	}

	public static void init() {
		if (initialized) {
			return;
		}
		initialized = true;

		PayloadTypeRegistry.serverboundPlay()
				.register(OpenQuickContainerPayload.TYPE, OpenQuickContainerPayload.CODEC);
		ServerPlayNetworking.registerGlobalReceiver(OpenQuickContainerPayload.TYPE,
				(payload, context) -> QuickContainerOpener.open(context.player(), payload.inventoryIndex()));
	}
}
