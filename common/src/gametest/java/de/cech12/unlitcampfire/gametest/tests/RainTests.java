package de.cech12.unlitcampfire.gametest.tests;

import de.cech12.unlitcampfire.gametest.Campfires;
import de.cech12.unlitcampfire.gametest.Config;
import de.cech12.unlitcampfire.gametest.KnownIssues;
import de.cech12.unlitcampfire.gametest.Platforms;
import de.cech12.unlitcampfire.gametest.TestUtils;
import de.cech12.unlitcampfire.gametest.UnlitCampfireGameTests;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.commands.FillBiomeCommand;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.block.Blocks;

import java.util.Map;

/**
 * Campfires in the rain. The test areas have access to the sky.
 */
public final class RainTests {

    private static final BlockPos POS = TestUtils.CENTER;

    private RainTests() {}

    public static void register(UnlitCampfireGameTests.TestCollector tests) {
        tests.add("rain/goes_out", RainTests::goesOut);
        tests.add("rain/time_starts_again", RainTests::timeStartsAgain);
        tests.add("rain/infinite_campfires", RainTests::infiniteCampfires);
        tests.add("rain/without_mod_behavior", RainTests::burnsForeverInRain);
        tests.add("rain/roof", RainTests::roof);
        tests.add("rain/particle_factor", RainTests::particleFactor);
    }

    /** Runs code while it is raining. It must not wait for later ticks, because the weather is the same for all tests. */
    private static void inRain(GameTestHelper helper, Runnable code) {
        // the biome of the test world has no rain
        var plains = helper.getLevel().registryAccess().lookupOrThrow(Registries.BIOME).getOrThrow(Biomes.PLAINS);
        FillBiomeCommand.fill(helper.getLevel(), helper.absolutePos(BlockPos.ZERO), helper.absolutePos(new BlockPos(4, 8, 4)), plains);
        helper.getLevel().setRainLevel(1);
        try {
            helper.assertTrue(helper.getLevel().isRainingAt(helper.absolutePos(POS.above(4))), "test setup broken: it does not rain");
            code.run();
        } finally {
            helper.getLevel().setRainLevel(0);
        }
    }

    /** By default a campfire goes out after 160 ticks, a soul campfire does not. */
    public static void goesOut(GameTestHelper helper) {
        inRain(helper, () -> {
            Campfires.CAMPFIRE.placeLit(helper);
            TestUtils.assertEquals(helper, Campfires.ticksUntilUnlit(helper, 3000), 160, "ticks of a campfire in the rain");
            TestUtils.assertEquals(helper, helper.getBlockState(POS), Campfires.CAMPFIRE.state(false, false), "campfire that went out");
            Campfires.SOUL_CAMPFIRE.placeLit(helper);
            TestUtils.assertEquals(helper, Campfires.ticksUntilUnlit(helper, 3000), 2000, "ticks of a soul campfire in the rain");
            for (Campfires kind : Campfires.values()) {
                // 0 means immediately
                Map.of(50, 50, 0, 1, -1, 2000).forEach((option, ticks) ->
                        Config.with(Map.of(kind.option("X_RAIN_UNLIT_TIME"), option, kind.other().option("X_RAIN_UNLIT_TIME"), 20), () -> {
                            kind.placeLit(helper);
                            TestUtils.assertEquals(helper, Campfires.ticksUntilUnlit(helper, 3000), ticks, "ticks of " + kind + " in the rain with option " + option);
                        }));
                // rain never destroys the campfire
                Config.with(Map.of(kind.option("X_RAIN_UNLIT_TIME"), 10, kind.option("X_BREAKS_WHEN_UNLIT_BY_TIME"), true), () -> {
                    kind.placeLit(helper);
                    Campfires.tick(helper, 20);
                    helper.assertBlockPresent(kind.block(), POS);
                });
            }
        });
        helper.succeed();
    }

    /** Short rain showers do not add up. */
    public static void timeStartsAgain(GameTestHelper helper) {
        Campfires.CAMPFIRE.placeLit(helper);
        for (int shower = 0; shower < 3; shower++) {
            inRain(helper, () -> Campfires.tick(helper, 150));
            helper.assertTrue(Campfires.isLit(helper), "the campfire went out after 150 ticks in the rain");
            Campfires.tick(helper, 1);
        }
        helper.succeed();
    }

    /** Infinite campfires ignore the rain, unless the option is disabled. */
    public static void infiniteCampfires(GameTestHelper helper) {
        inRain(helper, () -> {
            for (Campfires kind : Campfires.values()) {
                for (boolean ignoresRain : new boolean[]{true, false}) {
                    Config.with(Map.of(kind.option("X_RAIN_UNLIT_TIME"), 30, kind.option("INFINITE_X_IGNORES_RAIN"), ignoresRain, kind.other().option("INFINITE_X_IGNORES_RAIN"), !ignoresRain), () -> {
                        kind.place(helper, kind.state(true, true));
                        TestUtils.assertEquals(helper, Campfires.ticksUntilUnlit(helper, 1000), ignoresRain ? -1 : 30, "ticks of an infinite " + kind + ", ignores rain: " + ignoresRain);
                    });
                }
            }
        });
        helper.succeed();
    }

    /** With lit time 0 and rain time -1 the campfires burn like in vanilla. */
    public static void burnsForeverInRain(GameTestHelper helper) {
        inRain(helper, () -> {
            for (Campfires kind : Campfires.values()) {
                Config.with(Map.of(kind.option("X_LIT_TIME"), 0, kind.option("X_RAIN_UNLIT_TIME"), -1), () -> {
                    kind.placeLit(helper);
                    TestUtils.assertEquals(helper, Campfires.ticksUntilUnlit(helper, 3000), -1, "ticks of " + kind);
                });
            }
        });
        helper.succeed();
    }

    public static void roof(GameTestHelper helper) {
        helper.setBlock(POS.above(3), Blocks.GLASS);
        inRain(helper, () -> {
            Campfires.CAMPFIRE.placeLit(helper);
            TestUtils.assertEquals(helper, Campfires.ticksUntilUnlit(helper, 3000), 2000, "ticks of a campfire below a roof");
        });
        helper.succeed();
    }

    private static final String KI_PARTICLES = "KI-3: the rain particle factor does not affect crackling and lava particles";

    /** The option multiplies the random effects (smoke, sounds) in the rain. The effects themselves only exist on the client. */
    public static void particleFactor(GameTestHelper helper) {
        for (Campfires kind : Campfires.values()) {
            kind.placeLit(helper);
            int normal = randomCalls(helper);
            helper.assertTrue(normal > 0, "test setup broken: no random effects");
            inRain(helper, () -> {
                KnownIssues.check(helper, KI_PARTICLES, Platforms.ALL, () ->
                        TestUtils.assertEquals(helper, randomCalls(helper), 2 * normal, "random effects in the rain of " + kind));
                KnownIssues.check(helper, KI_PARTICLES, Platforms.ALL, () -> Config.with(Map.of(kind.option("X_RAIN_PARTICLE_FACTOR"), 5, kind.other().option("X_RAIN_PARTICLE_FACTOR"), 3), () ->
                        TestUtils.assertEquals(helper, randomCalls(helper), 5 * normal, "random effects in the rain of " + kind + " with factor 5")));
            });
        }
        helper.succeed();
    }

    /** @return number of decisions about random effects in one animation tick */
    private static int randomCalls(GameTestHelper helper) {
        int[] calls = new int[1];
        var random = new net.minecraft.world.level.levelgen.LegacyRandomSource(0) {
            @Override
            public int nextInt(int bound) {
                calls[0]++;
                return bound - 1; // no effect, so that every tick needs the same number of decisions
            }
        };
        var state = helper.getBlockState(POS);
        state.getBlock().animateTick(state, helper.getLevel(), helper.absolutePos(POS), random);
        return calls[0];
    }

}
