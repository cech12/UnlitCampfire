package de.cech12.unlitcampfire.gametest;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.Enchantment;

import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Loader specific operations that the game tests need, but that cannot be done with vanilla code alone.
 * Each loader provides an implementation in its gametest source set (see META-INF/services).
 */
public interface IGameTestPlatform {

    /**
     * Reads the raw values of all config options of the mod.
     *
     * @return values (Double for every number, Boolean or String), keyed by the option name of the config classes
     */
    Map<String, Object> getConfig();

    /**
     * Changes config values of the mod at runtime, as if a server admin changed the config file. Loaders with a
     * validating config system (Forge, NeoForge) must apply their correction of invalid values here.
     *
     * @param values raw values (Number, Boolean or String) of the options to change, keyed like {@link #getConfig()}
     */
    void setConfig(Map<String, Object> values);

    /**
     * Reads the defaults of all options from the config definition of the loader (Forge/NeoForge: the config spec,
     * Fabric: the initial values of the config class), not from the current config values.
     *
     * @return default values of the config definition, keyed like {@link #getConfig()}
     */
    Map<String, Object> defaultConfig();

    /**
     * Runs code while no config is loaded (e.g. in the main menu or during startup).
     *
     * @param code code that uses the config service
     * @return false if the config of the loader is always loaded, then the code is not executed
     */
    boolean whileConfigIsNotLoaded(Runnable code);

    /**
     * Checks if an item can get the enchantment (enchanted book in an anvil).
     *
     * @param stack item to enchant
     * @param enchantment enchantment
     * @return true if the item supports the enchantment
     */
    boolean canEnchant(ItemStack stack, Holder<Enchantment> enchantment);

    /** Ways to change the wake-up time in the event of the loader. */
    enum SleepAdjustment {
        /** absolute time */
        ABSOLUTE,
        /** number of ticks */
        RELATIVE,
        /** the normal wake-up time of vanilla */
        WAKE_UP_MARKER,
        /** a time marker that does not exist */
        UNKNOWN_MARKER
    }

    /**
     * Posts the event of the loader that is fired when all players slept. The time itself is not changed.
     *
     * @param level level of the sleeping players
     * @param adjustment kind of the wake-up time
     * @param ticks absolute time or number of ticks, ignored for markers
     * @return false if the loader does not have this kind of wake-up time, then no event is posted
     */
    boolean postSleepFinished(ServerLevel level, SleepAdjustment adjustment, long ticks);

    /**
     * Reads the data that the server sends to Jade for a block.
     *
     * @param level level of the block
     * @param pos absolute position of the block
     * @return data, empty if the mod does not support Jade on this loader
     */
    Optional<CompoundTag> jadeServerData(ServerLevel level, BlockPos pos);

    /**
     * Reads the texts that The One Probe shows for a block.
     *
     * @param level level of the block
     * @param pos absolute position of the block
     * @return texts of the mod, empty if the mod does not support The One Probe on this loader
     */
    Optional<List<Component>> theOneProbeTexts(ServerLevel level, BlockPos pos);

    /**
     * Notifies the mod that the config file was changed, like the loader does it. The mod uses the current config
     * values. Does nothing on loaders without such an event (Fabric).
     */
    void fireConfigReload();

    /**
     * Reads how many tooltip lines the config screen shows for the options and categories.
     *
     * @return number of lines, keyed by the name of the category or "category.option", empty on loaders without own
     *         texts in the config screen (Forge, NeoForge)
     */
    default Map<String, Integer> configTooltipLines() {
        return Map.of();
    }

}
