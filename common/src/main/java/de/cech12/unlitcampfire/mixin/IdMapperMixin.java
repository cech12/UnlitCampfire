package de.cech12.unlitcampfire.mixin;

import de.cech12.unlitcampfire.BlockStateIds;
import net.minecraft.core.IdMapper;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.ArrayList;
import java.util.List;

/**
 * All mod loaders fill (and refill) the block state ids with the add method. When a vanilla state is added, the
 * additional campfire states at the end of the list are moved behind it.
 */
@Mixin(IdMapper.class)
public abstract class IdMapperMixin<T> {

    @Shadow private int nextId;
    @Shadow @Final private List<T> idToT;

    @Shadow public abstract void addMapping(T thing, int id);

    @Inject(at = @At("HEAD"), method = "add", cancellable = true)
    private void addProxy(T thing, CallbackInfo info) {
        if (!(thing instanceof BlockState state) || this.nextId != this.idToT.size()) {
            return;
        }
        int end = this.nextId;
        int start = end;
        while (start > 0 && this.idToT.get(start - 1) instanceof BlockState last && BlockStateIds.isAdditionalState(last)) {
            start--;
        }
        if (start == end || !BlockStateIds.isVanillaBlock(state.getBlock()) || BlockStateIds.isAdditionalState(state)) {
            return;
        }
        List<T> additionalStates = new ArrayList<>(this.idToT.subList(start, end));
        this.addMapping(thing, start);
        for (int i = 0; i < additionalStates.size(); i++) {
            this.addMapping(additionalStates.get(i), start + 1 + i);
        }
        info.cancel();
    }

}
