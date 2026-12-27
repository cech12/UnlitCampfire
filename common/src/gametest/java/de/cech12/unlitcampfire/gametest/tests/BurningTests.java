package de.cech12.unlitcampfire.gametest.tests;

import de.cech12.unlitcampfire.gametest.Campfires;
import de.cech12.unlitcampfire.gametest.Config;
import de.cech12.unlitcampfire.gametest.GameTestPlatform;
import de.cech12.unlitcampfire.gametest.Platforms;
import de.cech12.unlitcampfire.gametest.TestUtils;
import de.cech12.unlitcampfire.gametest.UnlitCampfireGameTests;
import de.cech12.unlitcampfire.mixinaccess.ICampfireBlockMixin;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.IntTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.network.protocol.game.ClientboundLevelEventPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CampfireBlock;
import net.minecraft.world.level.block.LevelEvent;
import net.minecraft.world.level.block.entity.CampfireBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.level.storage.TagValueInput;
import net.minecraft.world.phys.Vec3;

import java.lang.reflect.Method;
import java.util.List;
import java.util.Map;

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
        tests.add("burning/generated_campfires_can_be_finite", BurningTests::generatedCampfiresCanBeFinite);
        tests.add("burning/generated_campfires_in_singleplayer", BurningTests::generatedCampfiresInSingleplayer);
        tests.add("burning/default_state_is_stable", BurningTests::defaultStateIsStable);
        tests.add("burning/lit_time_is_saved", BurningTests::litTimeIsSaved);
        tests.add("burning/lit_time_of_other_worlds", BurningTests::litTimeOfOtherWorlds);
        tests.add("burning/still_cooks_food", BurningTests::stillCooksFood);
        tests.add("burning/lit_by_burning_arrow", BurningTests::litByBurningArrow);
        tests.add("burning/put_out_by_water", BurningTests::putOutByWater);
        tests.add("burning/keeps_food_and_properties", BurningTests::keepsFoodAndProperties);
        tests.add("burning/plays_extinguish_sound", BurningTests::playsExtinguishSound);
        tests.add("burning/runs_out_from_the_beginning", BurningTests::runsOutFromTheBeginning);
        tests.add("burning/lit_time_marks_chunk_as_changed", BurningTests::litTimeMarksChunkAsChanged);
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
     * The placed blocks are really ticked by the game. The campfires are prepared to burn only 20 ticks. They have
     * an own test environment, because the sleep tests change all campfires of the world.
     */
    public static void goesOutInTheWorld(GameTestHelper helper) {
        Map<Campfires, BlockPos> positions = Map.of(Campfires.CAMPFIRE, POS, Campfires.SOUL_CAMPFIRE, POS.north(2));
        positions.forEach((kind, pos) -> {
            helper.setBlock(pos, kind.state(true, false));
            Campfires.access(helper.getBlockEntity(pos, CampfireBlockEntity.class)).unlitCampfire$removeLitTime(1980);
        });
        helper.startSequence()
                .thenExecuteAfter(15, () -> positions.forEach((kind, pos) ->
                        helper.assertTrue(helper.getBlockState(pos).getValue(CampfireBlock.LIT), "the " + kind + " went out too early")))
                .thenExecuteAfter(10, () -> positions.forEach((kind, pos) ->
                        helper.assertFalse(helper.getBlockState(pos).getValue(CampfireBlock.LIT), "the " + kind + " still burns")))
                .thenExecuteAfter(2, () -> positions.forEach((kind, pos) ->
                        TestUtils.assertEquals(helper, Campfires.litTime(helper.getBlockEntity(pos, CampfireBlockEntity.class)), 0L, "lit time of the unlit " + kind)))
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

    /** Loads a structure file with one campfire that has the given properties. */
    private static BlockState generatedCampfire(GameTestHelper helper, Campfires kind, Map<String, String> properties) {
        CompoundTag state = new CompoundTag();
        // names of the tags in structure files of this Minecraft version
        CompoundTag current = NbtUtils.writeBlockState(kind.block().defaultBlockState());
        for (String key : current.keySet()) {
            if (!(current.get(key) instanceof CompoundTag)) {
                state.putString(key, BuiltInRegistries.BLOCK.getKey(kind.block()).toString());
            } else if (!properties.isEmpty()) {
                CompoundTag saved = new CompoundTag();
                properties.forEach(saved::putString);
                state.put(key, saved);
            }
        }
        ListTag origin = new ListTag();
        ListTag size = new ListTag();
        for (int i = 0; i < 3; i++) {
            origin.add(IntTag.valueOf(0));
            size.add(IntTag.valueOf(1));
        }
        CompoundTag block = new CompoundTag();
        block.put("pos", origin);
        block.putInt("state", 0);
        ListTag blocks = new ListTag();
        blocks.add(block);
        ListTag palette = new ListTag();
        palette.add(state);
        CompoundTag structure = new CompoundTag();
        structure.put("size", size);
        structure.put("blocks", blocks);
        structure.put("palette", palette);
        StructureTemplate template = new StructureTemplate();
        template.load(helper.getLevel().holderLookup(Registries.BLOCK), structure);
        List<StructureTemplate.StructureBlockInfo> loaded = template.filterBlocks(BlockPos.ZERO, new StructurePlaceSettings(), kind.block());
        TestUtils.assertEquals(helper, loaded.size(), 1, "campfires in the structure");
        return loaded.getFirst().state();
    }

    /**
     * Campfires of generated structures (e.g. villages) burn infinitely by default. The structure files know the vanilla
     * properties, but not the property "infinite".
     */
    public static void generatedCampfires(GameTestHelper helper) {
        for (Campfires kind : Campfires.values()) {
            Map<String, String> vanilla = Map.of("lit", "true", "facing", "west", "signal_fire", "false", "waterlogged", "false");
            BlockState infinite = kind.state(true, true).setValue(CampfireBlock.FACING, Direction.WEST);
            TestUtils.assertEquals(helper, generatedCampfire(helper, kind, vanilla), infinite, "campfire of a vanilla structure");
            TestUtils.assertEquals(helper, generatedCampfire(helper, kind, Map.of()), kind.state(true, true), "campfire of a structure without properties");
            // structures that were saved with this mod keep their state
            Map<String, String> saved = Map.of("lit", "true", "facing", "west", "signal_fire", "false", "waterlogged", "false", "infinite", "false", "runs_out", "false");
            TestUtils.assertEquals(helper, generatedCampfire(helper, kind, saved), infinite.setValue(ICampfireBlockMixin.INFINITE, false), "campfire of a saved structure");
        }
        helper.succeed();
    }

    /** Generated campfires are lit but go out like others when the option is disabled. Placed campfires stay unlit. */
    public static void generatedCampfiresCanBeFinite(GameTestHelper helper) {
        for (Campfires kind : Campfires.values()) {
            BlockState before = kind.block().defaultBlockState();
            try {
                Config.with(kind.option("GENERATED_X_IS_LIT_INFINITELY"), false, () -> {
                    GameTestPlatform.INSTANCE.fireConfigReload();
                    BlockState generated = generatedCampfire(helper, kind, Map.of("lit", "true"));
                    TestUtils.assertEquals(helper, generated, kind.state(true, false), "campfire with the option disabled");
                    kind.place(helper, generated);
                    TestUtils.assertEquals(helper, Campfires.ticksUntilUnlit(helper, 3000), 2000, "lit time of a generated " + kind);
                    TestUtils.assertEquals(helper, generatedCampfire(helper, kind.other(), Map.of("lit", "true")), kind.other().state(true, true), "other campfire");
                    helper.setBlock(POS, Blocks.AIR);
                    ServerPlayer player = TestUtils.player(helper, GameType.SURVIVAL, new ItemStack(kind.block()));
                    helper.placeAt(player, player.getMainHandItem(), POS.below(), Direction.UP);
                    TestUtils.assertEquals(helper, helper.getBlockState(POS), kind.state(false, false).setValue(CampfireBlock.FACING, Direction.SOUTH), "placed campfire");
                });
            } finally {
                GameTestPlatform.INSTANCE.fireConfigReload();
            }
            TestUtils.assertEquals(helper, kind.block().defaultBlockState(), before, "default state after enabling the option again");
        }
        helper.succeed();
    }

    /**
     * Regression test for #111: Forge changes the default state only on dedicated servers. In singleplayer worlds the campfires are unlit by
     * default, but campfires of structures must burn infinitely, too.
     */
    public static void generatedCampfiresInSingleplayer(GameTestHelper helper) {
        Map<String, String> vanilla = Map.of("lit", "true", "facing", "north", "signal_fire", "false", "waterlogged", "false");
        for (Campfires kind : Campfires.values()) {
            withDefaultState(kind, kind.state(false, false), () ->
                    TestUtils.assertEquals(helper, generatedCampfire(helper, kind, vanilla), kind.state(true, true), "campfire of a vanilla structure"));
        }
        helper.succeed();
    }

    private static void withDefaultState(Campfires kind, BlockState state, Runnable code) {
        try {
            Method registerDefaultState = Block.class.getDeclaredMethod("registerDefaultState", BlockState.class);
            registerDefaultState.setAccessible(true);
            BlockState previous = kind.block().defaultBlockState();
            registerDefaultState.invoke(kind.block(), state);
            try {
                code.run();
            } finally {
                registerDefaultState.invoke(kind.block(), previous);
            }
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("Cannot change the default state", e);
        }
    }

    /**
     * Minecraft can save the default state without properties, so it must never change. Otherwise, the campfires of
     * existing worlds change (unlit on Fabric, lit infinitely on the other loaders).
     */
    public static void defaultStateIsStable(GameTestHelper helper) {
        boolean lit = !Platforms.current().equals(Platforms.FABRIC);
        for (Campfires kind : Campfires.values()) {
            TestUtils.assertEquals(helper, kind.block().defaultBlockState(), kind.state(lit, lit), "default state");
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
            TestUtils.assertEquals(helper, Campfires.litTime(campfire), 600L, "lit time after cooking");
        }
        helper.succeed();
    }

    /** Burning projectiles light both campfires, like in vanilla. */
    public static void litByBurningArrow(GameTestHelper helper) {
        Map<Campfires, BlockPos> positions = Map.of(Campfires.CAMPFIRE, POS, Campfires.SOUL_CAMPFIRE, POS.north(2));
        positions.forEach((kind, pos) -> {
            helper.setBlock(pos, kind.state(false, false));
            var arrow = helper.spawn(EntityTypes.ARROW, Vec3.atBottomCenterOf(pos.above(2)));
            arrow.igniteForSeconds(100);
            arrow.setDeltaMovement(0, -1, 0);
        });
        helper.succeedWhen(() -> positions.forEach((kind, pos) ->
                TestUtils.assertEquals(helper, helper.getBlockState(pos), kind.state(true, false), "campfire hit by a burning arrow")));
    }

    /** Water puts out a campfire, and a campfire that is placed in water is waterlogged. */
    public static void putOutByWater(GameTestHelper helper) {
        for (Campfires kind : Campfires.values()) {
            BlockState unlitInWater = kind.state(false, false).setValue(CampfireBlock.WATERLOGGED, true);
            kind.placeLit(helper);
            ((CampfireBlock) kind.block()).placeLiquid(helper.getLevel(), helper.absolutePos(POS), helper.getBlockState(POS), Fluids.WATER.defaultFluidState());
            TestUtils.assertEquals(helper, helper.getBlockState(POS), unlitInWater, "campfire after adding water");
            helper.setBlock(POS, Blocks.WATER);
            ServerPlayer player = TestUtils.player(helper, GameType.SURVIVAL, new ItemStack(kind.block()));
            helper.placeAt(player, player.getMainHandItem(), POS.below(), Direction.UP);
            TestUtils.assertEquals(helper, helper.getBlockState(POS), unlitInWater.setValue(CampfireBlock.FACING, Direction.SOUTH), "campfire placed in water");
            helper.setBlock(POS, Blocks.AIR);
        }
        helper.succeed();
    }

    /** Going out only changes the lit state: the food stays on the campfire. */
    public static void keepsFoodAndProperties(GameTestHelper helper) {
        for (Campfires kind : Campfires.values()) {
            BlockState lit = kind.state(true, false).setValue(CampfireBlock.FACING, Direction.EAST).setValue(CampfireBlock.SIGNAL_FIRE, true);
            CampfireBlockEntity campfire = kind.place(helper, lit);
            Campfires.tick(helper, 1900);
            campfire.placeFood(helper.getLevel(), null, new ItemStack(Items.COD));
            Campfires.tick(helper, 100);
            TestUtils.assertEquals(helper, helper.getBlockState(POS), lit.setValue(CampfireBlock.LIT, false), "campfire that went out");
            helper.assertTrue(helper.getBlockEntity(POS, CampfireBlockEntity.class) == campfire, "the block entity was replaced");
            helper.assertTrue(campfire.getItems().getFirst().is(Items.COD), "food on the campfire: " + campfire.getItems());
        }
        helper.succeed();
    }

    /** Players nearby hear a campfire that goes out or breaks. */
    public static void playsExtinguishSound(GameTestHelper helper) {
        for (Campfires kind : Campfires.values()) {
            for (boolean breaks : new boolean[]{false, true}) {
                Config.with(Map.of(kind.option("X_LIT_TIME"), 50, kind.option("X_BREAKS_WHEN_UNLIT_BY_TIME"), breaks), () -> {
                    kind.placeLit(helper);
                    TestUtils.assertEquals(helper, extinguishSounds(helper, 49), 0L, "sounds of a burning " + kind);
                    TestUtils.assertEquals(helper, extinguishSounds(helper, 1), 1L, "sounds of a " + kind + " that goes out, breaks: " + breaks);
                });
            }
        }
        helper.succeed();
    }

    private static long extinguishSounds(GameTestHelper helper, int ticks) {
        return TestUtils.packetsDuring(helper, () -> Campfires.tick(helper, ticks)).stream()
                .filter(packet -> packet instanceof ClientboundLevelEventPacket event
                        && event.getType() == LevelEvent.SOUND_EXTINGUISH_FIRE && event.getPos().equals(helper.absolutePos(POS)))
                .count();
    }

    /** The time of the lower light can be longer than the lit time. */
    public static void runsOutFromTheBeginning(GameTestHelper helper) {
        for (Campfires kind : Campfires.values()) {
            Config.with(Map.of(kind.option("X_LIT_TIME"), 100, kind.option("X_RUN_OUT_INDICATOR_TIME"), 200), () -> {
                kind.placeLit(helper);
                Campfires.tick(helper, 1);
                TestUtils.assertEquals(helper, helper.getBlockState(POS), kind.state(true, false).setValue(ICampfireBlockMixin.RUNS_OUT, true), "campfire after one tick");
                TestUtils.assertEquals(helper, Campfires.ticksUntilUnlit(helper, 1000), 99, "remaining lit time");
                TestUtils.assertEquals(helper, helper.getBlockState(POS), kind.state(false, false), "campfire that went out");
            });
        }
        helper.succeed();
    }

    /** Otherwise, the lit time is lost after leaving the world. */
    public static void litTimeMarksChunkAsChanged(GameTestHelper helper) {
        for (Campfires kind : Campfires.values()) {
            var access = Campfires.access(kind.placeLit(helper));
            Campfires.tick(helper, 10);
            assertMarksChunkAsChanged(helper, "burning for a second", () -> Campfires.tick(helper, 20));
            assertMarksChunkAsChanged(helper, "adding lit time", () -> access.unlitCampfire$addLitTime(5));
            assertMarksChunkAsChanged(helper, "removing lit time", () -> access.unlitCampfire$removeLitTime(5));
        }
        helper.succeed();
    }

    private static void assertMarksChunkAsChanged(GameTestHelper helper, String action, Runnable code) {
        var chunk = helper.getLevel().getChunkAt(helper.absolutePos(POS));
        chunk.tryMarkSaved();
        code.run();
        boolean changed = chunk.isUnsaved();
        chunk.markUnsaved(); // the chunk was not really saved
        helper.assertTrue(changed, "the chunk is not saved after " + action);
    }

    /** Campfires of worlds without this mod have no saved time. They start with the full lit time. */
    public static void litTimeOfOtherWorlds(GameTestHelper helper) {
        for (Campfires kind : Campfires.values()) {
            CampfireBlockEntity campfire = kind.placeLit(helper);
            Campfires.tick(helper, 700);
            var registries = helper.getLevel().registryAccess();
            CompoundTag saved = campfire.saveWithoutMetadata(registries);
            helper.assertTrue(saved.contains("CampfireLitTime"), "test setup broken: the lit time is not saved");
            saved.remove("CampfireLitTime");
            CampfireBlockEntity loaded = kind.placeLit(helper);
            loaded.loadWithComponents(TagValueInput.create(ProblemReporter.DISCARDING, registries, saved));
            TestUtils.assertEquals(helper, Campfires.litTime(loaded), 0L, "lit time after loading");
            TestUtils.assertEquals(helper, Campfires.ticksUntilUnlit(helper, 3000), 2000, "remaining lit time after loading");
        }
        helper.succeed();
    }

}
