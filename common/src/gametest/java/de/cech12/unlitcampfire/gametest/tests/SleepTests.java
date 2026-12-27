package de.cech12.unlitcampfire.gametest.tests;

import de.cech12.unlitcampfire.CommonLoader;
import de.cech12.unlitcampfire.gametest.Campfires;
import de.cech12.unlitcampfire.gametest.Config;
import de.cech12.unlitcampfire.gametest.GameTestPlatform;
import de.cech12.unlitcampfire.gametest.IGameTestPlatform.SleepAdjustment;
import de.cech12.unlitcampfire.gametest.Night;
import de.cech12.unlitcampfire.gametest.TestUtils;
import de.cech12.unlitcampfire.gametest.UnlitCampfireGameTests;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.CampfireBlockEntity;
import net.minecraft.world.level.block.state.properties.BedPart;

import java.util.Map;

/**
 * Optional: campfires continue to burn while the players sleep and the night is skipped.
 */
public final class SleepTests {

    private SleepTests() {}

    public static void register(UnlitCampfireGameTests.TestCollector tests) {
        tests.add("sleep/sleeping_players", helper -> Night.run(helper, () -> sleepingPlayers(helper)));
        tests.add("sleep/option", SleepTests::option);
        tests.add("sleep/not_affected_campfires", SleepTests::notAffectedCampfires);
        tests.add("sleep/campfire_that_was_not_saved", SleepTests::campfireThatWasNotSaved);
        tests.add("sleep/wake_up_time_of_other_mods", SleepTests::wakeUpTimeOfOtherMods);
    }

    /** A campfire that was already saved, see {@link #campfireThatWasNotSaved} for a new one. */
    private static CampfireBlockEntity saved(GameTestHelper helper, CampfireBlockEntity campfire) {
        campfire.saveWithoutMetadata(helper.getLevel().registryAccess());
        return campfire;
    }

    /**
     * A player really sleeps (environment "sleep": midnight). Both campfires lose the skipped time.
     */
    public static void sleepingPlayers(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        CampfireBlockEntity campfire = saved(helper, Campfires.CAMPFIRE.placeLit(helper));
        BlockPos soulPos = TestUtils.CENTER.north(2);
        helper.setBlock(soulPos, Campfires.SOUL_CAMPFIRE.state(true, false));
        CampfireBlockEntity soulCampfire = saved(helper, helper.getBlockEntity(soulPos, CampfireBlockEntity.class));
        BlockPos bed = new BlockPos(0, 1, 0);
        helper.setBlock(bed.south(), Blocks.BED.red().defaultBlockState().setValue(BedBlock.FACING, Direction.SOUTH).setValue(BedBlock.PART, BedPart.HEAD));
        ServerPlayer player = helper.makeMockServerPlayerInLevel();
        Map<String, Object> previous = GameTestPlatform.INSTANCE.getConfig();
        try {
            // the lit time is higher than a night, so that the campfire still burns afterward
            GameTestPlatform.INSTANCE.setConfig(Map.of("CAMPFIRE_AFFECTED_BY_SLEEP_TIME", true, "CAMPFIRE_LIT_TIME", 100000,
                    "SOUL_CAMPFIRE_AFFECTED_BY_SLEEP_TIME", true, "SOUL_CAMPFIRE_LIT_TIME", 100000));
            BlockPos pos = helper.absolutePos(bed.south());
            player.snapTo(pos.getX() + 0.5, pos.getY() + 1, pos.getZ() + 0.5);
            player.startSleeping(pos);
            for (int tick = 0; tick < 110; tick++) {
                player.doTick();
            }
            helper.assertTrue(player.isSleepingLongEnough(), "test setup broken: the player does not sleep");
            level.updateSleepingPlayerList();
            long before = Campfires.litTime(campfire);
            long soulBefore = Campfires.litTime(soulCampfire);
            long timeBefore = level.getOverworldClockTime();
            level.tick(() -> true);
            long skipped = level.getOverworldClockTime() - timeBefore;
            helper.assertTrue(skipped > 1000, "test setup broken: the night was not skipped, skipped ticks: " + skipped);
            long burned = Campfires.litTime(campfire) - before;
            helper.assertTrue(Math.abs(burned - skipped) <= 2, "the campfire burned " + burned + " ticks in the skipped " + skipped + " ticks");
            long soulBurned = Campfires.litTime(soulCampfire) - soulBefore;
            helper.assertTrue(Math.abs(soulBurned - skipped) <= 2, "the soul campfire burned " + soulBurned + " ticks in the skipped " + skipped + " ticks");
        } finally {
            GameTestPlatform.INSTANCE.setConfig(previous);
            level.getServer().getPlayerList().remove(player);
        }
        helper.succeed();
    }

    /** By default campfires are not affected, configurable for both campfires separately. */
    public static void option(GameTestHelper helper) {
        for (Campfires kind : Campfires.values()) {
            CampfireBlockEntity campfire = saved(helper, kind.placeLit(helper));
            CommonLoader.updateCampfiresAfterSleep(helper.getLevel(), 700);
            TestUtils.assertEquals(helper, Campfires.litTime(campfire), 0L, "lit time with default config");
            Config.with(kind.other().option("X_AFFECTED_BY_SLEEP_TIME"), true, () -> CommonLoader.updateCampfiresAfterSleep(helper.getLevel(), 700));
            TestUtils.assertEquals(helper, Campfires.litTime(campfire), 0L, "lit time with the option of the other campfire");
            Config.with(kind.option("X_AFFECTED_BY_SLEEP_TIME"), true, () -> {
                CommonLoader.updateCampfiresAfterSleep(helper.getLevel(), 700);
                TestUtils.assertEquals(helper, Campfires.litTime(campfire), 700L, "lit time after sleeping 700 ticks");
                CommonLoader.updateCampfiresAfterSleep(helper.getLevel(), 5000);
                TestUtils.assertEquals(helper, Campfires.ticksUntilUnlit(helper, 3000), 1, "ticks until unlit after sleeping longer than the lit time");
            });
        }
        helper.succeed();
    }

    /** Unlit, infinite (also with lit time 0) and removed campfires, and campfires of other dimensions or without a level. */
    public static void notAffectedCampfires(GameTestHelper helper) {
        for (Campfires kind : Campfires.values()) {
            Config.with(kind.option("X_AFFECTED_BY_SLEEP_TIME"), true, () -> {
                for (boolean lit : new boolean[]{false, true}) {
                    CampfireBlockEntity campfire = saved(helper, kind.place(helper, kind.state(lit, lit)));
                    CommonLoader.updateCampfiresAfterSleep(helper.getLevel(), 700);
                    TestUtils.assertEquals(helper, Campfires.litTime(campfire), 0L, "lit time of an unlit or infinite campfire");
                }
                CampfireBlockEntity campfire = saved(helper, kind.placeLit(helper));
                CommonLoader.updateCampfiresAfterSleep(helper.getLevel().getServer().getLevel(net.minecraft.world.level.Level.NETHER), 700);
                TestUtils.assertEquals(helper, Campfires.litTime(campfire), 0L, "lit time after sleeping in another dimension");
                helper.setBlock(TestUtils.CENTER, Blocks.AIR);
                CommonLoader.updateCampfiresAfterSleep(helper.getLevel(), 700);
                TestUtils.assertEquals(helper, Campfires.litTime(campfire), 0L, "lit time of a removed campfire");
                // must be ignored without a crash
                CampfireBlockEntity withoutLevel = new CampfireBlockEntity(helper.absolutePos(TestUtils.CENTER), kind.state(true, false));
                CommonLoader.addCampfire(null);
                CommonLoader.addCampfire(withoutLevel);
                CommonLoader.updateCampfiresAfterSleep(helper.getLevel(), 700);
                TestUtils.assertEquals(helper, Campfires.litTime(withoutLevel), 0L, "lit time of a campfire without level");
            });
            Config.with(Map.of(kind.option("X_AFFECTED_BY_SLEEP_TIME"), true, kind.option("X_LIT_TIME"), 0), () -> {
                CampfireBlockEntity campfire = saved(helper, kind.placeLit(helper));
                CommonLoader.updateCampfiresAfterSleep(helper.getLevel(), 700);
                TestUtils.assertEquals(helper, Campfires.litTime(campfire), 0L, "lit time of a campfire with lit time 0");
            });
        }
        helper.succeed();
    }

    /** A campfire that was placed shortly before sleeping must be affected, too. */
    public static void campfireThatWasNotSaved(GameTestHelper helper) {
        CampfireBlockEntity campfire = Campfires.CAMPFIRE.placeLit(helper);
        Campfires.tick(helper, 10);
        Config.with("CAMPFIRE_AFFECTED_BY_SLEEP_TIME", true, () -> CommonLoader.updateCampfiresAfterSleep(helper.getLevel(), 700));
        TestUtils.assertEquals(helper, Campfires.litTime(campfire), 710L, "lit time after sleeping 700 ticks");
        helper.succeed();
    }

    /**
     * Other mods can change the wake-up time with the event of the loader. Fabric has no such event, and not every loader
     * knows every adjustment.
     */
    public static void wakeUpTimeOfOtherMods(GameTestHelper helper) {
        long now = helper.getLevel().getOverworldClockTime();
        assertSleepFinished(helper, SleepAdjustment.ABSOLUTE, now + 700, 700);
        assertSleepFinished(helper, SleepAdjustment.ABSOLUTE, now, 0);
        assertSleepFinished(helper, SleepAdjustment.RELATIVE, 300, 300);
        assertSleepFinished(helper, SleepAdjustment.RELATIVE, 0, 0);
        assertSleepFinished(helper, SleepAdjustment.WAKE_UP_MARKER, 0, 24000 - now % 24000);
        assertSleepFinished(helper, SleepAdjustment.UNKNOWN_MARKER, 0, 0);
        helper.succeed();
    }

    private static void assertSleepFinished(GameTestHelper helper, SleepAdjustment adjustment, long ticks, long expected) {
        for (Campfires kind : Campfires.values()) {
            CampfireBlockEntity campfire = saved(helper, kind.placeLit(helper));
            Config.with(kind.option("X_AFFECTED_BY_SLEEP_TIME"), true, () -> {
                if (GameTestPlatform.INSTANCE.postSleepFinished(helper.getLevel(), adjustment, ticks)) {
                    TestUtils.assertEquals(helper, Campfires.litTime(campfire), expected, "lit time of " + kind + " after " + adjustment + " " + ticks);
                }
            });
        }
    }

}
