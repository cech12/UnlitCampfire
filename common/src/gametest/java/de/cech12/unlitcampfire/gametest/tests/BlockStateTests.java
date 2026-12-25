package de.cech12.unlitcampfire.gametest.tests;

import de.cech12.unlitcampfire.gametest.UnlitCampfireGameTests;
import de.cech12.unlitcampfire.mixinaccess.ICampfireBlockMixin;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

import java.util.List;

/**
 * Tests of the network ids of the block states.
 */
public final class BlockStateTests {

    private BlockStateTests() {}

    public static void register(UnlitCampfireGameTests.TestCollector tests) {
        tests.add("blockstate/vanilla_ids_are_not_shifted", BlockStateTests::vanillaIdsAreNotShifted);
    }

    /**
     * The vanilla block states have the same network ids as without this mod, the additional campfire states follow
     * behind them. Otherwise, clients with this mod see wrong blocks on servers without it (issue #93).
     */
    public static void vanillaIdsAreNotShifted(GameTestHelper helper) {
        int nextId = 0;
        for (Block block : BuiltInRegistries.BLOCK) {
            if (!BuiltInRegistries.BLOCK.getKey(block).getNamespace().equals(Identifier.DEFAULT_NAMESPACE)) {
                continue;
            }
            for (BlockState state : block.getStateDefinition().getPossibleStates()) {
                if (!isAdditionalState(state)) {
                    helper.assertValueEqual(Block.BLOCK_STATE_REGISTRY.getId(state), nextId, "id of " + state);
                    helper.assertTrue(Block.BLOCK_STATE_REGISTRY.byId(nextId) == state, "id " + nextId + " is not " + state);
                    nextId++;
                }
            }
        }
        for (Block campfire : List.of(Blocks.CAMPFIRE, Blocks.SOUL_CAMPFIRE)) {
            List<BlockState> additionalStates = campfire.getStateDefinition().getPossibleStates().stream()
                    .filter(BlockStateTests::isAdditionalState).toList();
            helper.assertValueEqual(additionalStates.size(), 96, "number of additional states of " + campfire);
            for (BlockState state : additionalStates) {
                helper.assertValueEqual(Block.BLOCK_STATE_REGISTRY.getId(state), nextId, "id of " + state);
                helper.assertTrue(Block.BLOCK_STATE_REGISTRY.byId(nextId) == state, "id " + nextId + " is not " + state);
                nextId++;
            }
        }
        helper.succeed();
    }

    private static boolean isAdditionalState(BlockState state) {
        return state.getValueOrElse(ICampfireBlockMixin.INFINITE, false) || state.getValueOrElse(ICampfireBlockMixin.RUNS_OUT, false);
    }

}
