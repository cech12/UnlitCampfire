package de.cech12.unlitcampfire;

import de.cech12.unlitcampfire.mixinaccess.ICampfireBlockEntityMixin;
import de.cech12.unlitcampfire.mixinaccess.ICampfireBlockMixin;
import de.cech12.unlitcampfire.platform.Services;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.CampfireBlock;
import net.minecraft.world.level.block.entity.BlockEntity;

import java.util.Collections;
import java.util.Objects;
import java.util.Set;
import java.util.WeakHashMap;

/**
 * A static class for all loaders which initializes everything which is used by all loaders.
 */
public class CommonLoader {

    private static final Set<BlockEntity> CAMPFIRES = Collections.newSetFromMap(new WeakHashMap<>());

    /**
     * Initialize method that should be called by every loader mod in the constructor.
     */
    public static void init() {
        Services.CONFIG.init();
    }

    private CommonLoader() {}

    public static void addCampfire(BlockEntity blockEntity) {
        if (blockEntity != null && blockEntity.getLevel() != null && !blockEntity.getLevel().isClientSide()) {
            CAMPFIRES.add(blockEntity);
        }
    }

    public static void updateCampfiresAfterSleep(LevelAccessor level, int sleepTime) {
        CAMPFIRES.removeIf(Objects::isNull);
        CAMPFIRES.removeIf(BlockEntity::isRemoved);
        CAMPFIRES.removeIf(campfire -> !(campfire instanceof ICampfireBlockEntityMixin));
        CAMPFIRES.stream()
                .filter(campfire -> level == campfire.getLevel())
                .filter(campfire -> campfire.getBlockState().hasProperty(CampfireBlock.LIT) && campfire.getBlockState().getValue(CampfireBlock.LIT))
                .filter(campfire -> campfire.getBlockState().hasProperty(ICampfireBlockMixin.INFINITE) && !campfire.getBlockState().getValue(ICampfireBlockMixin.INFINITE))
                .map(campfire -> (ICampfireBlockEntityMixin) campfire)
                .filter(campfire -> Services.CONFIG.isAffectedBySleepTime(campfire.unlitCampfire$isSoulCampfire()))
                .forEach(campfire -> campfire.unlitCampfire$removeLitTime(sleepTime));
    }

}
