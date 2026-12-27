package de.cech12.unlitcampfire.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import de.cech12.unlitcampfire.mixinaccess.ICampfireBlockMixin;
import de.cech12.unlitcampfire.platform.Services;
import net.minecraft.core.HolderGetter;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CampfireBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateHolder;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Structure files know the vanilla properties, but not the property "infinite". The default state of the campfires cannot
 * be used for generated campfires, because Minecraft saves default states without properties, so another default state
 * changes the campfires in existing worlds. (Forge and NeoForge change it on dedicated servers, NeoForge also in
 * singleplayer. The result is the same there.)
 */
@Mixin(StructureTemplate.class)
public abstract class StructureTemplateMixin {

    @WrapOperation(method = "loadPalette", at = @At(value = "INVOKE", target = "Lnet/minecraft/nbt/NbtUtils;readBlockState(Lnet/minecraft/core/HolderGetter;Lnet/minecraft/nbt/CompoundTag;)Lnet/minecraft/world/level/block/state/BlockState;"))
    private BlockState readBlockStateProxy(HolderGetter<Block> blocks, CompoundTag tag, Operation<BlockState> original) {
        BlockState state = original.call(blocks, tag);
        if (state.is(Blocks.CAMPFIRE) || state.is(Blocks.SOUL_CAMPFIRE)) {
            CompoundTag properties = tag.getCompoundOrEmpty(StateHolder.PROPERTIES_TAG);
            boolean isLitInfinitely = Services.CONFIG.isGeneratedCampfireLitInfinitely(state.is(Blocks.SOUL_CAMPFIRE));
            if (!properties.contains(ICampfireBlockMixin.INFINITE.getName())) {
                state = state.setValue(ICampfireBlockMixin.INFINITE, isLitInfinitely);
            }
            if (!properties.contains(CampfireBlock.LIT.getName())) {
                state = state.setValue(CampfireBlock.LIT, isLitInfinitely);
            }
        }
        return state;
    }

}
