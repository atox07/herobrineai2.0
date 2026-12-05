package io.github.atox07.herobrineai;

import cpw.mods.fml.common.eventhandler.EventPriority;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.TickEvent;
import java.io.IOException;
import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import net.minecraft.command.CommandException;
import net.minecraft.command.ICommandSender;
import net.minecraft.command.WrongUsageException;
import net.minecraft.entity.EntityLiving;
import net.minecraft.entity.effect.EntityLightningBolt;
import net.minecraft.entity.passive.EntityBat;
import net.minecraft.entity.passive.EntityWolf;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.network.play.server.S29PacketSoundEffect;
import net.minecraft.util.ChunkCoordinates;
import net.minecraft.util.MathHelper;
import net.minecraft.util.Vec3;
import net.minecraft.world.EnumDifficulty;
import net.minecraft.world.WorldServer;
import net.minecraft.world.WorldSavedData;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.event.world.WorldEvent;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

public final class WorldHaunting {
    private static final Logger LOG = LogManager.getLogger("HerobrineAI");
    private static final String DATA = "HerobrineAIHaunting";
    private static final int DAY_TICKS = 24000;
    private static final String EVENT_MOB = "HerobrineAIHauntMob";
    private static final String[] SOUNDS = {
        "mob.ghast.scream", "mob.wither.death", "mob.wither.hurt", "mob.bat.hurt",
        "game.player.hurt", "random.door_open", "random.door_close", "ambient.cave.cave"
    };

    private enum Event { APPARITION, SOUNDS, TORCH, WOLF, BATS, REDSTONE, TREE, JUMPSCARE }

    public static final class Settings extends WorldSavedData {
        boolean enabled;
        boolean natural = true;
        long nextTick = -1;
        int minSeconds = 45;
        int maxSeconds = 120;

        public Settings(String name) { super(name); }

        @Override public void readFromNBT(NBTTagCompound nbt) {
            enabled = nbt.getBoolean("Enabled");
            if (nbt.hasKey("MinSeconds")) minSeconds = MathHelper.clamp_int(nbt.getInteger("MinSeconds"), 5, 7200);
            if (nbt.hasKey("MaxSeconds")) maxSeconds = MathHelper.clamp_int(nbt.getInteger("MaxSeconds"), minSeconds, 7200);
            natural = nbt.hasKey("Natural") ? nbt.getBoolean("Natural") : minSeconds == 45 && maxSeconds == 120;
            if (nbt.hasKey("NextTick")) nextTick = nbt.getLong("NextTick");
        }

        @Override public void writeToNBT(NBTTagCompound nbt) {
            nbt.setBoolean("Enabled", enabled);
            nbt.setBoolean("Natural", natural);
            nbt.setLong("NextTick", nextTick);
            nbt.setInteger("MinSeconds", minSeconds);
            nbt.setInteger("MaxSeconds", maxSeconds);
        }
    }

    private static final class State {
        final Settings settings;
        long retryTick;
        Encounter encounter;
        AltarRitual ritual;

        State(Settings settings) { this.settings = settings; }

        void cancel() {
            if (encounter != null) encounter.dismiss();
            encounter = null;
            if (ritual != null) ritual.dismiss();
            ritual = null;
            retryTick = 0;
        }
    }

    private final Map<WorldServer, State> worlds = new IdentityHashMap<>();

    private State state(WorldServer world) {
        State existing = worlds.get(world);
        if (existing != null) return existing;
        Settings settings = (Settings) world.perWorldStorage.loadData(Settings.class, DATA);
        if (settings == null) {
            settings = new Settings(DATA);
            world.perWorldStorage.setData(DATA, settings);
        }
        State state = new State(settings);
        worlds.put(world, state);
        return state;
    }

    String status(WorldServer world) {
        Settings settings = state(world).settings;
        if (!settings.enabled) return "off";
        return settings.natural ? "natural" : settings.minSeconds + "–" + settings.maxSeconds + " s";
    }

    void command(ICommandSender sender, String[] args) {
        if (!(sender.getEntityWorld() instanceof WorldServer)) throw new CommandException("Haunting requires a server world.");
        State state = state((WorldServer) sender.getEntityWorld());
        String action = args.length == 1 ? "status" : args[1].toLowerCase(java.util.Locale.ROOT);
        Settings settings = state.settings;
        if (action.equals("cue")) {
            cue((WorldServer) sender.getEntityWorld(), state, sender, args);
            return;
        }
        if (action.equals("on") && (args.length == 2 || args.length == 4)) {
            boolean natural = args.length == 2;
            int min = natural ? settings.minSeconds : DirectorCommand.integer(args[2], 5, 7200);
            int max = natural ? settings.maxSeconds : DirectorCommand.integer(args[3], min, 7200);
            if (!settings.enabled || settings.natural != natural || settings.minSeconds != min || settings.maxSeconds != max) {
                state.cancel();
                settings.enabled = true;
                settings.natural = natural;
                settings.minSeconds = min;
                settings.maxSeconds = max;
                schedule((WorldServer) sender.getEntityWorld(), settings, sender.getEntityWorld().getTotalWorldTime(), false);
            }
        } else if (action.equals("off") && args.length == 2) {
            state.cancel();
            settings.enabled = false;
            settings.nextTick = -1;
            settings.markDirty();
        } else if (!action.equals("status") || args.length > 2) {
            throw new WrongUsageException("/hb haunting on [minSeconds maxSeconds] | off | status");
        }
        String interval = settings.natural ? "natural timing"
                : settings.minSeconds + "–" + settings.maxSeconds + " seconds between rolls";
        DirectorCommand.send(sender, "Haunting " + (settings.enabled ? "ON" : "OFF")
                + " in dimension " + sender.getEntityWorld().provider.dimensionId + " (" + interval + ").");
    }

    private static void cue(WorldServer world, State state, ICommandSender sender, String[] args) {
        if (args.length < 3 || args.length > 4) {
            throw new WrongUsageException("/hb haunting cue <redstone|tree|jumpscare> [player]");
        }
        EntityPlayerMP player = requirePlayer(world, sender, args.length == 4 ? args[3] : null);
        boolean performed;
        switch (args[2].toLowerCase(java.util.Locale.ROOT)) {
            case "redstone": performed = HauntingTerrain.placeRedstone(world, player); break;
            case "tree": performed = HauntingTerrain.bareTree(world, player); break;
            case "jumpscare":
                performed = startJumpscare(world, state, player, null);
                break;
            default: throw new WrongUsageException("/hb haunting cue <redstone|tree|jumpscare> [player]");
        }
        if (!performed) throw new CommandException("No suitable location nearby for " + args[2] + ".");
        DirectorCommand.send(sender, "Haunting cue " + args[2] + " — " + player.getCommandSenderName());
    }

    void actorJumpscare(WorldServer world, ICommandSender sender, Actor actor, String target) {
        if (actor.ephemeral) throw new CommandException("Select a regular NPC for a jumpscare.");
        EntityPlayerMP player = requirePlayer(world, sender, target);
        if (!startJumpscare(world, state(world), player, actor)) {
            throw new CommandException("No suitable location nearby for jumpscare.");
        }
        DirectorCommand.send(sender, "Jumpscare " + actor.title + " — " + player.getCommandSenderName());
    }

    private static EntityPlayerMP requirePlayer(WorldServer world, ICommandSender sender, String target) {
        Object candidate = target == null ? sender : world.getPlayerEntityByName(target);
        if (!(candidate instanceof EntityPlayerMP) || candidate instanceof FakePlayer
                || !((EntityPlayerMP) candidate).isEntityAlive()) {
            throw new CommandException("Choose a living player in this dimension.");
        }
        return (EntityPlayerMP) candidate;
    }

    private static boolean startJumpscare(WorldServer world, State state, EntityPlayerMP player, Actor actor) {
        if (state.encounter != null || state.ritual != null) {
            throw new CommandException("Wait for the current encounter to finish.");
        }
        Encounter encounter = new Encounter(player, Event.JUMPSCARE, world.getTotalWorldTime(), actor);
        if (!encounter.tick(world, world.getTotalWorldTime())) return false;
        state.encounter = encounter;
        return true;
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public void lightAltar(PlayerInteractEvent event) {
        if (event.action != PlayerInteractEvent.Action.RIGHT_CLICK_BLOCK || event.face != 1
                || event.useItem == cpw.mods.fml.common.eventhandler.Event.Result.DENY
                || !(event.world instanceof WorldServer) || event.world.provider.hasNoSky
                || !(event.entityPlayer instanceof EntityPlayerMP) || event.entityPlayer instanceof FakePlayer) return;
        EntityPlayerMP player = (EntityPlayerMP) event.entityPlayer;
        ItemStack held = player.getHeldItem();
        if (held == null || held.getItem() != Items.flint_and_steel
                || !isAltar(event.world, event.x, event.y, event.z)
                || !event.world.isAirBlock(event.x, event.y + 1, event.z)) return;
        State state = state((WorldServer) event.world);
        if (!state.settings.enabled && state.ritual == null) {
            state.ritual = new AltarRitual(player, event.x, event.y, event.z);
        }
    }

    private static boolean isAltar(net.minecraft.world.World world, int x, int y, int z) {
        if (y < 1 || y + 1 >= world.getActualHeight() || world.getBlock(x, y, z) != Blocks.netherrack) return false;
        for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++) {
            if (!world.blockExists(x + dx, y, z + dz)
                    || world.getBlock(x + dx, y - 1, z + dz) != Blocks.gold_block) return false;
            if (dx != 0 && dz != 0 && (world.getBlock(x + dx, y, z + dz) != Blocks.redstone_torch
                    || world.getBlockMetadata(x + dx, y, z + dz) != 5)) return false;
        }
        return true;
    }

    private static final class AltarRitual {
        private static final int[] STORM_FLASHES = {48, 62, 76, 90};
        private final EntityPlayerMP player;
        private final int x, y, z;
        private long started = -1;
        private int flash;
        private boolean storm, appeared;
        private Actor apparition;

        AltarRitual(EntityPlayerMP player, int x, int y, int z) {
            this.player = player;
            this.x = x;
            this.y = y;
            this.z = z;
        }

        boolean tick(WorldServer world, State state, long now) {
            if (started < 0) {
                // The interact event precedes vanilla ignition. Confirm the fire after the action.
                if (!world.blockExists(x, y + 1, z) || world.getBlock(x, y + 1, z) != Blocks.fire
                        || !isAltar(world, x, y, z)) return false;
                started = now;
                Packets.lightningFlash(world, x + 0.5, y + 1, z + 0.5);
                LOG.info("Herobrine altar lit by {} in dimension {}", player.getCommandSenderName(), world.provider.dimensionId);
            }
            long elapsed = now - started;
            if (!storm && elapsed >= 38) {
                storm = true;
                world.getWorldInfo().setRaining(true);
                world.getWorldInfo().setThundering(true);
                world.getWorldInfo().setRainTime(1200);
                world.getWorldInfo().setThunderTime(1200);
            }
            if (flash < STORM_FLASHES.length && elapsed >= STORM_FLASHES[flash]) {
                double angle = world.rand.nextDouble() * 2 * Math.PI;
                int distance = 6 + world.rand.nextInt(7);
                int sx = MathHelper.floor_double(x + Math.cos(angle) * distance);
                int sz = MathHelper.floor_double(z + Math.sin(angle) * distance);
                if (world.blockExists(sx, y, sz)) {
                    Packets.lightningFlash(world, sx + 0.5, world.getTopSolidOrLiquidBlock(sx, sz), sz + 0.5);
                }
                flash++;
            }
            if (!appeared && elapsed >= 106) {
                appeared = true;
                if (player.worldObj == world && player.isEntityAlive() && world.playerEntities.contains(player)) {
                    apparition = altarApparition(world, player);
                    if (apparition != null) ghast(player, apparition);
                }
            }
            if (elapsed < 126) return true;
            dismiss();
            state.settings.enabled = true;
            state.settings.natural = true;
            schedule(world, state.settings, now, true);
            LOG.info("Herobrine altar activated natural haunting in dimension {}", world.provider.dimensionId);
            return false;
        }

        void dismiss() {
            if (apparition == null || apparition.isDead) return;
            WorldServer world = (WorldServer) apparition.worldObj;
            for (int line = 0; line < 5; line++) {
                world.func_147487_a("largesmoke", apparition.posX, apparition.posY + line * 0.45,
                        apparition.posZ, 5, 0.12, 0.18, 0.12, 0.025);
            }
            apparition.setDead();
            apparition = null;
        }
    }

    @SubscribeEvent public void onUnload(WorldEvent.Unload event) {
        if (event.world.isRemote) return;
        State previous = worlds.remove(event.world);
        if (previous != null) previous.cancel();
    }

    void clear() {
        for (State state : worlds.values()) state.cancel();
        worlds.clear();
    }

    @SubscribeEvent public void tick(TickEvent.WorldTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !(event.world instanceof WorldServer)) return;
        WorldServer world = (WorldServer) event.world;
        State state = state(world);
        long now = world.getTotalWorldTime();
        if (state.ritual != null) {
            if (!state.ritual.tick(world, state, now)) state.ritual = null;
            return;
        }
        if (state.encounter != null && !state.encounter.tick(world, now)) state.encounter = null;
        if (!state.settings.enabled) return;
        if (state.settings.nextTick < 0) schedule(world, state.settings, now, false);
        if (now < state.settings.nextTick || now < state.retryTick || state.encounter != null) return;
        EntityPlayerMP target = target(world);
        if (target == null) {
            state.retryTick = now + 100;
            return;
        }
        schedule(world, state.settings, now, true);
        // Custom intervals retain the original plugin's 63% roll.
        if (!state.settings.natural && world.rand.nextInt(100) >= 63) return;
        List<Event> events = new ArrayList<>();
        events.add(Event.APPARITION);
        events.add(Event.SOUNDS);
        Fileset.Config config = Fileset.config();
        if (config.hauntTorches) events.add(Event.TORCH);
        if (config.hauntWolves && allowsAnimals(world) && world.difficultySetting != EnumDifficulty.PEACEFUL) events.add(Event.WOLF);
        if (config.hauntBats && allowsAnimals(world)) events.add(Event.BATS);
        if (config.hauntRedstone) events.add(Event.REDSTONE);
        if (config.hauntLeaflessTrees) events.add(Event.TREE);
        if (config.hauntJumpscares) events.add(Event.JUMPSCARE);
        state.encounter = new Encounter(target, events.get(world.rand.nextInt(events.size())), now);
    }

    private static void schedule(WorldServer world, Settings settings, long now, boolean afterEncounter) {
        Random random = world.rand;
        long delay = settings.natural ? naturalDelay(random, afterEncounter)
                : 20L * (settings.minSeconds + random.nextInt(settings.maxSeconds - settings.minSeconds + 1));
        settings.nextTick = now + delay;
        settings.markDirty();
    }

    static int naturalDelay(Random random, boolean afterEncounter) {
        int roll = random.nextInt(100);
        if (afterEncounter && roll < 20) return 400 + random.nextInt(801);
        if (roll >= 70) return DAY_TICKS + random.nextInt(DAY_TICKS + 1);
        return 6000 + random.nextInt(15601);
    }

    private static EntityPlayerMP target(WorldServer world) {
        List<EntityPlayerMP> players = new ArrayList<>();
        for (Object candidate : world.playerEntities) {
            if (candidate instanceof EntityPlayerMP && !(candidate instanceof FakePlayer)
                    && ((EntityPlayerMP) candidate).isEntityAlive()) players.add((EntityPlayerMP) candidate);
        }
        return players.isEmpty() ? null : players.get(world.rand.nextInt(players.size()));
    }

    private static final class Encounter {
        final EntityPlayerMP player;
        final Event event;
        final Actor template;
        long nextBeat;
        int beat, wolves, bats;
        Actor apparition;

        Encounter(EntityPlayerMP player, Event event, long now) {
            this(player, event, now, null);
        }

        Encounter(EntityPlayerMP player, Event event, long now, Actor template) {
            this.player = player;
            this.event = event;
            this.template = template;
            nextBeat = now;
            LOG.debug("Starting {} encounter near {}", event, player.getCommandSenderName());
        }

        boolean tick(WorldServer world, long now) {
            if (!player.isEntityAlive() || player.worldObj != world
                    || !world.playerEntities.contains(player)) {
                dismiss();
                return false;
            }
            if (apparition != null && (apparition.isDead
                    || (event != Event.JUMPSCARE && apparition.getDistanceSqToEntity(player) < 25))) dismiss();
            if (now < nextBeat) return true;
            switch (event) {
                case APPARITION:
                    if (beat % 2 == 0) {
                        apparition = show(world, player);
                    } else dismiss();
                    sound(world, player);
                    faunaRoll(world);
                    if (beat == 0 && Fileset.config().hauntLightning && world.rand.nextInt(100) < 24) lightning(world, player);
                    break;
                case SOUNDS: sound(world, player); break;
                case TORCH:
                    if (Fileset.config().hauntTorches && HauntingTerrain.breakTorch(world, player)) sound(world, player);
                    return false;
                case WOLF:
                    if (Fileset.config().hauntWolves && wolf(world, player)) sound(world, player);
                    return false;
                case BATS:
                    if (Fileset.config().hauntBats && bat(world, player)) sound(world, player);
                    return false;
                case REDSTONE:
                    HauntingTerrain.placeRedstone(world, player);
                    return false;
                case TREE:
                    HauntingTerrain.bareTree(world, player);
                    return false;
                case JUMPSCARE:
                    if (beat++ != 0) {
                        dismiss();
                        return false;
                    }
                    apparition = jumpscare(world, player, template);
                    if (apparition == null) return false;
                    ghast(player, apparition);
                    nextBeat = now + 22;
                    return true;
                default: return false;
            }
            nextBeat = now + (event == Event.APPARITION ? 35 : 30);
            if (++beat < 6) return true;
            dismiss();
            return false;
        }

        private void faunaRoll(WorldServer world) {
            int roll = world.rand.nextInt(100);
            if (roll >= 70 && roll < 80 && bats < 2 && Fileset.config().hauntBats && bat(world, player)) bats++;
            if (roll >= 80 && roll < 90 && wolves < 1 && Fileset.config().hauntWolves && wolf(world, player)) wolves++;
        }

        void dismiss() {
            if (apparition == null) return;
            if (!apparition.isDead) {
                apparition.burst();
                apparition.setDead();
            }
            apparition = null;
        }
    }

    private static void sound(WorldServer world, EntityPlayerMP player) {
        String sound = SOUNDS[world.rand.nextInt(SOUNDS.length)];
        player.playerNetServerHandler.sendPacket(new S29PacketSoundEffect(
                sound, player.posX, player.posY, player.posZ, 0.75F, 0.75F));
    }

    private static Actor show(WorldServer world, EntityPlayerMP player) {
        ChunkCoordinates position = nearbyGround(world, player, 7, 16);
        return position == null ? null : showAt(world, player,
                position.posX + 0.5, position.posY, position.posZ + 0.5, false, null);
    }

    private static void ghast(EntityPlayerMP player, Actor apparition) {
        player.playerNetServerHandler.sendPacket(new S29PacketSoundEffect(
                "mob.ghast.scream", apparition.posX, apparition.posY, apparition.posZ, 0.9F, 0.85F));
    }

    private static Actor altarApparition(WorldServer world, EntityPlayerMP player) {
        double yaw = Math.toRadians(player.rotationYaw);
        double feet = player.boundingBox.minY;
        double eyeY = feet + player.getEyeHeight();
        Vec3 eyes = Vec3.createVectorHelper(player.posX, eyeY, player.posZ);
        int blockY = MathHelper.floor_double(feet);
        if (blockY < 1 || feet + 2 >= world.getActualHeight()) return null;

        for (double distance : new double[] {3, 2.5, 2, 1.5, 3.5, 4, 4.5}) {
            double x = player.posX - Math.sin(yaw) * distance;
            double z = player.posZ + Math.cos(yaw) * distance;
            if (!world.blockExists(MathHelper.floor_double(x), blockY, MathHelper.floor_double(z))
                    || world.rayTraceBlocks(eyes, Vec3.createVectorHelper(x, eyeY, z)) != null) continue;
            Actor actor = showAt(world, player, x, feet, z, true, null);
            if (actor != null) return actor;
        }
        return null;
    }

    private static Actor jumpscare(WorldServer world, EntityPlayerMP player, Actor template) {
        Vec3 look = player.getLookVec();
        return look == null ? null : jumpscare(world, player, template, look);
    }

    private static Actor jumpscare(WorldServer world, EntityPlayerMP player, Actor template, Vec3 look) {
        Vec3 eyes = Vec3.createVectorHelper(player.posX, player.posY + player.getEyeHeight(), player.posZ);
        for (double distance : new double[] {2.2, 2.8, 3.4}) {
            Vec3 face = eyes.addVector(look.xCoord * distance, look.yCoord * distance, look.zCoord * distance);
            double y = face.yCoord - 1.6 * (template == null ? 1 : template.actorScale());
            if (y < 1 || y + 2 >= world.getActualHeight() || !world.blockExists(
                    MathHelper.floor_double(face.xCoord), MathHelper.floor_double(y), MathHelper.floor_double(face.zCoord))) continue;
            if (world.rayTraceBlocks(eyes, face) != null) continue;
            Actor actor = showAt(world, player, face.xCoord, y, face.zCoord, true, template);
            if (actor != null) return actor;
        }
        return null;
    }

    private static Actor showAt(WorldServer world, EntityPlayerMP player, double x, double y, double z, boolean close, Actor template) {
        Actor actor = template == null ? new Actor(world) : template.appearanceDouble();
        if (template == null) {
            try {
                actor.applyProfile("herobrine", Fileset.profile("herobrine"));
                actor.prepareSpawn(false);
            } catch (IOException | RuntimeException error) {
                LOG.warn("Cannot load Herobrine's apparition profile.", error);
                return null;
            }
        }
        actor.ephemeral = true;
        actor.stop();
        actor.frozen = true;
        actor.syncMotion();
        actor.invulnerable = true;
        actor.look = player.getCommandSenderName();
        float yaw = (float) Math.toDegrees(Math.atan2(player.posZ - z, player.posX - x)) - 90;
        actor.setLocationAndAngles(x, y, z, yaw, 0);
        if (close && (!world.getCollidingBoundingBoxes(actor, actor.boundingBox).isEmpty()
                || !world.checkNoEntityCollision(actor.boundingBox, actor))) return null;
        actor.rotationYawHead = actor.renderYawOffset = yaw;
        if (!world.spawnEntityInWorld(actor)) return null;
        actor.burst();
        return actor;
    }

    private static boolean allowsAnimals(WorldServer world) {
        return world.getGameRules().getGameRuleBooleanValue("doMobSpawning");
    }

    private static boolean wolf(WorldServer world, EntityPlayerMP player) {
        if (!allowsAnimals(world) || world.difficultySetting == EnumDifficulty.PEACEFUL
                || nearbyMobs(world, player, EntityWolf.class) >= 1) return false;
        ChunkCoordinates position = nearbyGround(world, player, 5, 9);
        if (position == null) return false;
        EntityWolf wolf = new EntityWolf(world);
        wolf.setAngry(true);
        wolf.setAttackTarget(player);
        return spawnMob(world, wolf, position, 0);
    }

    private static boolean bat(WorldServer world, EntityPlayerMP player) {
        if (!allowsAnimals(world) || nearbyMobs(world, player, EntityBat.class) >= 2) return false;
        ChunkCoordinates position = nearbyGround(world, player, 3, 7);
        return position != null && spawnMob(world, new EntityBat(world), position, 0.8);
    }

    private static int nearbyMobs(WorldServer world, EntityPlayerMP player, Class<? extends EntityLiving> kind) {
        int count = 0;
        for (Object entity : world.getEntitiesWithinAABB(kind, player.boundingBox.expand(32, 16, 32))) {
            if (((EntityLiving) entity).getEntityData().getBoolean(EVENT_MOB)) count++;
        }
        return count;
    }

    private static boolean spawnMob(WorldServer world, EntityLiving animal, ChunkCoordinates position, double lift) {
        animal.getEntityData().setBoolean(EVENT_MOB, true);
        animal.setPosition(position.posX + 0.5, position.posY + lift, position.posZ + 0.5);
        return world.spawnEntityInWorld(animal);
    }

    private static void lightning(WorldServer world, EntityPlayerMP player) {
        ChunkCoordinates position = nearbyGround(world, player, 18, 30);
        if (position != null) world.addWeatherEffect(new EntityLightningBolt(
                world, position.posX + 0.5, position.posY, position.posZ + 0.5));
    }

    static ChunkCoordinates nearbyGround(WorldServer world, EntityPlayerMP player, int min, int max) {
        int baseY = MathHelper.floor_double(player.posY);
        for (int attempt = 0; attempt < 18; attempt++) {
            double angle = world.rand.nextDouble() * 2 * Math.PI;
            int distance = min + world.rand.nextInt(max - min + 1);
            int x = MathHelper.floor_double(player.posX + Math.cos(angle) * distance);
            int z = MathHelper.floor_double(player.posZ + Math.sin(angle) * distance);
            for (int y = baseY + 4; y >= baseY - 5; y--) {
                if (y < 1 || y + 1 >= world.getActualHeight() || !world.blockExists(x, y, z)) continue;
                if (world.getBlock(x, y - 1, z).getMaterial().blocksMovement()
                        && world.isAirBlock(x, y, z) && world.isAirBlock(x, y + 1, z)) {
                    return new ChunkCoordinates(x, y, z);
                }
            }
        }
        return null;
    }
}
