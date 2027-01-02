package zy.stb.common;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;

/**
 * 工具箱改键与功能快捷键的同步工具。
 */
public final class KeyMappingSupport {
	private KeyMappingSupport() {
	}

	/** 把工具箱里选择的新键位同步到原版按键绑定；非法键位名时保留原绑定。 */
	public static void rebind(KeyMapping mapping, String name) {
		boolean changed = false;
		if (mapping != null) {
			try {
				mapping.setKey(InputConstants.getKey(name));
				// setKey 只改字段；重建按键表后新键才会真正参与触发
				KeyMapping.resetMapping();
				changed = true;
			} catch (IllegalArgumentException ignored) {
				// 非法键位名：保留原绑定
			}
		}
		if (!changed) {
			return;
		}
		// 键位也会写入 options.txt，立即保存避免下次启动被旧键位覆盖
		Minecraft minecraft = Minecraft.getInstance();
		if (minecraft != null && minecraft.options != null) {
			minecraft.options.save();
		}
	}

	/** 缓存的键名解析结果：键名未变时直接复用，避免每次查询重新解析 */
	private static KeyMapping cachedMapping;
	private static String cachedKeyName;
	private static InputConstants.Key cachedKey;

	/** 改键并返回实际生效的键位名；没有原版按键绑定时直接返回传入的名字。 */
	public static String rebindAndGetName(KeyMapping mapping, String name) {
		rebind(mapping, name);
		return mapping != null ? mapping.saveString() : name;
	}

	/** 原版按键绑定中的键位与配置不一致时返回新键位名，否则返回 {@code null}。 */
	public static String changedKeyName(KeyMapping mapping, String configuredKey) {
		if (mapping == null) {
			return null;
		}
		String name = mapping.saveString();
		return name.equals(configuredKey) ? null : name;
	}

	/**
	 * 快捷键是否按住。
	 *
	 * <p>键盘键直接读取物理按键状态：改键后立即生效，也不依赖原版按键表是否已刷新；
	 * 鼠标键没有等价的底层查询，回退到原版按键绑定的状态。</p>
	 */
	public static boolean isKeyDown(KeyMapping mapping) {
		if (mapping == null || mapping.isUnbound()) {
			return false;
		}
		InputConstants.Key key = resolveKey(mapping);
		if (key.getType() == InputConstants.Type.KEYBOARD) {
			return InputConstants.isKeyDown(key.getValue());
		}
		return mapping.isDown();
	}

	/** 解析按键绑定对应的键，键名未变化时复用上次结果 */
	private static InputConstants.Key resolveKey(KeyMapping mapping) {
		String name = mapping.saveString();
		if (mapping == cachedMapping && name.equals(cachedKeyName) && cachedKey != null) {
			return cachedKey;
		}
		InputConstants.Key key;
		try {
			key = InputConstants.getKey(name);
		} catch (IllegalArgumentException e) {
			key = InputConstants.UNKNOWN;
		}
		cachedMapping = mapping;
		cachedKeyName = name;
		cachedKey = key;
		return key;
	}
}
