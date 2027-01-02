package zy.stb.feature.hud;

/**
 * 状态效果图标网格排布的位置计算：按原版规则对每个已显示的效果计数并返回槽位坐标，
 * 由混入按顺序绘制。
 */
public final class EffectTimerLayout {
	private EffectTimerLayout() {
	}

	/** 排布累加器：与原版绘制循环同步调用 {@link #next} 得到每个已显示效果的槽位。 */
	public static final class Cursor {
		private final int baseX;
		private final int baseY;
		private int beneficialCount;
		private int harmfulCount;

		public Cursor(int baseX, int baseY) {
			this.baseX = baseX;
			this.baseY = baseY;
		}

		/**
		 * 为一个已显示的效果占用下一个槽位并返回坐标。
		 *
		 * @param beneficial 是否有益效果（有害效果排在第一行下方 26px）
		 */
		public EffectTimerText.Slot next(boolean beneficial) {
			return beneficial
					? EffectTimerText.slot(baseX, baseY, true, ++beneficialCount)
					: EffectTimerText.slot(baseX, baseY, false, ++harmfulCount);
		}
	}
}
