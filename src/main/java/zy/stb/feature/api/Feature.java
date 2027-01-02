package zy.stb.feature.api;

import java.util.List;

/**
 * 工具箱中一张功能卡片的统一契约：稳定的功能标识、界面文案翻译键与开关读写。
 *
 * <p>实现类只负责把开关读写转发到各功能既有的配置逻辑，不改变任何配置节名与字段；
 * 界面层通过 {@link FeatureRegistry} 按固定顺序取得全部 18 个功能。</p>
 */
public interface Feature {
	/** 功能标识：同时是收藏列表的存储键与卡片文案翻译键的中段。 */
	String id();

	/** 卡片标题翻译键。 */
	default String titleKey() {
		return "gui.simple-toolbox.card." + id() + ".title";
	}

	/** 卡片简介翻译键。 */
	default String descriptionKey() {
		return "gui.simple-toolbox.card." + id() + ".description";
	}

	/** 详情页说明翻译键。 */
	default String detailKey() {
		return "gui.simple-toolbox.card." + id() + ".detail";
	}

	/** 功能是否已开启。 */
	boolean isEnabled();

	/** 切换功能开关（各功能自行决定是否立即或延迟写入配置）。 */
	void setEnabled(boolean enabled);

	/** 详情页控件声明（按两列网格顺序）；默认只有占满整行的主开关。 */
	default List<Control> controls() {
		return List.of(Control.mainToggleFull());
	}

	/** 详情页区块声明；默认由 {@link #controls()} 组成普通控件网格。 */
	default DetailSection detailSection() {
		return new DetailSection.Controls(controls());
	}
}
