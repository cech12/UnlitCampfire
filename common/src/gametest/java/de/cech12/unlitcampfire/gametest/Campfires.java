package de.cech12.unlitcampfire.gametest;

import de.cech12.unlitcampfire.mixinaccess.ICampfireBlockEntityMixin;
import de.cech12.unlitcampfire.mixinaccess.ICampfireBlockMixin;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.item.crafting.RecipeManager;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CampfireBlock;
import net.minecraft.world.level.block.entity.CampfireBlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Both campfires with their config options, and methods to place and run them.
 */
public enum Campfires {

    CAMPFIRE(Blocks.CAMPFIRE, "CAMPFIRE"),
    SOUL_CAMPFIRE(Blocks.SOUL_CAMPFIRE, "SOUL_CAMPFIRE");

    private static final BlockPos POS = TestUtils.CENTER;

    private final Block block;
    private final String optionName;

    Campfires(Block block, String optionName) {
        this.block = block;
        this.optionName = optionName;
    }

    public Block block() {
        return this.block;
    }

    /** @return name of a config option of this campfire, "X" is replaced by the name of the campfire (e.g. "X_LIT_TIME") */
    public String option(String option) {
        return option.replaceAll("(^|_)X(_|$)", "$1" + this.optionName + "$2");
    }

    /** @return the other campfire, to check that its options have no effect */
    public Campfires other() {
        return this == CAMPFIRE ? SOUL_CAMPFIRE : CAMPFIRE;
    }

    /** Lit campfire that goes out after some time, like a campfire that a player has placed and lit. */
    public CampfireBlockEntity placeLit(GameTestHelper helper) {
        return this.place(helper, this.state(true, false));
    }

    public CampfireBlockEntity place(GameTestHelper helper, BlockState state) {
        helper.setBlock(POS, Blocks.AIR);
        helper.setBlock(POS, state);
        return helper.getBlockEntity(POS, CampfireBlockEntity.class);
    }

    public BlockState state(boolean lit, boolean infinite) {
        return this.block.defaultBlockState().setValue(CampfireBlock.LIT, lit)
                .setValue(ICampfireBlockMixin.INFINITE, infinite).setValue(ICampfireBlockMixin.RUNS_OUT, false);
    }

    /**
     * Runs ticks of the placed campfire immediately (like the block entity ticker of vanilla). So a test can run it for
     * a long time without waiting and with changed config values.
     */
    public static void tick(GameTestHelper helper, int ticks) {
        var level = helper.getLevel();
        BlockPos pos = helper.absolutePos(POS);
        var recipes = RecipeManager.createCheck(RecipeType.CAMPFIRE_COOKING);
        for (int tick = 0; tick < ticks; tick++) {
            if (!(level.getBlockEntity(pos) instanceof CampfireBlockEntity campfire)) {
                return;
            }
            BlockState state = campfire.getBlockState();
            if (state.getValue(CampfireBlock.LIT)) {
                CampfireBlockEntity.cookTick(level, pos, state, campfire, recipes);
            } else {
                CampfireBlockEntity.cooldownTick(level, pos, state, campfire);
            }
        }
    }

    /** @return ticks until the placed campfire is not lit anymore, -1 if it still burns after the given maximum */
    public static int ticksUntilUnlit(GameTestHelper helper, int maxTicks) {
        for (int tick = 0; tick <= maxTicks; tick++) {
            if (!isLit(helper)) {
                return tick;
            }
            tick(helper, 1);
        }
        return -1;
    }

    public static boolean isLit(GameTestHelper helper) {
        return helper.getBlockState(POS).getValueOrElse(CampfireBlock.LIT, false);
    }

    /** @return ticks that the campfire has already burned (negative after adding burnables) */
    public static long litTime(CampfireBlockEntity campfire) {
        return access(campfire).unlitCampfire$getLitTime();
    }

    public static ICampfireBlockEntityMixin access(CampfireBlockEntity campfire) {
        return (ICampfireBlockEntityMixin) campfire;
    }

}
