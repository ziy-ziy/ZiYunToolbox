package zy.stb.feature;

import java.util.ArrayDeque;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.network.chat.Component;

import zy.stb.config.ConfigSchema;
import zy.stb.config.ConfigSection;
import zy.stb.config.FeatureConfig;
import zy.stb.feature.api.Control;
import zy.stb.feature.api.Feature;

/**
 * 聊天栏与定位条头像：两个开关分别控制聊天栏与定位条。
 * 开启聊天栏头像后，聊天消息中的玩家名称前显示发送者头像；
 * 开启定位条头像后，定位条上的玩家标记替换为对应玩家的头像。
 *
 * <p>配置保存在 {@code config/simple-toolbox.json} 的 {@code chatLocatorAvatar} 节，在工具箱界面切换后自动保存。</p>
 */
public final class ChatLocatorAvatarFeature {
	private static final String SECTION = ConfigSchema.CHAT_LOCATOR_AVATAR;

	/** 配置文件结构：chat 聊天栏头像，locator 定位条头像 */
	private static final class Config {
		boolean chat = false;
		boolean locator = false;
	}

	private static final ConfigSection<Config> CONFIG = new ConfigSection<>(
			FeatureConfig.store(), SECTION, Config.class, Config::new);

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
		return CONFIG.get();
	}

	/** 配置面板卡片契约实例，供 {@link FeatureRegistry} 注册使用。 */
	public static final Feature DESCRIPTOR = new Descriptor();

	/** 卡片契约适配：向本类既有静态入口转发开关与控件声明，保持外部静态调用不变。 */
	private static final class Descriptor implements Feature {
		private static final List<Control> CONTROLS = List.of(
				Control.namedToggle(
						"gui.simple-toolbox.content.chatLocatorAvatar.chat",
						ChatLocatorAvatarFeature::isChatEnabled,
						() -> ChatLocatorAvatarFeature.setChatEnabled(!ChatLocatorAvatarFeature.isChatEnabled())
				),
				Control.namedToggle(
						"gui.simple-toolbox.content.chatLocatorAvatar.locator",
						ChatLocatorAvatarFeature::isLocatorEnabled,
						() -> ChatLocatorAvatarFeature.setLocatorEnabled(!ChatLocatorAvatarFeature.isLocatorEnabled())
				)
		);

@Override
		public String id() {
			return "chatLocatorAvatar";
		}

		@Override
		public boolean isEnabled() {
			return ChatLocatorAvatarFeature.isEnabled();
		}

		@Override
		public void setEnabled(boolean enabled) {
			ChatLocatorAvatarFeature.setChatEnabled(enabled);
			ChatLocatorAvatarFeature.setLocatorEnabled(enabled);
		}

		@Override
		public List<Control> controls() {
			return CONTROLS;
		}
	}

	/** 定位条圆点贴图与头像可见区域的无状态几何换算。 */
	public static final class AvatarGeometry {
		/** 定位条圆点基准贴图边长（像素） */
		public static final int LOCATOR_DOT_BASE = 9;

		private AvatarGeometry() {
		}

		/** 定位条圆点贴图路径 → 对应头像（覆盖圆点）的可见区域边长（像素）。 */
		public static int locatorDotSize(String spritePath) {
			return switch (spritePath == null ? "" : spritePath) {
				case "hud/locator_bar_dot/default_0", "hud/locator_bar_dot/default_1" -> 7;
				case "hud/locator_bar_dot/default_2" -> 5;
				case "hud/locator_bar_dot/default_3" -> 3;
				default -> LOCATOR_DOT_BASE;
			};
		}

		/** 定位条圆点贴图路径 → 头像相对圆点绘制原点的内缩（像素）。 */
		public static int locatorDotInset(String spritePath) {
			return (LOCATOR_DOT_BASE - locatorDotSize(spritePath)) / 2;
		}

		/** 定位条头像的水平起点：与原版圆点一致，在屏幕水平居中（宽度 9）后按角度偏移。 */
		public static int locatorAvatarX(int guiWidth, double angle) {
			int offset = (int) Math.floor(angle * 173.0 / 2.0 / 60.0);
			int x = (int) Math.ceil((guiWidth - LOCATOR_DOT_BASE) / 2.0f);
			return x + offset;
		}

		/** 定位条头像的纵坐标起点（与圆点绘制原点一致）。 */
		public static int locatorAvatarY(int top) {
			return top - 2;
		}
	}
}
