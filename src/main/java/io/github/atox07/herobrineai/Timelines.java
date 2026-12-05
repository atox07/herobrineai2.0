package io.github.atox07.herobrineai;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.TickEvent;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.command.CommandException;
import net.minecraft.command.ICommandSender;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.ChunkCoordinates;

public final class Timelines {
    private static final int MAX_STEPS = 256;
    private static final int MAX_TICK = 72000;
    private final Map<String, Playback> active = new HashMap<>();
    private final Map<String, Trigger> triggers = new HashMap<>();
    private boolean executing;

    private static class Owner {
        final UUID playerId;
        final String playerName;
        final int dimension;

        Owner(ICommandSender sender) {
            EntityPlayerMP player = sender instanceof EntityPlayerMP ? (EntityPlayerMP) sender : null;
            playerId = player == null ? null : player.getUniqueID();
            playerName = player == null ? "" : player.getCommandSenderName();
            dimension = sender.getEntityWorld().provider.dimensionId;
        }

        ICommandSender current() {
            MinecraftServer server = MinecraftServer.getServer();
            if (playerId == null) return server;
            EntityPlayerMP player = server.getConfigurationManager().func_152612_a(playerName);
            if (player == null || !playerId.equals(player.getUniqueID()) || player.dimension != dimension) return null;
            return player.canCommandSenderUseCommand(2, "hb") ? player : null;
        }
    }

    private static final class Playback extends Owner {
        final List<JsonObject> steps;
        final boolean scene;
        final boolean loop;
        int time, index;
        boolean paused;

        Playback(ICommandSender sender, List<JsonObject> steps, boolean scene, boolean loop) {
            super(sender);
            this.steps = steps;
            this.scene = scene;
            this.loop = loop;
        }
    }

    private static final class Trigger extends Owner {
        final boolean scene = true;
        final String id;
        final double x, y, z, radiusSquared;
        boolean inside;

        Trigger(ICommandSender sender, String id, double x, double y, double z, double radius) {
            super(sender);
            this.id = id;
            this.x = x;
            this.y = y;
            this.z = z;
            radiusSquared = radius * radius;
        }
    }

    void clear() {
        active.clear();
        triggers.clear();
    }

    void cancel(ICommandSender sender) {
        Owner owner = new Owner(sender);
        active.keySet().removeIf(key -> key.startsWith(prefix(owner)));
        triggers.keySet().removeIf(key -> key.startsWith(prefix(owner)));
    }

    private static String prefix(Owner owner) { return owner.playerId + ":" + owner.dimension + ":"; }
    private static String directory(boolean scene) { return scene ? "scenes" : "dialogues"; }

    void command(ICommandSender sender, String[] args, boolean scene) throws IOException {
        if (executing) throw new CommandException("A sequence cannot control another sequence.");
        String category = args[0];
        String folder = directory(scene);
        if (args.length == 1 || args[1].equals("list")) {
            DirectorCommand.send(sender, folder + ": " + Fileset.names(folder, ".json"));
            return;
        }
        DirectorCommand.need(args, 3, category + " <action> <id>");
        String operation = args[1], id = args[2];
        if (!Fileset.validId(id)) throw new CommandException("Invalid timeline ID.");
        String key = prefix(new Owner(sender)) + folder + ":" + id;
        switch (operation) {
            case "play":
            case "repeat":
                start(sender, scene, id, key, operation.equals("repeat"));
                break;
            case "pause":
            case "resume":
                Playback playback = active.get(key);
                if (playback == null) throw new CommandException("Sequence is idle: " + id);
                playback.paused = operation.equals("pause");
                break;
            case "stop":
                if (active.remove(key) == null) throw new CommandException("Sequence is idle: " + id);
                break;
            case "clear":
                JsonObject empty = new JsonObject();
                empty.add("events", new JsonArray());
                Fileset.writeTimeline(folder, id, empty);
                break;
            case "add":
                add(folder, id, args, scene);
                break;
            case "trigger":
                if (!scene || !(sender instanceof EntityPlayerMP)) throw new CommandException("A scene trigger requires an in-game director.");
                arm(sender, id, key, args);
                break;
            case "disarm":
                if (!scene || triggers.remove(key) == null) throw new CommandException("No armed trigger: " + id);
                break;
            default:
                throw new CommandException("Unknown timeline action: " + operation);
        }
        DirectorCommand.send(sender, category + " " + id + " — " + operation);
    }

    private void arm(ICommandSender sender, String id, String key, String[] args) throws IOException {
        if (!triggers.containsKey(key) && triggers.size() >= 32) throw new CommandException("Maximum 32 active triggers.");
        JsonObject scene = Fileset.readTimeline("scenes", id);
        if (scene == null) throw new CommandException("Unknown scene: " + id);
        double x, y, z, radius;
        if (args.length == 3 && scene.has("trigger")) {
            JsonObject trigger = scene.getAsJsonObject("trigger");
            x = DirectorCommand.number(required(trigger, "x"), -29999984, 29999984);
            y = DirectorCommand.number(required(trigger, "y"), -64, 320);
            z = DirectorCommand.number(required(trigger, "z"), -29999984, 29999984);
            radius = DirectorCommand.number(required(trigger, "radius"), 1, 128);
        } else {
            DirectorCommand.need(args, 7, "scene trigger <id> <x> <y> <z> <radius>");
            ChunkCoordinates at = sender.getPlayerCoordinates();
            x = DirectorCommand.coordinate(at.posX, args[3]);
            y = DirectorCommand.coordinate(at.posY, args[4]);
            z = DirectorCommand.coordinate(at.posZ, args[5]);
            radius = DirectorCommand.number(args[6], 1, 128);
        }
        triggers.put(key, new Trigger(sender, id, x, y, z, radius));
    }

    private static void add(String folder, String id, String[] args, boolean scene) throws IOException {
        DirectorCommand.need(args, scene ? 5 : 7, scene
                ? "scene add <id> <tick> <command>" : "dialogue add <id> <tick> <actor> <*|player> <message>");
        JsonObject timeline = Fileset.readTimeline(folder, id);
        if (timeline == null) timeline = new JsonObject();
        if (!timeline.has("events")) timeline.add("events", new JsonArray());
        JsonArray steps = timeline.getAsJsonArray("events");
        if (steps.size() >= MAX_STEPS) throw new CommandException("A sequence can contain up to " + MAX_STEPS + " events.");
        JsonObject step = new JsonObject();
        step.addProperty("tick", DirectorCommand.integer(args[3], 0, MAX_TICK));
        if (scene) {
            step.addProperty("command", DirectorCommand.tail(args, 4));
        } else {
            step.addProperty("actor", args[4]);
            step.addProperty("recipient", args[5]);
            step.addProperty("text", DirectorCommand.tail(args, 6));
        }
        validate(step, scene);
        steps.add(step);
        Fileset.writeTimeline(folder, id, timeline);
    }

    private static String required(JsonObject object, String field) {
        if (!object.has(field)) throw new CommandException("Missing timeline field: " + field);
        return object.get(field).getAsString();
    }

    private static int tick(JsonObject event) {
        return DirectorCommand.integer(required(event, "tick"), 0, MAX_TICK);
    }

    private static void validate(JsonObject event, boolean scene) {
        tick(event);
        if (scene) {
            String command = required(event, "command").trim();
            if (command.isEmpty() || command.length() > 512) throw new CommandException("Expected a command of 1–512 characters.");
        } else {
            String text = required(event, "text");
            if (text.isEmpty() || text.length() > 512) throw new CommandException("Expected a line of 1–512 characters.");
            required(event, "actor");
        }
    }

    private void start(ICommandSender sender, boolean scene, String id, String key, boolean loop) throws IOException {
        if (!active.containsKey(key) && active.size() >= 32) throw new CommandException("Maximum 32 running sequences.");
        JsonObject timeline = Fileset.readTimeline(directory(scene), id);
        if (timeline == null || !timeline.has("events")) throw new CommandException("Missing sequence: " + id);
        JsonArray events = timeline.getAsJsonArray("events");
        if (events.size() == 0 || events.size() > MAX_STEPS) throw new CommandException("Expected 1–256 events.");
        List<JsonObject> steps = new ArrayList<>();
        for (JsonElement element : events) {
            JsonObject event = element.getAsJsonObject();
            validate(event, scene);
            steps.add(event);
        }
        steps.sort(Comparator.comparingInt(Timelines::tick));
        active.put(key, new Playback(sender, steps, scene, loop));
    }

    @SubscribeEvent
    public void tick(TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        evaluateTriggers();
        int remaining = 32;
        for (String key : new ArrayList<>(active.keySet())) {
            Playback playback = active.get(key);
            if (playback == null) continue;
            ICommandSender sender = playback.current();
            if (sender == null) {
                active.remove(key);
                continue;
            }
            if (playback.paused) continue;
            while (playback.index < playback.steps.size() && remaining > 0) {
                JsonObject step = playback.steps.get(playback.index);
                if (tick(step) > playback.time) break;
                try {
                    execute(playback, sender, step);
                    playback.index++;
                    remaining--;
                } catch (RuntimeException error) {
                    DirectorCommand.send(sender, "Sequence stopped at tick " + playback.time + ": " + error.getMessage());
                    active.remove(key);
                    break;
                }
            }
            if (playback.index == playback.steps.size()) {
                if (playback.loop) {
                    playback.time = 0;
                    playback.index = 0;
                } else active.remove(key);
            } else if (remaining > 0) playback.time++;
        }
    }

    private void evaluateTriggers() {
        for (String key : new ArrayList<>(triggers.keySet())) {
            Trigger trigger = triggers.get(key);
            if (!(trigger.current() instanceof EntityPlayerMP)) {
                triggers.remove(key);
                continue;
            }
            EntityPlayerMP player = (EntityPlayerMP) trigger.current();
            boolean inside = player.getDistanceSq(trigger.x, trigger.y, trigger.z) <= trigger.radiusSquared;
            if (inside && !trigger.inside && !active.containsKey(key)) {
                try {
                    start(player, trigger.scene, trigger.id, key, false);
                } catch (IOException | RuntimeException error) {
                    DirectorCommand.send(player, "Trigger disarmed: " + error.getMessage());
                    triggers.remove(key);
                }
            }
            trigger.inside = inside;
        }
    }

    private void execute(Playback playback, ICommandSender sender, JsonObject step) {
        executing = true;
        try {
            if (playback.scene) {
                String command = required(step, "command");
                if (MinecraftServer.getServer().getCommandManager().executeCommand(sender, command) == 0) {
                    throw new CommandException("Failed command: " + command);
                }
            } else {
                String actorId = required(step, "actor");
                Actor actor = DirectorCommand.findActor(sender.getEntityWorld(), actorId);
                if (actor == null) throw new CommandException("Actor missing or ambiguous: " + actorId);
                DirectorCommand.speak(sender.getEntityWorld(), actor, required(step, "text"),
                        step.has("recipient") ? required(step, "recipient") : "*");
            }
        } finally {
            executing = false;
        }
    }
}
