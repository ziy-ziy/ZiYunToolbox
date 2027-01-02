package zy.stb.feature.api;

import java.util.List;

/**
 * 详情页内容区的区块声明：普通控件按两列网格排布，
 * 自定义描边色板编辑器与准星样式网格是两种专用区块，由界面层负责绘制。
 */
public sealed interface DetailSection
		permits DetailSection.Controls, DetailSection.CustomOutlinePalette, DetailSection.CrosshairGrid {

	/** 按两列网格顺序排布的控件列表。 */
	record Controls(List<Control> controls) implements DetailSection {
	}

	/** 自定义描边色板编辑器：宽度 / 不透明度 / 彩虹速度、四色槽位、色块、RGB 通道与保存 / 恢复色板按钮。 */
	record CustomOutlinePalette() implements DetailSection {
	}

	/** 自定义准星样式网格：12 个样式缩略图。 */
	record CrosshairGrid() implements DetailSection {
	}
}
