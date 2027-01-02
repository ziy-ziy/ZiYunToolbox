package zy.stb.mixin;

import net.minecraft.client.gui.components.inventory.SlotWidget;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.gen.Invoker;
import org.spongepowered.asm.mixin.Mixin;

/**
 * 读取容器界面的布局字段，供一键整理按钮定位与快捷容器右键识别使用。
 */
@Mixin(AbstractContainerScreen.class)
public interface ContainerScreenAccessor {
	@Accessor("leftPos")
	int simpleToolbox$leftPos();

	@Accessor("topPos")
	int simpleToolbox$topPos();

	/** 当前鼠标悬停的槽位控件，与原版判断点击槽位的方式一致。 */
	@Invoker("getHoveredSlot")
	SlotWidget simpleToolbox$hoveredSlotWidget();
}
