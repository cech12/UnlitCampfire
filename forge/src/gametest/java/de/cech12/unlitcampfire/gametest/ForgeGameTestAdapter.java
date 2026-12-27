package de.cech12.unlitcampfire.gametest;

import com.electronwill.nightconfig.core.CommentedConfig;
import de.cech12.unlitcampfire.Constants;
import de.cech12.unlitcampfire.platform.ForgeConfigHelper;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraftforge.common.ForgeConfigSpec;
import net.minecraftforge.event.level.SleepFinishedTimeEvent;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.config.ConfigTracker;
import net.minecraftforge.fml.config.ModConfig;
import net.minecraftforge.fml.event.config.ModConfigEvent;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import net.minecraftforge.registries.RegisterEvent;

import java.lang.reflect.Field;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Thin Forge adapter for the common game tests. Only part of the gametest source set, which is loaded as separate
 * test mod (ForgeGradle does not merge it into the main mod).
 */
@Mod(ForgeGameTestAdapter.MOD_ID)
public final class ForgeGameTestAdapter implements IGameTestPlatform {

    /** mod id of the test mod */
    public static final String MOD_ID = "unlitcampfire_gametest";

    /** Only used by the ServiceLoader. */
    public ForgeGameTestAdapter() {}

    /**
     * Constructor of the test mod.
     * @param context mod loading context
     */
    public ForgeGameTestAdapter(FMLJavaModLoadingContext context) {
        RegisterEvent.getBus(context.getModBusGroup()).addListener(ForgeGameTestAdapter::register);
    }

    private static void register(RegisterEvent event) {
        event.register(Registries.TEST_FUNCTION, helper -> UnlitCampfireGameTests.registerTestFunctions(helper::register));
        event.register(Registries.TEST_ENVIRONMENT_DEFINITION_TYPE, helper -> UnlitCampfireGameTests.registerEnvironmentTypes(helper::register));
    }

    /** All options of the config definition, keyed by the name of their constant. */
    @SuppressWarnings("unchecked")
    private static Map<String, ForgeConfigSpec.ConfigValue<Object>> options() {
        Map<String, ForgeConfigSpec.ConfigValue<Object>> options = new LinkedHashMap<>();
        for (Field field : ForgeConfigHelper.class.getDeclaredFields()) {
            if (ForgeConfigSpec.ConfigValue.class.isAssignableFrom(field.getType())) {
                options.put(field.getName(), (ForgeConfigSpec.ConfigValue<Object>) read(field, null));
            }
        }
        return options;
    }

    private static Object read(Field field, Object owner) {
        try {
            field.setAccessible(true);
            return field.get(owner);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("Cannot access the config", e);
        }
    }

    private static Object toCommon(Object value) {
        return value instanceof Number number ? (Object) number.doubleValue() : value;
    }

    private static Object toLoader(ForgeConfigSpec.ConfigValue<Object> option, Object value) {
        Object converted = value;
        if (value instanceof Number number) {
            Object type = option.getDefault();
            converted = type instanceof Integer ? (Object) (int) number.doubleValue() : type instanceof Long ? (Object) (long) number.doubleValue() : (Object) number.doubleValue();
        }
        // like loading a config file: Forge corrects invalid values (the mod itself does not do it here)
        ForgeConfigSpec.ValueSpec spec = spec().getSpec().get(option.getPath());
        return spec.test(converted) ? converted : spec.correct(converted);
    }

    @Override
    public Map<String, Object> getConfig() {
        Map<String, Object> values = new LinkedHashMap<>();
        options().forEach((name, option) -> values.put(name, toCommon(option.get())));
        return values;
    }

    @Override
    public void setConfig(Map<String, Object> values) {
        Map<String, ForgeConfigSpec.ConfigValue<Object>> options = options();
        values.forEach((name, value) -> options.get(name).set(toLoader(options.get(name), value)));
    }

    @Override
    public Map<String, Object> defaultConfig() {
        Map<String, Object> values = new LinkedHashMap<>();
        options().forEach((name, option) -> values.put(name, toCommon(option.getDefault())));
        return values;
    }

    @Override
    public boolean whileConfigIsNotLoaded(Runnable code) {
        ForgeConfigSpec spec = spec();
        CommentedConfig loaded;
        try {
            loaded = (CommentedConfig) read(ForgeConfigSpec.class.getDeclaredField("childConfig"), spec);
        } catch (NoSuchFieldException e) {
            throw new IllegalStateException("Cannot access the config", e);
        }
        spec.setConfig(null);
        try {
            code.run();
        } finally {
            spec.setConfig(loaded);
        }
        return true;
    }

    private static ForgeConfigSpec spec() {
        try {
            return (ForgeConfigSpec) read(ForgeConfigHelper.class.getDeclaredField("SERVER_CONFIG"), null);
        } catch (NoSuchFieldException e) {
            throw new IllegalStateException("Cannot access the config", e);
        }
    }

    @Override
    public boolean canEnchant(ItemStack stack, Holder<Enchantment> enchantment) {
        return enchantment.value().canEnchant(stack);
    }

    @Override
    public boolean postSleepFinished(ServerLevel level, SleepAdjustment adjustment, long ticks) {
        if (adjustment != SleepAdjustment.ABSOLUTE) {
            return false;
        }
        SleepFinishedTimeEvent.BUS.post(new SleepFinishedTimeEvent(level, ticks, ticks));
        return true;
    }

    @Override
    public Optional<CompoundTag> jadeServerData(ServerLevel level, BlockPos pos) {
        return Optional.empty();
    }

    @Override
    public Optional<List<Component>> theOneProbeTexts(ServerLevel level, BlockPos pos) {
        return Optional.empty();
    }

    @Override
    public void fireConfigReload() {
        ModConfig config = ConfigTracker.INSTANCE.configSets().get(ModConfig.Type.SERVER).stream()
                .filter(modConfig -> modConfig.getModId().equals(Constants.MOD_ID)).findFirst().orElseThrow();
        var container = ModList.get().getModContainerById(Constants.MOD_ID).orElseThrow();
        ModConfigEvent.Reloading.getBus(container.getModBusGroup()).post(new ModConfigEvent.Reloading(config));
    }

}
