package zy.toolbox.gui;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import zy.toolbox.client.ZiYunToolboxClient;
import zy.toolbox.feature.FeatureConfig;
import zy.toolbox.feature.InterfaceStateFeature;
import zy.toolbox.feature.ToggleFeature;
import zy.toolbox.feature.UiStyleFeature;
import cn.enaium.fabric.imgui.DefaultImGui;
import cn.enaium.fabric.imgui.ImGuiRenderable;
import cn.enaium.fabric.imgui.font.ImGuiFonts;
import cn.enaium.fabric.imgui.font.SystemFonts;
import imgui.ImDrawList;
import imgui.ImFont;
import imgui.ImFontAtlas;
import imgui.ImFontConfig;
import imgui.ImGui;
import imgui.ImGuiIO;
import imgui.flag.ImGuiConfigFlags;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.PreeditEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.util.ARGB;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * ZiYun Toolbox 的 Dear ImGui 服务，通过 {@code META-INF/services} 被 fabric-gui-imgui 发现。
 *
 * <p>替换默认配置，使得：</p>
 * <ul>
 *   <li>字体图集按面板实际绘制的物理像素大小烘焙一次：构建图集之前预加载界面需要的全部字形（中文 + 拉丁文）。
 *       该绑定自带的后端只在首次渲染时上传一次图集、不会重建，因此首帧之前未预加载的字符之后无法绘制。</li>
 *   <li>不写入 {@code imgui.ini}，ImGui 也不接管 SDL 光标（光标仍由原版管理）。</li>
 *   <li>主界面（{@link ToolboxScreen}）每帧通过 ImGui 前景绘制列表直接提交绘制，不创建离屏纹理或跨帧像素缓存，
 *       避免窗口缩放、帧间状态变化时的画面错位；开启「背景模糊」时复用原版菜单背景模糊且不叠加暗色遮罩。</li>
 * </ul>
 */
public class ToolboxImGuiService extends DefaultImGui {
	private static final Logger LOGGER = LoggerFactory.getLogger("ziyuntoolbox");

	/** 界面正文的基准字号单位（按 360 逻辑像素高度缩放） */
	public static final float FONT_UNITS = 8f;

	/** 侧边栏导航文字（收藏 / 全部 / 设置）相对基准字号的放大倍数 */
	public static final float NAV_FONT_SCALE = 1.3f;

	/** 内容区标题与卡片标题相对基准字号的放大倍数 */
	public static final float HEADING_FONT_SCALE = 1.35f;

	/** 导航文字需要的字形（各语言界面标签） */
	private static final String NAV_TEXT =
			"收藏全部设置收藏全部設定简体中文繁體台灣香港日本語EnglishFavoritesAllSettings";

	/** 语言文件中的卡片标题条目 */
	private static final Pattern TITLE_ENTRY = Pattern.compile(
			"\"gui\\.ziyuntoolbox\\.card\\.[^\"]+\\.title\"\\s*:\\s*\"([^\"]*)\""
	);

	private static final float FALLBACK_SIZE = 24f;
	private static final String PROBE_TEXT = "中发门见";

	/** 界面提示里可能出现的按键名称对应的额外字形（鼠标按键、导航键等，由原版语言文件提供） */
	private static final String EXTRA_UI_TEXT = "鼠标左右中侧键滚轮按钮空格回车退格制表符上下页面首尾插入删除大小写锁定控制菜单窗口前方向左键右键";

	/** 优先使用的系统中文字体族，按顺序尝试；{@link SystemFonts} 会匹配文件名与 TTC 字面名 */
	private static final List<String> FONT_FAMILIES = List.of(
			"Microsoft YaHei", "msyh", "SimHei", "SimSun",
			"Noto Sans CJK SC", "Noto Sans SC", "Source Han Sans",
			"WenQuanYi Micro Hei", "WenQuanYi Zen Hei",
			"PingFang SC", "Hiragino Sans GB", "Arial Unicode"
	);

	private static final List<String> LANG_FILES = List.of(
			"/assets/ziyuntoolbox/lang/zh_cn.json",
			"/assets/ziyuntoolbox/lang/zh_tw.json",
			"/assets/ziyuntoolbox/lang/zh_hk.json",
			"/assets/ziyuntoolbox/lang/ja_jp.json",
			"/assets/ziyuntoolbox/lang/en_us.json"
	);

	// 保持原生字体包装器与其配置存活，直至 ImGui 上下文销毁
	private static volatile ImFont fontRef;
	private static volatile ImFontConfig fontConfig;
	private static volatile ImFont navFontRef;
	private static volatile ImFontConfig navFontConfig;
	private static volatile ImFont headingFontRef;
	private static volatile ImFontConfig headingFontConfig;
	private static volatile String fontFamily;

	/** 导航文字专用字体（按放大后的物理像素单独烘焙，避免拉伸模糊）；不可用时返回 {@code null} */
	static ImFont navFont() {
		return navFontRef;
	}

	/** 内容区标题与卡片标题专用字体（按放大后的物理像素单独烘焙）；不可用时返回 {@code null} */
	static ImFont headingFont() {
		return headingFontRef;
	}

	/** 一份单独烘焙的附加字体及其配置（配置需保持存活，直至 ImGui 上下文销毁） */
	private record BakedFont(ImFont font, ImFontConfig config) {
	}

	public ToolboxImGuiService() {
		super(null);
	}

	/** 创建工具箱主界面。 */
	public static Screen createScreen() {
		return new ToolboxScreen();
	}

	/**
	 * 配置 ImGuiIO（字体图集、IO 标志）。父类 {@code create()} 在创建 ImGui 上下文之后、初始化后端之前调用本方法。
	 */
	@Override
	public void configure(ImGuiIO data) {
		data.setIniFilename(null);
		// 打开界面时 ImGui 不得隐藏或替换 SDL 光标
		data.setConfigFlags(ImGuiConfigFlags.NoMouseCursorChange);

		var atlas = data.getFonts();
		float size = bakedFontSize();
		String text = requiredText();

		ImFont font = null;
		String loadedFontFile = null;
		int loadedFaceIndex = 0;
		for (String family : FONT_FAMILIES) {
			List<SystemFonts.FontFile> files;
			try {
				files = SystemFonts.findFontFiles(family);
			} catch (Throwable t) {
				LOGGER.warn("Failed to query system fonts for '{}'", family, t);
				files = List.of();
			}
			for (SystemFonts.FontFile file : files) {
				boolean usable;
				try {
					usable = SystemFonts.supports(file, PROBE_TEXT);
				} catch (Throwable t) {
					usable = false;
				}
				if (!usable) continue;
				try {
					ImFontConfig config = new ImFontConfig();
					config.setFontNo(file.getFaceIndex());
					// 每像素一个纹素：下面的尺寸已经是物理像素，不需要过采样
					config.setOversampleH(1);
					config.setOversampleV(1);
					ImFont candidate = atlas.addFontFromFileTTF(file.getFile().getAbsolutePath(), size, config);
					if (candidate != null && candidate.isLoaded()) {
						fontConfig = config;
						font = candidate;
						fontFamily = file.getFamily();
						loadedFontFile = file.getFile().getAbsolutePath();
						loadedFaceIndex = file.getFaceIndex();
					} else {
						config.destroy();
					}
				} catch (Throwable t) {
					LOGGER.warn("Failed to load system font {} ({})", family, file, t);
				}
				if (font != null) break;
			}
			if (font != null) break;
		}

		if (font == null) {
			LOGGER.warn("No CJK system font found; falling back to the default ImGui font (Chinese text will not render)");
			try {
				font = atlas.addFontDefault();
			} catch (Throwable t) {
				LOGGER.error("Failed to add the default ImGui font", t);
			}
		}

		if (font != null && font.isLoaded()) {
			try {
				int missing = ImGuiFonts.preload(font, size, text);
				LOGGER.info(
						"ImGui font '{}' baked at {} px; {} of {} preloaded characters are missing",
						fontFamily != null ? fontFamily : "default", size, missing, text.length()
				);
			} catch (Throwable t) {
				LOGGER.warn("Failed to preload ImGui glyphs", t);
			}
		}

		// 侧边栏导航文字和标题文字各自单独按放大后的像素尺寸烘焙，字形纹素保持 1:1
		navFontRef = null;
		navFontConfig = null;
		headingFontRef = null;
		headingFontConfig = null;
		if (font != null && font.isLoaded() && loadedFontFile != null) {
			BakedFont nav = bakeFont(atlas, loadedFontFile, loadedFaceIndex, navBakedFontSize(), NAV_TEXT, "navigation");
			if (nav != null) {
				navFontRef = nav.font();
				navFontConfig = nav.config();
			}
			BakedFont heading = bakeFont(
					atlas, loadedFontFile, loadedFaceIndex, headingBakedFontSize(), headingText(), "heading"
			);
			if (heading != null) {
				headingFontRef = heading.font();
				headingFontConfig = heading.config();
			}
		}

		// ImGui 会在烘焙尺寸上预加载默认的 0x20..0xFF 范围，之后后端只上传一次图集
		try {
			atlas.build();
		} catch (Throwable t) {
			LOGGER.error("Failed to build the ImGui font atlas", t);
		}

		if (font != null && font.isLoaded()) {
			try {
				data.setFontDefault(font);
			} catch (Throwable t) {
				LOGGER.warn("Failed to set the ImGui default font", t);
			}
		}
		fontRef = font;
	}

	/**
	 * 字体图集的物理像素大小。界面按 {@code FONT_UNITS * (logicalHeight / 360)} 逻辑像素绘制文字，
	 * 后端再乘帧缓冲缩放；按两者的乘积烘焙可让字形纹素保持 1:1。Dear ImGui 只对小于 128 px 的字形做预烘焙。
	 */
	private float bakedFontSize() {
		try {
			var window = Minecraft.getInstance().getWindow();
			int logicalH = window.getScreenHeight();
			if (logicalH <= 0) return FALLBACK_SIZE;
			int logicalW = window.getScreenWidth();
			float fbScale = logicalW > 0 ? (float) window.getWidth() / logicalW : 1f;
			float s = clamp(logicalH / 360f, 0.75f, 6f);
			int px = Math.round(FONT_UNITS * s * clamp(fbScale, 1f, 3f));
			return clamp(px, 10, 120);
		} catch (Throwable t) {
			return FALLBACK_SIZE;
		}
	}

	/** 用同一字体文件按指定物理像素再烘焙一份，并预加载 text 中的全部字形；失败返回 {@code null}。 */
	private static BakedFont bakeFont(ImFontAtlas atlas, String fontFile, int faceIndex, float sizePx, String text, String label) {
		ImFontConfig config = new ImFontConfig();
		try {
			config.setFontNo(faceIndex);
			config.setOversampleH(1);
			config.setOversampleV(1);
			ImFont baked = atlas.addFontFromFileTTF(fontFile, sizePx, config);
			if (baked != null && baked.isLoaded()) {
				ImGuiFonts.preload(baked, sizePx, text);
				return new BakedFont(baked, config);
			}
		} catch (Throwable t) {
			LOGGER.warn("Failed to bake the {} font", label, t);
		}
		config.destroy();
		return null;
	}

	/** 侧边栏导航字体的物理像素大小：基准字号乘以放大倍数，与绘制时导航字的整数像素一致。 */
	private float navBakedFontSize() {
		return scaledBakedFontSize(NAV_FONT_SCALE);
	}

	/** 标题字体的物理像素大小：基准字号乘以放大倍数，与绘制时标题字的整数像素一致。 */
	private float headingBakedFontSize() {
		return scaledBakedFontSize(HEADING_FONT_SCALE);
	}

	private static float scaledBakedFontSize(float scale) {
		try {
			var window = Minecraft.getInstance().getWindow();
			int logicalH = window.getScreenHeight();
			if (logicalH <= 0) return Math.round(FALLBACK_SIZE * scale);
			int logicalW = window.getScreenWidth();
			float fbScale = logicalW > 0 ? (float) window.getWidth() / logicalW : 1f;
			float s = clamp(logicalH / 360f, 0.75f, 6f);
			int px = Math.round(Math.round(FONT_UNITS * s) * scale * clamp(fbScale, 1f, 3f));
			return clamp(px, 10, 127);
		} catch (Throwable t) {
			return Math.round(FALLBACK_SIZE * scale);
		}
	}

	/** 标题文字需要的字形：导航标签（内容区页签标题）加上语言文件中所有卡片标题。 */
	private static String headingText() {
		Set<Character> chars = new LinkedHashSet<>();
		for (int i = 0; i < NAV_TEXT.length(); i++) chars.add(NAV_TEXT.charAt(i));
		for (String lang : LANG_FILES) {
			try (InputStream input = ToolboxImGuiService.class.getResourceAsStream(lang)) {
				if (input == null) continue;
				String json = new String(input.readAllBytes(), StandardCharsets.UTF_8);
				Matcher matcher = TITLE_ENTRY.matcher(json);
				while (matcher.find()) {
					String title = matcher.group(1);
					for (int i = 0; i < title.length(); i++) {
						char c = title.charAt(i);
						if (c >= 0x20) chars.add(c);
					}
				}
			} catch (IOException | RuntimeException t) {
				LOGGER.warn("Failed to read title strings from language file {}", lang, t);
			}
		}
		StringBuilder sb = new StringBuilder(chars.size());
		for (char c : chars) sb.append(c);
		return sb.toString();
	}

	/** 配置界面可能绘制的全部字符：可打印 ASCII、常用符号、按键名，以及自带语言文件里的所有字符。 */
	private static String requiredText() {
		Set<Character> chars = new LinkedHashSet<>();
		for (int code = 0x20; code <= 0x7E; code++) chars.add((char) code);
		chars.add('·'); // 中点
		chars.add('…'); // 省略号
		// 「按 X 关闭」提示中的按键名可能来自原版语言文件（例如鼠标按键）
		for (int i = 0; i < EXTRA_UI_TEXT.length(); i++) chars.add(EXTRA_UI_TEXT.charAt(i));
		for (String lang : LANG_FILES) {
			try (InputStream input = ToolboxImGuiService.class.getResourceAsStream(lang)) {
				if (input == null) continue;
				String json = new String(input.readAllBytes(), StandardCharsets.UTF_8);
				for (int i = 0; i < json.length(); i++) {
					char c = json.charAt(i);
					if (c >= 0x20) chars.add(c);
				}
			} catch (IOException | RuntimeException t) {
				LOGGER.warn("Failed to read language file {}", lang, t);
			}
		}
		StringBuilder sb = new StringBuilder(chars.size());
		for (char c : chars) sb.append(c);
		return sb.toString();
	}

	private static float clamp(float value, float min, float max) {
		return Math.max(min, Math.min(max, value));
	}
}

/**
 * 紫芸工具箱主界面：左侧导航 + 右侧内容区，全部通过 ImDrawList 以抗锯齿圆角矩形和系统字体绘制。
 *
 * <ul>
 *   <li>面板占屏幕宽高各 80%，居中；每帧按当前窗口尺寸重新计算布局，窗口缩放时自适应。</li>
 *   <li>F7 打开 / 关闭；Esc 在详情页返回列表，在列表页关闭界面；打开时暂停游戏（单人）。</li>
 * </ul>
 */
class ToolboxScreen extends Screen implements ImGuiRenderable {
	private static final float BACKGROUND_DIM = 0.5f;

	private final ToolboxSidebar sidebar = new ToolboxSidebar();
	private final ToolboxContent content = new ToolboxContent();
	/** 跨帧复用的文本宽度缓存（字体与字号不变时无需重新测量） */
	private final TextContext textContext = new TextContext();
	/** 跨帧复用的画布与面板映射，避免每帧分配 */
	private final ToolboxCanvas canvas = new ToolboxCanvas();
	private final PanelTransform transform = new PanelTransform();

	/** 首帧丢弃打开界面之前 ImGui 后端积压的输入事件 */
	private boolean inputSynced;

	/** 是否已通过 TextInputManager 开启系统文本输入 */
	private boolean textInputActive;

	/** 是否已恢复上次退出时保存的界面（首帧绘制前恢复一次） */
	private boolean interfaceRestored;

	public ToolboxScreen() {
		super(Component.translatable("screen.ziyuntoolbox.toolbox"));
	}

	/** 开启「保存界面」时，记录退出前所在的页签、详情页与列表滚动位置 */
	private void saveInterfaceState() {
		if (!InterfaceStateFeature.isEnabled()) return;
		InterfaceStateFeature.saveState(sidebar.selectedItem(), content.openFeatureId(), content.listScroll());
	}

	/** 退出编辑状态、停止文本输入并关闭界面 */
	private void closeNow() {
		saveInterfaceState();
		content.clearInputFocus();
		content.endSliderDrag();
		content.binding = null;
		stopTextInput();
		// 关闭界面时立即落盘滑条等延迟保存的修改，避免 400ms 合并窗口内退出导致丢失
		FeatureConfig.flushNow();
		super.onClose();
	}

	@Override
	public void onClose() {
		if (content.isDetailOpen()) {
			content.closeDetail();
			return;
		}
		closeNow();
	}

	/** F7 直接关闭整个界面（详情页也一并退出；状态在关闭前记录） */
	private void closeScreen() {
		closeNow();
	}

	@Override
	public void removed() {
		saveInterfaceState();
		stopTextInput();
		FeatureConfig.flushNow();
		super.removed();
	}

	@Override
	public boolean isPauseScreen() {
		return true;
	}

	@Override
	public void extractBackground(GuiGraphicsExtractor g) {
		// 开启「背景模糊」功能时使用原版菜单背景模糊（强度跟随原版「菜单背景模糊」设置），不再叠加暗色遮罩
		if (ToggleFeature.INVENTORY_BLUR.isEnabled()) {
			extractBlurredBackground(g);
			// GuiRenderer 只有在模糊之后还存在至少一个原版绘制元素时才会执行 processBlurEffect，
			// 否则直接跳过模糊；本界面没有原版控件（全部用 ImGui 绘制），这里补一个 1 像素全透明矩形，
			// 确保模糊阶段每帧都会执行，不会因为临时提示消失后模糊突然失效。
			g.fill(0, 0, 1, 1, 0);
			return;
		}
		g.fill(0, 0, width, height, ARGB.color(Math.round(BACKGROUND_DIM * 255f), 0, 0, 0));
	}

	// ---- 键盘 / 字符 / 输入法 ----

	@Override
	public boolean keyPressed(KeyEvent event) {
		// 先交给内容区：改键等待时任何按键（包括 F7）都要被录制为新键位
		if (content.keyPressed(event)) return true;
		if (!event.repeat() && ZiYunToolboxClient.OPEN_TOOLBOX.matches(event)) {
			closeScreen();
			return true;
		}
		return super.keyPressed(event);
	}

	@Override
	public boolean charTyped(CharacterEvent event) {
		if (content.charTyped(event)) return true;
		return super.charTyped(event);
	}

	@Override
	public boolean preeditUpdated(PreeditEvent event) {
		if (content.isInputFocused()) {
			content.setPreeditText(event != null ? event.fullText() : null);
			return true;
		}
		return false;
	}

	private void stopTextInput() {
		Minecraft mc = minecraft;
		if (textInputActive) {
			if (mc != null) mc.textInputManager().stopTextInput(this);
			textInputActive = false;
		}
		content.setPreeditText(null);
	}

	// ---- 绘制 ----

	@Override
	public void render(ImGuiIO io) {
		// 必须最先执行：把 ImGui 的帧缓冲缩放对齐到主渲染目标，避免 Vulkan 下裁剪矩形越界崩溃
		syncFramebufferScale(io);

		if (!inputSynced) {
			inputSynced = true;
			try {
				io.clearEventsQueue();
				io.clearInputKeys();
				io.clearInputMouse();
			} catch (Throwable t) {
				// 输入清理失败不影响渲染
			}
			return;
		}

		float screenW = io.getDisplaySizeX();
		float screenH = io.getDisplaySizeY();
		if (!(screenW >= 8f && screenH >= 8f)) return;

		ImFont font;
		try {
			font = ImGui.getFont();
		} catch (Throwable t) {
			font = null;
		}
		if (font == null || !font.isLoaded()) return;

		float s = Math.max(0.75f, Math.min(6f, screenH / 360f));
		int fontPx = Math.max(6, Math.round(ToolboxImGuiService.FONT_UNITS * s));
		textContext.update(font, fontPx);
		TextContext tc = textContext;
		ImDrawList dl = ImGui.getForegroundDrawList();

		if (!interfaceRestored) {
			interfaceRestored = true;
			content.restoreSavedInterface(sidebar);
		}

		PanelTransform tr = transform.update(screenW, screenH);
		// 每帧读取外观设置：拖滑条时立即生效（半透明程度 / 圆角缩放）
		ToolboxCanvas c = canvas.update(
				dl, font, tc, tr.ox, tr.oy, tr.sx, tr.sy,
				UiStyleFeature.opacity(), UiStyleFeature.cornerRadius() / UiStyleFeature.BASE_RADIUS
		);

		float mx = io.getMousePosX();
		float my = io.getMousePosY();
		boolean mouseValid = Float.isFinite(mx) && Float.isFinite(my) && mx > -1.0e6f && my > -1.0e6f;
		float dx = mouseValid ? tr.toDesignX(mx) : -1f;
		float dy = mouseValid ? tr.toDesignY(my) : -1f;

		// 面板：半透明圆角底板（透明度由设置页的「不透明度」控制）
		ToolboxArt.Palette t = c.palette;
		float panelRadius = ToolboxSidebar.PANEL_RADIUS;
		c.round(0f, 0f, PanelTransform.DESIGN_WIDTH, PanelTransform.DESIGN_HEIGHT, panelRadius, t.panelBackground(), 0, c.opacity, 1f);
		sidebar.draw(c, dx, dy, mouseValid);
		content.drawContent(c, sidebar.selectedItem(), sidebar.selectedLabel(), dx, dy, mouseValid);
		c.round(0f, 0f, PanelTransform.DESIGN_WIDTH, PanelTransform.DESIGN_HEIGHT, panelRadius, 0, t.panelBorder());

		// 鼠标滚轮：卡片列表上下滚动（在下一帧绘制时生效）
		if (mouseValid) {
			content.scrollList(dx, dy, io.getMouseWheel());
		}

		// 点击（左键）：先绘制本帧以更新命中区域，再处理点击；按住不放时拖动设置页滑条
		if (mouseValid && io.getMouseClicked(0)) {
			handleClick(dx, dy);
		} else if (mouseValid && io.getMouseDown(0)) {
			content.dragSlider(dx);
		} else {
			content.endSliderDrag();
		}

		syncTextInput(tr);
	}

	private void handleClick(float dx, float dy) {
		// 1) 侧边栏导航：切换类目并退出详情页
		if (sidebar.click(dx, dy)) {
			content.closeDetail();
			clickSound();
			return;
		}
		// 2) 内容区
		if (content.click(sidebar.selectedItem(), dx, dy)) {
			clickSound();
		}
	}

	private static void clickSound() {
		AbstractWidget.playButtonClickSound(Minecraft.getInstance().getSoundManager());
	}

	/**
	 * 输入框聚焦期间开启系统文本输入（新版原版只在 EditBox 聚焦时才开启），
	 * 并把输入框的 GUI 区域告诉系统，让输入法候选框跟随输入框位置。
	 */
	private void syncTextInput(PanelTransform tr) {
		Minecraft mc = minecraft;
		if (mc == null) return;
		InputField field = content.focusedInput();
		boolean focused = field != null;
		if (focused && !textInputActive) {
			mc.textInputManager().startTextInput(this);
			textInputActive = true;
		} else if (!focused && textInputActive) {
			stopTextInput();
		}
		Bounds bounds = field != null ? field.bounds : null;
		if (focused && bounds != null) {
			float guiScale = Math.max(1f, mc.getWindow().getGuiScale());
			int left = Math.round((tr.ox + bounds.x * tr.sx) / guiScale);
			int top = Math.round((tr.oy + bounds.y * tr.sy) / guiScale);
			int right = Math.round((tr.ox + (bounds.x + bounds.width) * tr.sx) / guiScale);
			int bottom = Math.round((tr.oy + (bounds.y + bounds.height) * tr.sy) / guiScale);
			mc.textInputManager().setTextInputArea(left, top, right, bottom);
		}
	}

	/**
	 * 把 ImGui 的帧缓冲缩放重新对齐到 Minecraft 实际绘制的主渲染目标。
	 * SDL 在部分 Vulkan 环境下给出的窗口像素尺寸比主渲染目标多 1 像素（例如 1921 vs 1920），
	 * 后端不做裁剪钳制，会导致首帧 enableScissor 越界抛异常。
	 */
	private static void syncFramebufferScale(ImGuiIO io) {
		try {
			var target = Minecraft.getInstance().gameRenderer.mainRenderTarget();
			int fbW = target.width;
			int fbH = target.height;
			float dw = io.getDisplaySizeX();
			float dh = io.getDisplaySizeY();
			if (fbW <= 0 || fbH <= 0 || !(dw > 0f && dh > 0f)) return;
			float sx = fbW / dw;
			float sy = fbH / dh;
			int guard = 0;
			while ((int) (dw * sx) > fbW && guard++ < 8) sx = Math.nextDown(sx);
			guard = 0;
			while ((int) (dh * sy) > fbH && guard++ < 8) sy = Math.nextDown(sy);
			if (sx > 0f && sy > 0f && Float.isFinite(sx) && Float.isFinite(sy)) {
				io.setDisplayFramebufferScale(sx, sy);
			}
		} catch (Throwable t) {
			// 失败时沿用 SDL 提供的缩放
		}
	}
}
