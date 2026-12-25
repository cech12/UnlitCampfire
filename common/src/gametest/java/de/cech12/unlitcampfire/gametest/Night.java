package de.cech12.unlitcampfire.gametest;

import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.clock.WorldClocks;

/**
 * Midnight for tests that need darkness.
 */
public final class Night {

    private static final long MIDNIGHT = 18000;

    private Night() {}

    /**
     * Runs a test at midnight. The time of the test environment is not enough: the game test server ticks as fast as
     * possible, so on a slow machine the night can be over before the test area is loaded. The environment only makes
     * sure that no other test runs at the same time, and restores the old time afterward.
     */
    public static void run(GameTestHelper helper, Runnable test) {
        helper.startSequence()
                .thenExecute(() -> {
                    var clock = helper.getLevel().registryAccess().getOrThrow(WorldClocks.OVERWORLD);
                    helper.getLevel().getServer().clockManager().setTotalTicks(clock, MIDNIGHT);
                })
                // the brightness of the sky is updated in the next tick
                .thenExecuteAfter(2, () -> {
                    helper.assertTrue(helper.getLevel().isDarkOutside(), "test setup broken: it is not dark");
                    test.run();
                });
    }

}
