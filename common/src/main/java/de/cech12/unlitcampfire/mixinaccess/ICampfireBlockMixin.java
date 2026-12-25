package de.cech12.unlitcampfire.mixinaccess;

import net.minecraft.core.BlockPos;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BooleanProperty;

public interface ICampfireBlockMixin {

    BooleanProperty INFINITE = BooleanProperty.create("infinite");
    BooleanProperty RUNS_OUT = BooleanProperty.create("runs_out");

    long unlitCampfire$getMaxLitTime(BlockState state);

    long unlitCampfire$getMaxLitTimeExtension(BlockState state);

    long unlitCampfire$getRunsOutIndicatorTime(BlockState state);

    boolean unlitCampfire$burnsInfinite(BlockState state);

    /**
     * Sets the default state, which is used for missing properties of campfires in generated structures.
     */
    void unlitCampfire$setGeneratedLitInfinitely(boolean litInfinitely);

    //vanilla method, must be part of this interface to be overridden by the mixin
    void animateTick(BlockState state, Level level, BlockPos pos, RandomSource random);

}
