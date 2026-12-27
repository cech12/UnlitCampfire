package de.cech12.unlitcampfire.gametest.tests;

import de.cech12.unlitcampfire.gametest.Campfires;
import de.cech12.unlitcampfire.gametest.Config;
import de.cech12.unlitcampfire.gametest.TestUtils;
import de.cech12.unlitcampfire.gametest.UnlitCampfireGameTests;
import de.cech12.unlitcampfire.mixinaccess.ICampfireBlockMixin;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.commands.FillBiomeCommand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.CampfireBlockEntity;
import net.minecraft.world.level.levelgen.LegacyRandomSource;

import java.lang.reflect.Field;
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
        tests.add("rain/smoke_factor", RainTests::smokeFactor);
        tests.add("rain/goes_out_in_the_world", RainTests::goesOutInTheWorld);
        tests.add("rain/time_starts_again_after_lighting", RainTests::timeStartsAgainAfterLighting);
        tests.add("rain/lit_time_zero_goes_out", RainTests::litTimeZeroGoesOut);
        tests.add("rain/burned_out_in_the_same_tick", RainTests::burnedOutInTheSameTick);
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

    /** The option multiplies the random effects (smoke, sounds) in the rain. The effects themselves only exist on the client. */
    public static void particleFactor(GameTestHelper helper) {
        for (Campfires kind : Campfires.values()) {
            kind.placeLit(helper);
            int normal = randomCalls(helper);
            helper.assertTrue(normal > 0, "test setup broken: no random effects");
            inRain(helper, () -> {
                TestUtils.assertEquals(helper, randomCalls(helper), 2 * normal, "random effects in the rain of " + kind);
                Config.with(Map.of(kind.option("X_RAIN_PARTICLE_FACTOR"), 5, kind.other().option("X_RAIN_PARTICLE_FACTOR"), 3), () ->
                        TestUtils.assertEquals(helper, randomCalls(helper), 5 * normal, "random effects in the rain of " + kind + " with factor 5"));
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

    /** A campfire that was put out and lit again in the rain burns the full rain time. */
    public static void timeStartsAgainAfterLighting(GameTestHelper helper) {
        inRain(helper, () -> {
            Campfires.CAMPFIRE.placeLit(helper);
            Campfires.tick(helper, 100);
            helper.useBlock(POS, TestUtils.player(helper, GameType.SURVIVAL, new ItemStack(Items.WOODEN_SHOVEL)));
            helper.assertFalse(Campfires.isLit(helper), "test setup broken: still lit");
            Campfires.tick(helper, 1);
            helper.useBlock(POS, TestUtils.player(helper, GameType.SURVIVAL, new ItemStack(Items.FLINT_AND_STEEL)));
            TestUtils.assertEquals(helper, Campfires.ticksUntilUnlit(helper, 3000), 160, "ticks in the rain after lighting it again");
        });
        helper.succeed();
    }

    /** Regression test for #40: with lit time 0 the rain still puts out the campfire if infinite campfires do not ignore it. */
    public static void litTimeZeroGoesOut(GameTestHelper helper) {
        inRain(helper, () -> {
            for (Campfires kind : Campfires.values()) {
                Config.with(Map.of(kind.option("X_LIT_TIME"), 0, kind.option("X_RAIN_UNLIT_TIME"), 30, kind.option("INFINITE_X_IGNORES_RAIN"), false), () -> {
                    kind.placeLit(helper);
                    TestUtils.assertEquals(helper, Campfires.ticksUntilUnlit(helper, 1000), 30, "ticks of " + kind + " in the rain");
                });
            }
        });
        helper.succeed();
    }

    /** The time in the rain ends in the same tick as the lit time (the campfire must break) or as the normal light. */
    public static void burnedOutInTheSameTick(GameTestHelper helper) {
        inRain(helper, () -> {
            for (Campfires kind : Campfires.values()) {
                Config.with(Map.of(kind.option("X_LIT_TIME"), 30, kind.option("X_RAIN_UNLIT_TIME"), 30, kind.option("X_BREAKS_WHEN_UNLIT_BY_TIME"), true), () -> {
                    kind.placeLit(helper);
                    Campfires.tick(helper, 30);
                    helper.assertBlockPresent(Blocks.AIR, POS);
                });
                Config.with(Map.of(kind.option("X_LIT_TIME"), 100, kind.option("X_RUN_OUT_INDICATOR_TIME"), 70, kind.option("X_RAIN_UNLIT_TIME"), 30), () -> {
                    kind.placeLit(helper);
                    Campfires.tick(helper, 29);
                    TestUtils.assertEquals(helper, helper.getBlockState(POS), kind.state(true, false).setValue(ICampfireBlockMixin.RUNS_OUT, false), "campfire before going out");
                    Campfires.tick(helper, 1);
                    TestUtils.assertEquals(helper, helper.getBlockState(POS), kind.state(false, false), "campfire that went out in the rain");
                });
            }
        });
        helper.succeed();
    }

    /** The option also multiplies the smoke above the campfire. */
    public static void smokeFactor(GameTestHelper helper) {
        for (Campfires kind : Campfires.values()) {
            CampfireBlockEntity campfire = kind.placeLit(helper);
            TestUtils.assertEquals(helper, additionalSmoke(helper, campfire), 0, "additional smoke of " + kind + " without rain");
            inRain(helper, () -> {
                TestUtils.assertEquals(helper, additionalSmoke(helper, campfire), 1, "additional smoke of " + kind + " with factor 2");
                for (int factor : new int[]{1, 5}) {
                    Config.with(Map.of(kind.option("X_RAIN_PARTICLE_FACTOR"), factor, kind.other().option("X_RAIN_PARTICLE_FACTOR"), 3), () ->
                            TestUtils.assertEquals(helper, additionalSmoke(helper, campfire), factor - 1, "additional smoke of " + kind + " with factor " + factor));
                }
            });
        }
        helper.succeed();
    }

    /** @return smoke particles that the mod adds to the random smoke of vanilla (which is switched off) in one client tick */
    private static int additionalSmoke(GameTestHelper helper, CampfireBlockEntity campfire) {
        int[] calls = new int[1];
        var random = new LegacyRandomSource(0) {
            @Override
            public boolean nextBoolean() {
                calls[0]++;
                return true;
            }

            @Override
            public float nextFloat() {
                return 0.99F; // no smoke of vanilla
            }
        };
        // the server has no client level, so it pretends to be one during this call
        withLevelField(helper.getLevel(), "random", random, () -> withLevelField(helper.getLevel(), "isClientSide", true, () ->
                CampfireBlockEntity.particleTick(helper.getLevel(), campfire.getBlockPos(), campfire.getBlockState(), campfire)));
        return calls[0] / 2; // every particle needs two random booleans
    }

    private static void withLevelField(Level level, String name, Object value, Runnable code) {
        try {
            Field field = Level.class.getDeclaredField(name);
            field.setAccessible(true);
            Object previous = field.get(level);
            field.set(level, value);
            try {
                code.run();
            } finally {
                field.set(level, previous);
            }
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("Cannot change the field " + name + " of the level", e);
        }
    }

    /** The placed blocks are really ticked by the game in real rain (environment "rain"), one of them below a roof. */
    public static void goesOutInTheWorld(GameTestHelper helper) {
        BlockPos roofed = POS.north(2);
        var plains = helper.getLevel().registryAccess().lookupOrThrow(Registries.BIOME).getOrThrow(Biomes.PLAINS);
        FillBiomeCommand.fill(helper.getLevel(), helper.absolutePos(new BlockPos(-8, 0, -8)), helper.absolutePos(new BlockPos(12, 8, 12)), plains);
        helper.setBlock(roofed.above(2), Blocks.GLASS);
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(helper.getLevel().isRainingAt(helper.absolutePos(POS.above())), "test setup broken: it does not rain"))
                .thenExecute(() -> {
                    Campfires.CAMPFIRE.placeLit(helper);
                    helper.setBlock(roofed, Campfires.CAMPFIRE.state(true, false));
                })
                .thenExecuteAfter(140, () -> helper.assertTrue(Campfires.isLit(helper), "the campfire went out too early"))
                .thenExecuteAfter(40, () -> {
                    helper.assertFalse(Campfires.isLit(helper), "the campfire still burns");
                    TestUtils.assertEquals(helper, helper.getBlockState(roofed), Campfires.CAMPFIRE.state(true, false), "campfire below a roof");
                })
                .thenSucceed();
    }

}
