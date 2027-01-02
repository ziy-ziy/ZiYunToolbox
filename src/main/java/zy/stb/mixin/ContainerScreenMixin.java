package zy.stb.mixin;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.inventory.SlotWidget;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.Minecraft;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerInput;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;

import zy.stb.feature.inventory.InventoryTransferFeature;
import zy.stb.feature.inventory.QuickMoveHandler;
import zy.stb.feature.InventorySortFeature;
import zy.stb.feature.QuickContainersFeature;

/**
 * 容器界面交互：一键整理、一键上移、移动整组物品与快捷潜影盒 / 工作台。
 *
 * <ul>
 *   <li>一键整理：点击可整理区域右上角的整理按钮，或按原版按键绑定里的「一键整理」键整理当前界面；
 *       有存储容器的界面整理容器（漏斗、发射器、投掷器除外），熔炉、工作台等界面整理玩家主背包。
 *       只有输入框获得焦点时（如铁砧改名）才不响应快捷键；容器界面初始化时焦点会自动落在物品槽位上，
 *       因此不能简单地按「有焦点就跳过」处理。</li>
 *   <li>一键上移：点击玩家背包上方的上移按钮时，把玩家背包里的物品整组移入当前容器。</li>
 *   <li>移动整组物品：按住快捷键点击或拖动鼠标左键时，把槽位里的整组物品快速移到另一边。
 *       按下时先处理一次点击，之后拖动过程中鼠标每进入一个新槽位就再处理一次；同一个槽位只处理一次。
 *       快捷键未按住时完全交还原版处理。</li>
 *   <li>快捷潜影盒与工作台：在玩家背包界面右键快捷容器物品时，请求服务端直接打开。</li>
 * </ul>
 */
@Mixin(AbstractContainerScreen.class)
public abstract class ContainerScreenMixin {
	@Shadow
	@Final
	protected AbstractContainerMenu menu;

	@Shadow
	private boolean doubleclick;

	@Shadow
	private boolean skipNextRelease;

	@Shadow
	private SlotWidget lastClickSlotWidget;

	@Shadow
	protected abstract SlotWidget getHoveredSlot();

	@Shadow
	protected abstract void slotClicked(SlotWidget slot, int slotId, int mouseButton, ContainerInput input);

	/** 本次拖动中已处理过的槽位，避免同一格反复移动。 */
	@Unique
	private SlotWidget simpleToolbox$lastQuickMoveSlot;

	@Inject(method = "mouseClicked", at = @At("HEAD"), cancellable = true)
	private void simpleToolbox$onMouseClicked(MouseButtonEvent event, boolean doubleClick,
			CallbackInfoReturnable<Boolean> cir) {
		simpleToolbox$lastQuickMoveSlot = null;
		// 移动整组物品：按住快捷键点击（手上拿着物品时交还原版 / 其他逻辑处理）
		if (QuickMoveHandler.shouldStartQuickMove(InventorySortFeature.isQuickMoveEnabled(), event.isLeftMouse(),
				simpleToolbox$quickMoveKeyDown(), menu.getCarried().isEmpty())) {
			SlotWidget hovered = getHoveredSlot();
			if (hovered != null) {
				if (!hovered.slot().getItem().isEmpty()) {
					slotClicked(hovered, hovered.slot().index, 0, ContainerInput.QUICK_MOVE);
				}
				simpleToolbox$lastQuickMoveSlot = hovered;
				// 与直接点击槽位时的原版状态保持一致，避免松开鼠标时触发双击整理
				lastClickSlotWidget = hovered;
				doubleclick = false;
				skipNextRelease = true;
				cir.setReturnValue(true);
				return;
			}
		}
		AbstractContainerScreen<?> screen = (AbstractContainerScreen<?>) (Object) this;
		if (event.isLeftMouse()) {
			// 一键整理：点击整理按钮
			if (InventorySortFeature.isEnabled() && InventorySortFeature.isOverButton(screen, event.x(), event.y())) {
				InventorySortFeature.sortOpenContainer(Minecraft.getInstance(), screen);
				cir.setReturnValue(true);
				return;
			}
			// 一键上移：点击上移按钮
			if (InventoryTransferFeature.isOverButton(screen, event.x(), event.y())) {
				InventoryTransferFeature.transferInventoryToContainer(Minecraft.getInstance(), screen);
				cir.setReturnValue(true);
				return;
			}
		}
		// 快捷潜影盒与工作台：右键快捷容器物品
		if (event.isRightMouse() && QuickContainersFeature.tryOpenFromInventory(screen)) {
			cir.setReturnValue(true);
		}
	}

	@Inject(method = "mouseDragged", at = @At("HEAD"), cancellable = true)
	private void simpleToolbox$quickMoveOnDrag(MouseButtonEvent event, double dragX, double dragY,
			CallbackInfoReturnable<Boolean> cir) {
		if (!QuickMoveHandler.shouldDragQuickMove(InventorySortFeature.isQuickMoveEnabled(), event.isLeftMouse(),
				simpleToolbox$quickMoveKeyDown())) {
			return;
		}
		// 手上拿着物品时交还原版的拖动分堆逻辑
		if (!menu.getCarried().isEmpty()) {
			simpleToolbox$lastQuickMoveSlot = null;
			return;
		}
		SlotWidget hovered = getHoveredSlot();
		if (hovered == null) {
			simpleToolbox$lastQuickMoveSlot = null;
			cir.setReturnValue(true);
			return;
		}
		if (hovered != simpleToolbox$lastQuickMoveSlot) {
			boolean hasItem = !hovered.slot().getItem().isEmpty();
			simpleToolbox$lastQuickMoveSlot = hovered;
			if (QuickMoveHandler.shouldQuickMoveSlot(hasItem, false)) {
				slotClicked(hovered, hovered.slot().index, 0, ContainerInput.QUICK_MOVE);
			}
		}
		// 按住快捷键时不再执行原版的拖动分堆逻辑
		cir.setReturnValue(true);
	}

	@Inject(method = "mouseReleased", at = @At("HEAD"))
	private void simpleToolbox$resetQuickMoveDrag(MouseButtonEvent event, CallbackInfoReturnable<Boolean> cir) {
		if (event.isLeftMouse()) {
			simpleToolbox$lastQuickMoveSlot = null;
		}
	}

	@Inject(method = "keyPressed", at = @At("HEAD"), cancellable = true)
	private void simpleToolbox$sortOnHotkey(KeyEvent event, CallbackInfoReturnable<Boolean> cir) {
		// 只有输入框聚焦时不响应，避免影响正常打字
		boolean focusedEditBox = ((Screen) (Object) this).getFocused() instanceof EditBox;
		InputConstants.Key configured = InventorySortFeature.configuredKey();
		boolean keyMatches = configured != null && configured.equals(InputConstants.getKey(event));
		if (!QuickMoveHandler.shouldSortOnHotkey(InventorySortFeature.isEnabled(), event.repeat(), focusedEditBox,
				keyMatches)) {
			return;
		}
		AbstractContainerScreen<?> screen = (AbstractContainerScreen<?>) (Object) this;
		InventorySortFeature.sortOpenContainer(Minecraft.getInstance(), screen);
		cir.setReturnValue(true);
	}

	/** 「移动整组物品」快捷键当前是否被按住；键位名非法或未绑定时返回 {@code false}。 */
	@Unique
	private static boolean simpleToolbox$quickMoveKeyDown() {
		InputConstants.Key key;
		try {
			key = InputConstants.getKey(InventorySortFeature.quickMoveKeyName());
		} catch (IllegalArgumentException e) {
			return false;
		}
		if (key == null || key.getType() != InputConstants.Type.KEYBOARD) {
			return false;
		}
		// 容器界面打开时原版不会更新 KeyMapping 的按下状态，因此直接查询键盘
		return InputConstants.isKeyDown(key.getValue());
	}
}
