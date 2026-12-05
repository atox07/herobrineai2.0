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
    private boolean timeline, dialogue, requested, confirmRemove;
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
        String previous = input == null ? "" : input.getText();
        buttonList.clear();
        button(1, 8, 24, 76, "cast");
        button(2, 88, 24, 76, "timeline");
        button(3, 224, 24, 86, "refresh");
        if (timeline) {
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
        } else {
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
            textField(8, 179, 213, previous);
        }
    }

    private void button(int id, int x, int y, int w, String key) {
        buttonList.add(new GuiButton(id, left + x, top + y, w, 20, key.length() == 1 ? key : label(key)));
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
            skins = entries(tree, "skins");
            actors = entries(tree, "actors");
            scenes = names(tree, "scenes");
            dialogues = names(tree, "dialogues");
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
            case 1:
            case 2:
                timeline = button.id == 2;
                confirmRemove = false;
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
            case 20: actorCommand("float", "true"); return;
            case 21: actorCommand("float", "false"); return;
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
            case 40:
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
            default: return;
        }
    }

    private String category() { return dialogue ? "dialogue" : "scene"; }

    private void timelineCommand(String verb) {
        if (sequence().isEmpty()) status = label("selectSequence");
        else send("/hb " + category() + " " + verb + " " + sequence());
    }

    @Override public void updateScreen() { input.updateCursorCounter(); }
    @Override public void onGuiClosed() { Keyboard.enableRepeatEvents(false); }
    @Override public boolean doesGuiPauseGame() { return false; }

    @Override protected void mouseClicked(int x, int y, int button) {
        super.mouseClicked(x, y, button);
        input.mouseClicked(x, y, button);
    }

    @Override protected void keyTyped(char character, int code) {
        if (code == Keyboard.KEY_ESCAPE) {
            super.keyTyped(character, code);
        } else if (code == Keyboard.KEY_RETURN && input.isFocused()) {
            if (timeline && !input.getText().trim().isEmpty()) {
                send("/hb " + category() + " add " + input.getText().trim());
                refresh();
            } else if (!input.getText().trim().isEmpty()) actorCommand("say", input.getText().trim());
        } else input.textboxKeyTyped(character, code);
    }

    @Override public void drawScreen(int mouseX, int mouseY, float delta) {
        drawDefaultBackground();
        drawRect(left, top, left + 318, top + 226, 0xee121824);
        drawRect(left, top, left + 318, top + 2, 0xff9a60fb);
        drawString(fontRendererObj, "HerobrineAI", left + 9, top + 9, WHITE);
        if (timeline) {
            drawString(fontRendererObj, display(sequence(), 165), left + 124, top + 59, WHITE);
            drawString(fontRendererObj, label(dialogue ? "dialogueHint" : "sceneHint"), left + 8, top + 117, MUTED);
            drawString(fontRendererObj, label(dialogue ? "dialogueExample" : "sceneExample"), left + 8, top + 132, WHITE);
        } else {
            drawString(fontRendererObj, label("skin") + " " + display(selection(skins, skinIndex), 135), left + 34, top + 59, WHITE);
            String actorTitle = actors.isEmpty() ? "" : actors.get(actorIndex).getValue().getAsString();
            drawString(fontRendererObj, label("actor") + " " + display(actorTitle, 126), left + 34, top + 83, WHITE);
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
        drawString(fontRendererObj, display(status, 300, ""), left + 8, top + 207, MUTED);
    }

    private String display(String value, int pixels) { return display(value, pixels, "—"); }

    private String display(String value, int pixels, String empty) {
        return value.isEmpty() ? empty : fontRendererObj.trimStringToWidth(value, pixels);
    }
}
