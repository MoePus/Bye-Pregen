package com.moepus.byepregen.yalight.engine;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.common.extensions.IForgeBlock;

import java.lang.reflect.Method;

public final class YABlockStateLightClass {
    public static final int CLEAR = 0;
    public static final int FULL = 1;
    public static final int SHAPED = 2;
    public static final int SLOW = 3;

    private static final int VALUES_PER_WORD = 16;
    private static final int BITS_PER_VALUE = 2;
    private static final int VALUE_MASK = 3;
    private static final ClassValue<Boolean> DYNAMIC_LIGHT_BLOCKS = new ClassValue<>() {
        @Override
        protected Boolean computeValue(Class<?> type) {
            try {
                Method method = type.getMethod(
                        "getLightEmission", BlockState.class, BlockGetter.class, BlockPos.class);
                return method.getDeclaringClass() != IForgeBlock.class;
            } catch (ReflectiveOperationException | LinkageError exception) {
                return true;
            }
        }
    };
    private static volatile Table table = buildPackedTable();

    private record Table(int size, int[] packed) {
    }

    private YABlockStateLightClass() {
    }

    public static void initialize() {
        // Class initialization builds the first snapshot; Forge remaps publish replacements.
    }

    public static void rebuild() {
        table = buildPackedTable();
    }

    public static int fromRawId(int rawId) {
        Table snapshot = table;
        if (rawId < 0 || rawId >= snapshot.size()) {
            return SLOW;
        }
        int wordIndex = rawId / VALUES_PER_WORD;
        int word = snapshot.packed()[wordIndex];
        int shift = (rawId % VALUES_PER_WORD) * BITS_PER_VALUE;
        return (word >>> shift) & VALUE_MASK;
    }

    private static Table buildPackedTable() {
        int size = Block.BLOCK_STATE_REGISTRY.size();
        int[] packed = new int[(size + VALUES_PER_WORD - 1) / VALUES_PER_WORD];
        for (int rawId = 0; rawId < size; ++rawId) {
            int lightClass = classifySafely(Block.stateById(rawId));
            packed[rawId / VALUES_PER_WORD] |= lightClass << ((rawId % VALUES_PER_WORD) * BITS_PER_VALUE);
        }
        return new Table(size, packed);
    }

    private static int classifySafely(BlockState state) {
        if (state == null) {
            return SLOW;
        }
        try {
            return classify(state);
        } catch (Throwable throwable) {
            return SLOW;
        }
    }

    private static int classify(BlockState state) {
        if (needsStateLightColor(state)) {
            return SLOW;
        }
        if (state.getBlock().hasDynamicShape()) {
            return SLOW;
        }

        // Only classify facts that are stable without a world/pos lookup. Everything ambiguous stays slow.
        int lightBlock = state.getLightBlock(EmptyBlockGetter.INSTANCE, BlockPos.ZERO);
        boolean emptyShape = YALightMath.isEmptyShape(state);
        if (lightBlock == 0 && emptyShape) {
            return CLEAR;
        }
        if (lightBlock == 0) {
            return SHAPED;
        }
        // FULL is packed as the constant 1, so it must be safe to use a constant full face shape.
        if (lightBlock >= 15 && state.isSolidRender(EmptyBlockGetter.INSTANCE, BlockPos.ZERO)) {
            return FULL;
        }
        return SLOW;
    }

    static boolean isPotentialLightSource(BlockState state) {
        return state.getLightEmission() != 0 || DYNAMIC_LIGHT_BLOCKS.get(state.getBlock().getClass());
    }

    private static boolean needsStateLightColor(BlockState state) {
        return isPotentialLightSource(state) || state.emissiveRendering(EmptyBlockGetter.INSTANCE, BlockPos.ZERO);
    }
}
