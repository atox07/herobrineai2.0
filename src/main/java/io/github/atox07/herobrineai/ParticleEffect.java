package io.github.atox07.herobrineai;

import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import net.minecraft.world.World;

public final class ParticleEffect {
    public static final List<String> NAMES = Arrays.asList("smoke", "largesmoke", "portal",
            "flame", "cloud", "reddust", "spell", "witchMagic", "magicCrit", "crit",
            "enchantmenttable", "happyVillager", "angryVillager", "heart", "note",
            "snowballpoof", "lava", "explode", "mobSpell", "splash", "bubble");
    final String type;
    final int count, interval;
    final double radius, height;
    final long expires;

    ParticleEffect(String type, int count, int interval, double radius, double height, long expires) {
        this.type = normalize(type);
        this.count = Math.max(1, Math.min(24, count));
        this.interval = Math.max(2, Math.min(1200, interval));
        this.radius = Math.max(0, Math.min(8, radius));
        this.height = Math.max(-8, Math.min(8, height));
        this.expires = expires;
    }

    static String normalize(String type) {
        if (type.equalsIgnoreCase("gray") || type.equalsIgnoreCase("grey")) return "smoke";
        if (type.equalsIgnoreCase("purple")) return "#a03cff";
        if (type.matches("#[0-9a-fA-F]{6}")) return type.toLowerCase(Locale.ROOT);
        for (String name : NAMES) if (name.equalsIgnoreCase(type)) return name;
        throw new IllegalArgumentException("Unknown particle: " + type);
    }

    static ParticleEffect defaults() {
        Fileset.Config config = Fileset.config();
        return new ParticleEffect(config.particle, config.count, config.interval, config.radius, 0.9, 0);
    }

    String serialize() {
        return type + "," + count + "," + interval + "," + radius + "," + height + "," + expires;
    }

    static ParticleEffect parse(String record) {
        String[] parts = record.split(",");
        return new ParticleEffect(parts[0], Integer.parseInt(parts[1]), Integer.parseInt(parts[2]),
                Double.parseDouble(parts[3]), Double.parseDouble(parts[4]), Long.parseLong(parts[5]));
    }

    void render(Actor actor) {
        World world = actor.worldObj;
        boolean colored = type.startsWith("#");
        int rgb = colored ? Integer.parseInt(type.substring(1), 16) : 0;
        for (int i = 0; i < count; i++) {
            double angle = world.rand.nextDouble() * 2 * Math.PI;
            double distance = world.rand.nextDouble() * radius;
            world.spawnParticle(colored ? "mobSpell" : type,
                    actor.posX + Math.cos(angle) * distance,
                    actor.posY + height + (world.rand.nextDouble() - 0.5) * radius,
                    actor.posZ + Math.sin(angle) * distance,
                    (rgb >> 16 & 255) / 255.0, (rgb >> 8 & 255) / 255.0, (rgb & 255) / 255.0);
        }
    }
}
