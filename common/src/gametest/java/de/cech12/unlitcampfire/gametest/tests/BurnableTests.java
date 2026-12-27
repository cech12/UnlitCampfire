package de.cech12.unlitcampfire.gametest.tests;

import de.cech12.unlitcampfire.ModTags;
import de.cech12.unlitcampfire.gametest.Campfires;
import de.cech12.unlitcampfire.gametest.Config;
import de.cech12.unlitcampfire.gametest.Resources;
import de.cech12.unlitcampfire.gametest.TestUtils;
import de.cech12.unlitcampfire.gametest.UnlitCampfireGameTests;
import de.cech12.unlitcampfire.mixinaccess.ICampfireBlockMixin;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.stats.Stats;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CookingFuel;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.entity.CampfireBlockEntity;
import net.minecraft.world.level.storage.loot.providers.number.ints.ResolvableInt;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Using items on a lit campfire: burnable items extend the lit time, magma cream makes it infinite.
 */
public final class BurnableTests {

    private static final BlockPos POS = TestUtils.CENTER;

    private BurnableTests() {}

    public static void register(UnlitCampfireGameTests.TestCollector tests) {
        tests.add("burnable/extends_the_lit_time", BurnableTests::extendsTheLitTime);
        tests.add("burnable/maximum", BurnableTests::maximum);
        tests.add("burnable/other_items", BurnableTests::otherItems);
        tests.add("burnable/keeps_the_bucket", BurnableTests::keepsTheBucket);
        tests.add("burnable/creative_mode", BurnableTests::creativeMode);
        tests.add("burnable/can_be_disabled", BurnableTests::canBeDisabled);
        tests.add("burnable/removes_the_runs_out_indicator", BurnableTests::removesTheRunsOutIndicator);
        tests.add("burnable/unlit_or_infinite_campfire", BurnableTests::unlitOrInfiniteCampfire);
        tests.add("burnable/magma_cream_makes_infinite", BurnableTests::magmaCreamMakesInfinite);
        tests.add("burnable/infinite_items_of_data_packs", BurnableTests::infiniteItemsOfDataPacks);
        tests.add("burnable/changing_the_lit_time", BurnableTests::changingTheLitTime);
        tests.add("burnable/stack_with_remainder", BurnableTests::stackWithRemainder);
        tests.add("burnable/infinite_campfire_does_not_run_out", BurnableTests::infiniteCampfireDoesNotRunOut);
        tests.add("burnable/off_hand", BurnableTests::offHand);
        tests.add("burnable/magma_cream_without_burnables", BurnableTests::magmaCreamWithoutBurnables);
        tests.add("burnable/interaction_result", BurnableTests::interactionResult);
        tests.add("burnable/without_burn_time", BurnableTests::withoutBurnTime);
    }

    /** Uses the stack on the campfire and returns the player. */
    private static ServerPlayer use(GameTestHelper helper, GameType gameType, ItemStack stack) {
        ServerPlayer player = TestUtils.player(helper, gameType, stack);
        helper.useBlock(POS, player);
        return player;
    }

    private static void assertHand(GameTestHelper helper, ServerPlayer player, ItemStack expected) {
        helper.assertTrue(ItemStack.matches(player.getMainHandItem(), expected), "main hand contains " + player.getMainHandItem() + " instead of " + expected);
    }

    /** Every burnable extends the time by its burn time in a furnace and is consumed. */
    public static void extendsTheLitTime(GameTestHelper helper) {
        for (Campfires kind : Campfires.values()) {
            Map.of(Items.COAL, 1600, Items.STICK, 100, Items.OAK_PLANKS, 300).forEach((item, burnTime) -> {
                CampfireBlockEntity campfire = kind.placeLit(helper);
                Campfires.tick(helper, 100);
                ServerPlayer player = use(helper, GameType.SURVIVAL, new ItemStack(item, 3));
                assertHand(helper, player, new ItemStack(item, 2));
                TestUtils.assertEquals(helper, Campfires.litTime(campfire), 100L - burnTime, "lit time after adding " + item);
                TestUtils.assertEquals(helper, player.getStats().getValue(Stats.CUSTOM.get(Stats.INTERACT_WITH_CAMPFIRE)), 1, "statistic");
                TestUtils.assertEquals(helper, Campfires.ticksUntilUnlit(helper, 5000), 1900 + burnTime, "remaining ticks after adding " + item);
            });
        }
        helper.succeed();
    }

    /** Burnables can be added until the additional time (default 2000) is reached. */
    public static void maximum(GameTestHelper helper) {
        for (Campfires kind : Campfires.values()) {
            CampfireBlockEntity campfire = kind.placeLit(helper);
            assertHand(helper, use(helper, GameType.SURVIVAL, new ItemStack(Items.COAL, 1)), ItemStack.EMPTY);
            assertHand(helper, use(helper, GameType.SURVIVAL, new ItemStack(Items.COAL, 1)), ItemStack.EMPTY);
            assertHand(helper, use(helper, GameType.SURVIVAL, new ItemStack(Items.COAL, 1)), new ItemStack(Items.COAL));
            TestUtils.assertEquals(helper, Campfires.litTime(campfire), -3200L, "lit time after three coals");
            Config.with(Map.of(kind.option("X_MAX_LIT_TIME_EXTENSION"), 100, kind.other().option("X_MAX_LIT_TIME_EXTENSION"), 2000), () -> {
                CampfireBlockEntity limited = kind.placeLit(helper);
                use(helper, GameType.SURVIVAL, new ItemStack(Items.STICK));
                assertHand(helper, use(helper, GameType.SURVIVAL, new ItemStack(Items.STICK)), new ItemStack(Items.STICK));
                TestUtils.assertEquals(helper, Campfires.litTime(limited), -100L, "lit time with a lower maximum");
                Campfires.tick(helper, 1);
                assertHand(helper, use(helper, GameType.SURVIVAL, new ItemStack(Items.STICK)), ItemStack.EMPTY);
                TestUtils.assertEquals(helper, Campfires.litTime(limited), -199L, "lit time after refilling");
            });
        }
        helper.succeed();
    }

    /** Items that do not burn, and wooden shovels, which are used to put out the campfire. */
    public static void otherItems(GameTestHelper helper) {
        for (Campfires kind : Campfires.values()) {
            for (var item : List.of(Items.DIAMOND, Items.IRON_INGOT)) {
                CampfireBlockEntity campfire = kind.placeLit(helper);
                assertHand(helper, use(helper, GameType.SURVIVAL, new ItemStack(item)), new ItemStack(item));
                TestUtils.assertEquals(helper, Campfires.litTime(campfire), 0L, "lit time after using " + item);
            }
            CampfireBlockEntity campfire = kind.placeLit(helper);
            ServerPlayer player = use(helper, GameType.SURVIVAL, new ItemStack(Items.WOODEN_SHOVEL));
            helper.assertTrue(player.getMainHandItem().is(Items.WOODEN_SHOVEL), "the shovel is burned");
            helper.assertFalse(Campfires.isLit(helper), "the shovel does not put out the campfire");
            TestUtils.assertEquals(helper, player.getMainHandItem().getDamageValue(), 1, "damage of the shovel");
            TestUtils.assertEquals(helper, Campfires.litTime(campfire), 0L, "lit time after using a shovel");
        }
        helper.succeed();
    }

    public static void keepsTheBucket(GameTestHelper helper) {
        for (Campfires kind : Campfires.values()) {
            CampfireBlockEntity campfire = kind.placeLit(helper);
            assertHand(helper, use(helper, GameType.SURVIVAL, new ItemStack(Items.LAVA_BUCKET)), new ItemStack(Items.BUCKET));
            TestUtils.assertEquals(helper, Campfires.litTime(campfire), -20000L, "lit time after adding lava");
        }
        helper.succeed();
    }

    public static void creativeMode(GameTestHelper helper) {
        CampfireBlockEntity campfire = Campfires.CAMPFIRE.placeLit(helper);
        assertHand(helper, use(helper, GameType.CREATIVE, new ItemStack(Items.COAL)), new ItemStack(Items.COAL));
        TestUtils.assertEquals(helper, Campfires.litTime(campfire), -1600L, "lit time");
        assertHand(helper, use(helper, GameType.CREATIVE, new ItemStack(Items.MAGMA_CREAM)), new ItemStack(Items.MAGMA_CREAM));
        helper.assertTrue(helper.getBlockState(POS).getValue(ICampfireBlockMixin.INFINITE), "not infinite");
        helper.succeed();
    }

    public static void canBeDisabled(GameTestHelper helper) {
        for (Campfires kind : Campfires.values()) {
            Config.with(kind.option("X_ADDING_BURNABLES"), false, () -> {
                CampfireBlockEntity campfire = kind.placeLit(helper);
                assertHand(helper, use(helper, GameType.SURVIVAL, new ItemStack(Items.COAL)), new ItemStack(Items.COAL));
                TestUtils.assertEquals(helper, Campfires.litTime(campfire), 0L, "lit time");
                TestUtils.assertEquals(helper, Campfires.ticksUntilUnlit(helper, 3000), 2000, "ticks until unlit");
                CampfireBlockEntity other = kind.other().placeLit(helper);
                use(helper, GameType.SURVIVAL, new ItemStack(Items.COAL));
                TestUtils.assertEquals(helper, Campfires.litTime(other), -1600L, "lit time of the other campfire");
            });
        }
        helper.succeed();
    }

    public static void removesTheRunsOutIndicator(GameTestHelper helper) {
        for (Campfires kind : Campfires.values()) {
            kind.placeLit(helper);
            Campfires.tick(helper, 1900);
            helper.assertTrue(helper.getBlockState(POS).getValue(ICampfireBlockMixin.RUNS_OUT), "test setup broken: does not run out");
            use(helper, GameType.SURVIVAL, new ItemStack(Items.COAL));
            Campfires.tick(helper, 1);
            TestUtils.assertEquals(helper, helper.getBlockState(POS), kind.state(true, false), "campfire after adding coal");
        }
        helper.succeed();
    }

    /** Burnables and magma cream are not wasted. */
    public static void unlitOrInfiniteCampfire(GameTestHelper helper) {
        for (Campfires kind : Campfires.values()) {
            for (boolean lit : new boolean[]{false, true}) {
                for (var item : List.of(Items.COAL, Items.MAGMA_CREAM)) {
                    CampfireBlockEntity campfire = kind.place(helper, kind.state(lit, lit));
                    assertHand(helper, use(helper, GameType.SURVIVAL, new ItemStack(item)), new ItemStack(item));
                    TestUtils.assertEquals(helper, helper.getBlockState(POS), kind.state(lit, lit), "campfire after using " + item);
                    TestUtils.assertEquals(helper, Campfires.litTime(campfire), 0L, "lit time after using " + item);
                }
            }
            // with a lit time of 0 every campfire is infinite
            Config.with(kind.option("X_LIT_TIME"), 0, () -> {
                for (var item : List.of(Items.COAL, Items.MAGMA_CREAM)) {
                    CampfireBlockEntity campfire = kind.placeLit(helper);
                    assertHand(helper, use(helper, GameType.SURVIVAL, new ItemStack(item)), new ItemStack(item));
                    TestUtils.assertEquals(helper, helper.getBlockState(POS), kind.state(true, false), "campfire with lit time 0 after using " + item);
                    TestUtils.assertEquals(helper, Campfires.litTime(campfire), 0L, "lit time with lit time 0 after using " + item);
                }
            });
        }
        helper.succeed();
    }

    public static void magmaCreamMakesInfinite(GameTestHelper helper) {
        for (Campfires kind : Campfires.values()) {
            CampfireBlockEntity campfire = kind.placeLit(helper);
            Campfires.tick(helper, 100);
            TestUtils.assertEquals(helper, Campfires.litTime(campfire), 100L, "lit time before using magma cream");
            ServerPlayer player = use(helper, GameType.SURVIVAL, new ItemStack(Items.MAGMA_CREAM, 2));
            assertHand(helper, player, new ItemStack(Items.MAGMA_CREAM));
            TestUtils.assertEquals(helper, helper.getBlockState(POS), kind.state(true, true), "campfire after using magma cream");
            TestUtils.assertEquals(helper, player.getStats().getValue(Stats.CUSTOM.get(Stats.INTERACT_WITH_CAMPFIRE)), 1, "statistic");
            Campfires.tick(helper, 1);
            TestUtils.assertEquals(helper, Campfires.litTime(campfire), 0L, "lit time after using magma cream");
            TestUtils.assertEquals(helper, Campfires.ticksUntilUnlit(helper, 5000), -1, "ticks until unlit");
        }
        helper.succeed();
    }

    /** Data packs can add other items with the tag unlitcampfire:makes_campfire_infinite. */
    public static void infiniteItemsOfDataPacks(GameTestHelper helper) {
        List<Item> items = new ArrayList<>();
        BuiltInRegistries.ITEM.getTagOrEmpty(ModTags.Items.MAKES_CAMPFIRE_INFINITE).forEach(item -> items.add(item.value()));
        TestUtils.assertEquals(helper, items, List.of(Items.MAGMA_CREAM), "items that make a campfire infinite by default");
        TestUtils.withTag(BuiltInRegistries.ITEM, ModTags.Items.MAKES_CAMPFIRE_INFINITE, Items.DIAMOND, () -> {
            Campfires.CAMPFIRE.placeLit(helper);
            assertHand(helper, use(helper, GameType.SURVIVAL, new ItemStack(Items.DIAMOND)), ItemStack.EMPTY);
            helper.assertTrue(helper.getBlockState(POS).getValue(ICampfireBlockMixin.INFINITE), "not infinite");
        });
        Resources.assertTranslated(helper, List.of("tag.item.unlitcampfire.makes_campfire_infinite", "hud.unlitcampfire.n_seconds", "hud.unlitcampfire.infinite", "config.jade.plugin_unlitcampfire.campfireinfo"));
        helper.succeed();
    }

    /** Methods of the block entity that change the lit time (burnables, sleeping), also with negative values. */
    public static void changingTheLitTime(GameTestHelper helper) {
        for (Campfires kind : Campfires.values()) {
            CampfireBlockEntity campfire = kind.placeLit(helper);
            var access = Campfires.access(campfire);
            TestUtils.assertEquals(helper, access.unlitCampfire$isSoulCampfire(), kind == Campfires.SOUL_CAMPFIRE, "soul campfire");
            helper.assertTrue(access.unlitCampfire$addLitTime(500) && access.unlitCampfire$getLitTime() == -500, "add: " + access.unlitCampfire$getLitTime());
            helper.assertTrue(access.unlitCampfire$addLitTime(-600) && access.unlitCampfire$getLitTime() == 100, "add negative: " + access.unlitCampfire$getLitTime());
            helper.assertTrue(access.unlitCampfire$removeLitTime(-50) && access.unlitCampfire$getLitTime() == 50, "remove negative: " + access.unlitCampfire$getLitTime());
            helper.assertTrue(access.unlitCampfire$removeLitTime(5000) && access.unlitCampfire$getLitTime() == 5050, "remove: " + access.unlitCampfire$getLitTime());
            helper.assertFalse(access.unlitCampfire$removeLitTime(1), "time was removed after the end");
            CampfireBlockEntity unlit = kind.place(helper, kind.state(false, false));
            helper.assertFalse(Campfires.access(unlit).unlitCampfire$addLitTime(10) || Campfires.access(unlit).unlitCampfire$removeLitTime(10), "the lit time of an unlit campfire was changed");
            CampfireBlockEntity infinite = kind.place(helper, kind.state(true, true));
            helper.assertFalse(Campfires.access(infinite).unlitCampfire$addLitTime(10) || Campfires.access(infinite).unlitCampfire$removeLitTime(10), "the lit time of an infinite campfire was changed");
            // the block entity does not know its block without a level
            CampfireBlockEntity withoutLevel = new CampfireBlockEntity(helper.absolutePos(POS), kind.state(true, false));
            helper.assertFalse(Campfires.access(withoutLevel).unlitCampfire$isSoulCampfire(), "a campfire without level is a soul campfire");
        }
        helper.succeed();
    }

    /** Regression test for #109: only one item of a stack is used, also if it leaves a container (stackable only with other mods or data packs). */
    public static void stackWithRemainder(GameTestHelper helper) {
        for (Campfires kind : Campfires.values()) {
            CampfireBlockEntity campfire = kind.placeLit(helper);
            ItemStack stack = new ItemStack(Items.LAVA_BUCKET);
            stack.set(DataComponents.MAX_STACK_SIZE, 16);
            stack.setCount(3);
            ServerPlayer player = use(helper, GameType.SURVIVAL, stack);
            TestUtils.assertEquals(helper, Campfires.litTime(campfire), -20000L, "lit time after adding lava");
            helper.assertTrue(player.getMainHandItem().is(Items.LAVA_BUCKET) && player.getMainHandItem().getCount() == 2, "main hand contains " + player.getMainHandItem() + " instead of 2 lava buckets");
            TestUtils.assertEquals(helper, player.getInventory().countItem(Items.BUCKET), 1, "empty buckets");
        }
        helper.succeed();
    }

    /** Regression test for #108: a campfire that is made infinite shortly before it goes out gets its full light back. */
    public static void infiniteCampfireDoesNotRunOut(GameTestHelper helper) {
        for (Campfires kind : Campfires.values()) {
            kind.placeLit(helper);
            Campfires.tick(helper, 1900);
            helper.assertTrue(helper.getBlockState(POS).getValue(ICampfireBlockMixin.RUNS_OUT), "test setup broken: does not run out");
            use(helper, GameType.SURVIVAL, new ItemStack(Items.MAGMA_CREAM));
            Campfires.tick(helper, 1);
            TestUtils.assertEquals(helper, helper.getBlockState(POS), kind.state(true, true), "campfire after using magma cream");
            // campfires of worlds that were saved before the fix
            kind.place(helper, kind.state(true, true).setValue(ICampfireBlockMixin.RUNS_OUT, true));
            Campfires.tick(helper, 1);
            TestUtils.assertEquals(helper, helper.getBlockState(POS), kind.state(true, true), "saved infinite campfire that runs out");
        }
        helper.succeed();
    }

    /** Burnables are used and replaced in the hand that holds them. */
    public static void offHand(GameTestHelper helper) {
        for (Campfires kind : Campfires.values()) {
            Map.of(Items.STICK, new ItemStack(Items.STICK), Items.LAVA_BUCKET, new ItemStack(Items.BUCKET)).forEach((item, remaining) -> {
                CampfireBlockEntity campfire = kind.placeLit(helper);
                ServerPlayer player = TestUtils.player(helper, GameType.SURVIVAL, ItemStack.EMPTY);
                player.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(item, item == Items.STICK ? 2 : 1));
                BlockPos pos = helper.absolutePos(POS);
                player.gameMode.useItemOn(player, helper.getLevel(), player.getOffhandItem(), InteractionHand.OFF_HAND, new BlockHitResult(Vec3.atCenterOf(pos), Direction.UP, pos, false));
                TestUtils.assertEquals(helper, Campfires.litTime(campfire), item == Items.STICK ? -100L : -20000L, "lit time after adding " + item);
                helper.assertTrue(ItemStack.matches(player.getOffhandItem(), remaining), "off hand contains " + player.getOffhandItem() + " instead of " + remaining);
                assertHand(helper, player, ItemStack.EMPTY);
            });
        }
        helper.succeed();
    }

    /** Only a successful interaction swings the arm. Otherwise, the item can still be used for something else. */
    public static void interactionResult(GameTestHelper helper) {
        for (Campfires kind : Campfires.values()) {
            for (Item item : List.of(Items.COAL, Items.MAGMA_CREAM)) {
                kind.placeLit(helper);
                TestUtils.assertEquals(helper, interact(helper, item), InteractionResult.SUCCESS_SERVER, "result of using " + item);
                kind.place(helper, kind.state(false, false));
                helper.assertFalse(interact(helper, item).consumesAction(), item + " can be used on an unlit campfire");
                kind.place(helper, kind.state(true, true));
                helper.assertFalse(interact(helper, item).consumesAction(), item + " can be used on an infinite campfire");
            }
            Campfires.access(kind.placeLit(helper)).unlitCampfire$addLitTime(2000);
            helper.assertFalse(interact(helper, Items.COAL).consumesAction(), "coal can be used on a campfire with the maximum lit time");
            kind.placeLit(helper);
            helper.assertFalse(interact(helper, Items.DIAMOND).consumesAction(), "a diamond can be used");
        }
        helper.succeed();
    }

    private static InteractionResult interact(GameTestHelper helper, Item item) {
        ServerPlayer player = TestUtils.player(helper, GameType.SURVIVAL, new ItemStack(item));
        BlockPos pos = helper.absolutePos(POS);
        return player.gameMode.useItemOn(player, helper.getLevel(), player.getMainHandItem(), InteractionHand.MAIN_HAND, new BlockHitResult(Vec3.atCenterOf(pos), Direction.UP, pos, false));
    }

    /** The option for burnables does not affect the items that make a campfire infinite. */
    public static void magmaCreamWithoutBurnables(GameTestHelper helper) {
        for (Campfires kind : Campfires.values()) {
            Config.with(kind.option("X_ADDING_BURNABLES"), false, () -> {
                kind.placeLit(helper);
                assertHand(helper, use(helper, GameType.SURVIVAL, new ItemStack(Items.MAGMA_CREAM)), ItemStack.EMPTY);
                TestUtils.assertEquals(helper, helper.getBlockState(POS), kind.state(true, true), "campfire after using magma cream");
            });
        }
        helper.succeed();
    }

    /** Data packs can create fuels that do not burn. They are not wasted. */
    public static void withoutBurnTime(GameTestHelper helper) {
        for (Campfires kind : Campfires.values()) {
            CampfireBlockEntity campfire = kind.placeLit(helper);
            ItemStack stack = new ItemStack(Items.COAL, 2);
            stack.set(DataComponents.COOKING_FUEL, new CookingFuel(new ResolvableInt.Constant(0), stack.get(DataComponents.COOKING_FUEL).speedMultiplier()));
            assertHand(helper, use(helper, GameType.SURVIVAL, stack.copy()), stack);
            TestUtils.assertEquals(helper, Campfires.litTime(campfire), 0L, "lit time after using a fuel without burn time");
        }
        helper.succeed();
    }

}
