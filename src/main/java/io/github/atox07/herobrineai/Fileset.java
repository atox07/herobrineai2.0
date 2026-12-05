package io.github.atox07.herobrineai;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;
import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.stream.MemoryCacheImageInputStream;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

public final class Fileset {
    private static final Gson JSON = new GsonBuilder().setPrettyPrinting().create();
    private static final Logger LOG = LogManager.getLogger("HerobrineAI");
    private static final String[] DEFAULTS = {"herobrine", "entity303", "null", "steve"};
    private static final String[] DIRECTORIES = {"skins", "characters", "dialogues", "scenes", "recordings"};
    private static Path root;
    private static Config config = new Config();
    private static final Map<String, String> skins = new TreeMap<>();
    private static final Map<String, FileStamp> stamps = new TreeMap<>();
    private static final Map<String, byte[]> skinsByHash = new LinkedHashMap<>();
    private static final String FALLBACK = "steve";

    public static class Config {
        public int maxActors = 64;
        public String particle = "smoke";
        public int count = 6;
        public int interval = 8;
        public double radius = 0.45;
        public double hoverHeight = 1.4;
        public boolean hauntTorches = true;
        public boolean hauntWolves = true;
        public boolean hauntBats = true;
        public boolean hauntLightning = false;
        public boolean hauntRedstone = true;
        public boolean hauntLeaflessTrees = true;
        public boolean hauntJumpscares = true;
        public int hauntTorchRadius = 5;
    }

    public static final class CharacterProfile {
        public String name, skin, nameColor = "white", chatColor = "white", mode = "manual";
        public double health = 20, damage = 4, speed = 0.25, scale = 1;
        public boolean invulnerable, floating, showName = true;
        public Map<String, String> equipment;
        public List<String> particles;
    }

    private static final class FileStamp {
        final long size;
        final java.nio.file.attribute.FileTime modified;

        FileStamp(Path file) throws IOException {
            size = Files.size(file);
            modified = Files.getLastModifiedTime(file);
        }

        boolean matches(FileStamp other) {
            return other != null && size == other.size && modified.equals(other.modified);
        }
    }

    static void init(Path gameDirectory) {
        root = gameDirectory.resolve("mods").resolve("HerobrineAI");
        try {
            for (String directory : DIRECTORIES) {
                Files.createDirectories(root.resolve(directory));
            }
            importLegacy(gameDirectory.resolve("HerobrineAI"));
            for (String skin : DEFAULTS) {
                Path target = root.resolve("skins").resolve(skin + ".png");
                if (!Files.exists(target)) {
                    try (InputStream input = Fileset.class.getResourceAsStream("/assets/herobrineai/skins/" + skin + ".png")) {
                        Files.copy(input, target);
                    }
                }
            }
            if (!Files.exists(root.resolve("config.json"))) write(root.resolve("config.json"), new Config());
        } catch (IOException error) {
            LOG.error("Cannot initialize " + root, error);
        }
        reload();
        LOG.info("HerobrineAI files: {}", root.toAbsolutePath());
    }

    private static void importLegacy(Path legacy) {
        Path imported = root.resolve(".legacy-imported");
        if (Files.exists(imported) || !Files.isDirectory(legacy, LinkOption.NOFOLLOW_LINKS)) return;
        try {
            importFile(legacy.resolve("config.json"), root.resolve("config.json"));
            for (String directory : DIRECTORIES) {
                Path source = legacy.resolve(directory);
                if (!Files.isDirectory(source, LinkOption.NOFOLLOW_LINKS)) continue;
                try (DirectoryStream<Path> files = Files.newDirectoryStream(source)) {
                    for (Path file : files) importFile(file, root.resolve(directory).resolve(file.getFileName()));
                }
            }
            Files.createFile(imported);
        } catch (IOException error) {
            LOG.warn("Could not import all HerobrineAI files from " + legacy, error);
        }
    }

    private static void importFile(Path source, Path target) throws IOException {
        if (Files.isRegularFile(source, LinkOption.NOFOLLOW_LINKS) && !Files.exists(target)) {
            Files.copy(source, target);
        }
    }

    static void reload() {
        try {
            Config loaded = JSON.fromJson(read(root.resolve("config.json")), Config.class);
            if (loaded != null) config = loaded;
        } catch (IOException | RuntimeException error) {
            LOG.warn("Cannot read config.json. Keeping previous settings.", error);
        }
        synchronized (Fileset.class) {
            stamps.clear();
            refresh();
        }
    }

    static Config config() { return config; }

    static synchronized void refresh() {
        List<String> present = new ArrayList<>();
        for (String id : names("skins", ".png")) {
            Path path = file("skins", id, ".png");
            present.add(id);
            try {
                FileStamp stamp = new FileStamp(path);
                if (stamp.matches(stamps.get(id))) continue;
                stamps.put(id, stamp);
                skins.remove(id);
                if (stamp.size > 256 * 1024) throw new IOException("skin exceeds 256 KiB");
                byte[] png = encodeSkin(decodeSkin(Files.readAllBytes(path)));
                String hash = hash(png);
                skins.put(id, hash);
                skinsByHash.put(hash, png);
            } catch (IOException | RuntimeException error) {
                LOG.warn("Skipping skin " + id + ": " + error.getMessage());
            }
        }
        stamps.keySet().retainAll(present);
        skins.keySet().retainAll(present);
        if (skinsByHash.size() > 512) skinsByHash.keySet().retainAll(skins.values());
    }

    public static BufferedImage decodeSkin(byte[] bytes) throws IOException {
        ImageReader reader = ImageIO.getImageReadersByFormatName("png").next();
        try (MemoryCacheImageInputStream stream = new MemoryCacheImageInputStream(new ByteArrayInputStream(bytes))) {
            reader.setInput(stream);
            int height = reader.getHeight(0);
            if (reader.getWidth(0) != 64 || (height != 32 && height != 64)) {
                throw new IOException("expected a 64x32 or 64x64 PNG");
            }
            return reader.read(0);
        } finally {
            reader.dispose();
        }
    }

    private static byte[] encodeSkin(BufferedImage source) throws IOException {
        BufferedImage normalized = new BufferedImage(64, source.getHeight(), BufferedImage.TYPE_INT_ARGB);
        normalized.setRGB(0, 0, 64, source.getHeight(),
                source.getRGB(0, 0, 64, source.getHeight(), null, 0, 64), 0, 64);
        ByteArrayOutputStream data = new ByteArrayOutputStream();
        ImageIO.write(normalized, "png", data);
        return data.toByteArray();
    }

    public static String hash(byte[] bytes) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(bytes);
            StringBuilder result = new StringBuilder(64);
            for (byte value : digest) {
                int unsigned = value & 255;
                result.append(Character.forDigit(unsigned >>> 4, 16));
                result.append(Character.forDigit(unsigned & 15, 16));
            }
            return result.toString();
        } catch (NoSuchAlgorithmException error) {
            throw new IllegalStateException(error);
        }
    }

    static synchronized byte[] skinByHash(String hash) { return skinsByHash.get(hash); }

    static synchronized String skinHash(String id) { return skins.getOrDefault(id, skins.getOrDefault(FALLBACK, "")); }

    static synchronized Map<String, String> catalog() { return new TreeMap<>(skins); }

    static List<String> names(String directory, String suffix) {
        List<String> names = new ArrayList<>();
        try (DirectoryStream<Path> entries = Files.newDirectoryStream(root.resolve(directory), "*" + suffix)) {
            for (Path entry : entries) {
                String filename = entry.getFileName().toString();
                String key = filename.substring(0, filename.length() - suffix.length());
                if (validId(key) && Files.isRegularFile(entry)) names.add(key);
            }
        } catch (IOException error) {
            LOG.warn("Cannot list " + directory, error);
        }
        java.util.Collections.sort(names);
        return names;
    }

    static boolean validId(String id) { return id != null && id.matches("[a-zA-Z0-9_-]{1,48}"); }

    static Path file(String directory, String id, String suffix) {
        if (!validId(id)) throw new IllegalArgumentException("Invalid ID: " + id);
        return root.resolve(directory).resolve(id + suffix);
    }

    static CharacterProfile profile(String id) throws IOException {
        Path path = file("characters", id, ".json");
        if (Files.exists(path)) {
            CharacterProfile profile = JSON.fromJson(read(path), CharacterProfile.class);
            if (profile == null) throw new IOException("Empty profile: " + id);
            return profile;
        }
        return new CharacterProfile();
    }

    static JsonObject readTimeline(String directory, String id) throws IOException {
        Path path = file(directory, id, ".json");
        return Files.exists(path) ? read(path) : null;
    }

    static void writeTimeline(String directory, String id, JsonObject timeline) throws IOException {
        write(file(directory, id, ".json"), timeline);
    }

    private static JsonObject read(Path path) throws IOException {
        if (Files.size(path) > 1024 * 1024) throw new IOException("JSON file exceeds 1 MiB: " + path.getFileName());
        try (Reader reader = Files.newBufferedReader(path, StandardCharsets.UTF_8)) {
            return new JsonParser().parse(reader).getAsJsonObject();
        }
    }

    private static void write(Path path, Object data) throws IOException {
        Path temporary = Files.createTempFile(path.getParent(), "hb-", ".tmp");
        try {
            Files.write(temporary, JSON.toJson(data).getBytes(StandardCharsets.UTF_8));
            Files.move(temporary, path, StandardCopyOption.REPLACE_EXISTING);
        } finally {
            Files.deleteIfExists(temporary);
        }
    }

    static String title(String id) {
        if ("entity303".equalsIgnoreCase(id)) return "Entity303";
        return id.substring(0, 1).toUpperCase(Locale.ROOT) + id.substring(1);
    }

    private Fileset() {}
}
