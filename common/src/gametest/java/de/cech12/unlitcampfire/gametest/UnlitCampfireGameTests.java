package de.cech12.unlitcampfire.gametest;

import com.mojang.serialization.MapCodec;
import de.cech12.unlitcampfire.Constants;
import de.cech12.unlitcampfire.gametest.tests.BlockStateTests;
import de.cech12.unlitcampfire.gametest.tests.BurnableTests;
import de.cech12.unlitcampfire.gametest.tests.BurningTests;
import de.cech12.unlitcampfire.gametest.tests.ConfigTests;
import de.cech12.unlitcampfire.gametest.tests.HudTests;
import de.cech12.unlitcampfire.gametest.tests.MetaTests;
import de.cech12.unlitcampfire.gametest.tests.RainTests;
import de.cech12.unlitcampfire.gametest.tests.SleepTests;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.TestEnvironmentDefinition;
import net.minecraft.resources.Identifier;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.BiConsumer;
import java.util.function.Consumer;

/**
 * Central entry point of all game tests. The loader adapters only call the register methods of this class.
 * <p>
 * Every test function registered here needs a test instance json in
 * {@code common/src/gametest/resources/data/unlitcampfire/test_instance/<name>.json} (checked by
 * {@link MetaTests#everyTestFunctionHasAnInstance}).
 */
public final class UnlitCampfireGameTests {

    private static Map<Identifier, Consumer<GameTestHelper>> tests;

    private UnlitCampfireGameTests() {}

    /**
     * @return all test functions of this mod, keyed by id
     */
    public static synchronized Map<Identifier, Consumer<GameTestHelper>> getTests() {
        if (tests == null) {
            Map<Identifier, Consumer<GameTestHelper>> map = new LinkedHashMap<>();
            TestCollector collector = (name, test) -> {
                Identifier id = Constants.id(name);
                if (map.put(id, test) != null) {
                    throw new IllegalStateException("Duplicate game test " + id);
                }
            };
            BlockStateTests.register(collector);
            BurnableTests.register(collector);
            BurningTests.register(collector);
            ConfigTests.register(collector);
            HudTests.register(collector);
            MetaTests.register(collector);
            RainTests.register(collector);
            SleepTests.register(collector);
            tests = Collections.unmodifiableMap(map);
        }
        return tests;
    }

    /**
     * Registers all test functions. Must be called while the test function registry is writable.
     *
     * @param registrar loader specific registration callback
     */
    public static void registerTestFunctions(BiConsumer<Identifier, Consumer<GameTestHelper>> registrar) {
        getTests().forEach(registrar);
    }

    /**
     * Registers all test environment types. Must be called while the test environment definition type registry is
     * writable.
     *
     * @param registrar loader specific registration callback
     */
    public static void registerEnvironmentTypes(BiConsumer<Identifier, MapCodec<? extends TestEnvironmentDefinition<?>>> registrar) {
        registrar.accept(Constants.id("config"), ConfigEnvironment.CODEC);
    }

    /**
     * Collects test functions of a test class.
     */
    @FunctionalInterface
    public interface TestCollector {
        /**
         * @param name test name (path of the test id, must match the test_instance json file name)
         * @param test test function
         */
        void add(String name, Consumer<GameTestHelper> test);
    }

}
