package de.cech12.unlitcampfire.gametest;

import de.cech12.unlitcampfire.compat.JadeCompat;
import de.cech12.unlitcampfire.platform.FabricConfigHelper;
import me.shedaniel.autoconfig.AutoConfig;
import me.shedaniel.autoconfig.annotation.ConfigEntry;
import net.fabricmc.api.ModInitializer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.Enchantment;
import snownee.jade.api.BlockAccessor;

import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.lang.reflect.Proxy;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Thin Fabric adapter for the common game tests. Only part of the gametest source set (separate test mod).
 */
public final class FabricGameTestAdapter implements ModInitializer, IGameTestPlatform {

    @Override
    public void onInitialize() {
        UnlitCampfireGameTests.registerTestFunctions((id, test) -> Registry.register(BuiltInRegistries.TEST_FUNCTION, id, test));
        UnlitCampfireGameTests.registerEnvironmentTypes((id, codec) -> Registry.register(BuiltInRegistries.TEST_ENVIRONMENT_DEFINITION_TYPE, id, codec));
    }

    /** An option of the config class: a public field of the config object (or of a nested category object). */
    private record Option(Object owner, Field field) {

        private Object get() {
            try {
                Object value = this.field.get(this.owner);
                return value instanceof Number number ? (Object) number.doubleValue() : value;
            } catch (ReflectiveOperationException e) {
                throw new IllegalStateException("Cannot read the config option " + this.field, e);
            }
        }

        private void set(Object value) {
            Class<?> type = this.field.getType();
            Object converted = value;
            if (value instanceof Number number) {
                converted = type == int.class ? (Object) (int) number.doubleValue() : type == long.class ? (Object) (long) number.doubleValue() : (Object) number.doubleValue();
            }
            try {
                this.field.set(this.owner, converted);
            } catch (ReflectiveOperationException e) {
                throw new IllegalStateException("Cannot change the config option " + this.field, e);
            }
        }

    }

    /** Options with another name than on the other loaders. */
    private static final Map<String, String> RENAMED_OPTIONS = Map.of(
            "CAMPFIRE_MAX_LIT_TIME", "CAMPFIRE_MAX_LIT_TIME_EXTENSION",
            "SOUL_CAMPFIRE_MAX_LIT_TIME", "SOUL_CAMPFIRE_MAX_LIT_TIME_EXTENSION");

    private static Map<String, Option> options(Object config) {
        Map<String, Option> options = new LinkedHashMap<>();
        for (Field field : config.getClass().getFields()) {
            if (Modifier.isStatic(field.getModifiers())) {
                continue;
            }
            if (field.getType().isPrimitive() || field.getType() == String.class) {
                options.put(RENAMED_OPTIONS.getOrDefault(field.getName(), field.getName()), new Option(config, field));
            } else {
                try {
                    options.putAll(options(field.get(config)));
                } catch (ReflectiveOperationException e) {
                    throw new IllegalStateException("Cannot read the config category " + field, e);
                }
            }
        }
        return options;
    }

    private static Map<String, Object> values(FabricConfigHelper config) {
        Map<String, Object> values = new LinkedHashMap<>();
        options(config).forEach((name, option) -> values.put(name, option.get()));
        return values;
    }

    private static FabricConfigHelper config() {
        return AutoConfig.getConfigHolder(FabricConfigHelper.class).getConfig();
    }

    @Override
    public Map<String, Object> getConfig() {
        return values(config());
    }

    @Override
    public void setConfig(Map<String, Object> values) {
        Map<String, Option> options = options(config());
        values.forEach((name, value) -> options.get(name).set(value));
    }

    @Override
    public Map<String, Object> defaultConfig() {
        return values(new FabricConfigHelper());
    }

    @Override
    public boolean whileConfigIsNotLoaded(Runnable code) {
        return false; // the config is loaded by the mod initializer and never unloaded
    }

    @Override
    public boolean canEnchant(ItemStack stack, Holder<Enchantment> enchantment) {
        return enchantment.value().canEnchant(stack);
    }

    @Override
    public boolean postSleepFinished(ServerLevel level, SleepAdjustment adjustment, long ticks) {
        return false; // Fabric has no event to change the wake-up time
    }

    @Override
    public Optional<CompoundTag> jadeServerData(ServerLevel level, BlockPos pos) {
        BlockAccessor accessor = (BlockAccessor) Proxy.newProxyInstance(BlockAccessor.class.getClassLoader(), new Class<?>[]{BlockAccessor.class},
                (proxy, method, args) -> switch (method.getName()) {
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
        return Optional.empty();
    }

    @Override
    public void fireConfigReload() {
        // the mod always reads the current values
    }

    @Override
    public Map<String, Integer> configTooltipLines() {
        Map<String, Integer> lines = new LinkedHashMap<>();
        for (Field category : FabricConfigHelper.class.getFields()) {
            if (Modifier.isStatic(category.getModifiers())) {
                continue;
            }
            lines.put(category.getName(), tooltipLines(category));
            for (Field option : category.getType().getFields()) {
                if (!Modifier.isStatic(option.getModifiers())) {
                    lines.put(category.getName() + "." + option.getName(), tooltipLines(option));
                }
            }
        }
        return lines;
    }

    private static int tooltipLines(Field field) {
        ConfigEntry.Gui.Tooltip tooltip = field.getAnnotation(ConfigEntry.Gui.Tooltip.class);
        return tooltip == null ? 0 : tooltip.count();
    }

}
