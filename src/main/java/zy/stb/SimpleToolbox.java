package zy.stb;

import net.fabricmc.api.ModInitializer;
import net.minecraft.resources.Identifier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import zy.stb.network.QuickContainersNetworking;

/**
 * 主入口：初始化快捷容器网络包与公共入口方法，功能逻辑主要在客户端实现。
 */
public class SimpleToolbox implements ModInitializer {
	public static final String MOD_ID = "simple-toolbox";
	public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

	@Override
	public void onInitialize() {
		QuickContainersNetworking.init();
	}

	public static Identifier id(String path) {
		return Identifier.fromNamespaceAndPath(MOD_ID, path);
	}
}