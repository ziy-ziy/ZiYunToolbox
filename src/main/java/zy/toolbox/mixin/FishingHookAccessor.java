package zy.toolbox.mixin;

import net.minecraft.world.entity.projectile.FishingHook;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/**
 * 读取鱼漂的咬钩状态：原版字段是私有的，且没有公开的读取方法。
 *
 * <p>该字段由同步数据 {@code DATA_BITING} 在客户端更新，能准确反映鱼是否上钩。</p>
 */
@Mixin(FishingHook.class)
public interface FishingHookAccessor {
	@Accessor("biting")
	boolean ziyunToolbox$isBiting();
}
