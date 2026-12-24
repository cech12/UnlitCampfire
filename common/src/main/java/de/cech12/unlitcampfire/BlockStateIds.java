package de.cech12.unlitcampfire;

import de.cech12.unlitcampfire.mixinaccess.ICampfireBlockMixin;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.CampfireBlock;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Block states are sent over the network as sequential numbers. The block states this mod adds to the vanilla campfires
 * must not shift the numbers of the vanilla block states. Otherwise, clients with this mod see wrong blocks on servers
 * without it (issue #93). For that reason they are numbered after all vanilla block states.
 */
public class BlockStateIds {

    private BlockStateIds() {}

    /**
     * @return true, if the given state belongs to a vanilla campfire and has no counterpart in vanilla.
     */
    public static boolean isAdditionalState(BlockState state) {
        return state.getBlock() instanceof CampfireBlock
                && state.hasProperty(ICampfireBlockMixin.INFINITE) && state.hasProperty(ICampfireBlockMixin.RUNS_OUT)
                && (state.getValue(ICampfireBlockMixin.INFINITE) || state.getValue(ICampfireBlockMixin.RUNS_OUT))
                && isVanillaBlock(state.getBlock());
    }

    @SuppressWarnings("deprecation")
    public static boolean isVanillaBlock(Block block) {
        return block.builtInRegistryHolder().key().location().getNamespace().equals(ResourceLocation.DEFAULT_NAMESPACE);
    }

}
