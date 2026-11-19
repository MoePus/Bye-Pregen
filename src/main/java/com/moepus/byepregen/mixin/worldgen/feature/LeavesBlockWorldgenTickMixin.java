package com.moepus.byepregen.mixin.worldgen.feature;

import com.moepus.byepregen.Byepregen;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.WorldGenRegion;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluids;
import org.mixinlite.injector.InjectLite;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(value = LeavesBlock.class,remap = false, priority = 500)
public abstract class LeavesBlockWorldgenTickMixin {
    @Unique
    private static final TagKey<Block> byepregen$KEEP_WORLDGEN_LEAF_TICKS = TagKey.create(
            Registries.BLOCK, ResourceLocation.fromNamespaceAndPath(Byepregen.MODID, "keep_worldgen_leaf_ticks"));

    @InjectLite(method = "updateShape", at = @At("HEAD"), cancel = true, cancelOnNonNull = true)
    private BlockState byepregen$skipStableWorldgenLeafTick(
            final BlockState state,
            final Direction direction,
            final BlockState neighborState,
            final LevelAccessor level,
            final BlockPos pos,
            final BlockPos neighborPos
    ) {
        if (!(level instanceof WorldGenRegion) || state.is(byepregen$KEEP_WORLDGEN_LEAF_TICKS)) {
            return null;
        }

        if (state.getValue(LeavesBlock.WATERLOGGED)) {
            level.scheduleTick(pos, Fluids.WATER, Fluids.WATER.getTickDelay(level));
        }

        return state;
    }
}
