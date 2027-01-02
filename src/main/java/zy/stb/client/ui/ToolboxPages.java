package zy.stb.client.ui;

import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.resources.language.I18n;

import zy.stb.SimpleToolbox;
import zy.stb.client.ui.LayoutSpec.AccentColor;
import zy.stb.client.ui.LayoutSpec.Palette;
import zy.stb.client.ui.ToolboxCanvas.Bounds;
import zy.stb.feature.CustomCrosshairFeature;
import zy.stb.feature.CustomOutlineFeature;
import zy.stb.feature.api.Control;
import zy.stb.feature.api.DetailSection;
import zy.stb.feature.api.Feature;
import zy.stb.feature.api.FeatureRegistry;

/**
 * 工具箱内部页面集合：左侧边栏、卡片列表页、功能详情页与外观设置页统一作为静态嵌套类管理。
 * 所有页面均用 GuiGraphicsExtractor 纯代码直角绘制，文案跟随游戏语言（I18n）。
 */
public final class ToolboxPages {
	private static final String TOGGLE_ON_KEY = "gui.simple-toolbox.content.toggle.on";
	private static final String TOGGLE_OFF_KEY = "gui.simple-toolbox.content.toggle.off";
	private static final String SAVE_KEY = "gui.simple-toolbox.content.save";
	private static final String WAITING_KEY = "gui.simple-toolbox.content.keybind.waiting";

	private ToolboxPages() {
	}

	/** 左侧边栏：顶部「收藏 / 全部」、底部「设置」、底部快捷键提示与分隔线，全部直角绘制。 */
	public static final class Sidebar {
		private static final String HINT_KEY = "gui.simple-toolbox.sidebar.hint";
		private static final String[] TOP_LABEL_KEYS = {
				"gui.simple-toolbox.sidebar.favorites",
				"gui.simple-toolbox.sidebar.all"
		};
		private static final String SETTINGS_LABEL_KEY = "gui.simple-toolbox.sidebar.settings";

		/** 默认选中「全部」页签，打开即可看到全部功能卡片 */
		private int selectedItem = LayoutSpec.ALL_TAB;
		private final Bounds[] itemBounds = { new Bounds(), new Bounds(), new Bounds() };

		public int selectedItem() {
			return selectedItem;
		}

		public String selectedLabel() {
			return I18n.get(selectedItem < TOP_LABEL_KEYS.length ? TOP_LABEL_KEYS[selectedItem] : SETTINGS_LABEL_KEY);
		}

		/** 点击命中页签区域时返回 true 并切换选中项。 */
		public boolean click(float designX, float designY) {
			for (int i = 0; i < itemBounds.length; i++) {
				if (itemBounds[i].contains(designX, designY)) {
					selectedItem = i;
					return true;
				}
			}
			return false;
		}

		public void draw(ToolboxCanvas c, float mx, float my) {
			Palette t = c.palette;
			c.rect(LayoutSpec.SIDEBAR_LEFT, LayoutSpec.TOP, LayoutSpec.SIDEBAR_WIDTH,
					LayoutSpec.BOTTOM - LayoutSpec.TOP, t.sidebarBackground(), 0);
			c.fillMul(LayoutSpec.SIDEBAR_RIGHT, LayoutSpec.TOP, 2f, LayoutSpec.BOTTOM - LayoutSpec.TOP,
					t.panelBorder(), c.opacity);

			for (int i = 0; i < TOP_LABEL_KEYS.length; i++) {
				float centerY = LayoutSpec.SIDEBAR_INNER_TOP + LayoutSpec.SIDEBAR_ITEM_HEIGHT / 2f
						+ i * LayoutSpec.SIDEBAR_ITEM_SPACING;
				drawItem(c, TOP_LABEL_KEYS[i], i, centerY, mx, my);
			}
			drawHintAndDivider(c);
			drawItem(c, SETTINGS_LABEL_KEY, TOP_LABEL_KEYS.length, settingsCenterY(c), mx, my);
		}

		private void drawItem(ToolboxCanvas c, String labelKey, int index, float centerY, float mx, float my) {
			Palette t = c.palette;
			Bounds bounds = itemBounds[index].set(
					LayoutSpec.SIDEBAR_LEFT + LayoutSpec.SIDEBAR_ITEM_MARGIN_X,
					centerY - LayoutSpec.SIDEBAR_ITEM_HEIGHT / 2f,
					LayoutSpec.SIDEBAR_WIDTH - LayoutSpec.SIDEBAR_ITEM_MARGIN_X * 2f,
					LayoutSpec.SIDEBAR_ITEM_HEIGHT);

			boolean selected = index == selectedItem;
			boolean hovered = bounds.contains(mx, my);
			if (selected || hovered) {
				int bg = selected ? t.selectedBackground() : t.hoverBackground();
				c.rect(bounds.x, bounds.y, bounds.w, bounds.h, bg, 0);
			}
			if (selected) {
				float barH = bounds.h * 0.56f;
				c.rect(bounds.x, bounds.y + (bounds.h - barH) * 0.5f,
						LayoutSpec.SIDEBAR_ACCENT_BAR_WIDTH, barH, t.accentStrong(), 0);
			}
			int color = selected ? t.accentStrong() : (hovered ? t.textPrimary() : t.textMuted());
			float textX = LayoutSpec.SIDEBAR_LEFT + LayoutSpec.SIDEBAR_PADDING;
			float textY = c.centeredTextY(bounds.y, bounds.h, c.bodyScale);
			c.textBody(textX, textY, color, I18n.get(labelKey));
		}

		private void drawHintAndDivider(ToolboxCanvas c) {
			Palette t = c.palette;
			String hint = I18n.get(HINT_KEY);
			float lineH = c.bodyLineH();
			float hintTopY = LayoutSpec.BOTTOM - LayoutSpec.SIDEBAR_HINT_BOTTOM_PADDING - lineH;
			float dividerY = hintTopY - LayoutSpec.SIDEBAR_DIVIDER_GAP;
			c.fill(LayoutSpec.SIDEBAR_LEFT, dividerY, LayoutSpec.SIDEBAR_WIDTH, 1f, t.sidebarDivider());

			float textW = c.textWidthDesign(hint, c.bodyScale);
			float x = LayoutSpec.SIDEBAR_LEFT + (LayoutSpec.SIDEBAR_WIDTH - textW) * 0.5f;
			c.textBody(x, hintTopY, t.hintText(), hint);
		}

		private float settingsCenterY(ToolboxCanvas c) {
			float lineH = c.bodyLineH();
			float hintTopY = LayoutSpec.BOTTOM - LayoutSpec.SIDEBAR_HINT_BOTTOM_PADDING - lineH;
			return (hintTopY - LayoutSpec.SIDEBAR_DIVIDER_GAP) - LayoutSpec.SIDEBAR_ITEM_DIVIDER_GAP
					- LayoutSpec.SIDEBAR_ITEM_HEIGHT / 2f;
		}
	}

	/**
	 * 卡片列表页：标题、统计、分割线、3 列直角卡片网格、正方形收藏标记与视口滚动裁剪。
	 * 卡片开关状态来自真实 Feature 接口，点击卡片主体进入详情页，点击右上角正方形切换收藏。
	 */
	public static final class ListPage {
		private float listScroll;
		private int listTab = -1;
		private float listTop;
		private float listBottom;
		private float listMaxScroll;
		private final List<Bounds> cardBounds = new ArrayList<>();
		private final List<Bounds> favBounds = new ArrayList<>();
		private final List<Feature> shownCards = new ArrayList<>();

		public void clearViewport() {
			listTop = 0f;
			listBottom = 0f;
			listMaxScroll = 0f;
			shownCards.clear();
		}

		/** 当前页签对应的功能列表：「全部」按注册表顺序，「收藏」按收藏集合过滤并保持固定顺序。 */
		public static List<Feature> featuresForTab(int tab) {
			List<Feature> all = FeatureRegistry.all();
			if (tab == LayoutSpec.ALL_TAB) return all;
			List<Feature> filtered = new ArrayList<>();
			for (Feature f : all) {
				if (UiState.isFavorite(f.id())) filtered.add(f);
			}
			return filtered;
		}

		/**
		 * 处理列表页点击：右上角正方形收藏标记优先于卡片主体。
		 * 返回被点击打开详情页的功能；仅切换收藏或未命中时返回 null。
		 */
		public Feature click(int tab, float designX, float designY) {
			if (designY < listTop || designY >= listBottom) return null;
			for (int i = 0; i < favBounds.size() && i < shownCards.size(); i++) {
				if (favBounds.get(i).contains(designX, designY)) {
					UiState.toggleFavorite(shownCards.get(i).id());
					return null;
				}
			}
			for (int i = 0; i < cardBounds.size() && i < shownCards.size(); i++) {
				if (cardBounds.get(i).contains(designX, designY)) {
					return shownCards.get(i);
				}
			}
			return null;
		}

		public boolean scroll(float designX, float designY, float wheel) {
			if (wheel == 0f || !(listBottom > listTop)) return false;
			if (designX < LayoutSpec.LEFT || designX > LayoutSpec.RIGHT
					|| designY < LayoutSpec.TOP || designY > LayoutSpec.BOTTOM) return false;
			if (listMaxScroll > 0f) {
				listScroll = Math.max(0f, Math.min(listMaxScroll, listScroll - wheel * LayoutSpec.LIST_SCROLL_STEP));
			}
			return true;
		}

		public void draw(ToolboxCanvas c, List<Feature> features, String title, int tab, float mx, float my) {
			Palette t = c.palette;
			if (tab != listTab) {
				listTab = tab;
				listScroll = 0f;
			}
			c.textHeading(LayoutSpec.INNER_LEFT, LayoutSpec.INNER_TOP, t.textPrimary(), title);
			if (features.isEmpty()) {
				clearViewport();
				if (tab == LayoutSpec.FAVORITES_TAB) {
					float emptyY = LayoutSpec.INNER_TOP + c.headingLineH() + LayoutSpec.TITLE_SUMMARY_GAP;
					c.textBody(LayoutSpec.INNER_LEFT, emptyY, t.textMuted(),
							I18n.get("gui.simple-toolbox.content.favorites.empty"));
				}
				return;
			}

			int enabledCount = 0;
			for (Feature f : features) if (f.isEnabled()) enabledCount++;
			float summaryY = LayoutSpec.INNER_TOP + c.headingLineH() + LayoutSpec.TITLE_SUMMARY_GAP;
			c.textBody(LayoutSpec.INNER_LEFT, summaryY, t.textMuted(),
					I18n.get("gui.simple-toolbox.content.summary", features.size(), enabledCount));

			float dividerY = summaryY + c.bodyLineH() + LayoutSpec.SUMMARY_DIVIDER_GAP;
			c.fill(LayoutSpec.INNER_LEFT, dividerY, LayoutSpec.INNER_RIGHT - LayoutSpec.INNER_LEFT,
					LayoutSpec.DIVIDER_HEIGHT, t.contentDivider());
			float gridTop = dividerY + LayoutSpec.DIVIDER_HEIGHT + LayoutSpec.DIVIDER_CARDS_GAP;

			int rows = (features.size() + LayoutSpec.CARD_COLUMNS - 1) / LayoutSpec.CARD_COLUMNS;
			float contentHeight = rows * LayoutSpec.CARD_HEIGHT + (rows - 1) * LayoutSpec.CARD_GAP;
			float viewportHeight = LayoutSpec.INNER_BOTTOM - gridTop;
			listTop = gridTop;
			listBottom = LayoutSpec.INNER_BOTTOM;
			listMaxScroll = Math.max(0f, contentHeight - viewportHeight);
			listScroll = Math.max(0f, Math.min(listMaxScroll, listScroll));

			drawCards(c, features, gridTop, mx, my);
			drawScrollbar(c, viewportHeight);
		}

		private void drawCards(ToolboxCanvas c, List<Feature> features, float gridTop, float mx, float my) {
			Palette t = c.palette;
			shownCards.clear();
			shownCards.addAll(features);
			ensureBoundsCapacity(features.size());

			// 视口裁剪框固定在视口原位（内部已抵消内容区过渡位移）
			c.enableViewportScissor(LayoutSpec.INNER_LEFT - 2f, listTop - 2f,
					LayoutSpec.INNER_RIGHT + 2f, listBottom + 2f);
			try {
				float gridWidth = LayoutSpec.INNER_RIGHT - LayoutSpec.INNER_LEFT;
				float cardWidth = (int) ((gridWidth - LayoutSpec.CARD_GAP * (LayoutSpec.CARD_COLUMNS - 1)) / LayoutSpec.CARD_COLUMNS);
				for (int i = 0; i < features.size(); i++) {
					Feature card = features.get(i);
					float x = LayoutSpec.INNER_LEFT + (i % LayoutSpec.CARD_COLUMNS) * (cardWidth + LayoutSpec.CARD_GAP);
					float y = gridTop + (i / LayoutSpec.CARD_COLUMNS) * (LayoutSpec.CARD_HEIGHT + LayoutSpec.CARD_GAP) - listScroll;
					if (y + LayoutSpec.CARD_HEIGHT <= listTop || y >= listBottom) {
						cardBounds.get(i).set(0f, 0f, 0f, 0f);
						favBounds.get(i).set(0f, 0f, 0f, 0f);
						continue;
					}
					cardBounds.get(i).set(x, y, cardWidth, LayoutSpec.CARD_HEIGHT);
					boolean hovered = my >= listTop && my < listBottom
							&& mx >= x && mx < x + cardWidth && my >= y && my < y + LayoutSpec.CARD_HEIGHT;
					boolean enabled = card.isEnabled();
					c.rect(x, y, cardWidth, LayoutSpec.CARD_HEIGHT,
							enabled ? t.accentCardSoft() : (hovered ? t.cardHoverBackground() : t.cardBackground()),
							enabled ? t.accentStrong() : (hovered ? t.cardHoverBorder() : t.cardBorder()));

					drawCardContent(c, card, x, y, cardWidth, t);
					drawFavoriteMark(c, card, x, y, cardWidth, mx, my, i, t);
				}
			} finally {
				c.graphics().disableScissor();
			}
		}

		private void drawCardContent(ToolboxCanvas c, Feature card, float x, float y, float cardWidth, Palette t) {
			float contentX = x + LayoutSpec.CARD_PADDING;
			float contentY = y + LayoutSpec.CARD_PADDING;
			c.textHeading(contentX, contentY, t.textPrimary(), I18n.get(card.titleKey()));
			float dy = contentY + c.headingLineH() + LayoutSpec.CARD_TITLE_DESC_GAP;
			float maxDescWidth = cardWidth - 2f * LayoutSpec.CARD_PADDING;
			for (String line : c.wrapText(I18n.get(card.descriptionKey()), maxDescWidth, c.bodyScale)) {
				c.textBody(contentX, dy, t.textMuted(), line);
				dy += c.bodyLineH() + LayoutSpec.CARD_DESC_LINE_GAP;
			}
		}

		/** 预分配并复用命中矩形，避免列表每帧反复创建对象。 */
		private void ensureBoundsCapacity(int count) {
			while (cardBounds.size() < count) cardBounds.add(new Bounds());
			while (favBounds.size() < count) favBounds.add(new Bounds());
		}

		/** 右上角正方形收藏标记：与标题行垂直居中，未收藏空心、悬浮强调色、已收藏实心。 */
		private void drawFavoriteMark(ToolboxCanvas c, Feature card, float cardX, float cardY, float cardWidth,
				float mx, float my, int index, Palette t) {
			float size = LayoutSpec.FAV_MARK_SIZE;
			float bx = cardX + cardWidth - LayoutSpec.CARD_PADDING - size;
			float by = cardY + LayoutSpec.CARD_PADDING + (c.headingLineH() - size) * 0.5f;
			float hitPad = LayoutSpec.FAV_HIT_PADDING;
			favBounds.get(index).set(bx - hitPad, by - hitPad, size + hitPad * 2f, size + hitPad * 2f);

			boolean hovered = my >= listTop && my < listBottom && favBounds.get(index).contains(mx, my);
			boolean active = UiState.isFavorite(card.id());
			int color = (active || hovered) ? t.accent() : t.textMuted();
			c.square(bx, by, size, active, color);
		}

		private void drawScrollbar(ToolboxCanvas c, float viewportHeight) {
			if (listMaxScroll <= 0f || viewportHeight <= 0f) return;
			Palette t = c.palette;
			float width = 4f;
			float thumbHeight = Math.max(32f, viewportHeight * viewportHeight / (viewportHeight + listMaxScroll));
			float travel = Math.max(0f, viewportHeight - thumbHeight);
			float y = listTop + listScroll / listMaxScroll * travel;
			c.fill(LayoutSpec.RIGHT - 18f, y, width, thumbHeight, t.accentStrong());
		}
	}

	/**
	 * 功能详情页：按 Feature.detailSection() 声明式描述符纯代码直角绘制全部控件并处理交互。
	 * 普通控件按两列网格排布；自定义描边色板与 12 准星样式网格为两种专用区块。
	 */
	public static final class DetailPage {
		private final Map<Control.Input, InputField> inputFields = new IdentityHashMap<>();
		private final List<ClickRegion> clickPool = new ArrayList<>();
		private final List<SliderRegion> sliderPool = new ArrayList<>();
		private int clickCount;
		private int sliderCount;
		private final Bounds saveBounds = new Bounds();
		private SliderRegion activeSlider;
		private Feature activeFeature;
		private float detailScroll;
		private float viewTop;
		private float viewBottom;
		private float maxScroll;

		/** 当前正在等待录制按键的 KeyBind 控件描述符；未在改键时为 null */
		public Control.KeyBind binding;
		/** 自定义描边当前正在编辑的色板槽位（0 ~ PALETTE_SIZE-1） */
		public int outlineSlot;

		private static final class InputField {
			final int maxLength;
			final boolean allowDot;
			final boolean allowMinus;
			final StringBuilder text = new StringBuilder();
			final Bounds bounds = new Bounds();
			boolean focused;
			String preedit = "";

			InputField(Control.Input spec) {
				this.maxLength = spec.maxLength();
				this.allowDot = spec.allowDot();
				this.allowMinus = spec.allowMinus();
			}

			void setText(String value) {
				text.setLength(0);
				text.append(value);
				preedit = "";
			}

			void clearFocus() {
				focused = false;
				preedit = "";
			}

			void backspace() {
				if (!text.isEmpty()) text.deleteCharAt(text.length() - 1);
			}

			/** 字符过滤：全角数字/句点/减号转半角，按 allowDot、allowMinus、maxLength 约束接受。 */
			void accept(int cp) {
				if (cp >= '０' && cp <= '９') cp = '0' + (cp - '０');
				else if (cp == '．' || cp == '。') cp = '.';
				else if (cp == '－' || cp == '−' || cp == '—') cp = '-';
				char c = (char) cp;
				if (allowDot && c == '.' && text.indexOf(".") < 0 && text.length() < maxLength) text.append('.');
				else if (allowMinus && c == '-' && text.isEmpty() && text.length() < maxLength) text.append('-');
				else if (c >= '0' && c <= '9' && text.length() < maxLength) text.append(c);
			}
		}

		/** 可点击控件命中区域（池化复用） */
		private static final class ClickRegion {
			final Bounds bounds = new Bounds();
			Runnable action;
			boolean hitsInput;
			InputField input;
		}

		/** 滑条命中与轨道几何（池化复用） */
		private static final class SliderRegion {
			final Bounds bounds = new Bounds();
			float trackX;
			float trackWidth;
			java.util.function.Consumer<Float> onChange;

			void apply(float designX) {
				if (trackWidth <= 0f || onChange == null) return;
				float f = Math.max(0f, Math.min(1f, (designX - trackX) / trackWidth));
				onChange.accept(f);
			}
		}

		private ClickRegion nextClick(Runnable action) {
			if (clickCount >= clickPool.size()) clickPool.add(new ClickRegion());
			ClickRegion r = clickPool.get(clickCount++);
			r.bounds.set(0f, 0f, 0f, 0f);
			r.action = action;
			r.hitsInput = false;
			r.input = null;
			return r;
		}

		private SliderRegion nextSlider() {
			if (sliderCount >= sliderPool.size()) sliderPool.add(new SliderRegion());
			SliderRegion s = sliderPool.get(sliderCount++);
			s.bounds.set(0f, 0f, 0f, 0f);
			return s;
		}

		public boolean hasBinding() {
			return binding != null;
		}

		public void cancelBinding() {
			binding = null;
		}

		public boolean hasFocus() {
			return focusedField() != null;
		}

		public void reset() {
			detailScroll = 0f;
			activeSlider = null;
			binding = null;
			clearAllInputFocus();
		}

		public void clearAllInputFocus() {
			for (InputField f : inputFields.values()) f.clearFocus();
		}

		public void resetInputTexts(Feature feature) {
			if (feature == null) return;
			for (Control ctrl : feature.controls()) {
				if (ctrl instanceof Control.Input input) {
					fieldFor(input).setText(input.value().get());
				}
			}
		}

		public void clearInputFocus(Feature feature) {
			clearAllInputFocus();
			if (feature != null) resetInputTexts(feature);
		}

		private InputField focusedField() {
			for (InputField f : inputFields.values()) {
				if (f.focused) return f;
			}
			return null;
		}

		/** 供输入法候选框定位使用的设计稿命中矩形；无聚焦输入框时返回 null。 */
		public Bounds focusedBounds() {
			InputField f = focusedField();
			return f != null ? f.bounds : null;
		}

		private InputField fieldFor(Control.Input ctrl) {
			return inputFields.computeIfAbsent(ctrl, InputField::new);
		}

		private boolean isDirty(Feature feature) {
			for (Control ctrl : feature.controls()) {
				if (ctrl instanceof Control.Input input) {
					if (!fieldFor(input).text.toString().equals(input.value().get())) return true;
				}
			}
			return false;
		}

		private void saveInputs(Feature feature) {
			for (Control ctrl : feature.controls()) {
				if (ctrl instanceof Control.Input input) {
					input.apply().accept(fieldFor(input).text.toString());
				}
			}
			resetInputTexts(feature);
		}

		private void focusInput(InputField field) {
			for (InputField other : inputFields.values()) {
				if (other != field) other.clearFocus();
			}
			field.focused = true;
			field.preedit = "";
			binding = null;
		}

		public boolean click(Feature feature, float designX, float designY) {
			activeFeature = feature;
			// 1) 滑条优先
			for (int i = 0; i < sliderCount; i++) {
				SliderRegion s = sliderPool.get(i);
				if (s.bounds.contains(designX, designY)) {
					activeSlider = s;
					s.apply(designX);
					return true;
				}
			}
			// 2) 保存按钮（优先于输入框区域）
			if (saveBounds.w > 0f && saveBounds.contains(designX, designY)) {
				saveInputs(feature);
				return true;
			}
			// 3) 登记的可点击控件（按钮/开关/快捷键/色板槽/色块/准星格/输入框区域）
			for (int i = 0; i < clickCount; i++) {
				ClickRegion r = clickPool.get(i);
				if (r.bounds.contains(designX, designY)) {
					if (r.hitsInput && r.input != null) {
						focusInput(r.input);
					} else if (r.action != null) {
						r.action.run();
					}
					return true;
				}
			}
			// 4) 空白处：取消输入焦点并丢弃未保存输入
			clearInputFocus(feature);
			return true;
		}

		public void drag(float designX) {
			if (activeSlider != null) activeSlider.apply(designX);
		}

		public void endDrag() {
			activeSlider = null;
		}

		public boolean isDragging() {
			return activeSlider != null;
		}

		public boolean scroll(float designX, float designY, float wheel) {
			if (wheel == 0f || maxScroll <= 0f) return false;
			if (designX < LayoutSpec.LEFT || designX > LayoutSpec.RIGHT
					|| designY < LayoutSpec.TOP || designY > LayoutSpec.BOTTOM) return false;
			detailScroll = Math.max(0f, Math.min(maxScroll, detailScroll - wheel * LayoutSpec.LIST_SCROLL_STEP));
			return true;
		}

		public void setPreedit(String text) {
			InputField f = focusedField();
			if (f != null) f.preedit = text == null ? "" : text;
		}

		/** 键盘处理：改键录制优先（Esc 取消改键，其余按键写入键位名），其次输入框退格。 */
		public boolean keyPressed(KeyEvent event) {
			if (binding != null) {
				if (event.repeat()) return true;
				if (event.key() == InputConstants.KEY_ESCAPE) {
					binding = null;
					return true;
				}
				String name = InputConstants.getKey(event).getName();
				Control.KeyBind target = binding;
				target.setKey().accept(name);
				binding = null;
				return true;
			}
			InputField f = focusedField();
			if (f == null) return false;
			if (event.key() == InputConstants.KEY_BACKSPACE) {
				f.backspace();
				return true;
			}
			return false;
		}

		public boolean charTyped(CharacterEvent event) {
			InputField f = focusedField();
			if (f == null) return false;
			f.accept(event.codepoint());
			return true;
		}

		public void draw(ToolboxCanvas c, Feature feature, float mx, float my) {
			if (activeFeature != feature) {
				reset();
				activeFeature = feature;
				resetInputTexts(feature);
			}
			Palette t = c.palette;
			c.textHeading(LayoutSpec.INNER_LEFT, LayoutSpec.INNER_TOP, t.textPrimary(), I18n.get(feature.titleKey()));
			float headerY = LayoutSpec.INNER_TOP + c.headingLineH() + LayoutSpec.TITLE_DESC_GAP;
			float maxDescWidth = LayoutSpec.INNER_RIGHT - LayoutSpec.INNER_LEFT;
			for (String line : c.wrapText(I18n.get(feature.detailKey()), maxDescWidth, c.bodyScale)) {
				c.textBody(LayoutSpec.INNER_LEFT, headerY, t.textMuted(), line);
				headerY += c.bodyLineH() + LayoutSpec.DESC_LINE_GAP;
			}
			float dividerY = headerY - LayoutSpec.DESC_LINE_GAP + LayoutSpec.SUMMARY_DIVIDER_GAP;
			c.fill(LayoutSpec.INNER_LEFT, dividerY, LayoutSpec.INNER_RIGHT - LayoutSpec.INNER_LEFT,
					LayoutSpec.DIVIDER_HEIGHT, t.contentDivider());
			float gridTop = dividerY + LayoutSpec.DIVIDER_HEIGHT + LayoutSpec.DIVIDER_CARDS_GAP;

			// 视口滚动计算：固定表头与分割线不动，下方控件区在视口内滚动
			clickCount = 0;
			sliderCount = 0;
			saveBounds.set(0f, 0f, 0f, 0f);

			float estimateBottom = gridTop + estimateHeight(feature);
			maxScroll = Math.max(0f, estimateBottom - LayoutSpec.INNER_BOTTOM);
			detailScroll = Math.max(0f, Math.min(maxScroll, detailScroll));
			viewTop = gridTop;
			viewBottom = LayoutSpec.INNER_BOTTOM;

			float rowTop = gridTop - detailScroll;
			float controlWidth = (int) ((LayoutSpec.INNER_RIGHT - LayoutSpec.INNER_LEFT - LayoutSpec.CONTROL_GAP) / 2f);
			float leftX = LayoutSpec.INNER_LEFT;
			float rightX = leftX + controlWidth + LayoutSpec.CONTROL_GAP;
			float rowStep = LayoutSpec.CONTROL_HEIGHT + LayoutSpec.CONTROL_GAP;

			c.enableViewportScissor(LayoutSpec.INNER_LEFT - 2f, viewTop - 2f,
					LayoutSpec.INNER_RIGHT + 2f, viewBottom + 2f);
			try {
				DetailSection section = feature.detailSection();
				if (section instanceof DetailSection.CrosshairGrid) {
					drawToggle(c, feature, leftX, rowTop, LayoutSpec.INNER_RIGHT - LayoutSpec.INNER_LEFT, mx, my, t);
					drawCrosshairGrid(c, rowTop + rowStep, mx, my, t);
				} else if (section instanceof DetailSection.CustomOutlinePalette) {
					drawCustomOutline(c, feature, rowTop, leftX, rightX, controlWidth, rowStep, mx, my, t);
				} else {
					drawControlsGrid(c, feature, section instanceof DetailSection.Controls cs ? cs.controls() : List.of(),
							rowTop, leftX, rightX, controlWidth, rowStep, mx, my, t);
				}
			} finally {
				c.graphics().disableScissor();
			}
		}

		/** 估算控件区内容总高度（用于滚轮范围计算）。 */
		private float estimateHeight(Feature feature) {
			DetailSection section = feature.detailSection();
			if (section instanceof DetailSection.CrosshairGrid) return LayoutSpec.CONTROL_HEIGHT + LayoutSpec.CONTROL_GAP + 420f;
			if (section instanceof DetailSection.CustomOutlinePalette) {
				return 7f * LayoutSpec.CONTROL_HEIGHT + 6f * LayoutSpec.CONTROL_GAP + 2f * 16f + 80f + 40f;
			}
			List<Control> controls = section instanceof DetailSection.Controls cs ? cs.controls() : List.of();
			int rows = 0;
			int col = 0;
			for (Control ctrl : controls) {
				boolean full = ctrl instanceof Control.MainToggle mt && mt.fullWidth()
						|| ctrl instanceof Control.Input in && in.layout() == Control.Input.Layout.FULL_ROW_WITH_SAVE;
				if (full) {
					if (col != 0) { rows++; col = 0; }
					rows++;
				} else {
					col++;
					if (col >= 2) { col = 0; rows++; }
				}
			}
			if (col != 0) rows++;
			return rows * (LayoutSpec.CONTROL_HEIGHT + LayoutSpec.CONTROL_GAP);
		}

		private void drawControlsGrid(ToolboxCanvas c, Feature feature, List<Control> controls,
			float rowTop, float leftX, float rightX, float controlWidth, float rowStep, float mx, float my, Palette t) {
			float rightInputWidth = controlWidth - LayoutSpec.SAVE_BUTTON_WIDTH - LayoutSpec.CONTROL_GAP;
			int row = 0;
			int col = 0;
			for (Control ctrl : controls) {
				float cy = rowTop + row * rowStep;
				float cx = col == 0 ? leftX : rightX;
				if (ctrl instanceof Control.MainToggle mt) {
					if (mt.fullWidth()) {
						if (col != 0) { row++; col = 0; cy = rowTop + row * rowStep; }
						drawToggle(c, feature, leftX, cy, LayoutSpec.INNER_RIGHT - LayoutSpec.INNER_LEFT, mx, my, t);
						row++; col = 0;
					} else {
						drawToggle(c, feature, cx, cy, controlWidth, mx, my, t);
						if (++col >= 2) { col = 0; row++; }
					}
				} else if (ctrl instanceof Control.NamedToggle nt) {
					boolean on = nt.getter().getAsBoolean();
					String label = I18n.get(nt.labelKey(), I18n.get(on ? TOGGLE_ON_KEY : TOGGLE_OFF_KEY));
					drawToggleButton(c, cx, cy, controlWidth, on, label, nt.toggle(), mx, my, t);
					if (++col >= 2) { col = 0; row++; }
				} else if (ctrl instanceof Control.Choice ch) {
					drawTextButton(c, cx, cy, controlWidth, ch.text().get(), false, mx, my, ch.cycle(), t);
					if (++col >= 2) { col = 0; row++; }
				} else if (ctrl instanceof Control.KeyBind kb) {
					String label = kb == binding ? I18n.get(WAITING_KEY)
							: I18n.get(kb.labelKey(), keyDisplayName(kb.keyName().get()));
					drawButtonBox(c, cx, cy, controlWidth, label, kb == binding, mx, my);
					Control.KeyBind target = kb;
					nextClick(() -> startBind(feature, target)).bounds.set(cx, cy, controlWidth, LayoutSpec.CONTROL_HEIGHT);
					if (++col >= 2) { col = 0; row++; }
				} else if (ctrl instanceof Control.Input in) {
					InputField field = fieldFor(in);
					String label = in.labelKey() != null ? I18n.get(in.labelKey()) : null;
					switch (in.layout()) {
						case HALF -> {
							drawInput(c, field, label, cx, cy, controlWidth, t);
							if (++col >= 2) { col = 0; row++; }
						}
						case HALF_WITH_SAVE -> {
							drawInputWithSave(c, field, label, cx, cy, rightInputWidth, feature, mx, my, t);
							if (++col >= 2) { col = 0; row++; }
						}
						case FULL_ROW_WITH_SAVE -> {
							if (col != 0) { row++; col = 0; cy = rowTop + row * rowStep; }
							float fullInputWidth = (LayoutSpec.INNER_RIGHT - LayoutSpec.INNER_LEFT)
								- LayoutSpec.SAVE_BUTTON_WIDTH - LayoutSpec.CONTROL_GAP;
							drawInputWithSave(c, field, label, leftX, cy, fullInputWidth, feature, mx, my, t);
							row++; col = 0;
						}
					}
				}
			}
		}


		private void startBind(Feature feature, Control.KeyBind target) {
			clearInputFocus(feature);
			binding = target;
		}

		public static String keyDisplayName(String name) {
			if (name == null || name.isBlank()) return "?";
			try {
				return InputConstants.getKey(name).getDisplayName().getString();
			} catch (RuntimeException e) {
				return "?";
			}
		}

		// ---- 基础直角控件绘制 ----

		private void drawToggle(ToolboxCanvas c, Feature feature, float x, float y, float w, float mx, float my, Palette t) {
			boolean on = feature.isEnabled();
			String label = I18n.get(on ? TOGGLE_ON_KEY : TOGGLE_OFF_KEY);
			drawToggleButton(c, x, y, w, on, label, () -> feature.setEnabled(!feature.isEnabled()), mx, my, t);
		}

		private void drawToggleButton(ToolboxCanvas c, float x, float y, float w, boolean on, String label,
				Runnable action, float mx, float my, Palette t) {
			float h = LayoutSpec.CONTROL_HEIGHT;
			boolean hovered = mx >= x && mx < x + w && my >= y && my < y + h && my >= viewTop && my < viewBottom;
			if (on) {
				c.rect(x, y, w, h, t.accent(), hovered ? t.accentStrong() : t.accent());
			} else {
				c.rect(x, y, w, h, t.toggleOffBackground(), hovered ? t.accentStrong() : t.toggleOffBorder());
			}
			int color = on ? t.accentText() : t.textPrimary();
			drawCenteredText(c, x, y, w, h, color, label);
			nextClick(action).bounds.set(x, y, w, h);
		}

		private void drawTextButton(ToolboxCanvas c, float x, float y, float w, String label, boolean highlighted,
				float mx, float my, Runnable action, Palette t) {
			drawButtonBox(c, x, y, w, label, highlighted, mx, my);
			nextClick(action).bounds.set(x, y, w, LayoutSpec.CONTROL_HEIGHT);
		}

		private void drawButtonBox(ToolboxCanvas c, float x, float y, float w, String label, boolean highlighted,
				float mx, float my) {
			Palette t = c.palette;
			float h = LayoutSpec.CONTROL_HEIGHT;
			boolean hovered = mx >= x && mx < x + w && my >= y && my < y + h && my >= viewTop && my < viewBottom;
			boolean active = highlighted || hovered;
			c.rect(x, y, w, h, active ? t.accent() : t.buttonBackground(), active ? t.accentStrong() : t.inputBorder());
			drawCenteredText(c, x, y, w, h, active ? t.accentText() : t.buttonText(), label);
		}

		private void drawCenteredText(ToolboxCanvas c, float x, float y, float w, float h, int color, String label) {
			float tw = c.textWidthDesign(label, c.bodyScale);
			float tx = Math.max(x + 8f, x + (w - tw) * 0.5f);
			c.textBody(tx, c.centeredTextY(y, h, c.bodyScale), color, label);
		}

		/** 直角滑条绘制并登记拖动回调。 */
		private SliderRegion drawSlider(ToolboxCanvas c, float x, float y, float w, String label, String valueText,
				float defaultMarker, int value, float min, float max, float mx, float my,
				java.util.function.Consumer<Float> onChange, Palette t) {
			float h = LayoutSpec.CONTROL_HEIGHT;
			boolean hovered = mx >= x && mx < x + w && my >= y && my < y + h && my >= viewTop && my < viewBottom;
			c.rect(x, y, w, h, hovered ? t.buttonBackground() : t.inputBackground(),
					hovered ? t.accent() : t.inputBorder());

			float textY = c.centeredTextY(y, h, c.bodyScale);
			c.textBody(x + LayoutSpec.SLIDER_TEXT_PADDING, textY, t.textMuted(), label);
			float valueW = c.textWidthDesign(valueText, c.bodyScale);
			c.textBody(x + w - LayoutSpec.SLIDER_TEXT_PADDING - valueW, textY, t.textPrimary(), valueText);

			float labelW = c.textWidthDesign(label, c.bodyScale);
			float tx = x + LayoutSpec.SLIDER_TEXT_PADDING + labelW + LayoutSpec.INPUT_LABEL_GAP;
			float trackEnd = x + w - LayoutSpec.SLIDER_TEXT_PADDING - valueW - LayoutSpec.INPUT_LABEL_GAP;
			float tw = Math.max(4f, trackEnd - tx);

			float trackH = LayoutSpec.SLIDER_TRACK_HEIGHT;
			float trackY = y + (h - trackH) * 0.5f;
			c.fill(tx, trackY, tw, trackH, t.trackBackground());
			float fraction = Math.max(0f, Math.min(1f, (value - min) / (max - min)));
			if (fraction > 0.01f) {
				c.fill(tx, trackY, Math.max(trackH, tw * fraction), trackH, t.accent());
			}

			float markerFrac = (defaultMarker - min) / (max - min);
			if (markerFrac > 0f && markerFrac < 1f) {
				c.fill(tx + tw * markerFrac - 0.5f, trackY - 2f, 1f, trackH + 4f, Palette.withAlpha(t.textMuted(), 0.7f));
			}

			SliderRegion s = nextSlider();
			s.bounds.set(x, y, w, h);
			s.trackX = tx;
			s.trackWidth = tw;
			s.onChange = onChange;

			boolean active = activeSlider == s || hovered;
			float knobSize = LayoutSpec.SLIDER_KNOB_SIZE;
			c.square(tx + tw * fraction - knobSize * 0.5f, y + (h - knobSize) * 0.5f,
					knobSize, true, active ? t.accentStrong() : t.accent());
			return s;
		}

		/** 数字输入框：左侧标签文字、右侧数值右对齐绘制。 */
		private void drawInput(ToolboxCanvas c, InputField field, String label, float x, float y, float w, Palette t) {
			field.bounds.set(x, y, w, LayoutSpec.CONTROL_HEIGHT);
			float h = LayoutSpec.CONTROL_HEIGHT;
			c.rect(x, y, w, h, t.inputBackground(), field.focused ? t.accentStrong() : t.inputBorder());

			float ty = c.centeredTextY(y, h, c.bodyScale);
			float pad = LayoutSpec.INPUT_PADDING;
			float rightEdge = x + w - pad;
			float minValueX = x + pad;
			if (label != null && !label.isEmpty()) {
				c.textBody(x + pad, ty, t.textMuted(), label);
				minValueX += c.textWidthDesign(label, c.bodyScale) + LayoutSpec.INPUT_LABEL_GAP;
			}

			String value = field.text.toString();
			String display = value + field.preedit;
			float valueW = c.textWidthDesign(value, c.bodyScale);
			float totalW = c.textWidthDesign(display, c.bodyScale);
			float drawX = Math.max(minValueX, rightEdge - totalW);

			c.textBody(drawX, ty, t.textPrimary(), value);
			if (!field.preedit.isEmpty()) {
				c.textBody(drawX + valueW, ty, t.textMuted(), field.preedit);
			}
			if (field.focused && field.preedit.isEmpty() && (System.currentTimeMillis() / 500) % 2 == 0L) {
				float cursorX = Math.min(drawX + totalW + 1f, rightEdge - 2f);
				c.fill(cursorX, ty + 1f, 2f, Math.max(6f, c.bodyLineH() - 2f), t.textPrimary());
			}

			ClickRegion r = nextClick(null);
			r.hitsInput = true;
			r.input = field;
			r.bounds.set(x, y, w, h);
		}

		private void drawInputWithSave(ToolboxCanvas c, InputField field, String label, float x, float y, float w,
				Feature feature, float mx, float my, Palette t) {
			drawInput(c, field, label, x, y, w, t);
			float sx = x + w + LayoutSpec.CONTROL_GAP;
			saveBounds.set(sx, y, LayoutSpec.SAVE_BUTTON_WIDTH, LayoutSpec.CONTROL_HEIGHT);
			drawButtonBox(c, sx, y, LayoutSpec.SAVE_BUTTON_WIDTH, I18n.get(SAVE_KEY), isDirty(feature), mx, my);
		}

		// ---- 自定义描边专用区块 ----

		private void drawCustomOutline(ToolboxCanvas c, Feature feature, float rowTop, float leftX, float rightX,
				float controlWidth, float rowStep, float mx, float my, Palette t) {
			// 第 1 行：主开关 / 预设切换
			drawToggle(c, feature, leftX, rowTop, controlWidth, mx, my, t);
			int preset = CustomOutlineFeature.preset();
			String presetName = preset < 0
					? I18n.get("gui.simple-toolbox.content.customOutline.preset.custom")
					: I18n.get("gui.simple-toolbox.content.customOutline.preset." + preset);
			drawTextButton(c, rightX, rowTop, controlWidth,
					I18n.get("gui.simple-toolbox.content.customOutline.preset", presetName), false, mx, my,
					CustomOutlineFeature::cyclePreset, t);

			// 第 2 行：描边宽度 / 描边不透明度
			float row2 = rowTop + rowStep;
			float width = CustomOutlineFeature.width();
			drawSlider(c, leftX, row2, controlWidth,
					I18n.get("gui.simple-toolbox.content.customOutline.width"),
					String.format(Locale.ROOT, "%.1f", width),
					Math.round(CustomOutlineFeature.DEFAULT_WIDTH * 10f), Math.round(width * 10f),
					CustomOutlineFeature.MIN_WIDTH * 10f, CustomOutlineFeature.MAX_WIDTH * 10f, mx, my,
					f -> CustomOutlineFeature.setWidth(CustomOutlineFeature.MIN_WIDTH
							+ f * (CustomOutlineFeature.MAX_WIDTH - CustomOutlineFeature.MIN_WIDTH)), t);

			int opacityPercent = Math.round(CustomOutlineFeature.opacity() * 100f);
			drawSlider(c, rightX, row2, controlWidth,
					I18n.get("gui.simple-toolbox.content.customOutline.opacity"),
					I18n.get("gui.simple-toolbox.content.percent", opacityPercent),
					Math.round(CustomOutlineFeature.DEFAULT_OPACITY * 100f), opacityPercent,
					Math.round(CustomOutlineFeature.MIN_OPACITY * 100f), Math.round(CustomOutlineFeature.MAX_OPACITY * 100f),
					mx, my, f -> CustomOutlineFeature.setOpacity(CustomOutlineFeature.MIN_OPACITY
							+ f * (CustomOutlineFeature.MAX_OPACITY - CustomOutlineFeature.MIN_OPACITY)), t);

			// 第 3 行：彩虹速度（选择彩虹渐变预设时生效）
			float row3 = rowTop + rowStep * 2f;
			float speed = CustomOutlineFeature.rainbowSpeed();
			drawSlider(c, leftX, row3, controlWidth,
					I18n.get("gui.simple-toolbox.content.customOutline.speed"),
					String.format(Locale.ROOT, "%.1f", speed),
					Math.round(CustomOutlineFeature.DEFAULT_SPEED * 10f), Math.round(speed * 10f),
					CustomOutlineFeature.MIN_SPEED * 10f, CustomOutlineFeature.MAX_SPEED * 10f, mx, my,
					f -> CustomOutlineFeature.setRainbowSpeed(CustomOutlineFeature.MIN_SPEED
							+ f * (CustomOutlineFeature.MAX_SPEED - CustomOutlineFeature.MIN_SPEED)), t);

			// 第 4 行：四个色板槽位（左侧色块 + 槽位标签）
			float row4 = rowTop + rowStep * 3f;
			float totalWidth = LayoutSpec.INNER_RIGHT - LayoutSpec.INNER_LEFT;
			float slotGap = 12f;
			float slotWidth = (totalWidth - slotGap * (CustomOutlineFeature.PALETTE_SIZE - 1)) / CustomOutlineFeature.PALETTE_SIZE;
			float chip = LayoutSpec.CONTROL_HEIGHT - 16f;
			for (int i = 0; i < CustomOutlineFeature.PALETTE_SIZE; i++) {
				float x = leftX + i * (slotWidth + slotGap);
				int slotIndex = i;
				boolean selected = i == outlineSlot;
				boolean hovered = mx >= x && mx < x + slotWidth && my >= row4 && my < row4 + LayoutSpec.CONTROL_HEIGHT
						&& my >= viewTop && my < viewBottom;
				c.rect(x, row4, slotWidth, LayoutSpec.CONTROL_HEIGHT,
						selected ? t.previewHoverBackground() : (hovered ? t.hoverBackground() : t.inputBackground()),
						selected || hovered ? t.accentStrong() : t.inputBorder());
				c.fill(x + 8f, row4 + 8f, chip, chip, CustomOutlineFeature.paletteColor(i) | 0xFF000000);
				String label = I18n.get("gui.simple-toolbox.content.customOutline.slot", i + 1);
				c.textBody(x + 12f + chip, c.centeredTextY(row4, LayoutSpec.CONTROL_HEIGHT, c.bodyScale),
						selected ? t.textPrimary() : t.textMuted(), label);
				nextClick(() -> outlineSlot = slotIndex).bounds.set(x, row4, slotWidth, LayoutSpec.CONTROL_HEIGHT);
			}

			// 颜色选择器色块网格（8 列）：点击写入当前槽位
			float swatchTop = row4 + LayoutSpec.CONTROL_HEIGHT + 16f;
			int columns = 8;
			int swatchCount = CustomOutlineFeature.SWATCH_COLORS.length;
			int swatchRows = (swatchCount + columns - 1) / columns;
			float swatchGap = 8f;
			float swatchWidth = (totalWidth - swatchGap * (columns - 1)) / columns;
			float swatchHeight = 32f;
			int activeColor = CustomOutlineFeature.paletteColor(outlineSlot) | 0xFF000000;
			for (int i = 0; i < swatchCount; i++) {
				int col = i % columns;
				int row = i / columns;
				float x = leftX + col * (swatchWidth + swatchGap);
				float y = swatchTop + row * (swatchHeight + swatchGap);
				int swatchIndex = i;
				int color = CustomOutlineFeature.SWATCH_COLORS[i] | 0xFF000000;
				boolean selected = color == activeColor;
				boolean hovered = mx >= x && mx < x + swatchWidth && my >= y && my < y + swatchHeight
						&& my >= viewTop && my < viewBottom;
				c.fill(x, y, swatchWidth, swatchHeight, color);
				int borderColor = selected ? t.accentStrong() : (hovered ? t.textPrimary() : t.inputBorder());
				c.rect(x, y, swatchWidth, swatchHeight, 0, borderColor);
				nextClick(() -> CustomOutlineFeature.setPaletteColor(outlineSlot, CustomOutlineFeature.SWATCH_COLORS[swatchIndex]))
						.bounds.set(x, y, swatchWidth, swatchHeight);
			}
			float swatchBottom = swatchTop + swatchRows * swatchHeight + (swatchRows - 1) * swatchGap;

			// RGB 三通道滑条与色板保存/恢复按钮
			float row6 = swatchBottom + 16f;
			drawSlider(c, leftX, row6, controlWidth,
					I18n.get("gui.simple-toolbox.content.customOutline.red"),
					Integer.toString(CustomOutlineFeature.paletteChannel(outlineSlot, 0)),
					0f, CustomOutlineFeature.paletteChannel(outlineSlot, 0), 0f, 255f, mx, my,
					f -> CustomOutlineFeature.setPaletteChannel(outlineSlot, 0, Math.round(f * 255f)), t);
			drawSlider(c, rightX, row6, controlWidth,
					I18n.get("gui.simple-toolbox.content.customOutline.green"),
					Integer.toString(CustomOutlineFeature.paletteChannel(outlineSlot, 1)),
					0f, CustomOutlineFeature.paletteChannel(outlineSlot, 1), 0f, 255f, mx, my,
					f -> CustomOutlineFeature.setPaletteChannel(outlineSlot, 1, Math.round(f * 255f)), t);

			float row7 = row6 + rowStep;
			drawSlider(c, leftX, row7, controlWidth,
					I18n.get("gui.simple-toolbox.content.customOutline.blue"),
					Integer.toString(CustomOutlineFeature.paletteChannel(outlineSlot, 2)),
					0f, CustomOutlineFeature.paletteChannel(outlineSlot, 2), 0f, 255f, mx, my,
					f -> CustomOutlineFeature.setPaletteChannel(outlineSlot, 2, Math.round(f * 255f)), t);

			float buttonGap = 12f;
			float buttonWidth = (controlWidth - buttonGap) * 0.5f;
			drawTextButton(c, rightX, row7, buttonWidth,
					I18n.get("gui.simple-toolbox.content.customOutline.savePalette"),
					CustomOutlineFeature.isPaletteDirty(), mx, my, CustomOutlineFeature::savePalette, t);
			drawTextButton(c, rightX + buttonWidth + buttonGap, row7, buttonWidth,
					I18n.get("gui.simple-toolbox.content.customOutline.restorePalette"),
					false, mx, my, CustomOutlineFeature::restoreDefaultPalette, t);
		}

		// ---- 准星样式网格专用区块（4 列 × 3 行缩略图） ----

		private void drawCrosshairGrid(ToolboxCanvas c, float gridTop, float mx, float my, Palette t) {
			float gridWidth = LayoutSpec.INNER_RIGHT - LayoutSpec.INNER_LEFT;
			float rowStep = Math.min(150f, (viewBottom - gridTop + LayoutSpec.CARD_GAP) / 3f);
			int columns = LayoutSpec.CROSSHAIR_TILE_COLUMNS;
			float tileWidth = (int) ((gridWidth - LayoutSpec.CARD_GAP * (columns - 1)) / columns);
			float tileHeight = rowStep - LayoutSpec.CARD_GAP;
			float texSize = CustomCrosshairFeature.TEXTURE_SIZE;
			int selected = CustomCrosshairFeature.style();
			int count = CustomCrosshairFeature.STYLE_COUNT;

			for (int style = 1; style <= count; style++) {
				int index = style - 1;
				int col = index % columns;
				int row = index / columns;
				float x = LayoutSpec.INNER_LEFT + col * (tileWidth + LayoutSpec.CARD_GAP);
				float y = gridTop + row * rowStep;
				int styleIndex = style;
				boolean isSelected = style == selected;
				boolean hovered = mx >= x && mx < x + tileWidth && my >= y && my < y + tileHeight
						&& my >= viewTop && my < viewBottom;
				int fillColor = hovered ? t.previewHoverBackground() : t.previewBackground();
				int borderColor = isSelected ? t.accentStrong() : (hovered ? t.textMuted() : t.inputBorder());
				c.rect(x, y, tileWidth, tileHeight, fillColor, borderColor);

				float texX = x + (tileWidth - texSize) * 0.5f;
				float texY = y + (tileHeight - (texSize + LayoutSpec.CROSSHAIR_TILE_LABEL_GAP + c.bodyLineH())) * 0.5f;
				c.image(SimpleToolbox.id("textures/crosshair/style_" + style + ".png"), texX, texY, texSize, texSize);

				String label = I18n.get("gui.simple-toolbox.content.crosshairStyle", style);
				float labelX = x + (tileWidth - c.textWidthDesign(label, c.bodyScale)) * 0.5f;
				c.textBody(labelX, texY + texSize + LayoutSpec.CROSSHAIR_TILE_LABEL_GAP,
						isSelected ? t.accentStrong() : t.textMuted(), label);
				nextClick(() -> CustomCrosshairFeature.setStyle(styleIndex)).bounds.set(x, y, tileWidth, tileHeight);
			}
		}
	}

	/** 设置页（纯 UI 外观，固定暗黑主题）：第一行左半宽「不透明度滑条」，第二行左半宽「强调色」8 色色块切换，直角绘制并实时生效。 */
	public static final class SettingsPage {
		private static final AccentColor[] ACCENTS = AccentColor.ALL;

		private final Bounds opacityBounds = new Bounds();
		private final Bounds[] swatchBounds = createSwatchBounds();
		private float trackX;
		private float trackWidth;
		private boolean draggingOpacity;

		private static Bounds[] createSwatchBounds() {
			Bounds[] bounds = new Bounds[ACCENTS.length];
			for (int i = 0; i < bounds.length; i++) bounds[i] = new Bounds();
			return bounds;
		}

		public boolean isDraggingOpacity() {
			return draggingOpacity;
		}

		public void endDrag() {
			draggingOpacity = false;
		}

		public boolean click(float designX, float designY) {
			if (opacityBounds.contains(designX, designY)) {
				draggingOpacity = true;
				applyOpacityAt(designX);
				return true;
			}
			for (int i = 0; i < swatchBounds.length; i++) {
				if (swatchBounds[i].contains(designX, designY)) {
					UiState.setAccent(ACCENTS[i].key());
					return true;
				}
			}
			return false;
		}

		public void drag(float designX) {
			if (draggingOpacity) applyOpacityAt(designX);
		}

		private void applyOpacityAt(float designX) {
			if (trackWidth <= 0f) return;
			float fraction = Math.max(0f, Math.min(1f, (designX - trackX) / trackWidth));
			UiState.setOpacity(UiState.MIN_OPACITY + fraction * (UiState.MAX_OPACITY - UiState.MIN_OPACITY));
		}

		public void draw(ToolboxCanvas c, String title, float mx, float my) {
			Palette t = c.palette;
			c.textHeading(LayoutSpec.INNER_LEFT, LayoutSpec.INNER_TOP, t.textPrimary(), title);
			float summaryY = LayoutSpec.INNER_TOP + c.headingLineH() + LayoutSpec.TITLE_SUMMARY_GAP;
			c.textBody(LayoutSpec.INNER_LEFT, summaryY, t.textMuted(),
					I18n.get("gui.simple-toolbox.card.appearance.description"));
			float dividerY = summaryY + c.bodyLineH() + LayoutSpec.SUMMARY_DIVIDER_GAP;
			c.fill(LayoutSpec.INNER_LEFT, dividerY, LayoutSpec.INNER_RIGHT - LayoutSpec.INNER_LEFT,
					LayoutSpec.DIVIDER_HEIGHT, t.contentDivider());
			float rowTop = dividerY + LayoutSpec.DIVIDER_HEIGHT + LayoutSpec.DIVIDER_CARDS_GAP;

			float controlWidth = (int) ((LayoutSpec.INNER_RIGHT - LayoutSpec.INNER_LEFT - LayoutSpec.CONTROL_GAP) / 2f);
			float leftX = LayoutSpec.INNER_LEFT;

			drawOpacitySlider(c, leftX, rowTop, controlWidth, t, mx, my);
			drawAccentRow(c, leftX, rowTop + LayoutSpec.CONTROL_HEIGHT + LayoutSpec.CONTROL_GAP, controlWidth, t, mx, my);
		}

		private void drawOpacitySlider(ToolboxCanvas c, float x, float y, float w, Palette t, float mx, float my) {
			float h = LayoutSpec.CONTROL_HEIGHT;
			opacityBounds.set(x, y, w, h);
			boolean hovered = opacityBounds.contains(mx, my);
			boolean active = draggingOpacity || hovered;
			c.rect(x, y, w, h, hovered ? t.buttonBackground() : t.inputBackground(),
					hovered ? t.accentStrong() : t.inputBorder());

			String label = I18n.get("gui.simple-toolbox.content.opacity");
			int percent = Math.round(UiState.opacity() * 100f);
			String valueText = I18n.get("gui.simple-toolbox.content.percent", percent);
			float textY = c.centeredTextY(y, h, c.bodyScale);
			c.textBody(x + LayoutSpec.SLIDER_TEXT_PADDING, textY, t.textMuted(), label);

			float valueW = c.textWidthDesign(valueText, c.bodyScale);
			c.textBody(x + w - LayoutSpec.SLIDER_TEXT_PADDING - valueW, textY, t.textPrimary(), valueText);

			float labelW = c.textWidthDesign(label, c.bodyScale);
			float tx = x + LayoutSpec.SLIDER_TEXT_PADDING + labelW + LayoutSpec.INPUT_LABEL_GAP;
			float trackEnd = x + w - LayoutSpec.SLIDER_TEXT_PADDING - valueW - LayoutSpec.INPUT_LABEL_GAP;
			float tw = Math.max(4f, trackEnd - tx);
			trackX = tx;
			trackWidth = tw;

			float trackH = LayoutSpec.SLIDER_TRACK_HEIGHT;
			float trackY = y + (h - trackH) * 0.5f;
			c.fill(tx, trackY, tw, trackH, t.trackBackground());
			float fraction = Math.max(0f, Math.min(1f, (UiState.opacity() - UiState.MIN_OPACITY)
					/ (UiState.MAX_OPACITY - UiState.MIN_OPACITY)));
			if (fraction > 0.01f) {
				c.fill(tx, trackY, Math.max(trackH, tw * fraction), trackH, t.accent());
			}

			float markerFrac = (UiState.DEFAULT_OPACITY - UiState.MIN_OPACITY)
					/ (UiState.MAX_OPACITY - UiState.MIN_OPACITY);
			c.fill(tx + tw * markerFrac - 0.5f, trackY - 2f, 1f, trackH + 4f, Palette.withAlpha(t.textMuted(), 0.7f));

			float knobSize = LayoutSpec.SLIDER_KNOB_SIZE;
			c.square(tx + tw * fraction - knobSize * 0.5f, y + (h - knobSize) * 0.5f,
					knobSize, true, active ? t.accentStrong() : t.accent());
		}

		/** 左侧半宽强调色切换条：色块组靠右，最右色块与上方 100% 滑块手柄同心同宽；选中框为紧贴的 2px 方框。 */
		private void drawAccentRow(ToolboxCanvas c, float x, float y, float w, Palette t, float mx, float my) {
			float h = LayoutSpec.ACCENT_ROW_HEIGHT;
			c.rect(x, y, w, h, t.inputBackground(), t.inputBorder());

			String label = I18n.get("gui.simple-toolbox.content.accent");
			float textY = c.centeredTextY(y, h, c.bodyScale);
			c.textBody(x + LayoutSpec.SLIDER_TEXT_PADDING, textY, t.textMuted(), label);

			float size = LayoutSpec.ACCENT_SWATCH_SIZE;
			float gap = LayoutSpec.ACCENT_SWATCH_GAP;
			String valueText = I18n.get("gui.simple-toolbox.content.percent", Math.round(UiState.opacity() * 100f));
			float valueW = c.textWidthDesign(valueText, c.bodyScale);
			// 上方滑条手柄在 100% 时的中心即轨道右端 trackEnd；令最右色块中心与它重合，两者左右边缘像素级对齐且位置固定
			float knobCenterX = x + w - LayoutSpec.SLIDER_TEXT_PADDING - valueW - LayoutSpec.INPUT_LABEL_GAP;
			float lastSwatchX = knobCenterX - size * 0.5f;
			float sx = lastSwatchX - (ACCENTS.length - 1) * (size + gap);
			float sy = y + (h - size) * 0.5f;
			String currentKey = UiState.accentKey();
			float halfGap = gap * 0.5f;

			for (int i = 0; i < ACCENTS.length; i++) {
				AccentColor color = ACCENTS[i];
				swatchBounds[i].set(sx - halfGap, sy - 4f, size + halfGap * 2f, size + 8f);
				c.square(sx, sy, size, true, color.swatch());
				// 外框总边长 size+4、偏移 2，中心与色块完全重合，内孔恰为色块尺寸，绘制紧贴的 2px 粗边线
				if (color.key().equals(currentKey)) {
					c.squareOutline(sx - 2f, sy - 2f, size + 4f, 2, t.textPrimary());
				} else if (swatchBounds[i].contains(mx, my)) {
					c.squareOutline(sx - 1f, sy - 1f, size + 2f, t.textMuted());
				}
				sx += size + gap;
			}
		}
	}
}
