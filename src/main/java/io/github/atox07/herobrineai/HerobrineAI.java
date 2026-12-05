package io.github.atox07.herobrineai;

import cpw.mods.fml.common.FMLCommonHandler;
import cpw.mods.fml.common.Mod;
import cpw.mods.fml.common.SidedProxy;
import cpw.mods.fml.common.event.FMLPreInitializationEvent;
import cpw.mods.fml.common.event.FMLServerStartingEvent;
import cpw.mods.fml.common.event.FMLServerStoppedEvent;
import cpw.mods.fml.common.network.NetworkRegistry;
import cpw.mods.fml.common.network.simpleimpl.SimpleNetworkWrapper;
import cpw.mods.fml.common.registry.EntityRegistry;
import cpw.mods.fml.relauncher.Side;
import net.minecraftforge.common.MinecraftForge;

@Mod(modid = HerobrineAI.ID, name = "HerobrineAI Forge", version = "0.2.0",
     acceptedMinecraftVersions = "[1.7.10]", dependencies = "required-after:Forge@[10.13.4.1614,)")
public final class HerobrineAI {
    public static final String ID = "herobrineai";
    public static final SimpleNetworkWrapper NETWORK = NetworkRegistry.INSTANCE.newSimpleChannel(ID);
    public static final Timelines TIMELINES = new Timelines();
    static final WorldHaunting HAUNTING = new WorldHaunting();

    @SidedProxy(clientSide = "io.github.atox07.herobrineai.client.ClientProxy",
                serverSide = "io.github.atox07.herobrineai.CommonProxy")
    public static CommonProxy proxy;

    @Mod.EventHandler
    public void init(FMLPreInitializationEvent event) {
        Fileset.init(event.getModConfigurationDirectory().getParentFile().toPath().resolve("HerobrineAI"));
        EntityRegistry.registerModEntity(Actor.class, "Actor", 1, this, 80, 2, true);
        NETWORK.registerMessage(Packets.SkinRequestHandler.class, Packets.SkinRequest.class, 0, Side.SERVER);
        NETWORK.registerMessage(Packets.ReplyHandler.class, Packets.Reply.class, 1, Side.CLIENT);
        FMLCommonHandler.instance().bus().register(TIMELINES);
        FMLCommonHandler.instance().bus().register(HAUNTING);
        MinecraftForge.EVENT_BUS.register(HAUNTING);
        proxy.init();
    }

    @Mod.EventHandler
    public void serverStarting(FMLServerStartingEvent event) {
        Fileset.reload();
        event.registerServerCommand(new DirectorCommand());
    }

    @Mod.EventHandler
    public void serverStopped(FMLServerStoppedEvent event) {
        TIMELINES.clear();
        HAUNTING.clear();
    }
}
