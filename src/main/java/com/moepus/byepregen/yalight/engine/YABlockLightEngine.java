package com.moepus.byepregen.yalight.engine;

import com.moepus.byepregen.yalight.storage.YAChunkLightData;
import com.moepus.byepregen.yalight.storage.YALightStorage;
import com.moepus.byepregen.yalight.storage.YANibbleArray;
import com.moepus.byepregen.yalight.storage.YAVisibleLightReader;

import java.util.function.BiConsumer;
import java.util.function.BiPredicate;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.DataLayer;
import net.minecraft.world.level.chunk.LightChunkGetter;
import net.minecraft.world.level.lighting.BlockLightEngine;
import net.minecraft.world.level.lighting.LayerLightSectionStorage;

public final class YABlockLightEngine extends BlockLightEngine implements YALightLayerEngine {
    private static final BiPredicate<BlockState, BlockPos> LIGHT_SOURCE_FILTER =
            (state, pos) -> YABlockStateLightClass.isPotentialLightSource(state);

    final LightChunkGetter chunkGetter;
    final BlockGetter levelReader;
    final YALightStorage storage;
    final YAChunkRunCache runCache;
    final BlockPos.MutableBlockPos mutablePos = new BlockPos.MutableBlockPos();
    private final YALightQueue lightQueue = new YALightQueue(LightLayer.BLOCK);
    private final YADLongQueue decreaseQueue = new YADLongQueue();
    private final YADLongQueue increaseQueue = new YADLongQueue();
    private final YALightBlockAccess blocks;
    private final BiConsumer<BlockPos, BlockState> lightSourceVisitor = this::queueLightSource;

    public YABlockLightEngine(LightChunkGetter chunkGetter) {
        super(chunkGetter, null);
        this.chunkGetter = chunkGetter;
        this.runCache = new YAChunkRunCache(chunkGetter);
        this.levelReader = chunkGetter.getLevel();
        this.storage = new YALightStorage(chunkGetter, chunkGetter.getLevel(), LightLayer.BLOCK);
        this.blocks = new YALightBlockAccess(this.runCache, chunkGetter, this.levelReader, this.mutablePos);
    }

    @Override
    public LightChunkGetter chunkGetter() {
        return this.chunkGetter;
    }

    @Override
    public LightLayer lightLayer() {
        return LightLayer.BLOCK;
    }

    @Override
    public YALightStorage storage() {
        return this.storage;
    }

    @Override
    public YAChunkRunCache runCache() {
        return this.runCache;
    }

    @Override
    public YALightQueue lightQueue() {
        return this.lightQueue;
    }

    @Override
    public YADLongQueue decreaseQueue() {
        return this.decreaseQueue;
    }

    @Override
    public YADLongQueue increaseQueue() {
        return this.increaseQueue;
    }

    @Override
    public YALightBlockAccess blockAccess() {
        return this.blocks;
    }

    @Override
    public int sourceLight(long pos, int block) {
        if (!this.blocks.isSlow(block)) {
            return 0;
        }
        BlockState state = this.blocks.toState(block);
        return state.getLightEmission(this.levelReader, this.mutablePos.set(pos));
    }

    @Override
    public void checkBlock(BlockPos pos) {
        YALightLayerEngine.super.checkBlock(pos);
    }

    @Override
    public boolean hasLightWork() {
        return YALightLayerEngine.super.hasLightWork();
    }

    @Override
    public int runLightUpdates() {
        return YALightLayerEngine.super.runLightUpdates();
    }

    @Override
    public void updateSectionStatus(SectionPos pos, boolean isEmpty) {
        YALightLayerEngine.super.updateSectionStatus(pos, isEmpty);
    }

    @Override
    public void setLightEnabled(ChunkPos pos, boolean lightEnabled) {
        YALightLayerEngine.super.setLightEnabled(pos, lightEnabled);
    }

    @Override
    public void propagateLightSources(ChunkPos pos) {
        YALightLayerEngine.super.propagateLightSources(pos);
    }

    @Override
    public DataLayer getDataLayerData(SectionPos pos) {
        return YALightLayerEngine.super.getDataLayerData(pos);
    }

    @Override
    public int getLightValue(BlockPos pos) {
        int chunkX = pos.getX() >> 4;
        int chunkZ = pos.getZ() >> 4;
        YAChunkLightData data = this.storage.existingData(this.storage.chunkAccess(chunkX, chunkZ));
        return this.getVisibleLightValue(pos, data);
    }

    int getVisibleLightValue(BlockPos pos, YAChunkLightData data) {
        YANibbleArray[] sections = data == null
                ? YAVisibleLightReader.EMPTY_SECTIONS
                : data.visibleSections();
        int sectionIndex = this.storage.sectionIndex(pos.getY() >> 4);
        return YAVisibleLightReader.blockLight(sections, sectionIndex, pos);
    }

    @Override
    public void queueSectionData(long sectionPos, @Nullable DataLayer data) {
        this.queueSectionData(SectionPos.of(sectionPos), data);
    }

    @Override
    public void retainData(ChunkPos pos, boolean retainData) {
        // YA light data is chunk-owned.
    }

    @Override
    public String getDebugData(long sectionPos) {
        return this.getDebugData(SectionPos.of(sectionPos));
    }

    @Override
    public LayerLightSectionStorage.SectionType getDebugSectionType(long sectionPos) {
        return this.lightOnInSection(SectionPos.of(sectionPos))
                ? LayerLightSectionStorage.SectionType.LIGHT_AND_DATA
                : LayerLightSectionStorage.SectionType.EMPTY;
    }

    @Override
    public void checkBlockInternal(long pos) {
        int x = BlockPos.getX(pos);
        int y = BlockPos.getY(pos);
        int z = BlockPos.getZ(pos);
        if (!this.canUseSection(x >> 4, y >> 4, z >> 4)) {
            return;
        }

        int block = this.blocks.blockAt(x, y, z);
        int emitted = 0;
        // Fast classes are guaranteed non-emissive; only slow blocks need a BlockState source query.
        if (this.blocks.isSlow(block)) {
            BlockState state = this.blocks.toState(block);
            emitted = state.getLightEmission(this.levelReader, this.mutablePos.set(pos));
        }
        int current = this.getCachedUpdatingLight(x, y, z);
        if (current > emitted) {
            this.setCachedUpdatingLight(x, y, z, 0);
            this.enqueueDecrease(pos, current, YALightMath.ALL_DIRECTIONS);
        } else {
            this.enqueueDecrease(pos, 1, YALightMath.ALL_DIRECTIONS);
        }
        if (emitted > 0) {
            this.enqueueIncrease(pos, emitted, YALightMath.ALL_DIRECTIONS, YALightMath.FLAG_WRITE_LEVEL);
        }
    }

    @Override
    public void propagateLightSourcesInternal(ChunkAccess chunk, boolean fresh) {
        // Forge's default light-source scan prefilters sections at BlockPos.ZERO.
        chunk.findBlocks(LIGHT_SOURCE_FILTER, this.lightSourceVisitor);
    }

    private void queueLightSource(BlockPos pos, BlockState state) {
        int emitted = state.getLightEmission(this.levelReader, pos);
        if (emitted <= 0) {
            return;
        }
        int x = pos.getX();
        int y = pos.getY();
        int z = pos.getZ();
        if (this.getCachedUpdatingLight(x, y, z) < emitted) {
            this.setCachedUpdatingLight(x, y, z, emitted);
        }
        this.enqueueIncrease(pos.asLong(), emitted, YALightMath.ALL_DIRECTIONS, 0L);
    }

    @Override
    public void propagateIncrease(long pos, long meta) {
        YABlockLightPropagation.increase(this, pos, meta);
    }

    @Override
    public void propagateDecrease(long pos, long meta) {
        YABlockLightPropagation.decrease(this, pos, meta);
    }
}
