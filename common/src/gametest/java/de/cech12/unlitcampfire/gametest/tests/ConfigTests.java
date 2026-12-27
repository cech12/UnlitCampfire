package de.cech12.unlitcampfire.gametest.tests;

import de.cech12.unlitcampfire.gametest.Campfires;
import de.cech12.unlitcampfire.gametest.Config;
import de.cech12.unlitcampfire.gametest.GameTestPlatform;
import de.cech12.unlitcampfire.gametest.Platforms;
import de.cech12.unlitcampfire.gametest.Resources;
import de.cech12.unlitcampfire.gametest.TestUtils;
import de.cech12.unlitcampfire.gametest.UnlitCampfireGameTests;
import de.cech12.unlitcampfire.platform.Services;
import net.minecraft.gametest.framework.GameTestHelper;

import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.TreeMap;
import java.util.function.BooleanSupplier;
import java.util.function.LongSupplier;
import java.util.stream.Stream;

/**
 * Defaults, ranges and tooltips of the config options.
 */
public final class ConfigTests {

    /** Documented range and default of a number option with the method of the config service that reads it. */
    private record Number(long min, long max, long defaultValue, LongSupplier getter) {}

    /** Documented default of a switch with the method of the config service that reads it. */
    private record Switch(boolean defaultValue, BooleanSupplier getter) {}

    private ConfigTests() {}

    public static void register(UnlitCampfireGameTests.TestCollector tests) {
        tests.add("config/default_values", ConfigTests::defaultValues);
        tests.add("config/default_values_while_not_loaded", ConfigTests::defaultValuesWhileNotLoaded);
        tests.add("config/every_option_is_used", ConfigTests::everyOptionIsUsed);
        tests.add("config/values_are_limited", ConfigTests::valuesAreLimited);
        tests.add("config/tooltips_show_defaults_and_ranges", ConfigTests::tooltipsShowDefaultsAndRanges);
        tests.add("config/menu_texts", ConfigTests::menuTexts);
    }

    private static Map<String, Number> numbers(Campfires kind) {
        boolean soul = kind == Campfires.SOUL_CAMPFIRE;
        Map<String, Number> numbers = new LinkedHashMap<>();
        numbers.put(kind.option("X_LIT_TIME"), new Number(0, 2000000, soul ? 2000 : 2000, () -> Services.CONFIG.getLitTime(soul)));
        numbers.put(kind.option("X_RUN_OUT_INDICATOR_TIME"), new Number(0, 2000000, soul ? 600 : 600, () -> Services.CONFIG.getRunOutIndicatorTime(soul)));
        numbers.put(kind.option("X_RAIN_UNLIT_TIME"), new Number(-1, 2000000, soul ? -1 : 160, () -> Services.CONFIG.getRainUnlitTime(soul)));
        numbers.put(kind.option("X_RAIN_PARTICLE_FACTOR"), new Number(1, 10, soul ? 2 : 2, () -> Services.CONFIG.getRainParticleFactor(soul)));
        numbers.put(kind.option("X_MAX_LIT_TIME_EXTENSION"), new Number(1, 2000000, soul ? 2000 : 2000, () -> Services.CONFIG.getMaxLitTimeExtension(soul)));
        return numbers;
    }

    private static Map<String, Switch> switches(Campfires kind) {
        boolean soul = kind == Campfires.SOUL_CAMPFIRE;
        Map<String, Switch> switches = new LinkedHashMap<>();
        switches.put(kind.option("X_BREAKS_WHEN_UNLIT_BY_TIME"), new Switch(false, () -> Services.CONFIG.isBreakingWhenUnlitByTime(soul)));
        switches.put(kind.option("X_ADDING_BURNABLES"), new Switch(true, () -> Services.CONFIG.canAddBurnables(soul)));
        switches.put(kind.option("X_AFFECTED_BY_SLEEP_TIME"), new Switch(false, () -> Services.CONFIG.isAffectedBySleepTime(soul)));
        switches.put(kind.option("GENERATED_X_IS_LIT_INFINITELY"), new Switch(true, () -> Services.CONFIG.isGeneratedCampfireLitInfinitely(soul)));
        switches.put(kind.option("INFINITE_X_IGNORES_RAIN"), new Switch(true, () -> Services.CONFIG.isInfiniteCampfireIgnoringRain(soul)));
        return switches;
    }

    /** Values that the config service of the mod returns right now, keyed like the config options. */
    private static Map<String, Object> serviceValues() {
        Map<String, Object> values = new HashMap<>();
        for (Campfires kind : Campfires.values()) {
            numbers(kind).forEach((option, number) -> values.put(option, (double) number.getter().getAsLong()));
            switches(kind).forEach((option, value) -> values.put(option, value.getter().getAsBoolean()));
        }
        return values;
    }

    /** Documented defaults (wiki, config descriptions). */
    private static Map<String, Object> defaults() {
        Map<String, Object> values = new HashMap<>();
        for (Campfires kind : Campfires.values()) {
            numbers(kind).forEach((option, number) -> values.put(option, (double) number.defaultValue()));
            switches(kind).forEach((option, value) -> values.put(option, value.defaultValue()));
        }
        return values;
    }

    /** The defaults of the config definition are the documented ones and are used by the test environment "default". */
    public static void defaultValues(GameTestHelper helper) {
        TestUtils.assertEquals(helper, GameTestPlatform.INSTANCE.defaultConfig(), defaults(), "defaults of the config definition");
        TestUtils.assertEquals(helper, serviceValues(), defaults(), "values of the config service");
        helper.succeed();
    }

    /** Other values than the defaults, all different. */
    private static Map<String, Object> changedValues() {
        Map<String, Object> changed = new HashMap<>();
        for (Campfires kind : Campfires.values()) {
            numbers(kind).forEach((option, number) -> changed.put(option, (double) (3 + changed.size() % 7)));
            switches(kind).forEach((option, value) -> changed.put(option, !value.defaultValue()));
        }
        return changed;
    }

    /** While no config is loaded (main menu, startup), the defaults are used instead of crashing (Forge, NeoForge). */
    public static void defaultValuesWhileNotLoaded(GameTestHelper helper) {
        Config.with(changedValues(), () -> {
            GameTestPlatform.INSTANCE.whileConfigIsNotLoaded(() -> TestUtils.assertEquals(helper, serviceValues(), defaults(), "values without loaded config"));
            TestUtils.assertEquals(helper, serviceValues(), changedValues(), "values after loading the config again");
        });
        helper.succeed();
    }

    /** Every option changes exactly one value (campfire and soul campfire are not mixed up). */
    public static void everyOptionIsUsed(GameTestHelper helper) {
        changedValues().forEach((option, value) -> Config.with(option, value, () -> {
            Map<String, Object> expected = defaults();
            expected.put(option, value);
            TestUtils.assertEquals(helper, serviceValues(), expected, "values after changing " + option);
        }));
        helper.succeed();
    }

    private static long valueOf(String option, Number number, long value) {
        long[] result = new long[1];
        Config.with(option, value, () -> result[0] = number.getter().getAsLong());
        return result[0];
    }

    /** Values outside the documented ranges are never used. The nearest limit is used instead. */
    public static void valuesAreLimited(GameTestHelper helper) {
        for (Campfires kind : Campfires.values()) {
            numbers(kind).forEach((option, number) -> {
                TestUtils.assertEquals(helper, valueOf(option, number, number.min()), number.min(), option + " with its minimum");
                TestUtils.assertEquals(helper, valueOf(option, number, number.max()), number.max(), option + " with its maximum");
                TestUtils.assertEquals(helper, valueOf(option, number, number.min() - 1), number.min(), option + " below its minimum");
                TestUtils.assertEquals(helper, valueOf(option, number, number.max() + 1), number.max(), option + " above its maximum");
            });
        }
        helper.succeed();
    }

    /** The tooltips in the config screen (Cloth Config, Fabric) show the real defaults and ranges. */
    public static void tooltipsShowDefaultsAndRanges(GameTestHelper helper) {
        for (Campfires kind : Campfires.values()) {
            String category = kind.option("X") + ".";
            Resources.assertConfigTooltip(helper, kind.option("X"));
            numbers(kind).forEach((option, number) -> {
                if (option.endsWith("_EXTENSION")) {
                    // other name on Fabric, the tooltip does not show the range
                    Resources.assertConfigTooltip(helper, category + option.replace("_EXTENSION", ""), (int) number.defaultValue());
                } else {
                    Resources.assertConfigTooltip(helper, category + option, (int) number.min(), (int) number.max(), (int) number.defaultValue());
                }
            });
            switches(kind).forEach((option, value) -> Resources.assertConfigTooltip(helper, category + option, String.valueOf(value.defaultValue())));
        }
        helper.succeed();
    }

    /**
     * Regression test for #51: every option in the config screen (Cloth Config, Fabric) has a name, and the tooltip has
     * exactly as many translated lines as the config class shows.
     */
    public static void menuTexts(GameTestHelper helper) {
        Map<String, Integer> translated = new TreeMap<>();
        for (Campfires kind : Campfires.values()) {
            String category = kind.option("X");
            translated.put(category, Resources.configTooltipLines(helper, category));
            Stream.concat(numbers(kind).keySet().stream(), switches(kind).keySet().stream())
                    // other name on Fabric
                    .map(option -> category + "." + option.replace("_EXTENSION", ""))
                    .forEach(option -> translated.put(option, Resources.configTooltipLines(helper, option)));
        }
        Map<String, Integer> shown = GameTestPlatform.INSTANCE.configTooltipLines();
        helper.assertTrue(!shown.isEmpty() || !Platforms.current().equals(Platforms.FABRIC), "test setup broken: no tooltips found");
        if (!shown.isEmpty()) {
            TestUtils.assertEquals(helper, translated, new TreeMap<>(shown), "tooltip lines");
        }
        helper.succeed();
    }

}
