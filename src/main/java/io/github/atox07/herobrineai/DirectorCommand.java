package io.github.atox07.herobrineai;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import net.minecraft.command.CommandBase;
import net.minecraft.command.CommandException;
import net.minecraft.command.ICommandSender;
import net.minecraft.command.WrongUsageException;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.ChatComponentText;
import net.minecraft.util.ChunkCoordinates;
import net.minecraft.util.MathHelper;
import net.minecraft.world.World;
import net.minecraft.world.WorldServer;

public final class DirectorCommand extends CommandBase {
    private static final String[] HELP = {
        "spawn <profile|skin> [as alias] [at x y z | front player [height]]",
        "list | skins | reload | removeall | cancel | allworlds",
        "remove <actor> | position <actor> | catalog",
        "fly|float <actor> <on|off> [vertical offset]",
        "gravity|freeze|invulnerable|sneak|run|use <actor> <true|false>",
        "mode <actor> <manual|autonomous|idle|follow|hostile|passive|floating|scripted> [target]",
        "lookat|follow|attack|hostile|haunt <actor> <player|actor>",
        "jumpscare <actor> [player] | health <actor> [maximum [current] | heal]",
        "lookat <actor> off | nameplate|bossbar <actor> <true|false>",
        "record start|play <actor> <take> | save | discard | stop <actor> | list",
        "attack|haunt <player> (legacy Herobrine)",
        "haunting on [minSeconds maxSeconds] | off | status",
        "haunting cue <redstone|tree|jumpscare> [player]",
        "burn|curse|heads|bury|cave|pyramid|temple|graveyard <player>",
        "stop|swing|vanish|appear <actor>",
        "lightning <actor> [loop [intervalTicks] | off]",
        "teleport|move <actor> <x> <y> <z> (supports ~)",
        "rotate <actor> <yaw> <pitch>",
        "explode <actor> [strength] [breakBlocks] | loop [intervalTicks] [strength] [breakBlocks] | off",
        "particle <actor> <type|#RRGGBB|off> [count] [intervalTicks] [radius] [durationTicks] [height] [add]",
        "say <actor> <message> | tell <actor> <player> <message>",
        "equip <actor> <hand|boots|legs|chest|head> <item|none> | inventory <actor>",
        "scene list | scene play|pause|resume|repeat|stop <id>",
        "scene add <id> <tick> <command> | scene clear <id>",
        "scene trigger <id> <x> <y> <z> <radius> | scene disarm <id>",
        "dialogue list | dialogue play|pause|resume|repeat|stop <id>",
        "dialogue add <id> <tick> <actor> <*|player> <message> | dialogue clear <id>"
    };

    private static final List<String> ACTIONS = Arrays.asList("help", "catalog", "spawn", "list",
            "skins", "reload", "remove", "removeall", "float", "fly", "gravity", "freeze", "lookat",
            "follow", "attack", "hostile", "jumpscare", "health", "haunt", "haunting", "stop", "teleport", "move", "say", "tell", "particle",
            "vanish", "appear", "lightning", "explode", "invulnerable", "mode", "rotate", "sneak",
            "run", "use", "swing", "equip", "inventory", "position", "allworlds", "cancel", "scene", "dialogue", "record", "nameplate", "bossbar");

    @Override public String getCommandName() { return "hb"; }
    @Override public List<String> getCommandAliases() { return Collections.singletonList("hb-ai"); }
    @Override public int getRequiredPermissionLevel() { return 2; }
    @Override public String getCommandUsage(ICommandSender sender) { return "/hb help"; }

    static List<Actor> actors(World world) {
        List<Actor> result = new ArrayList<>();
        if (world == null) return result;
        for (Object entity : world.loadedEntityList) {
            if (entity instanceof Actor && !((Actor) entity).isDead && ((Actor) entity).performerId() < 0) result.add((Actor) entity);
        }
        return result;
    }

    static String actorId(Actor actor) {
        return actor.alias.isEmpty() ? actor.getUniqueID().toString() : actor.alias;
    }

    static Actor findActor(World world, String key) {
        Actor profileMatch = null;
        int matches = 0;
        for (Actor actor : actors(world)) {
            if (actor.ephemeral) continue;
            if (actorId(actor).equalsIgnoreCase(key) || actor.getUniqueID().toString().equalsIgnoreCase(key)) return actor;
            if (actor.profileId.equalsIgnoreCase(key)) {
                profileMatch = actor;
                matches++;
            }
        }
        return matches == 1 ? profileMatch : null;
    }

    static EntityLivingBase findTarget(World world, String key) {
        EntityLivingBase player = world.getPlayerEntityByName(key);
        return player == null ? findActor(world, key) : player;
    }

    private static Actor requireActor(World world, String key) {
        Actor actor = findActor(world, key);
        if (actor == null) throw new CommandException("Actor missing or ambiguous: " + key + ". Use /hb list for IDs.");
        return actor;
    }

    private static EntityLivingBase requireTarget(World world, String key) {
        EntityLivingBase target = findTarget(world, key);
        if (target == null) throw new CommandException("Target missing or ambiguous: " + key);
        return target;
    }

    static void send(ICommandSender sender, String line) { sender.addChatMessage(new ChatComponentText(line)); }

    static void speak(World world, Actor actor, String message, String recipient) {
        ChatComponentText chat = new ChatComponentText(Actor.color(actor.chatColor) + "<" + actor.title + "> "
                + message);
        if ("*".equals(recipient)) {
            MinecraftServer.getServer().getConfigurationManager().sendChatMsg(chat);
        } else {
            net.minecraft.entity.player.EntityPlayer player = world.getPlayerEntityByName(recipient);
            if (player == null) throw new CommandException("Player is unavailable: " + recipient);
            player.addChatMessage(chat);
        }
    }

    @Override public void processCommand(ICommandSender sender, String[] arguments) {
        try {
            execute(sender, arguments);
        } catch (IOException | IllegalArgumentException | IllegalStateException error) {
            throw new CommandException("%s", error.getMessage());
        }
    }

    private void execute(ICommandSender sender, String[] args) throws IOException {
        String action = args.length == 0 ? "help" : args[0].toLowerCase(Locale.ROOT);
        World world = sender.getEntityWorld();
        if (LegacyEvents.COMMANDS.contains(action)) {
            LegacyEvents.execute(sender, args);
            return;
        }
        switch (action) {
            case "help":
                for (String line : HELP) send(sender, "/hb " + line);
                return;
            case "skins":
                Fileset.refresh();
                send(sender, "Skins: " + Fileset.catalog().keySet());
                return;
            case "reload":
                Fileset.reload();
                for (WorldServer dimension : MinecraftServer.getServer().worldServers) {
                    if (dimension != null) for (Actor actor : actors(dimension)) actor.refreshSkin();
                }
                send(sender, "Configuration and skins reloaded.");
                return;
            case "catalog":
                if (sender instanceof EntityPlayerMP) catalog((EntityPlayerMP) sender);
                return;
            case "list":
                for (Actor actor : actors(world)) send(sender, actorId(actor) + " — " + actor.title + " [" + actor.mode + "]");
                if (actors(world).isEmpty()) send(sender, "No actors in loaded chunks.");
                return;
            case "removeall":
                List<Actor> current = actors(world);
                for (Actor actor : current) actor.removeByCommand();
                send(sender, "Removed " + current.size() + " loaded actors.");
                return;
            case "allworlds":
                for (WorldServer dimension : MinecraftServer.getServer().worldServers) {
                    if (dimension != null) send(sender, dimension.provider.dimensionId + ": " + actors(dimension).size() + " loaded actors");
                }
                return;
            case "cancel":
                for (Actor actor : actors(world)) {
                    HerobrineAI.RECORDINGS.stop(actor);
                    actor.stop();
                }
                HerobrineAI.TIMELINES.cancel(sender);
                send(sender, "Stopped movement and active sequences.");
                return;
            case "haunting":
                HerobrineAI.HAUNTING.command(sender, args);
                return;
            case "record":
                HerobrineAI.RECORDINGS.command(sender, args);
                return;
            case "scene":
            case "dialogue":
                HerobrineAI.TIMELINES.command(sender, args, action.equals("scene"));
                return;
            case "spawn":
                need(args, 2, "spawn <profile|skin> [as alias] [at x y z | front player [height]]");
                Actor spawned = spawn(sender, args);
                send(sender, "Spawned " + spawned.title + " — " + actorId(spawned));
                return;
            case "position":
                if (args.length == 1) {
                    Actor herobrine = findActor(world, "herobrine");
                    if (herobrine == null) throw new CommandException("Herobrine is absent. Use /hb spawn herobrine.");
                    position(sender, herobrine);
                    return;
                }
                break;
            case "attack":
            case "haunt":
                if (args.length == 2) {
                    EntityLivingBase target = requireTarget(world, args[1]);
                    Actor legacy = findActor(world, "herobrine");
                    if (legacy == null) legacy = spawn(sender, new String[] {"spawn", "herobrine", "front", args[1]});
                    legacy.pursue(action.equals("attack") ? Actor.Mode.HOSTILE : Actor.Mode.AUTONOMOUS, target);
                    return;
                }
                break;
            default:
                if (!ACTIONS.contains(action)) throw new WrongUsageException("/hb help");
        }
        need(args, 2, action + " <actor> ...");
        Actor actor = requireActor(world, args[1]);
        switch (action) {
            case "remove": actor.removeByCommand(); break;
            case "inventory":
                if (!(sender instanceof EntityPlayerMP) || !actor.canEditInventory((EntityPlayerMP) sender)) {
                    throw new CommandException("Choose a loaded actor that is not playing a recording.");
                }
                EntityPlayerMP viewer = (EntityPlayerMP) sender;
                viewer.openGui(HerobrineAI.instance, HerobrineAI.INVENTORY_GUI, world, actor.getEntityId(), 0, 0);
                break;
            case "position": position(sender, actor); break;
            case "jumpscare":
                if (args.length > 3) throw new WrongUsageException("/hb jumpscare <actor> [player]");
                HerobrineAI.HAUNTING.actorJumpscare((WorldServer) world, sender, actor, args.length == 3 ? args[2] : null);
                break;
            case "health":
                if (args.length > 4) throw new WrongUsageException("/hb health <actor> [maximum [current] | heal]");
                if (args.length == 3 && args[2].equalsIgnoreCase("heal")) {
                    actor.setHealth(actor.getMaxHealth());
                } else if (args.length >= 3) {
                    double maximum = number(args[2], 1, 1024);
                    Float current = args.length == 4 ? (float) number(args[3], 1, maximum) : null;
                    actor.setVitals(maximum, current);
                }
                send(sender, healthSummary(actor));
                break;
            case "float":
            case "fly":
            case "gravity":
            case "freeze":
            case "invulnerable":
            case "nameplate":
            case "bossbar":
            case "sneak":
            case "run":
            case "use":
                toggle(actor, action, args);
                break;
            case "lookat":
            case "follow":
            case "attack":
            case "hostile":
            case "haunt":
                need(args, 3, action + " <actor> <target>");
                if (action.equals("lookat") && args[2].equalsIgnoreCase("off")) {
                    actor.look = "";
                    break;
                }
                EntityLivingBase target = requireTarget(world, args[2]);
                if (actor == target) throw new CommandException("An actor cannot target itself.");
                if (action.equals("lookat")) actor.look = args[2];
                else actor.pursue(action.equals("follow") ? Actor.Mode.FOLLOW
                        : action.equals("haunt") ? Actor.Mode.AUTONOMOUS : Actor.Mode.HOSTILE, target);
                send(sender, actorId(actor) + " → " + target.getCommandSenderName() + " (" + action + ")");
                break;
            case "mode":
                need(args, 3, "mode <actor> <mode> [target]");
                Actor.Mode mode = Actor.Mode.valueOf(args[2].toUpperCase(Locale.ROOT));
                if (mode == Actor.Mode.FOLLOW || mode == Actor.Mode.HOSTILE || (mode == Actor.Mode.AUTONOMOUS && args.length > 3)) {
                    need(args, 4, "mode <actor> " + args[2] + " <target>");
                    EntityLivingBase subject = requireTarget(world, args[3]);
                    if (actor == subject) throw new CommandException("An actor cannot target itself.");
                    actor.pursue(mode, subject);
                    send(sender, actorId(actor) + " → " + subject.getCommandSenderName() + " (" + mode + ")");
                } else {
                    actor.stop();
                    actor.mode = mode;
                    if (mode == Actor.Mode.FLOATING) actor.setParticle(ParticleEffect.defaults(), true);
                }
                break;
            case "stop": HerobrineAI.RECORDINGS.stop(actor); actor.stop(); break;
            case "swing": actor.swingItem(); break;
            case "vanish": actor.visibility(false); break;
            case "appear": actor.visibility(true); break;
            case "move":
            case "teleport":
                need(args, 5, action + " <actor> <x> <y> <z>");
                double x = coordinate(actor.posX, args[2]), y = coordinate(actor.posY, args[3]);
                double z = coordinate(actor.posZ, args[4]);
                validatePosition(x, y, z);
                if (action.equals("move")) actor.moveTo(x, y, z);
                else {
                    actor.stop();
                    actor.burst();
                    world.getChunkFromBlockCoords(MathHelper.floor_double(x), MathHelper.floor_double(z));
                    actor.setPositionAndUpdate(x, y, z);
                    actor.burst();
                }
                break;
            case "rotate":
                need(args, 4, "rotate <actor> <yaw> <pitch>");
                actor.look = "";
                actor.rotationYaw = MathHelper.wrapAngleTo180_float((float) number(args[2], -36000, 36000));
                actor.rotationYawHead = actor.rotationYaw;
                actor.renderYawOffset = actor.rotationYaw;
                actor.rotationPitch = (float) number(args[3], -90, 90);
                break;
            case "lightning":
            case "explode":
                effect(sender, actor, action, args);
                break;
            case "particle": particle(actor, args); break;
            case "say":
                need(args, 3, "say <actor> <message>");
                speak(world, actor, tail(args, 2), "*");
                break;
            case "tell":
                need(args, 4, "tell <actor> <player> <message>");
                speak(world, actor, tail(args, 3), args[2]);
                break;
            case "equip":
                need(args, 4, "equip <actor> <slot> <item|none>");
                actor.equip(args[2], args[3]);
                break;
            default: throw new WrongUsageException("/hb help");
        }
    }

    private static void effect(ICommandSender sender, Actor actor, String action, String[] args) {
        boolean lightning = action.equals("lightning");
        String operation = args.length > 2 ? args[2].toLowerCase(Locale.ROOT) : "";
        if (operation.equals("off") && args.length == 3) {
            if (lightning) actor.lightningLoop(0);
            else actor.explosionLoop(0, 0, false);
            send(sender, action + " loop off — " + actorId(actor));
            return;
        }
        if (operation.equals("loop") && args.length <= (lightning ? 4 : 6)) {
            int interval = args.length > 3 ? integer(args[3], 20, 12000) : lightning ? 40 : 60;
            if (lightning) {
                actor.lightningLoop(interval);
            } else {
                float strength = args.length > 4 ? (float) number(args[4], 0, 8) : 2;
                boolean breakBlocks = args.length > 5 && parseBoolean(sender, args[5]);
                actor.explosionLoop(interval, strength, breakBlocks);
            }
            send(sender, action + " loop every " + interval + " ticks — " + actorId(actor));
            return;
        }
        if (lightning) {
            if (args.length != 2) throw new WrongUsageException("/hb lightning <actor> [loop [intervalTicks] | off]");
            actor.lightning();
        } else {
            if (args.length > 4 || operation.equals("off") || operation.equals("loop")) {
                throw new WrongUsageException("/hb explode <actor> [strength] [breakBlocks] | loop [intervalTicks] [strength] [breakBlocks] | off");
            }
            float strength = args.length > 2 ? (float) number(args[2], 0, 8) : 2;
            actor.explode(strength, args.length > 3 && parseBoolean(sender, args[3]));
        }
    }

    private static void toggle(Actor actor, String action, String[] args) {
        need(args, 3, action + " <actor> <true|false>");
        boolean flight = action.equals("fly") || action.equals("float");
        String setting = args[2].toLowerCase(Locale.ROOT);
        if (!setting.equals("true") && !setting.equals("false") && !(flight && (setting.equals("on") || setting.equals("off")))) {
            throw new CommandException(flight ? "Expected on or off." : "Expected true or false.");
        }
        boolean value = setting.equals("true") || setting.equals("on");
        switch (action) {
            case "fly":
            case "float":
                double offset = args.length > 3 ? number(args[3], -32, 32) : 0;
                if (value) {
                    validatePosition(actor.posX, actor.posY + offset, actor.posZ);
                    actor.prepareSpawn(true);
                    if (offset != 0) actor.setPositionAndUpdate(actor.posX, actor.posY + offset, actor.posZ);
                }
                actor.floating = value;
                if (!value && actor.mode == Actor.Mode.FLOATING) actor.stop();
                break;
            case "gravity": actor.gravity = value; break;
            case "freeze": actor.frozen = value; break;
            case "invulnerable": actor.invulnerable = value; break;
            case "nameplate": actor.showName(value); break;
            case "bossbar": actor.showBossBar(value); break;
            case "sneak": actor.sneak(value); break;
            case "run": actor.run(value); break;
            case "use": actor.use(value); break;
            default: throw new IllegalArgumentException(action);
        }
        actor.syncMotion();
    }

    private static void particle(Actor actor, String[] args) {
        need(args, 3, "particle <actor> <type|#RRGGBB|off> [count] [interval] [radius] [duration] [height] [add]");
        if ("off".equalsIgnoreCase(args[2])) {
            actor.setParticle(null, false);
            return;
        }
        Fileset.Config config = Fileset.config();
        int count = args.length > 3 ? integer(args[3], 1, 24) : config.count;
        int interval = args.length > 4 ? integer(args[4], 2, 1200) : config.interval;
        double radius = args.length > 5 ? number(args[5], 0, 8) : config.radius;
        int duration = args.length > 6 ? integer(args[6], 0, 72000) : 0;
        double height = args.length > 7 ? number(args[7], -8, 8) : 0.9;
        if (args.length > 8 && !"add".equalsIgnoreCase(args[8])) throw new CommandException("Use add to keep earlier layers.");
        actor.setParticle(new ParticleEffect(args[2], count, interval, radius, height,
                duration == 0 ? 0 : actor.worldObj.getTotalWorldTime() + duration), args.length > 8);
    }

    private static Actor spawn(ICommandSender sender, String[] args) throws IOException {
        World world = sender.getEntityWorld();
        if (actors(world).size() >= Math.max(1, Math.min(256, Fileset.config().maxActors))) {
            throw new CommandException("Loaded actor limit reached.");
        }
        String id = args[1];
        Fileset.refresh();
        if (!Fileset.catalog().containsKey(id) && !Fileset.names("characters", ".json").contains(id)) {
            throw new CommandException("Profile or skin not found: " + id + ". Use /hb skins.");
        }
        String alias = "";
        int next = 2;
        if (args.length > next && "as".equals(args[next])) {
            need(args, next + 2, "spawn <skin> as <alias>");
            alias = args[next + 1];
            if (!Fileset.validId(alias) || findActor(world, alias) != null) throw new CommandException("Alias invalid or already used.");
            next += 2;
        }
        ChunkCoordinates origin = sender instanceof MinecraftServer ? world.getSpawnPoint() : sender.getPlayerCoordinates();
        double x = origin.posX + 0.5, y = origin.posY, z = origin.posZ + 0.5;
        float yaw = 0;
        boolean explicitHeight = false;
        double height = 0;
        if (args.length > next && "at".equals(args[next])) {
            if (args.length != next + 4) throw new WrongUsageException("/hb spawn <skin> at <x> <y> <z>");
            x = coordinate(x, args[next + 1]);
            y = coordinate(y, args[next + 2]);
            z = coordinate(z, args[next + 3]);
            explicitHeight = true;
        } else if (args.length > next) {
            if (!"front".equals(args[next]) || args.length < next + 2 || args.length > next + 3) {
                throw new WrongUsageException("/hb spawn <skin> [as alias] [at x y z | front player [height]]");
            }
            EntityLivingBase front = requireTarget(world, args[next + 1]);
            double facing = Math.toRadians(front.rotationYaw);
            x = front.posX - Math.sin(facing) * 4;
            explicitHeight = args.length == next + 3;
            if (explicitHeight) height = number(args[next + 2], -8, 32);
            y = front.posY + height;
            z = front.posZ + Math.cos(facing) * 4;
            yaw = front.rotationYaw + 180;
        } else if (sender instanceof EntityPlayerMP) {
            EntityPlayerMP player = (EntityPlayerMP) sender;
            yaw = player.rotationYaw + 180;
            double facing = Math.toRadians(player.rotationYaw);
            x = player.posX - Math.sin(facing) * 4;
            y = player.posY;
            z = player.posZ + Math.cos(facing) * 4;
        }
        Actor actor = new Actor(world);
        actor.alias = alias;
        actor.applyProfile(id, Fileset.profile(id));
        actor.invulnerable = true;
        actor.prepareSpawn(true);
        if (!explicitHeight) y += Fileset.config().hoverHeight;
        validatePosition(x, y, z);
        world.getChunkFromBlockCoords(MathHelper.floor_double(x), MathHelper.floor_double(z));
        actor.setLocationAndAngles(x, y, z, yaw, 0);
        actor.rotationYawHead = yaw;
        actor.renderYawOffset = yaw;
        if (!world.spawnEntityInWorld(actor)) throw new CommandException("Could not spawn in that chunk.");
        actor.burst();
        return actor;
    }

    static void need(String[] args, int minimum, String usage) {
        if (args.length < minimum) throw new WrongUsageException("/hb " + usage);
    }

    static String tail(String[] args, int from) { return String.join(" ", Arrays.copyOfRange(args, from, args.length)); }

    static double number(String text, double min, double max) {
        double value = Double.parseDouble(text);
        if (!Double.isFinite(value) || value < min || value > max) throw new CommandException("Value outside allowed range: " + text);
        return value;
    }

    static int integer(String text, int min, int max) {
        int value = Integer.parseInt(text);
        if (value < min || value > max) throw new CommandException("Value outside allowed range: " + text);
        return value;
    }

    static double coordinate(double base, String text) {
        double value = text.startsWith("~") ? base + (text.length() == 1 ? 0 : Double.parseDouble(text.substring(1)))
                : Double.parseDouble(text);
        if (!Double.isFinite(value)) throw new CommandException("Invalid coordinate: " + text);
        return value;
    }

    private static void validatePosition(double x, double y, double z) {
        if (Math.abs(x) > 29999984 || Math.abs(z) > 29999984 || y < -64 || y > 320) {
            throw new CommandException("Coordinates outside the supported world bounds.");
        }
    }

    private static void position(ICommandSender sender, Actor actor) {
        send(sender, String.format(Locale.ROOT, "%s — %.2f %.2f %.2f", actorId(actor), actor.posX, actor.posY, actor.posZ));
    }

    private static String healthSummary(Actor actor) {
        return String.format(Locale.ROOT, "%s — %.1f / %.1f HP", actorId(actor), actor.getHealth(), actor.getMaxHealth());
    }

    private static void catalog(EntityPlayerMP player) {
        Fileset.refresh();
        JsonObject data = new JsonObject();
        JsonObject skins = new JsonObject();
        int count = 0;
        for (Map.Entry<String, String> skin : Fileset.catalog().entrySet()) {
            if (count++ >= 110) break;
            skins.addProperty(skin.getKey(), skin.getValue());
        }
        data.add("skins", skins);
        JsonObject actors = new JsonObject();
        count = 0;
        for (Actor actor : actors(player.worldObj)) {
            if (actor.ephemeral) continue;
            if (count++ >= 48) break;
            JsonObject entry = new JsonObject();
            entry.addProperty("title", actor.title);
            entry.addProperty("hp", actor.getHealth());
            entry.addProperty("max", actor.getMaxHealth());
            actors.add(actorId(actor), entry);
        }
        data.add("actors", actors);
        data.addProperty("recording", HerobrineAI.RECORDINGS.active(player));
        data.addProperty("haunting", HerobrineAI.HAUNTING.status((WorldServer) player.worldObj));
        JsonArray players = new JsonArray();
        for (Object candidate : player.worldObj.playerEntities) {
            if (candidate instanceof EntityPlayerMP && players.size() < 64) {
                players.add(new com.google.gson.JsonPrimitive(((EntityPlayerMP) candidate).getCommandSenderName()));
            }
        }
        data.add("players", players);
        for (String directory : Arrays.asList("scenes", "dialogues", Recordings.DIRECTORY)) {
            JsonArray names = new JsonArray();
            count = 0;
            for (String name : Fileset.names(directory, directory.equals(Recordings.DIRECTORY) ? Recordings.SUFFIX : ".json")) {
                if (count++ >= 36) break;
                names.add(new com.google.gson.JsonPrimitive(name));
            }
            data.add(directory, names);
        }
        byte[] bytes = data.toString().getBytes(StandardCharsets.UTF_8);
        if (bytes.length > Packets.MAX_PAYLOAD) throw new CommandException("Catalog exceeds the packet limit. Use /hb list or /hb skins.");
        HerobrineAI.NETWORK.sendTo(new Packets.Reply(Packets.CATALOG, "", bytes), player);
    }

    @Override public List<String> addTabCompletionOptions(ICommandSender sender, String[] args) {
        if (args.length == 1) {
            List<String> all = new ArrayList<>(ACTIONS);
            all.addAll(LegacyEvents.COMMANDS);
            return getListOfStringsMatchingLastWord(args, all.toArray(new String[0]));
        }
        String action = args[0];
        List<String> options = new ArrayList<>();
        if (args.length == 2) {
            if (action.equals("spawn")) {
                options.addAll(Fileset.catalog().keySet());
                for (String id : Fileset.names("characters", ".json")) if (!options.contains(id)) options.add(id);
            } else if (action.equals("record")) {
                options.addAll(Arrays.asList("start", "save", "discard", "play", "stop", "list"));
            } else if (action.equals("haunting")) {
                options.addAll(Arrays.asList("on", "off", "status", "cue"));
            } else if (action.equals("scene") || action.equals("dialogue")) {
                options.addAll(Arrays.asList("list", "add", "clear", "play", "pause", "resume", "repeat", "stop"));
                if (action.equals("scene")) options.addAll(Arrays.asList("trigger", "disarm"));
            } else if (LegacyEvents.COMMANDS.contains(action)) {
                options.addAll(Arrays.asList(MinecraftServer.getServer().getAllUsernames()));
            } else {
                for (Actor actor : actors(sender.getEntityWorld())) {
                    options.add(actorId(actor));
                    if (!options.contains(actor.profileId)) options.add(actor.profileId);
                }
                if (action.equals("attack") || action.equals("haunt")) options.addAll(Arrays.asList(MinecraftServer.getServer().getAllUsernames()));
            }
        } else if (args.length == 3) {
            switch (action) {
                case "spawn": options.addAll(Arrays.asList("as", "at", "front")); break;
                case "particle":
                    options.addAll(ParticleEffect.NAMES);
                    options.addAll(Arrays.asList("off", "gray", "purple", "#a03cff"));
                    break;
                case "follow":
                case "hostile":
                case "jumpscare":
                case "lookat":
                case "attack":
                case "haunt":
                case "tell":
                    options.addAll(Arrays.asList(MinecraftServer.getServer().getAllUsernames()));
                    if (!action.equals("tell") && !action.equals("jumpscare")) for (Actor actor : actors(sender.getEntityWorld())) options.add(actorId(actor));
                    break;
                case "mode":
                    for (Actor.Mode mode : Actor.Mode.values()) options.add(mode.name().toLowerCase(Locale.ROOT));
                    break;
                case "haunting":
                    if (args[1].equals("cue")) options.addAll(Arrays.asList("redstone", "tree", "jumpscare"));
                    break;
                case "scene": options.addAll(Fileset.names("scenes", ".json")); break;
                case "dialogue": options.addAll(Fileset.names("dialogues", ".json")); break;
                case "record":
                    for (Actor actor : actors(sender.getEntityWorld())) options.add(actorId(actor));
                    break;
                case "equip": options.addAll(Arrays.asList("hand", "boots", "legs", "chest", "head")); break;
                case "lightning":
                case "explode":
                    options.addAll(Arrays.asList("loop", "off"));
                    break;
                case "fly":
                case "float":
                    options.addAll(Arrays.asList("on", "off", "true", "false"));
                    break;
                case "gravity":
                case "freeze":
                case "invulnerable":
                case "nameplate":
                case "bossbar":
                case "sneak":
                case "run":
                case "use":
                    options.addAll(Arrays.asList("true", "false"));
                    break;
                default: break;
            }
        } else if (args.length == 4 && action.equals("record") && args[1].equals("play")) {
            options.addAll(Fileset.names(Recordings.DIRECTORY, Recordings.SUFFIX));
        } else if ((action.equals("spawn") && "front".equals(args[args.length - 2]))
                || (args.length == 4 && action.equals("haunting") && args[1].equals("cue"))) {
            options.addAll(Arrays.asList(MinecraftServer.getServer().getAllUsernames()));
        }
        return getListOfStringsMatchingLastWord(args, options.toArray(new String[0]));
    }
}
