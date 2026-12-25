package de.cech12.unlitcampfire.gametest.tests;

import de.cech12.unlitcampfire.gametest.Campfires;
import de.cech12.unlitcampfire.gametest.Config;
import de.cech12.unlitcampfire.gametest.KnownIssues;
import de.cech12.unlitcampfire.gametest.Platforms;
import de.cech12.unlitcampfire.gametest.TestUtils;
import de.cech12.unlitcampfire.gametest.UnlitCampfireGameTests;
import de.cech12.unlitcampfire.mixinaccess.ICampfireBlockMixin;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CampfireBlock;
import net.minecraft.world.level.block.entity.CampfireBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.TagValueInput;

import java.util.Map;
import java.util.Set;

/**
 * Placing, lighting and burning out.
 */
public final class BurningTests {

    private static final BlockPos POS = TestUtils.CENTER;

    private BurningTests() {}

    public static void register(UnlitCampfireGameTests.TestCollector tests) {
        tests.add("burning/placed_unlit", BurningTests::placedUnlit);
        tests.add("burning/lit_with_flint_and_steel", BurningTests::litWithFlintAndSteel);
        tests.add("burning/goes_out_in_the_world", BurningTests::goesOutInTheWorld);
        tests.add("burning/lit_time", BurningTests::litTime);
        tests.add("burning/lit_time_zero_burns_forever", BurningTests::litTimeZeroBurnsForever);
        tests.add("burning/time_starts_again_after_lighting", BurningTests::timeStartsAgainAfterLighting);
        tests.add("burning/breaks_when_burned_out", BurningTests::breaksWhenBurnedOut);
        tests.add("burning/runs_out_indicator", BurningTests::runsOutIndicator);
        tests.add("burning/runs_out_light", BurningTests::runsOutLight);
        tests.add("burning/infinite", BurningTests::infinite);
        tests.add("burning/generated_campfires", BurningTests::generatedCampfires);
        tests.add("burning/lit_time_is_saved", BurningTests::litTimeIsSaved);
        tests.add("burning/still_cooks_food", BurningTests::stillCooksFood);
    }

    /** The main feature: a placed campfire is unlit, burns not infinitely and keeps the vanilla properties. */
    public static void placedUnlit(GameTestHelper helper) {
        for (Campfires kind : Campfires.values()) {
            for (Direction direction : Direction.Plane.HORIZONTAL) {
                helper.setBlock(POS, Blocks.AIR);
                ServerPlayer player = TestUtils.player(helper, GameType.SURVIVAL, new ItemStack(kind.block()));
                player.setYRot(direction.toYRot());
                helper.placeAt(player, player.getMainHandItem(), POS.below(), Direction.UP);
                helper.assertBlockPresent(kind.block(), POS);
                TestUtils.assertEquals(helper, helper.getBlockState(POS), kind.state(false, false).setValue(CampfireBlock.FACING, direction), "placed campfire");
            }
            // on hay it is still a signal fire
            helper.setBlock(POS, Blocks.AIR);
            helper.setBlock(POS.below(), Blocks.HAY_BLOCK);
            ServerPlayer player = TestUtils.player(helper, GameType.SURVIVAL, new ItemStack(kind.block()));
            helper.placeAt(player, player.getMainHandItem(), POS.below(), Direction.UP);
            helper.assertTrue(helper.getBlockState(POS).getValue(CampfireBlock.SIGNAL_FIRE) && !Campfires.isLit(helper), "campfire on hay: " + helper.getBlockState(POS));
            helper.setBlock(POS.below(), Blocks.STONE);
        }
        helper.succeed();
    }

    public static void litWithFlintAndSteel(GameTestHelper helper) {
        for (Campfires kind : Campfires.values()) {
            for (Item item : new Item[]{Items.FLINT_AND_STEEL, Items.FIRE_CHARGE}) {
                kind.place(helper, kind.state(false, false));
                helper.useBlock(POS, TestUtils.player(helper, GameType.SURVIVAL, new ItemStack(item)));
                TestUtils.assertEquals(helper, helper.getBlockState(POS), kind.state(true, false), "campfire after using " + item);
            }
            // a shovel puts it out
            helper.useBlock(POS, TestUtils.player(helper, GameType.SURVIVAL, new ItemStack(Items.WOODEN_SHOVEL)));
            helper.assertFalse(Campfires.isLit(helper), "the shovel does not put out the campfire");
        }
        helper.succeed();
    }

    /**
     * The placed block is really ticked by the game. The campfire is prepared to burn only 20 ticks. It has
     * an own test environment, because the sleep tests change all campfires of the world.
     */
    public static void goesOutInTheWorld(GameTestHelper helper) {
        CampfireBlockEntity campfire = Campfires.CAMPFIRE.placeLit(helper);
        Campfires.access(campfire).unlitCampfire$removeLitTime(1980);
        helper.startSequence()
                .thenExecuteAfter(15, () -> helper.assertTrue(Campfires.isLit(helper), "the campfire went out too early"))
                .thenExecuteAfter(10, () -> helper.assertFalse(Campfires.isLit(helper), "the campfire still burns"))
                .thenExecuteAfter(2, () -> TestUtils.assertEquals(helper, Campfires.litTime(campfire), 0L, "lit time of the unlit campfire"))
                .thenSucceed();
    }

    /** By default 2000 ticks, configurable for both campfires separately. */
    public static void litTime(GameTestHelper helper) {
        for (Campfires kind : Campfires.values()) {
            kind.placeLit(helper);
            TestUtils.assertEquals(helper, Campfires.ticksUntilUnlit(helper, 3000), 2000, "default lit time of " + kind);
            TestUtils.assertEquals(helper, helper.getBlockState(POS), kind.state(false, false), "campfire that went out");
            Config.with(Map.of(kind.option("X_LIT_TIME"), 100, kind.other().option("X_LIT_TIME"), 50), () -> {
                kind.placeLit(helper);
                TestUtils.assertEquals(helper, Campfires.ticksUntilUnlit(helper, 3000), 100, "lit time of " + kind);
            });
        }
        helper.succeed();
    }

    public static void litTimeZeroBurnsForever(GameTestHelper helper) {
        for (Campfires kind : Campfires.values()) {
            Config.with(Map.of(kind.option("X_LIT_TIME"), 0, kind.other().option("X_LIT_TIME"), 50), () -> {
                CampfireBlockEntity campfire = kind.placeLit(helper);
                TestUtils.assertEquals(helper, Campfires.ticksUntilUnlit(helper, 5000), -1, "lit time of " + kind);
                helper.assertFalse(helper.getBlockState(POS).getValue(ICampfireBlockMixin.RUNS_OUT), "the campfire runs out");
                TestUtils.assertEquals(helper, Campfires.litTime(campfire), 0L, "counted lit time");
                helper.assertFalse(Campfires.access(campfire).unlitCampfire$addLitTime(10), "lit time can be added");
                helper.assertFalse(Campfires.access(campfire).unlitCampfire$removeLitTime(10), "lit time can be removed");
            });
        }
        helper.succeed();
    }

    public static void timeStartsAgainAfterLighting(GameTestHelper helper) {
        for (Campfires kind : Campfires.values()) {
            kind.placeLit(helper);
            Campfires.tick(helper, 1500);
            helper.assertTrue(helper.getBlockState(POS).getValue(ICampfireBlockMixin.RUNS_OUT), "test setup broken: does not run out");
            helper.useBlock(POS, TestUtils.player(helper, GameType.SURVIVAL, new ItemStack(Items.WOODEN_SHOVEL)));
            helper.assertFalse(Campfires.isLit(helper), "test setup broken: still lit");
            Campfires.tick(helper, 1);
            helper.useBlock(POS, TestUtils.player(helper, GameType.SURVIVAL, new ItemStack(Items.FLINT_AND_STEEL)));
            helper.assertTrue(Campfires.isLit(helper), "test setup broken: not lit again");
            Campfires.tick(helper, 1);
            helper.assertFalse(helper.getBlockState(POS).getValue(ICampfireBlockMixin.RUNS_OUT), "the campfire already runs out after lighting it again");
            TestUtils.assertEquals(helper, Campfires.ticksUntilUnlit(helper, 3000), 1999, "remaining lit time");
        }
        helper.succeed();
    }

    /** Optional: the campfire is destroyed after burning out. Its content is dropped. */
    public static void breaksWhenBurnedOut(GameTestHelper helper) {
        for (Campfires kind : Campfires.values()) {
            helper.killAllEntities();
            Config.with(Map.of(kind.option("X_BREAKS_WHEN_UNLIT_BY_TIME"), true, kind.option("X_LIT_TIME"), 10), () -> {
                CampfireBlockEntity campfire = kind.placeLit(helper);
                campfire.placeFood(helper.getLevel(), null, new ItemStack(Items.COD));
                Campfires.tick(helper, 9);
                helper.assertBlockPresent(kind.block(), POS);
                Campfires.tick(helper, 1);
                helper.assertBlockPresent(Blocks.AIR, POS);
            });
            helper.assertItemEntityCountIs(Items.COD, POS, 2, 1);
            Config.with(Map.of(kind.other().option("X_BREAKS_WHEN_UNLIT_BY_TIME"), true, kind.option("X_LIT_TIME"), 10), () -> {
                kind.placeLit(helper);
                Campfires.tick(helper, 20);
                helper.assertBlockPresent(kind.block(), POS);
            });
        }
        helper.succeed();
    }

    /** The state "runs out" shows that the remaining time is low (default 600 ticks). */
    public static void runsOutIndicator(GameTestHelper helper) {
        for (Campfires kind : Campfires.values()) {
            for (int indicator : new int[]{600, 100, 0}) {
                Config.with(Map.of(kind.option("X_RUN_OUT_INDICATOR_TIME"), indicator, kind.other().option("X_RUN_OUT_INDICATOR_TIME"), 1234), () -> {
                    kind.placeLit(helper);
                    Campfires.tick(helper, 2000 - indicator - 1);
                    helper.assertFalse(helper.getBlockState(POS).getValue(ICampfireBlockMixin.RUNS_OUT), "runs out too early with " + indicator);
                    Campfires.tick(helper, 1);
                    // with 0 it goes out without indicator
                    TestUtils.assertEquals(helper, helper.getBlockState(POS), kind.state(indicator > 0, false).setValue(ICampfireBlockMixin.RUNS_OUT, indicator > 0), "campfire " + indicator + " ticks before the end");
                });
            }
        }
        helper.succeed();
    }

    /** The light is lower while the campfire runs out. */
    public static void runsOutLight(GameTestHelper helper) {
        Map<Campfires, int[]> light = Map.of(Campfires.CAMPFIRE, new int[]{15, 10}, Campfires.SOUL_CAMPFIRE, new int[]{10, 6});
        light.forEach((kind, values) -> {
            for (BlockState state : kind.block().getStateDefinition().getPossibleStates()) {
                int expected = !state.getValue(CampfireBlock.LIT) ? 0 : values[state.getValue(ICampfireBlockMixin.RUNS_OUT) ? 1 : 0];
                TestUtils.assertEquals(helper, state.getLightEmission(), expected, "light of " + state);
            }
        });
        helper.succeed();
    }

    public static void infinite(GameTestHelper helper) {
        for (Campfires kind : Campfires.values()) {
            CampfireBlockEntity campfire = kind.place(helper, kind.state(true, true));
            TestUtils.assertEquals(helper, Campfires.ticksUntilUnlit(helper, 5000), -1, "lit time of an infinite " + kind);
            TestUtils.assertEquals(helper, helper.getBlockState(POS), kind.state(true, true), "infinite campfire");
            TestUtils.assertEquals(helper, Campfires.litTime(campfire), 0L, "counted lit time");
            helper.assertTrue(((ICampfireBlockMixin) kind.block()).unlitCampfire$burnsInfinite(helper.getBlockState(POS)), "does not burn infinitely");
        }
        helper.succeed();
    }

    /**
     * Campfires of generated structures (e.g. villages) burn infinitely by default. The structure files know the vanilla
     * properties, but not the property "infinite", so its default value is used.
     */
    public static void generatedCampfires(GameTestHelper helper) {
        HolderLookup<Block> blocks = helper.getLevel().holderLookup(Registries.BLOCK);
        for (Campfires kind : Campfires.values()) {
            CompoundTag properties = new CompoundTag();
            Map.of("lit", "true", "facing", "north", "signal_fire", "false", "waterlogged", "false").forEach(properties::putString);
            CompoundTag saved = new CompoundTag();
            // format of the block states in structure files
            CompoundTag current = NbtUtils.writeBlockState(kind.block().defaultBlockState());
            for (String key : current.keySet()) {
                if (current.get(key) instanceof CompoundTag) {
                    saved.put(key, properties);
                } else {
                    saved.putString(key, BuiltInRegistries.BLOCK.getKey(kind.block()).toString());
                }
            }
            BlockState loaded = NbtUtils.readBlockState(blocks, saved);
            helper.assertTrue(loaded.is(kind.block()) && loaded.getValue(CampfireBlock.LIT) && !loaded.getValue(ICampfireBlockMixin.RUNS_OUT), "test setup broken: loaded " + loaded);
            KnownIssues.check(helper, "KI-1: generated campfires do not burn infinitely", Set.of(Platforms.FABRIC), () ->
                    helper.assertTrue(loaded.getValue(ICampfireBlockMixin.INFINITE), "generated " + loaded));
        }
        helper.succeed();
    }

    /** Leaving the world: the campfire continues with the remaining time. Clients get the value for HUD mods. */
    public static void litTimeIsSaved(GameTestHelper helper) {
        for (Campfires kind : Campfires.values()) {
            CampfireBlockEntity campfire = kind.placeLit(helper);
            Campfires.tick(helper, 700);
            var registries = helper.getLevel().registryAccess();
            CompoundTag saved = campfire.saveWithoutMetadata(registries);
            TestUtils.assertEquals(helper, campfire.getUpdateTag(registries).getLongOr("CampfireLitTime", -1), 700L, "lit time for the client");
            CampfireBlockEntity loaded = kind.placeLit(helper);
            loaded.loadWithComponents(TagValueInput.create(ProblemReporter.DISCARDING, registries, saved));
            TestUtils.assertEquals(helper, Campfires.litTime(loaded), 700L, "lit time after loading");
            TestUtils.assertEquals(helper, Campfires.ticksUntilUnlit(helper, 3000), 1300, "remaining lit time after loading");
        }
        helper.succeed();
    }

    /** Vanilla behavior that the mod must not break. */
    public static void stillCooksFood(GameTestHelper helper) {
        for (Campfires kind : Campfires.values()) {
            helper.killAllEntities();
            CampfireBlockEntity campfire = kind.placeLit(helper);
            ServerPlayer player = TestUtils.player(helper, GameType.SURVIVAL, new ItemStack(Items.COD, 2));
            helper.useBlock(POS, player);
            TestUtils.assertEquals(helper, player.getMainHandItem().getCount(), 1, "remaining cods");
            TestUtils.assertEquals(helper, Campfires.litTime(campfire), 0L, "lit time after adding food");
            Campfires.tick(helper, 600);
            helper.assertItemEntityCountIs(Items.COOKED_COD, POS, 3, 1);
        }
        helper.succeed();
    }

}
