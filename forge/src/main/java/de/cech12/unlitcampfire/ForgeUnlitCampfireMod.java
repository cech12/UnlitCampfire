package de.cech12.unlitcampfire;

import net.minecraft.server.level.ServerLevel;
import net.minecraftforge.event.level.SleepFinishedTimeEvent;
import net.minecraftforge.eventbus.api.listener.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

@SuppressWarnings("unused")
@Mod(Constants.MOD_ID)
@Mod.EventBusSubscriber(modid = Constants.MOD_ID)
public class ForgeUnlitCampfireMod {

    public ForgeUnlitCampfireMod() {
        CommonLoader.init();
    }

    @SubscribeEvent
    public static void onSleepFinishTimeEvent(SleepFinishedTimeEvent event) {
        if (!(event.getLevel() instanceof ServerLevel level)) return;
        int sleepTime = (int) ((event.getNewTime() >= level.getDayTime()) ? (event.getNewTime() - level.getDayTime()) : (24000L - level.getDayTime() + event.getNewTime()));
        CommonLoader.updateCampfiresAfterSleep(level, sleepTime);
    }

}
