package zy.stb.feature.inventory;

/**
 * 「移动整组物品」与快捷键整理的纯判定逻辑。
 *
 * <p>只决定是否进入对应的处理分支；原版界面状态（{@code lastClickSlotWidget}、{@code doubleclick}、
 * {@code skipNextRelease}）的写入仍留在 Mixin 注入点原位，保证与原版行为一致。</p>
 */
public final class QuickMoveHandler {

	private QuickMoveHandler() {
	}

	/** 按下鼠标左键时是否进入「移动整组物品」：功能开启、左键、快捷键按住且鼠标上没拿物品。 */
	public static boolean shouldStartQuickMove(boolean quickMoveEnabled, boolean leftMouse, boolean keyDown,
			boolean carriedEmpty) {
		return quickMoveEnabled && leftMouse && keyDown && carriedEmpty;
	}

	/** 拖动鼠标时是否按「移动整组物品」处理：功能开启、左键且快捷键按住。 */
	public static boolean shouldDragQuickMove(boolean quickMoveEnabled, boolean leftMouse, boolean keyDown) {
		return quickMoveEnabled && leftMouse && keyDown;
	}

	/** 按下整理快捷键时是否触发整理：功能开启、非按键重复、焦点不在输入框且键位匹配。 */
	public static boolean shouldSortOnHotkey(boolean enabled, boolean repeat, boolean focusedEditBox,
			boolean keyMatches) {
		return enabled && !repeat && !focusedEditBox && keyMatches;
	}

	/** 拖动进入新槽位时是否需要发送一次整组快速移动：槽位有物品且与上次处理的槽位不同。 */
	public static boolean shouldQuickMoveSlot(boolean hasItem, boolean sameAsLastSlot) {
		return hasItem && !sameAsLastSlot;
	}
}
