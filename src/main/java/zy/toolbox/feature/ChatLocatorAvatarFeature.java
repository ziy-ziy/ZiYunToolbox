package zy.toolbox.feature;

import java.util.ArrayDeque;
import java.util.IdentityHashMap;
import java.util.Map;
import java.util.UUID;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.network.chat.Component;

/**
 * 聊天栏与定位条头像：两个开关分别控制聊天栏与定位条。
 * 开启聊天栏头像后，聊天消息中的玩家名称前显示发送者头像；
 * 开启定位条头像后，定位条上的玩家标记替换为对应玩家的头像。
 *
 * <p>配置保存在 {@code config/ziyuntoolbox.json} 的 {@code chatLocatorAvatar} 节，在工具箱界面切换后自动保存。</p>
 */
public final class ChatLocatorAvatarFeature {
	private static final String SECTION = "chatLocatorAvatar";

	/** 配置文件结构：chat 聊天栏头像，locator 定位条头像 */
	private static final class Config {
		boolean chat = false;
		boolean locator = false;
	}

	private static Config instance;

	/**
	 * 聊天消息内容 → 发送者 UUID。按消息对象身份存储（{@link IdentityHashMap}），
	 * 避免 {@code Component.equals/hashCode} 的深度比较开销；同时限制条目数，超出后按加入顺序淘汰最早的消息。
	 */
	private static final int MAX_TRACKED_MESSAGES = 1024;
	private static final Map<Component, UUID> MESSAGE_SENDERS = new IdentityHashMap<>(256);
	/** 按加入顺序记录已跟踪的消息对象，队列超过上限时淘汰最早条目 */
	private static final ArrayDeque<Component> MESSAGE_ORDER = new ArrayDeque<>();

	/** 聊天消息显示前暂存的发送者 UUID，供添加消息时记录 */
	private static UUID pendingSender;

	private ChatLocatorAvatarFeature() {
	}

	/** 任一开关开启即视为功能已启用（用于卡片高亮与统计） */
	public static boolean isEnabled() {
		Config config = config();
		return config.chat || config.locator;
	}

	/** 聊天栏头像是否已开启 */
	public static boolean isChatEnabled() {
		return config().chat;
	}

	/** 切换聊天栏头像开关：自动保存 */
	public static void setChatEnabled(boolean value) {
		Config config = config();
		if (config.chat == value) {
			return;
		}
		config.chat = value;
		FeatureConfig.save(SECTION, config);
	}

	/** 定位条头像是否已开启 */
	public static boolean isLocatorEnabled() {
		return config().locator;
	}

	/** 切换定位条头像开关：自动保存 */
	public static void setLocatorEnabled(boolean value) {
		Config config = config();
		if (config.locator == value) {
			return;
		}
		config.locator = value;
		FeatureConfig.save(SECTION, config);
	}

	/** 记下即将显示的玩家聊天消息的发送者 */
	public static void setPendingSender(UUID sender) {
		pendingSender = sender;
	}

	/** 清除暂存的发送者（消息未进入聊天栏时避免影响后续系统消息） */
	public static void clearPendingSender() {
		pendingSender = null;
	}

	/** 把暂存的发送者绑定到刚加入聊天栏的消息内容上 */
	public static void trackMessage(Component content) {
		UUID sender = pendingSender;
		pendingSender = null;
		if (sender != null) {
			if (MESSAGE_SENDERS.put(content, sender) == null) {
				MESSAGE_ORDER.addLast(content);
			}
			while (MESSAGE_ORDER.size() > MAX_TRACKED_MESSAGES) {
				MESSAGE_SENDERS.remove(MESSAGE_ORDER.removeFirst());
			}
		}
	}

	/** 聊天消息应显示的发送者信息；聊天栏头像关闭、非玩家消息或查不到玩家信息时返回 {@code null} */
	public static PlayerInfo chatAvatar(Component content) {
		if (!isChatEnabled()) {
			return null;
		}
		UUID sender = MESSAGE_SENDERS.get(content);
		if (sender == null) {
			return null;
		}
		ClientPacketListener connection = Minecraft.getInstance().getConnection();
		return connection != null ? connection.getPlayerInfo(sender) : null;
	}

	private static Config config() {
		if (instance == null) {
			Config loaded = FeatureConfig.load(SECTION, Config.class);
			instance = loaded != null ? loaded : new Config();
		}
		return instance;
	}
}
