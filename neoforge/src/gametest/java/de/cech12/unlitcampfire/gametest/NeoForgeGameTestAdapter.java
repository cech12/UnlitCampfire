package de.cech12.unlitcampfire.gametest;

import de.cech12.unlitcampfire.Constants;
import de.cech12.unlitcampfire.compat.JadeCompat;
import de.cech12.unlitcampfire.compat.TOPCompat;
import de.cech12.unlitcampfire.platform.NeoForgeConfigHelper;
import mcjty.theoneprobe.api.CompoundText;
import mcjty.theoneprobe.api.IProbeHitData;
import mcjty.theoneprobe.api.IProbeInfo;
import mcjty.theoneprobe.api.IProbeInfoProvider;
import mcjty.theoneprobe.api.ITheOneProbe;
import mcjty.theoneprobe.api.ProbeMode;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.clock.ClockTimeMarkers;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.Enchantment;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.ModList;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.config.IConfigSpec;
import net.neoforged.fml.config.ModConfigs;
import net.neoforged.fml.event.config.ModConfigEvent;
import net.neoforged.neoforge.common.ModConfigSpec;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.util.ClockAdjustment;
import net.neoforged.neoforge.event.level.SleepFinishedTimeEvent;
import net.neoforged.neoforge.registries.RegisterEvent;
import snownee.jade.api.BlockAccessor;

import java.lang.reflect.Field;
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Thin NeoForge adapter for the common game tests. Only part of the gametest source set.
 */
@EventBusSubscriber(modid = Constants.MOD_ID)
public final class NeoForgeGameTestAdapter implements IGameTestPlatform {

    /**
     * Registers all test functions.
     * @param event register event
     */
    @SubscribeEvent
    public static void register(RegisterEvent event) {
        event.register(Registries.TEST_FUNCTION, helper -> UnlitCampfireGameTests.registerTestFunctions(helper::register));
        event.register(Registries.TEST_ENVIRONMENT_DEFINITION_TYPE, helper -> UnlitCampfireGameTests.registerEnvironmentTypes(helper::register));
    }

    /** All options of the config definition, keyed by the name of their constant. */
    @SuppressWarnings("unchecked")
    private static Map<String, ModConfigSpec.ConfigValue<Object>> options() {
        Map<String, ModConfigSpec.ConfigValue<Object>> options = new LinkedHashMap<>();
        for (Field field : NeoForgeConfigHelper.class.getDeclaredFields()) {
            if (ModConfigSpec.ConfigValue.class.isAssignableFrom(field.getType())) {
                options.put(field.getName(), (ModConfigSpec.ConfigValue<Object>) read(field, null));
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

    private static Object toLoader(ModConfigSpec.ConfigValue<Object> option, Object value) {
        Object converted = value;
        if (value instanceof Number number) {
            Object type = option.getDefault();
            converted = type instanceof Integer ? (Object) (int) number.doubleValue() : type instanceof Long ? (Object) (long) number.doubleValue() : (Object) number.doubleValue();
        }
        // like loading a config file: NeoForge corrects invalid values (the mod itself does not do it here)
        ModConfigSpec.ValueSpec spec = option.getSpec();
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
        Map<String, ModConfigSpec.ConfigValue<Object>> options = options();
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
        ModConfigSpec spec = spec();
        IConfigSpec.ILoadedConfig loaded;
        try {
            loaded = (IConfigSpec.ILoadedConfig) read(ModConfigSpec.class.getDeclaredField("loadedConfig"), spec);
        } catch (NoSuchFieldException e) {
            throw new IllegalStateException("Cannot access the config", e);
        }
        spec.acceptConfig(null);
        try {
            code.run();
        } finally {
            spec.acceptConfig(loaded);
        }
        return true;
    }

    private static ModConfigSpec spec() {
        try {
            return (ModConfigSpec) read(NeoForgeConfigHelper.class.getDeclaredField("SERVER_CONFIG"), null);
        } catch (NoSuchFieldException e) {
            throw new IllegalStateException("Cannot access the config", e);
        }
    }

    @Override
    public boolean canEnchant(ItemStack stack, Holder<Enchantment> enchantment) {
        return stack.supportsEnchantment(enchantment);
    }

    @Override
    public boolean postSleepFinished(ServerLevel level, SleepAdjustment adjustment, long ticks) {
        NeoForge.EVENT_BUS.post(new SleepFinishedTimeEvent(level, switch (adjustment) {
            case ABSOLUTE -> new ClockAdjustment.Absolute(ticks);
            case RELATIVE -> new ClockAdjustment.Relative(ticks);
            case WAKE_UP_MARKER -> new ClockAdjustment.Marker(ClockTimeMarkers.WAKE_UP_FROM_SLEEP);
            case UNKNOWN_MARKER -> new ClockAdjustment.Marker(ResourceKey.create(ClockTimeMarkers.ROOT_ID, Constants.id("unknown")));
        }));
        return true;
    }

    /** Minimal implementation of an API interface of another mod. */
    @SuppressWarnings("unchecked")
    private static <T> T proxy(Class<T> type, InvocationHandler handler) {
        return (T) Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[]{type}, handler);
    }

    @Override
    public Optional<CompoundTag> jadeServerData(ServerLevel level, BlockPos pos) {
        BlockAccessor accessor = proxy(BlockAccessor.class, (proxy, method, args) -> switch (method.getName()) {
            case "getBlockState" -> level.getBlockState(pos);
            case "getBlockEntity" -> level.getBlockEntity(pos);
            default -> throw new UnsupportedOperationException(method.getName());
        });
        CompoundTag data = new CompoundTag();
        new JadeCompat().appendServerData(data, accessor);
        return Optional.of(data);
    }

    @Override
    public Optional<List<Component>> theOneProbeTexts(ServerLevel level, BlockPos pos) {
        List<IProbeInfoProvider> providers = new ArrayList<>();
        new TOPCompat.PluginTOPRegistry().apply(proxy(ITheOneProbe.class, (proxy, method, args) -> {
            if (!method.getName().equals("registerProvider")) {
                throw new UnsupportedOperationException(method.getName());
            }
            providers.add((IProbeInfoProvider) args[0]);
            return null;
        }));
        List<Component> texts = new ArrayList<>();
        IProbeInfo info = proxy(IProbeInfo.class, (proxy, method, args) -> {
            switch (method.getName()) {
                case "text" -> texts.add(((CompoundText) args[0]).get());
                case "horizontal" -> { }
                default -> throw new UnsupportedOperationException(method.getName());
            }
            return proxy;
        });
        IProbeHitData hitData = proxy(IProbeHitData.class, (proxy, method, args) -> {
            if (!method.getName().equals("getPos")) {
                throw new UnsupportedOperationException(method.getName());
            }
            return pos;
        });
        providers.getFirst().addProbeInfo(ProbeMode.NORMAL, info, null, level, level.getBlockState(pos), hitData);
        return Optional.of(texts);
    }

    @Override
    public void fireConfigReload() {
        var container = ModList.get().getModContainerById(Constants.MOD_ID).orElseThrow();
        container.getEventBus().post(new ModConfigEvent.Reloading(ModConfigs.getModConfigs(Constants.MOD_ID).getFirst()));
    }

}
