package zy.stb.feature.hud;

/**
 * 状态效果倒计时的纯计算：剩余时间格式化为 {@code 分:秒}（向上取整到秒，永久效果为 {@code **:**}），
 * 以及原版状态效果图标的 25px 网格排布位置。
 */
public final class EffectTimerText {
	/** 原版每个状态效果图标的占位边长（像素） */
	public static final int ICON_STEP = 25;
	/** 有害效果相对有益效果下移的距离（像素） */
	public static final int HARMFUL_ROW_OFFSET = 26;
	/** 倒计时文字颜色（白色，带阴影） */
	public static final int TEXT_COLOR = 0xFFFFFFFF;

	private EffectTimerText() {
	}

	/** 剩余时间格式化为 分:秒；永久效果显示为 **:** */
	public static String formatDuration(int durationTicks, boolean infinite) {
		if (infinite) {
			return "**:**";
		}
		// 向上取整到秒，避免最后不足一秒时显示 0:00
		int seconds = Math.max(0, (durationTicks + 19) / 20);
		int minutes = seconds / 60;
		int secs = seconds % 60;
		StringBuilder builder = new StringBuilder(8);
		builder.append(minutes).append(':');
		if (secs < 10) {
			builder.append('0');
		}
		builder.append(secs);
		return builder.toString();
	}

	/** 一个状态效果在图上的左上角位置（沿用原版 25px 网格排布）。 */
	public record Slot(int x, int y) {
	}

	/**
	 * 按原版排布顺序计算第 {@code index} 个已显示状态效果的位置：
	 * 有益效果从右向左排在第一行，有害效果从右向左排在第二行（下移 26px）。
	 *
	 * @param baseX        起始横坐标（屏幕宽度）
	 * @param baseY        起始纵坐标（1，演示模式下另加 15）
	 * @param index        按原版倒序比较器排序后、且已跳过不显示图标的第 index 个效果
	 * @param beneficial   该效果是否为有益效果
	 * @param visibleCount 与该效果同类（有益/有害）、在它之前（含自己）已排布的数量
	 */
	public static Slot slot(int baseX, int baseY, boolean beneficial, int visibleCount) {
		int x = baseX - ICON_STEP * visibleCount;
		int y = beneficial ? baseY : baseY + HARMFUL_ROW_OFFSET;
		return new Slot(x, y);
	}

	/** 倒计时文字在图标上的绘制位置：水平居中，垂直位于图标底部向上留出字体行高与 2px 间距。 */
	public static int textX(int slotX, int textWidth) {
		return slotX + (24 - textWidth) / 2;
	}

	public static int textY(int slotY, int lineHeight) {
		return slotY + 24 - lineHeight - 2;
	}
}
