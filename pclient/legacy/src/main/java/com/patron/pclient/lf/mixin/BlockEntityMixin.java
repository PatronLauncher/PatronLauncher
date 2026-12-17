package com.patron.pclient.lf.mixin;

import com.patron.pclient.lf.Cull189;
import com.patron.pclient.util.Occlusion;
import net.minecraft.block.entity.BlockEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

/** Duvar arkası eleme durumu nesnenin üstünde tutulur (arama tablosu gerekmez). */
@Mixin(BlockEntity.class)
public abstract class BlockEntityMixin implements Cull189.Holder {
	@Unique private Occlusion.State pclient$cullState;

	@Override public Occlusion.State pclient$cull() {
		if (pclient$cullState == null) pclient$cullState = new Occlusion.State();
		return pclient$cullState;
	}
}
