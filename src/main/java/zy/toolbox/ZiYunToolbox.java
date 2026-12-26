package zy.toolbox;

import net.fabricmc.api.ModInitializer;

import net.minecraft.resources.Identifier;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import zy.toolbox.network.QuickContainersNetworking;

public class ZiYunToolbox implements ModInitializer {
	public static final String MOD_ID = "ziyuntoolbox";
	public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

	@Override
	public void onInitialize() {
		QuickContainersNetworking.init();
	}

	public static Identifier id(String path) {
		return Identifier.fromNamespaceAndPath(MOD_ID, path);
	}
}
