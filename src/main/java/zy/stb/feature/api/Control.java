package zy.stb.feature.api;

import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.Supplier;

/**
 * 详情页控件描述符：功能通过 {@link Feature#controls()} 声明自己的详情页控件，
 * 界面层按声明顺序以两列网格布局绘制并处理交互，不再按功能枚举分支。
 *
 * <p>描述符只携带读写行为的回调，不直接依赖界面类；所有回调都在界面线程（绘制 / 点击时）调用。</p>
 */
public sealed interface Control
		permits Control.MainToggle, Control.NamedToggle, Control.Choice, Control.KeyBind, Control.Input {

	/** 主开关（控制功能自身的 enabled）。{@code fullWidth} 为 true 时占满整行。 */
	record MainToggle(boolean fullWidth) implements Control {
	}

	/** 带独立状态的子开关（如「头顶名后显示」「描边」等）。 */
	record NamedToggle(String labelKey, BooleanSupplier getter, Runnable toggle) implements Control {
	}

	/** 点击后循环切换取值的按钮（排序模式、进度窗口大小、描边预设等）。{@code text} 返回完整显示文案。 */
	record Choice(Supplier<String> text, Runnable cycle) implements Control {
	}

	/** 快捷键栏：点击后进入改键等待状态，录制到的按键名交给 {@code setKey} 写入配置。 */
	record KeyBind(String labelKey, Supplier<String> keyName, Consumer<String> setKey) implements Control {
	}

	/**
	 * 数字输入框（+ 保存按钮）。{@code value} 返回当前已保存值的规范文本，
	 * {@code apply} 按输入框文本写回配置（非法文本保持原值）。
	 */
	record Input(String labelKey, int maxLength, boolean allowDot, boolean allowMinus,
			Layout layout, Supplier<String> value, Consumer<String> apply) implements Control {

		/** 输入框在一行中的布局方式。 */
		public enum Layout {
			/** 半行宽，无保存按钮（与同一详情页中带保存按钮的输入框共用一次保存）。 */
			HALF,
			/** 半行宽，右侧附保存按钮。 */
			HALF_WITH_SAVE,
			/** 占满整行（跨两列），右侧附保存按钮。 */
			FULL_ROW_WITH_SAVE
		}
	}

	static MainToggle mainToggle() {
		return new MainToggle(false);
	}

	static MainToggle mainToggleFull() {
		return new MainToggle(true);
	}

	static NamedToggle namedToggle(String labelKey, BooleanSupplier getter, Runnable toggle) {
		return new NamedToggle(labelKey, getter, toggle);
	}

	static Choice choice(Supplier<String> text, Runnable cycle) {
		return new Choice(text, cycle);
	}

	static KeyBind keyBind(String labelKey, Supplier<String> keyName, Consumer<String> setKey) {
		return new KeyBind(labelKey, keyName, setKey);
	}

	static Input input(String labelKey, int maxLength, boolean allowDot, boolean allowMinus,
			Input.Layout layout, Supplier<String> value, Consumer<String> apply) {
		return new Input(labelKey, maxLength, allowDot, allowMinus, layout, value, apply);
	}

	/** 倍率转成输入框文字：整数不带小数点。 */
	static String formatNumber(double value) {
		if (value == Math.rint(value) && Math.abs(value) < 1e15) return Long.toString((long) value);
		return Double.toString(value);
	}

	/** 解析正数输入；非法或非正时返回 fallback。 */
	static double parsePositiveDouble(String text, double fallback) {
		try {
			double value = Double.parseDouble(text);
			return Double.isFinite(value) && value > 0 ? value : fallback;
		} catch (NumberFormatException e) {
			return fallback;
		}
	}

	/** 解析整数输入；非法时返回 {@code null}。 */
	static Integer parseIntOrNull(String text) {
		try {
			return Integer.parseInt(text);
		} catch (NumberFormatException e) {
			return null;
		}
	}
}
