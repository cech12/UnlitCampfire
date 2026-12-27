package de.cech12.unlitcampfire.gametest.tests;

import de.cech12.unlitcampfire.gametest.Campfires;
import de.cech12.unlitcampfire.gametest.GameTestPlatform;
import de.cech12.unlitcampfire.gametest.Resources;
import de.cech12.unlitcampfire.gametest.TestUtils;
import de.cech12.unlitcampfire.gametest.UnlitCampfireGameTests;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.world.level.block.Blocks;

import java.util.List;
import java.util.Optional;
import java.util.stream.Stream;

/**
 * Remaining lit time in the HUD mods Jade and The One Probe. Loaders without the integration are skipped.
 */
public final class HudTests {

    private static final BlockPos POS = TestUtils.CENTER;

    private HudTests() {}

    public static void register(UnlitCampfireGameTests.TestCollector tests) {
        tests.add("hud/jade", HudTests::jade);
        tests.add("hud/the_one_probe", HudTests::theOneProbe);
        tests.add("hud/texts", HudTests::texts);
    }

    private static Optional<CompoundTag> jadeData(GameTestHelper helper) {
        return GameTestPlatform.INSTANCE.jadeServerData(helper.getLevel(), helper.absolutePos(POS));
    }

    /** The server sends the lit times, the text is created by the client. */
    public static void jade(GameTestHelper helper) {
        for (Campfires kind : Campfires.values()) {
            kind.placeLit(helper);
            Campfires.tick(helper, 100);
            jadeData(helper).ifPresent(data -> {
                TestUtils.assertEquals(helper, data.getBooleanOr("BurnsInfinite", true), false, "BurnsInfinite");
                TestUtils.assertEquals(helper, data.getLongOr("MaxLitTime", -1), 2000L, "MaxLitTime");
                TestUtils.assertEquals(helper, data.getLongOr("LitTime", -1), 100L, "LitTime");
            });
            kind.place(helper, kind.state(true, true));
            jadeData(helper).ifPresent(data -> {
                TestUtils.assertEquals(helper, data.getBooleanOr("BurnsInfinite", false), true, "BurnsInfinite of an infinite campfire");
                helper.assertFalse(data.contains("LitTime"), "an infinite campfire has a lit time: " + data);
            });
        }
        helper.setBlock(POS, Blocks.STONE);
        jadeData(helper).ifPresent(data -> helper.assertTrue(data.isEmpty(), "data of another block: " + data));
        helper.succeed();
    }

    private static Optional<List<TranslatableContents>> probeTexts(GameTestHelper helper) {
        return GameTestPlatform.INSTANCE.theOneProbeTexts(helper.getLevel(), helper.absolutePos(POS))
                .map(texts -> texts.stream().flatMap(HudTests::translations).toList());
    }

    private static Stream<TranslatableContents> translations(Component text) {
        Stream<TranslatableContents> own = text.getContents() instanceof TranslatableContents contents ? Stream.of(contents) : Stream.empty();
        return Stream.concat(own, text.getSiblings().stream().flatMap(HudTests::translations));
    }

    /** Shows the remaining seconds, or that the campfire is infinite. */
    public static void theOneProbe(GameTestHelper helper) {
        for (Campfires kind : Campfires.values()) {
            kind.placeLit(helper);
            Campfires.tick(helper, 100);
            probeTexts(helper).ifPresent(texts -> {
                TestUtils.assertEquals(helper, texts.stream().map(TranslatableContents::getKey).toList(), List.of("hud.unlitcampfire.n_seconds"), "text");
                TestUtils.assertEquals(helper, ((Number) texts.getFirst().getArgs()[0]).longValue(), 95L, "remaining seconds");
            });
            kind.place(helper, kind.state(true, true));
            probeTexts(helper).ifPresent(texts ->
                    TestUtils.assertEquals(helper, texts.stream().map(TranslatableContents::getKey).toList(), List.of("hud.unlitcampfire.infinite"), "text of an infinite campfire"));
        }
        helper.setBlock(POS, Blocks.STONE);
        probeTexts(helper).ifPresent(texts -> helper.assertTrue(texts.isEmpty(), "there is a text for another block"));
        helper.succeed();
    }

    /** The English texts, with the placeholder for the remaining seconds. */
    public static void texts(GameTestHelper helper) {
        TestUtils.assertEquals(helper, Resources.english(Component.translatable("hud.unlitcampfire.n_seconds", 95)), "Burn time: 95s", "text of the remaining time");
        TestUtils.assertEquals(helper, Resources.english(Component.translatable("hud.unlitcampfire.infinite")), "Burns forever", "text of an infinite campfire");
        helper.succeed();
    }

}
