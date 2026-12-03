package modbase.client;

import modbase.ModBase;
import net.minecraft.client.renderer.item.ItemProperties;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.event.lifecycle.FMLClientSetupEvent;

@Mod.EventBusSubscriber(modid = ModBase.ID, value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.MOD)
public final class ControllerModel {
    private ControllerModel() {}

    @SubscribeEvent
    public static void register(FMLClientSetupEvent event) {
        event.enqueueWork(() -> ItemProperties.register(ModBase.CONTROLLER.get(),
                new ResourceLocation(ModBase.ID, "locked"),
                (stack, level, entity, seed) -> OrbitalClient.controllerPressed() ? 1.0f : 0.0f));
    }
}
