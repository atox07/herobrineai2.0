package io.github.atox07.herobrineai.client;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import io.github.atox07.herobrineai.Actor;
import io.github.atox07.herobrineai.ParticleEffect;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.gui.GuiTextField;
import net.minecraft.client.gui.inventory.GuiInventory;
import net.minecraft.client.resources.I18n;
import org.lwjgl.input.Keyboard;

final class DirectorScreen extends GuiScreen {
    static final int PREVIEW_ID = -19710;
    private static final int WHITE = 0xf0f1f5;
    private static final int MUTED = 0xa2afc6;
    private List<Map.Entry<String, JsonElement>> skins = Collections.emptyList(), actors = Collections.emptyList();
    private List<String> scenes = Collections.emptyList(), dialogues = Collections.emptyList();
    private int skinIndex, actorIndex, sequenceIndex, particleIndex;
    private int left, top;
    private static final int ACTORS = 1, TIMELINES = 2, POWERS = 4, HAUNTING = 5, RECORDING = 6;
    private static final String[] MODES = {"autonomous", "manual", "idle", "follow", "hostile", "passive", "floating", "scripted"};
    private static final String[] LEGACY = {"burn", "curse", "heads", "bury", "cave", "pyramid", "temple", "graveyard"};
    private static final String[][] POWER_BUTTONS = {
        {"autonomous", "manual", "idle", "follow", "hostile", "passive", "floating", "scripted",
            "lookOn", "lookOff", "nameOn", "nameOff"},
        {"lightning", "lightningLoop", "lightningOff", "bossOn", "explode", "explodeLoop", "explodeOff",
            "bossOff", "invulnerable", "vulnerable", "removeOne", "clearFx"},
        {"gravityOn", "gravityOff", "rotate", "equip", "sneakOn", "sneakOff", "runOn", "runOff",
            "useOn", "useOff", "swing", "position"},
        {"healthGet", "healthSet", "healFull"}
    };
    private int page = ACTORS, powerPage, takeIndex, playerIndex, legacyIndex;
    private boolean dialogue, requested, confirmRemove;
    private List<String> players = Collections.emptyList(), takes = Collections.emptyList();
    private String recording = "", hauntState = "";
    private final String[] fields = new String[7];
    private GuiTextField input;
    private Actor preview;
    private String status = "";

    @Override public void initGui() {
        left = (width - 318) / 2;
        top = (height - 226) / 2;
        Keyboard.enableRepeatEvents(true);
        if (!requested) {
            requested = true;
            refresh();
        }
        build();
    }

    private void build() {
        String previous = fields[page] == null ? "" : fields[page];
        buttonList.clear();
        tab(ACTORS, 8, 58, "cast");
        tab(POWERS, 69, 54, "powers");
        tab(HAUNTING, 126, 62, "haunting");
        tab(RECORDING, 191, 55, "recording");
        tab(TIMELINES, 249, 61, "timeline");
        button(3, 244, 3, 66, "refresh");
        switch (page) {
            case TIMELINES: buildTimelines(previous); break;
            case POWERS: buildPowers(previous); break;
            case HAUNTING: buildHaunting(previous); break;
            case RECORDING: buildRecording(previous); break;
            default: buildActors(previous); break;
        }
    }

    private void tab(int id, int x, int w, String key) {
        GuiButton tab = button(id, x, 25, w, key);
        tab.enabled = id != page;
    }

    private void buildTimelines(String previous) {
        button(40, 8, 53, 86, dialogue ? "dialogues" : "scenes");
        button(41, 98, 53, 22, "<");
        button(42, 288, 53, 22, ">");
        button(43, 8, 83, 56, "play");
        button(44, 69, 83, 56, "pause");
        button(45, 130, 83, 56, "resume");
        button(46, 191, 83, 56, "repeat");
        button(47, 252, 83, 58, "stop");
        button(48, 8, 178, 94, "saveEvent");
        button(49, 106, 178, 94, "runCommand");
        textField(8, 151, 302, previous);
    }

    private void buildActors(String previous) {
        button(10, 8, 53, 22, "<");
        button(11, 199, 53, 22, ">");
        button(12, 225, 53, 85, "spawn");
        button(13, 8, 77, 22, "<");
        button(14, 199, 77, 22, ">");
        button(15, 225, 77, 85, confirmRemove ? "confirm" : "removeAll");
        button(20, 8, 103, 50, "float");
        button(21, 61, 103, 50, "land");
        button(22, 114, 103, 50, "freeze");
        button(23, 167, 103, 54, "unfreeze");
        button(24, 8, 126, 50, "appear");
        button(25, 61, 126, 50, "vanish");
        button(26, 114, 126, 50, "attack");
        button(27, 167, 126, 54, "stop");
        button(28, 8, 149, 50, "move");
        button(29, 61, 149, 50, "teleport");
        button(30, 114, 149, 50, "particle");
        button(31, 167, 149, 54, "apply");
        button(32, 225, 178, 85, "say");
        button(33, 225, 201, 85, "inventory");
        textField(8, 179, 213, previous);
    }

    private void buildPowers(String previous) {
        arrows(13, 14, 50);
        arrows(50, 51, 72);
        button(52, 8, 94, 74, "behavior").enabled = powerPage != 0;
        button(53, 84, 94, 74, "effects").enabled = powerPage != 1;
        button(54, 160, 94, 74, "pose").enabled = powerPage != 2;
        button(55, 236, 94, 74, "stats").enabled = powerPage != 3;
        String[] powers = POWER_BUTTONS[powerPage];
        for (int i = 0; i < powers.length; i++) {
            button(100 + powerPage * 20 + i, 8 + (i % 4) * 76, 116 + (i / 4) * 22, 74, powers[i]);
        }
        if (powerPage == 0) {
            button(112, 8, 183, 142, "actorJumpscare");
            button(113, 154, 183, 156, "refreshTargets");
        }
        textField(8, 184, 302, previous);
        input.setVisible(powerPage != 0);
    }

    private void buildHaunting(String previous) {
        arrows(50, 51, 52);
        button(60, 8, 90, 72, "hauntOn");
        button(61, 84, 90, 72, "hauntTimed");
        button(62, 160, 90, 72, "hauntOff");
        button(63, 236, 90, 74, "hauntStatus");
        button(64, 8, 115, 72, "redstone");
        button(65, 84, 115, 72, "leafless");
        button(66, 160, 115, 72, "jumpscare");
        button(67, 236, 115, 74, "spawnFront");
        button(68, 8, 140, 22, "<");
        button(69, 199, 140, 22, ">");
        button(70, 236, 140, 74, "runEvent");
        textField(8, 179, 302, previous);
    }

    private void buildRecording(String previous) {
        arrows(13, 14, 52);
        arrows(71, 72, 76);
        button(73, 8, 121, 100, "recordStart");
        button(74, 112, 121, 96, "recordSave");
        button(75, 212, 121, 98, "recordDiscard");
        button(76, 8, 146, 100, "play");
        button(77, 112, 146, 96, "stop");
        textField(8, 179, 302, previous);
    }

    private void arrows(int previous, int next, int y) {
        button(previous, 8, y, 22, "<");
        button(next, 288, y, 22, ">");
    }

    private GuiButton button(int id, int x, int y, int w, String key) {
        GuiButton button = new GuiButton(id, left + x, top + y, w, 20, key.length() == 1 ? key : label(key));
        buttonList.add(button);
        return button;
    }

    private void textField(int x, int y, int w, String previous) {
        input = new GuiTextField(fontRendererObj, left + x, top + y, w, 18);
        input.setMaxStringLength(94);
        input.setText(previous);
    }

    private static String label(String key) { return I18n.format("gui.herobrineai." + key); }

    void catalog(byte[] data) {
        try {
            JsonObject tree = new JsonParser().parse(new String(data, StandardCharsets.UTF_8)).getAsJsonObject();
            String oldSkin = selection(skins, skinIndex);
            String oldActor = selection(actors, actorIndex);
            String oldSequence = sequence();
            String oldTake = selectedTake();
            String saved = recording;
            String oldPlayer = playerTarget();
            skins = entries(tree, "skins");
            actors = entries(tree, "actors");
            scenes = names(tree, "scenes");
            dialogues = names(tree, "dialogues");
            takes = names(tree, "recordings");
            players = names(tree, "players");
            playerIndex = Math.max(0, players.indexOf(oldPlayer));
            recording = tree.get("recording").getAsString();
            takeIndex = Math.max(0, takes.indexOf(!saved.isEmpty() && recording.isEmpty() && takes.contains(saved) ? saved : oldTake));
            hauntState = tree.get("haunting").getAsString();
            skinIndex = indexOf(skins, oldSkin);
            actorIndex = indexOf(actors, oldActor);
            sequenceIndex = Math.max(0, sequences().indexOf(oldSequence));
            status = "";
        } catch (RuntimeException error) {
            status = label("invalidCatalog");
        }
    }

    private static List<Map.Entry<String, JsonElement>> entries(JsonObject tree, String key) {
        return new ArrayList<>(tree.getAsJsonObject(key).entrySet());
    }

    private static List<String> names(JsonObject tree, String key) {
        List<String> list = new ArrayList<>();
        for (JsonElement name : tree.getAsJsonArray(key)) list.add(name.getAsString());
        return list;
    }

    private static int indexOf(List<Map.Entry<String, JsonElement>> entries, String key) {
        for (int i = 0; i < entries.size(); i++) if (entries.get(i).getKey().equals(key)) return i;
        return 0;
    }

    private static String selection(List<Map.Entry<String, JsonElement>> entries, int index) {
        return entries.isEmpty() ? "" : entries.get(index).getKey();
    }

    private static int cycle(int index, int delta, int size) { return size == 0 ? 0 : (index + delta + size) % size; }

    private List<String> sequences() { return dialogue ? dialogues : scenes; }
    private String sequence() { return sequences().isEmpty() ? "" : sequences().get(sequenceIndex); }
    private String particle() { return ParticleEffect.NAMES.get(particleIndex); }
    private String selectedTake() { return takes.isEmpty() ? "" : takes.get(takeIndex); }
    private String playerTarget() { return players.isEmpty() ? mc.thePlayer.getCommandSenderName() : players.get(playerIndex); }

    private boolean hasActor() {
        if (!actors.isEmpty()) return true;
        status = label("selectActor");
        return false;
    }

    private void recordAction(String verb, String take) {
        if (!hasActor()) return;
        if (take.isEmpty() || !take.matches("[a-zA-Z0-9_-]{1,48}")) {
            status = label("takeName");
            return;
        }
        send("/hb record " + verb + " " + selection(actors, actorIndex) + " " + take);
        if (verb.equals("start") && !status.equals(label("long"))) mc.displayGuiScreen(null);
    }

    private void refresh() {
        status = label("loading");
        mc.thePlayer.sendChatMessage("/hb catalog");
    }

    private void send(String command) {
        if (command.length() > 100) {
            status = label("long");
            return;
        }
        mc.thePlayer.sendChatMessage(command);
        status = command;
    }

    private void actorCommand(String command, String parameters) {
        String actor = selection(actors, actorIndex);
        if (actor.isEmpty()) {
            status = label("selectActor");
            return;
        }
        send("/hb " + command + " " + actor + (parameters.isEmpty() ? "" : " " + parameters));
    }

    private String argument(String fallback) { return input.getText().trim().isEmpty() ? fallback : input.getText().trim(); }

    @Override protected void actionPerformed(GuiButton button) {
        switch (button.id) {
            case ACTORS:
            case TIMELINES:
            case POWERS:
            case HAUNTING:
            case RECORDING:
                fields[page] = input.getText();
                page = button.id;
                confirmRemove = false;
                status = "";
                build();
                return;
            case 3:
                send("/hb reload");
                refresh();
                return;
            case 10: skinIndex = cycle(skinIndex, -1, skins.size()); return;
            case 11: skinIndex = cycle(skinIndex, 1, skins.size()); return;
            case 12:
                String skin = selection(skins, skinIndex);
                if (skin.isEmpty()) status = label("selectSkin");
                else {
                    send("/hb spawn " + skin);
                    refresh();
                }
                return;
            case 13: actorIndex = cycle(actorIndex, -1, actors.size()); return;
            case 14: actorIndex = cycle(actorIndex, 1, actors.size()); return;
            case 15:
                confirmRemove = !confirmRemove;
                if (!confirmRemove) {
                    send("/hb removeall");
                    refresh();
                }
                build();
                return;
            case 20:
                String offset = input.getText().trim();
                actorCommand("fly", "on" + (offset.matches("[+-]?(?:[0-9]+(?:[.][0-9]*)?|[.][0-9]+)") ? " " + offset : ""));
                return;
            case 21: actorCommand("fly", "off"); return;
            case 22: actorCommand("freeze", "true"); return;
            case 23: actorCommand("freeze", "false"); return;
            case 24: actorCommand("appear", ""); return;
            case 25: actorCommand("vanish", ""); return;
            case 26: actorCommand("attack", argument(mc.thePlayer.getCommandSenderName())); return;
            case 27: actorCommand("stop", ""); return;
            case 28: actorCommand("move", argument("~ ~ ~1")); return;
            case 29: actorCommand("teleport", argument("~ ~ ~1")); return;
            case 30: particleIndex = cycle(particleIndex, 1, ParticleEffect.NAMES.size()); return;
            case 31: actorCommand("particle", argument(particle())); return;
            case 32:
                if (!input.getText().trim().isEmpty()) actorCommand("say", input.getText().trim());
                return;
            case 33: actorCommand("inventory", ""); return;
            case 40:
                fields[page] = input.getText();
                dialogue = !dialogue;
                sequenceIndex = 0;
                build();
                return;
            case 41: sequenceIndex = cycle(sequenceIndex, -1, sequences().size()); return;
            case 42: sequenceIndex = cycle(sequenceIndex, 1, sequences().size()); return;
            case 43: timelineCommand("play"); return;
            case 44: timelineCommand("pause"); return;
            case 45: timelineCommand("resume"); return;
            case 46: timelineCommand("repeat"); return;
            case 47: timelineCommand("stop"); return;
            case 48:
                if (!input.getText().trim().isEmpty()) {
                    send("/hb " + category() + " add " + input.getText().trim());
                    refresh();
                }
                return;
            case 49:
                String command = input.getText().trim();
                if (!command.isEmpty()) send(command.startsWith("/") ? command : "/" + command);
                return;
            case 50: playerIndex = cycle(playerIndex, -1, players.size()); return;
            case 51: playerIndex = cycle(playerIndex, 1, players.size()); return;
            case 52:
            case 53:
            case 54:
            case 55:
                fields[page] = input.getText();
                powerPage = button.id - 52;
                build();
                return;
            case 60: haunt("on"); return;
            case 61: haunt("on " + argument("10 25")); return;
            case 62: haunt("off"); return;
            case 63: haunt("status"); return;
            case 64: send("/hb haunting cue redstone " + playerTarget()); return;
            case 65: send("/hb haunting cue tree " + playerTarget()); return;
            case 66: send("/hb haunting cue jumpscare " + playerTarget()); return;
            case 67:
                String selectedSkin = selection(skins, skinIndex);
                if (selectedSkin.isEmpty()) status = label("selectSkin");
                else {
                    send("/hb spawn " + selectedSkin + " front " + playerTarget());
                    refresh();
                }
                return;
            case 68: legacyIndex = cycle(legacyIndex, -1, LEGACY.length); return;
            case 69: legacyIndex = cycle(legacyIndex, 1, LEGACY.length); return;
            case 70: send("/hb " + LEGACY[legacyIndex] + " " + playerTarget()); return;
            case 71: takeIndex = cycle(takeIndex, -1, takes.size()); return;
            case 72: takeIndex = cycle(takeIndex, 1, takes.size()); return;
            case 73: recordAction("start", input.getText().trim()); return;
            case 74: send("/hb record save"); refresh(); return;
            case 75: send("/hb record discard"); refresh(); return;
            case 76: recordAction("play", selectedTake()); return;
            case 77:
                if (hasActor()) send("/hb record stop " + selection(actors, actorIndex));
                return;
            default: powerAction(button.id); return;
        }
    }

    private void haunt(String operation) {
        send("/hb haunting " + operation);
        refresh();
    }

    private void powerAction(int id) {
        if (id >= 100 && id < 108) {
            String mode = MODES[id - 100];
            actorCommand("mode", mode + (id == 103 || id == 104 ? " " + playerTarget() : ""));
            return;
        }
        switch (id) {
            case 108: actorCommand("lookat", playerTarget()); break;
            case 109: actorCommand("lookat", "off"); break;
            case 110: actorCommand("nameplate", "true"); break;
            case 111: actorCommand("nameplate", "false"); break;
            case 112: actorCommand("jumpscare", playerTarget()); break;
            case 113: refresh(); break;
            case 120: actorCommand("lightning", ""); break;
            case 121: actorCommand("lightning", "loop " + argument("40")); break;
            case 122: actorCommand("lightning", "off"); break;
            case 123: actorCommand("bossbar", "true"); break;
            case 124: actorCommand("explode", argument("2 false")); break;
            case 125: actorCommand("explode", "loop " + argument("60 2 false")); break;
            case 126: actorCommand("explode", "off"); break;
            case 127: actorCommand("bossbar", "false"); break;
            case 128: actorCommand("invulnerable", "true"); break;
            case 129: actorCommand("invulnerable", "false"); break;
            case 130: if (hasActor()) { actorCommand("remove", ""); refresh(); } break;
            case 131: actorCommand("particle", "off"); break;
            case 140: actorCommand("gravity", "true"); break;
            case 141: actorCommand("gravity", "false"); break;
            case 142: actorCommand("rotate", argument("0 0")); break;
            case 143: actorCommand("equip", argument("hand none")); break;
            case 144: actorCommand("sneak", "true"); break;
            case 145: actorCommand("sneak", "false"); break;
            case 146: actorCommand("run", "true"); break;
            case 147: actorCommand("run", "false"); break;
            case 148: actorCommand("use", "true"); break;
            case 149: actorCommand("use", "false"); break;
            case 150: actorCommand("swing", ""); break;
            case 151: actorCommand("position", ""); break;
            case 160:
                if (hasActor()) refresh();
                break;
            case 161: setHealth(); break;
            case 162:
                if (hasActor()) {
                    actorCommand("health", "heal");
                    refresh();
                }
                break;
            default: break;
        }
    }

    private void setHealth() {
        if (!hasActor()) return;
        String values = input.getText().trim();
        if (values.isEmpty()) {
            status = label("healthHint");
            return;
        }
        actorCommand("health", values);
        refresh();
    }

    private String category() { return dialogue ? "dialogue" : "scene"; }

    private void timelineCommand(String verb) {
        if (sequence().isEmpty()) status = label("selectSequence");
        else send("/hb " + category() + " " + verb + " " + sequence());
    }

    @Override public void updateScreen() { input.updateCursorCounter(); }
    @Override public void onGuiClosed() {
        if (input != null) fields[page] = input.getText();
        requested = false;
        Keyboard.enableRepeatEvents(false);
    }
    @Override public boolean doesGuiPauseGame() { return false; }

    @Override protected void mouseClicked(int x, int y, int button) {
        super.mouseClicked(x, y, button);
        input.mouseClicked(x, y, button);
    }

    @Override protected void keyTyped(char character, int code) {
        if (code == Keyboard.KEY_ESCAPE) {
            super.keyTyped(character, code);
        } else if (code == Keyboard.KEY_RETURN && input.isFocused()) {
            if (page == TIMELINES && !input.getText().trim().isEmpty()) {
                send("/hb " + category() + " add " + input.getText().trim());
                refresh();
            } else if (page == ACTORS && !input.getText().trim().isEmpty()) actorCommand("say", input.getText().trim());
            else if (page == POWERS && powerPage == 3) setHealth();
        } else input.textboxKeyTyped(character, code);
    }

    @Override public void drawScreen(int mouseX, int mouseY, float delta) {
        drawDefaultBackground();
        drawRect(left, top, left + 318, top + 226, 0xee121824);
        drawRect(left, top, left + 318, top + 2, 0xff9a60fb);
        drawString(fontRendererObj, "HerobrineAI", left + 9, top + 9, WHITE);
        if (page == TIMELINES) {
            drawString(fontRendererObj, display(sequence(), 165), left + 124, top + 59, WHITE);
            drawString(fontRendererObj, label(dialogue ? "dialogueHint" : "sceneHint"), left + 8, top + 117, MUTED);
            drawString(fontRendererObj, label(dialogue ? "dialogueExample" : "sceneExample"), left + 8, top + 132, WHITE);
        } else if (page == POWERS) {
            row("actor", actorTitle(), 56, 240);
            row("target", playerTarget(), 78, 240);
            if (powerPage == 3 && !actors.isEmpty()) {
                JsonObject details = actorDetails();
                String hp = String.format(java.util.Locale.ROOT, "%.1f / %.1f HP",
                        details.get("hp").getAsFloat(), details.get("max").getAsFloat());
                drawString(fontRendererObj, hp, left + 8, top + 150, WHITE);
            }
        } else if (page == HAUNTING) {
            row("target", playerTarget(), 58, 240);
            drawString(fontRendererObj, label("haunting") + "  " + (hauntState.isEmpty() ? "—"
                    : hauntState.equals("natural") || hauntState.equals("off") ? label(hauntState) : hauntState), left + 8, top + 76, MUTED);
            row("legacyEvent", label("legacy_" + LEGACY[legacyIndex]), 146, 163);
        } else if (page == RECORDING) {
            row("actor", actorTitle(), 58, 240);
            row("take", selectedTake(), 82, 240);
            drawString(fontRendererObj, recording.isEmpty() ? label("recordHint")
                    : label("recordActive") + " " + display(recording, 185), left + 8, top + 105, MUTED);
        } else {
            drawString(fontRendererObj, label("skin") + " " + display(selection(skins, skinIndex), 135), left + 34, top + 59, WHITE);
            row("actor", actorTitle(), 83, 126);
            if (!skins.isEmpty()) {
                if (preview == null || preview.worldObj != mc.theWorld) {
                    preview = new Actor(mc.theWorld);
                    preview.setEntityId(PREVIEW_ID);
                }
                preview.previewSkin(skins.get(skinIndex).getValue().getAsString());
                GuiInventory.func_147046_a(left + 267, top + 153, 27,
                        left + 267 - mouseX, top + 126 - mouseY, preview);
            }
            drawCenteredString(fontRendererObj, particle(), left + 267, top + 163, MUTED);
        }
        super.drawScreen(mouseX, mouseY, delta);
        input.drawTextBox();
        String hint = page == HAUNTING ? label("timingHint") : page == RECORDING ? label("takeName")
                : page == POWERS && powerPage != 0
                ? label(powerPage == 1 ? "effectsHint" : powerPage == 2 ? "poseHint" : "healthHint") : "";
        drawString(fontRendererObj, display(status.isEmpty() ? hint : status, page == ACTORS ? 215 : 300, ""), left + 8, top + 209, MUTED);
    }

    private String actorTitle() {
        return actors.isEmpty() ? "" : actorDetails().get("title").getAsString();
    }

    private JsonObject actorDetails() {
        return actors.get(actorIndex).getValue().getAsJsonObject();
    }

    private void row(String key, String value, int y, int pixels) {
        String prefix = label(key) + " ";
        drawString(fontRendererObj, prefix + display(value, pixels - fontRendererObj.getStringWidth(prefix)), left + 34, top + y, WHITE);
    }

    private String display(String value, int pixels) { return display(value, pixels, "—"); }

    private String display(String value, int pixels, String empty) {
        return value.isEmpty() ? empty : fontRendererObj.trimStringToWidth(value, pixels);
    }
}
