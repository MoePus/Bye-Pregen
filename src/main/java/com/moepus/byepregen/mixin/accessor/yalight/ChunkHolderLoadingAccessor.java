package com.moepus.byepregen.mixin.accessor.yalight;

import com.moepus.byepregen.MixinFeature;
import com.moepus.byepregen.MixinGate;
import javax.annotation.Nullable;
import net.minecraft.server.level.ChunkHolder;
import net.minecraft.world.level.chunk.LevelChunk;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@MixinGate(feature = MixinFeature.YA_LIGHT)
@Mixin(ChunkHolder.class)
public interface ChunkHolderLoadingAccessor {
    @Accessor(value = "currentlyLoading", remap = false)
    @Nullable
    LevelChunk byepregen$getCurrentlyLoading();
}
