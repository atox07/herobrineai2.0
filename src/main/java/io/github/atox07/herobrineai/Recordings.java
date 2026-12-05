package io.github.atox07.herobrineai;

import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.TickEvent;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.command.CommandException;
import net.minecraft.command.ICommandSender;
import net.minecraft.command.WrongUsageException;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.CompressedStreamTools;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.util.MathHelper;
import net.minecraft.world.WorldServer;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

public final class Recordings {
    static final String DIRECTORY = "recordings";
    static final String SUFFIX = ".nbt";
    private static final int MAX_FRAMES = 6000;
    private static final int MAX_SESSIONS = 8;
    private static final Logger LOG = LogManager.getLogger("HerobrineAI");
    private final Map<UUID, Capture> captures = new HashMap<>();
    private final Map<Actor, Playback> playbacks = new HashMap<>();

    private static final class Frame {
        final double x, y, z;
        final float yaw, pitch;
        final int pose;
        final ItemStack hand;

        Frame(EntityPlayerMP player, Frame previous) {
            x = player.posX;
            y = player.boundingBox.minY;
            z = player.posZ;
            yaw = player.rotationYaw;
            pitch = player.rotationPitch;
            pose = (player.isSneaking() ? 1 : 0) | (player.isSprinting() ? 2 : 0)
                    | (player.isUsingItem() ? 4 : 0) | (player.isSwingInProgress && player.swingProgressInt <= 1 ? 8 : 0);
            ItemStack held = player.getHeldItem();
            hand = previous != null && ItemStack.areItemStacksEqual(previous.hand, held)
                    ? previous.hand : held == null ? null : held.copy();
        }

        Frame(NBTTagCompound tag, Frame previous) throws IOException {
            x = tag.getDouble("X");
            y = tag.getDouble("Y");
            z = tag.getDouble("Z");
            yaw = tag.getFloat("Yaw");
            pitch = tag.getFloat("Pitch");
            pose = tag.getByte("Pose");
            hand = tag.hasKey("Hand", 10) ? ItemStack.loadItemStackFromNBT(tag.getCompoundTag("Hand"))
                    : tag.getBoolean("EmptyHand") || previous == null ? null : previous.hand;
            if (!Double.isFinite(x) || !Double.isFinite(y) || !Double.isFinite(z) || !Float.isFinite(yaw)
                    || !Float.isFinite(pitch) || Math.abs(x) > 29999984 || Math.abs(z) > 29999984 || y < -256 || y > 4096) {
                throw new IOException("Invalid recording position.");
            }
        }

        NBTTagCompound save(Frame previous) {
            NBTTagCompound tag = new NBTTagCompound();
            tag.setDouble("X", x);
            tag.setDouble("Y", y);
            tag.setDouble("Z", z);
            tag.setFloat("Yaw", yaw);
            tag.setFloat("Pitch", pitch);
            tag.setByte("Pose", (byte) pose);
            if (previous == null || hand != previous.hand) {
                if (hand == null) tag.setBoolean("EmptyHand", true);
                else tag.setTag("Hand", hand.writeToNBT(new NBTTagCompound()));
            }
            return tag;
        }

        void apply(Actor actor, Frame previous) {
            actor.setPositionAndRotation(x, y, z, yaw, pitch);
            actor.rotationYawHead = actor.renderYawOffset = yaw;
            actor.sneak((pose & 1) != 0);
            actor.run((pose & 2) != 0);
            actor.use((pose & 4) != 0);
            if ((pose & 8) != 0) actor.swingItem();
            if (previous == null || hand != previous.hand) actor.setCurrentItemOrArmor(0, hand == null ? null : hand.copy());
        }
    }

    private static final class Capture {
        final String id;
        final EntityPlayerMP player;
        final Actor avatar;
        final List<Frame> frames = new ArrayList<>();

        Capture(String id, EntityPlayerMP player, Actor avatar) {
            this.id = id;
            this.player = player;
            this.avatar = avatar;
        }

        void sample() {
            Frame previous = frames.isEmpty() ? null : frames.get(frames.size() - 1);
            Frame frame = new Frame(player, previous);
            frames.add(frame);
            frame.apply(avatar, previous);
        }

        void save() throws IOException {
            Path target = Fileset.file(DIRECTORY, id, SUFFIX);
            NBTTagCompound root = new NBTTagCompound();
            root.setInteger("Version", 1);
            root.setInteger("Dimension", avatar.worldObj.provider.dimensionId);
            NBTTagList list = new NBTTagList();
            Frame previous = null;
            for (Frame frame : frames) {
                list.appendTag(frame.save(previous));
                previous = frame;
            }
            root.setTag("Frames", list);
            Path temporary = Files.createTempFile(target.getParent(), "take-", ".tmp");
            try {
                try (OutputStream stream = Files.newOutputStream(temporary)) {
                    CompressedStreamTools.writeCompressed(root, stream);
                }
                Files.move(temporary, target);
            } finally {
                Files.deleteIfExists(temporary);
            }
        }
    }

    private static final class Playback {
        final ICommandSender director;
        final Actor actor;
        final List<Frame> frames;
        final boolean wasSneaking, wasRunning, wasUsing;
        final ItemStack held;
        int next;

        Playback(ICommandSender director, Actor actor, List<Frame> frames) {
            this.director = director;
            this.actor = actor;
            this.frames = frames;
            wasSneaking = actor.isSneaking();
            wasRunning = actor.isSprinting();
            wasUsing = actor.usingItem();
            held = actor.getHeldItem();
            actor.stop();
            actor.replaying = true;
            actor.replayOriginalHand = held;
            actor.syncMotion();
        }

        void release() {
            actor.replaying = false;
            actor.replayOriginalHand = null;
            actor.sneak(wasSneaking);
            actor.run(wasRunning);
            actor.use(wasUsing);
            actor.setCurrentItemOrArmor(0, held);
            actor.syncMotion();
        }

        boolean advance(WorldServer world) {
            if (!actor.isEntityAlive() || !actor.addedToChunk || next == frames.size()) return false;
            Frame frame = frames.get(next);
            if (!world.blockExists(MathHelper.floor_double(frame.x), MathHelper.floor_double(frame.y), MathHelper.floor_double(frame.z))) {
                DirectorCommand.send(director, "Recording stopped: its path left the loaded chunks.");
                return false;
            }
            frame.apply(actor, next == 0 ? null : frames.get(next - 1));
            next++;
            return true;
        }
    }

    String active(EntityPlayerMP player) {
        Capture capture = captures.get(player.getUniqueID());
        return capture == null ? "" : capture.id;
    }

    void command(ICommandSender sender, String[] args) throws IOException {
        String verb = args.length >= 2 ? args[1] : "list";
        switch (verb) {
            case "list":
                DirectorCommand.send(sender, "Recordings: " + String.join(", ", Fileset.names(DIRECTORY, SUFFIX)));
                return;
            case "start":
                if (args.length != 4) throw usage();
                if (!(sender instanceof EntityPlayerMP)) throw new CommandException("Recording requires a player.");
                start((EntityPlayerMP) sender, actor(sender, args[2]), args[3]);
                return;
            case "save":
            case "discard":
                if (args.length != 2 || !(sender instanceof EntityPlayerMP)) throw usage();
                EntityPlayerMP player = (EntityPlayerMP) sender;
                Capture capture = captures.get(player.getUniqueID());
                if (capture == null) throw new CommandException("You have no active recording.");
                if ("save".equals(verb)) capture.save();
                capture.avatar.setDead();
                captures.remove(player.getUniqueID());
                DirectorCommand.send(sender, "Recording " + verb + " — " + capture.id + " (" + capture.frames.size() + " ticks)");
                return;
            case "play":
                if (args.length != 4) throw usage();
                play(sender, actor(sender, args[2]), args[3]);
                return;
            case "stop":
                if (args.length != 3) throw usage();
                if (!stop(actor(sender, args[2]))) throw new CommandException("That actor is not playing a recording.");
                DirectorCommand.send(sender, "Playback stopped.");
                return;
            default:
                throw usage();
        }
    }

    private static WrongUsageException usage() {
        return new WrongUsageException("/hb record start|play <actor> <take> | save | discard | stop <actor> | list");
    }

    private static Actor actor(ICommandSender sender, String id) {
        Actor actor = DirectorCommand.findActor(sender.getEntityWorld(), id);
        if (actor == null || actor.ephemeral) throw new CommandException("Choose a loaded actor.");
        return actor;
    }

    private void start(EntityPlayerMP player, Actor source, String id) {
        Path path = Fileset.file(DIRECTORY, id, SUFFIX);
        if (Files.exists(path)) throw new CommandException("A recording with that name already exists.");
        if (captures.containsKey(player.getUniqueID())) throw new CommandException("Save or discard your current recording first.");
        if (captures.size() >= MAX_SESSIONS) throw new CommandException("Too many active recordings.");
        for (Capture other : captures.values()) {
            if (other.id.equalsIgnoreCase(id)) throw new CommandException("That recording name is already in use.");
        }
        Actor avatar = source.recordingDouble(player.getEntityId());
        Capture capture = new Capture(id, player, avatar);
        capture.sample();
        if (!player.worldObj.spawnEntityInWorld(avatar)) throw new CommandException("Unable to spawn the recording double.");
        captures.put(player.getUniqueID(), capture);
        DirectorCommand.send(player, "Recording started — " + id + ". F7 to save or discard.");
    }

    private void play(ICommandSender sender, Actor actor, String id) throws IOException {
        Path path = Fileset.file(DIRECTORY, id, SUFFIX);
        if (!Files.isRegularFile(path)) throw new CommandException("No recording named " + id + ".");
        if (Files.size(path) > 32L * 1024 * 1024) throw new IOException("Recording is too large.");
        NBTTagCompound root;
        try (InputStream stream = Files.newInputStream(path)) {
            root = CompressedStreamTools.readCompressed(stream);
        }
        if (root.getInteger("Version") != 1 || root.getInteger("Dimension") != actor.worldObj.provider.dimensionId) {
            throw new CommandException("Play the recording in its original dimension.");
        }
        NBTTagList list = root.getTagList("Frames", 10);
        if (list.tagCount() < 1 || list.tagCount() > MAX_FRAMES) throw new IOException("Invalid recording length.");
        List<Frame> frames = new ArrayList<>(list.tagCount());
        Frame previous = null;
        for (int i = 0; i < list.tagCount(); i++) {
            previous = new Frame(list.getCompoundTagAt(i), previous);
            frames.add(previous);
        }
        if (playbacks.size() >= MAX_SESSIONS && !playbacks.containsKey(actor)) throw new CommandException("Too many active playbacks.");
        Frame first = frames.get(0);
        if (!actor.worldObj.blockExists(MathHelper.floor_double(first.x), MathHelper.floor_double(first.y), MathHelper.floor_double(first.z))) {
            throw new CommandException("The recording start must be in a loaded chunk.");
        }
        stop(actor);
        actor.visibility(true);
        playbacks.put(actor, new Playback(sender, actor, frames));
        DirectorCommand.send(sender, "Playback started — " + id);
    }

    boolean stop(Actor actor) {
        Playback playback = playbacks.remove(actor);
        if (playback == null) return false;
        playback.release();
        return true;
    }

    @SubscribeEvent public void tick(TickEvent.WorldTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !(event.world instanceof WorldServer)) return;
        WorldServer world = (WorldServer) event.world;
        Iterator<Capture> recording = captures.values().iterator();
        while (recording.hasNext()) {
            Capture capture = recording.next();
            if (capture.avatar.worldObj != world) continue;
            if (capture.frames.size() < MAX_FRAMES && capture.player.isEntityAlive() && capture.player.worldObj == world
                    && world.playerEntities.contains(capture.player) && capture.avatar.isEntityAlive()) {
                capture.sample();
            } else {
                saveAutomatically(capture);
                recording.remove();
            }
        }
        Iterator<Playback> playing = playbacks.values().iterator();
        while (playing.hasNext()) {
            Playback playback = playing.next();
            if (playback.actor.worldObj == world && !playback.advance(world)) {
                playback.release();
                playing.remove();
            }
        }
    }

    private static void saveAutomatically(Capture capture) {
        capture.avatar.setDead();
        try {
            capture.save();
            DirectorCommand.send(capture.player, "Recording saved — " + capture.id);
        } catch (IOException error) {
            LOG.warn("Cannot save recording " + capture.id, error);
            DirectorCommand.send(capture.player, "Could not save recording — " + capture.id);
        }
    }

    void close() {
        for (Capture capture : captures.values()) saveAutomatically(capture);
        captures.clear();
        for (Playback playback : playbacks.values()) playback.release();
        playbacks.clear();
    }
}
