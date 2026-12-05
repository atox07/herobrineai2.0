package io.github.atox07.herobrineai.client;

import cpw.mods.fml.client.registry.ClientRegistry;
import cpw.mods.fml.client.registry.RenderingRegistry;
import cpw.mods.fml.common.FMLCommonHandler;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.TickEvent;
import io.github.atox07.herobrineai.Actor;
import io.github.atox07.herobrineai.ActorContainer;
import io.github.atox07.herobrineai.CommonProxy;
import io.github.atox07.herobrineai.Fileset;
import io.github.atox07.herobrineai.HerobrineAI;
import io.github.atox07.herobrineai.Packets;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.util.ArrayDeque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Set;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Queue;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.client.settings.KeyBinding;
import net.minecraft.entity.boss.BossStatus;
import net.minecraft.entity.effect.EntityLightningBolt;
import net.minecraftforge.client.event.RenderPlayerEvent;
import net.minecraftforge.common.MinecraftForge;
import net.minecraft.util.ResourceLocation;
import org.lwjgl.input.Keyboard;

public final class ClientProxy extends CommonProxy {
    private static final ResourceLocation DEFAULT = new ResourceLocation("herobrineai", "skins/steve.png");
    private static final Map<String, Skin> TEXTURES = new LinkedHashMap<>(32, 0.75F, true);
    private static final Map<String, Long> REQUESTED = new HashMap<>();
    private final Queue<Packets.Reply> replies = new ArrayDeque<>();
    private KeyBinding director;
    private Object connection;
    private Object world;
    private DirectorScreen screen;
    private final Set<Integer> doubles = new HashSet<>();
    private String actorBoss;

    static final class Skin {
        final ResourceLocation location;
        final boolean modern;

        Skin(ResourceLocation location, boolean modern) {
            this.location = location;
            this.modern = modern;
        }
    }

    @Override public Object actorInventoryScreen(ActorContainer container) { return new ActorInventoryScreen(container); }

    @Override public void init() {
        director = new KeyBinding("key.herobrineai.director", Keyboard.KEY_F7, "key.categories.herobrineai");
        ClientRegistry.registerKeyBinding(director);
        RenderingRegistry.registerEntityRenderingHandler(Actor.class, new ActorRenderer());
        FMLCommonHandler.instance().bus().register(this);
        MinecraftForge.EVENT_BUS.register(this);
    }

    @Override public void receive(Packets.Reply packet) {
        synchronized (replies) {
            if (replies.size() < 128) replies.add(packet);
        }
    }

    @SubscribeEvent
    public void tick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        Minecraft game = Minecraft.getMinecraft();
        if (connection != game.getNetHandler()) {
            connection = game.getNetHandler();
            REQUESTED.clear();
        }
        if (world != game.theWorld) {
            world = game.theWorld;
            screen = null;
        }
        updateActors(game);
        if (game.thePlayer != null && game.currentScreen == null && director.isPressed()) {
            if (screen == null) screen = new DirectorScreen();
            game.displayGuiScreen(screen);
        }
        for (int i = 0; i < 16; i++) {
            Packets.Reply reply;
            synchronized (replies) {
                reply = replies.poll();
            }
            if (reply == null) break;
            if (connection == null) continue;
            if (reply.kind == Packets.SKIN) load(reply);
            if (reply.kind == Packets.ALTAR_LIGHTNING && game.theWorld != null && reply.payload.length == 28) {
                ByteBuffer flash = ByteBuffer.wrap(reply.payload);
                if (flash.getInt() == game.theWorld.provider.dimensionId) {
                    double x = flash.getDouble(), y = flash.getDouble(), z = flash.getDouble();
                    game.theWorld.addWeatherEffect(new EntityLightningBolt(game.theWorld, x, y, z));
                }
            }
            if (reply.kind == Packets.CATALOG && game.currentScreen instanceof DirectorScreen) {
                ((DirectorScreen) game.currentScreen).catalog(reply.payload);
            }
        }
    }

    @SubscribeEvent
    public void hideRecordingPlayer(RenderPlayerEvent.Pre event) {
        if (doubles.contains(event.entityPlayer.getEntityId())) event.setCanceled(true);
    }

    private void updateActors(Minecraft game) {
        doubles.clear();
        Actor nearest = null;
        double distance = 64 * 64;
        if (game.theWorld != null && game.thePlayer != null) {
            for (Object entity : game.theWorld.loadedEntityList) {
                if (!(entity instanceof Actor)) continue;
                Actor actor = (Actor) entity;
                if (actor.hidden() || actor.isDead) continue;
                if (actor.performerId() >= 0) doubles.add(actor.performerId());
                if (actor.showsBossBar() && actor.getDistanceSqToEntity(game.thePlayer) < distance) {
                    nearest = actor;
                    distance = actor.getDistanceSqToEntity(game.thePlayer);
                }
            }
        }
        boolean ourBar = actorBoss != null && actorBoss.equals(BossStatus.bossName);
        if (nearest != null && (ourBar || BossStatus.statusBarTime <= 0)) {
            BossStatus.setBossStatus(nearest, false);
            BossStatus.statusBarTime = 8;
            actorBoss = BossStatus.bossName;
        } else if (nearest == null && ourBar) {
            BossStatus.statusBarTime = 0;
            actorBoss = null;
        }
    }

    static Skin skin(String hash) {
        if (hash == null || hash.length() != 64) return new Skin(DEFAULT, false);
        Skin existing = TEXTURES.get(hash);
        if (existing != null) return existing;
        long now = System.currentTimeMillis();
        Long last = REQUESTED.get(hash);
        if ((last == null || now - last >= 6000) && Minecraft.getMinecraft().getNetHandler() != null) {
            if (REQUESTED.size() >= 256) REQUESTED.values().removeIf(time -> now - time >= 6000);
            if (REQUESTED.size() < 256) {
                REQUESTED.put(hash, now);
                HerobrineAI.NETWORK.sendToServer(new Packets.SkinRequest(hash));
            }
        }
        return new Skin(DEFAULT, false);
    }

    private static void load(Packets.Reply reply) {
        if (!REQUESTED.containsKey(reply.key) || !Fileset.hash(reply.payload).equals(reply.key)) return;
        if (TEXTURES.containsKey(reply.key)) return;
        try {
            BufferedImage image = Fileset.decodeSkin(reply.payload);
            ResourceLocation key = new ResourceLocation("herobrineai", "dynamic/" + reply.key);
            Minecraft game = Minecraft.getMinecraft();
            game.getTextureManager().loadTexture(key, new DynamicTexture(image));
            TEXTURES.put(reply.key, new Skin(key, image.getHeight() == 64));
            REQUESTED.remove(reply.key);
            while (TEXTURES.size() > 160) {
                String oldest = TEXTURES.keySet().iterator().next();
                game.getTextureManager().deleteTexture(TEXTURES.remove(oldest).location);
            }
        } catch (IOException | RuntimeException ignored) {
            // Keep the bundled fallback for an unreadable skin.
        }
    }
}
