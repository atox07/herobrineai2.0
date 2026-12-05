package io.github.atox07.herobrineai;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityCreature;
import net.minecraft.entity.effect.EntityLightningBolt;
import net.minecraft.entity.boss.IBossDisplayData;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.SharedMonsterAttributes;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.ChatComponentText;
import net.minecraft.util.DamageSource;
import net.minecraft.util.IChatComponent;
import net.minecraft.util.EnumChatFormatting;
import net.minecraft.world.World;
import net.minecraft.world.WorldServer;

public final class Actor extends EntityCreature implements IBossDisplayData {
    public enum Mode { MANUAL, AUTONOMOUS, IDLE, FOLLOW, HOSTILE, PASSIVE, FLOATING, SCRIPTED }

    private static final int SKIN_HASH = 20;
    private static final int SCALE = 21;
    private static final int EFFECTS = 22;
    private static final int VISUAL_FLAGS = 23;
    private static final int TITLE = 24;
    private static final int PERFORMER = 25;
    private static final int HIDDEN = 1;
    private static final int SNEAK = 2;
    private static final int USE = 4;
    private static final int SHOW_NAME = 8;
    private static final int AIRBORNE = 16;
    private static final int FROZEN = 32;
    private static final int BOSS_BAR = 64;

    public String profileId = "steve";
    public String alias = "";
    public String title = "Steve";
    public String nameColor = "white", chatColor = "white";
    public Mode mode = Mode.MANUAL;
    public boolean floating, frozen, invulnerable, gravity = true;
    boolean ephemeral;
    boolean replaying;
    ItemStack replayOriginalHand;
    final ActorInventory inventory = new ActorInventory(this);
    private boolean running;
    public String target = "", look = "";
    private UUID uniqueTarget;
    private double damage = 4;
    private int meleeCooldown;
    private boolean moving;
    private double destinationX, destinationY, destinationZ;
    private double flightX, flightY, flightZ;
    private int lightningInterval, explosionInterval;
    private long nextLightning, nextExplosion;
    private float explosionStrength;
    private boolean explosionBreaksBlocks;
    private String seenEffects = "";
    private final List<ParticleEffect> particles = new ArrayList<>();
    private boolean hauntHidden;

    public Actor(World world) {
        super(world);
        setSize(0.6F, 1.8F);
        func_110163_bv();
    }

    @Override protected void entityInit() {
        super.entityInit();
        dataWatcher.addObject(SKIN_HASH, "");
        dataWatcher.addObject(SCALE, 1.0F);
        dataWatcher.addObject(EFFECTS, "");
        dataWatcher.addObject(VISUAL_FLAGS, (byte) (SHOW_NAME | AIRBORNE));
        dataWatcher.addObject(TITLE, "Steve");
        dataWatcher.addObject(PERFORMER, -1);
    }

    @Override protected boolean isAIEnabled() { return true; }
    @Override protected boolean canDespawn() { return false; }
    @Override public boolean canBePushed() { return false; }
    @Override public void applyEntityCollision(Entity other) {}
    @Override protected void collideWithNearbyEntities() {}

    @Override public void onStruckByLightning(EntityLightningBolt bolt) {
        if (!invulnerable) super.onStruckByLightning(bolt);
    }
    @Override public boolean canBeCollidedWith() { return !hidden() && super.canBeCollidedWith(); }
    @Override public boolean attackEntityFrom(DamageSource source, float amount) {
        return (!invulnerable && !hidden()) && super.attackEntityFrom(source, amount);
    }

    public String skinHash() { return dataWatcher.getWatchableObjectString(SKIN_HASH); }
    public String displayTitle() { return dataWatcher.getWatchableObjectString(TITLE); }
    @Override public IChatComponent func_145748_c_() { return new ChatComponentText(displayTitle()); }
    public float actorScale() { return dataWatcher.getWatchableObjectFloat(SCALE); }
    public boolean hidden() { return flag(HIDDEN); }
    public boolean usingItem() { return flag(USE); }
    public void previewSkin(String hash) {
        if (worldObj.isRemote) dataWatcher.updateObject(SKIN_HASH, hash);
    }

    public boolean showsName() { return flag(SHOW_NAME); }
    public boolean showsBossBar() { return flag(BOSS_BAR); }
    public int performerId() { return dataWatcher.getWatchableObjectInt(PERFORMER); }
    void showName(boolean visible) { flag(SHOW_NAME, visible); }
    void showBossBar(boolean visible) { flag(BOSS_BAR, visible); }

    Actor recordingDouble(int performer) {
        Actor copy = appearanceDouble();
        copy.dataWatcher.updateObject(PERFORMER, performer);
        return copy;
    }

    Actor appearanceDouble() {
        Actor copy = new Actor(worldObj);
        copy.title = title;
        copy.nameColor = nameColor;
        copy.refreshTitle();
        copy.updateSkin(skinId);
        copy.scale(actorScale());
        copy.showName(showsName());
        copy.particles.addAll(particles);
        copy.syncParticles();
        copy.ephemeral = true;
        copy.invulnerable = true;
        copy.floating = true;
        copy.frozen = true;
        copy.syncMotion();
        for (int slot = 0; slot < ActorInventory.EQUIPMENT; slot++) {
            ItemStack equipment = getEquipmentInSlot(slot);
            if (equipment != null) copy.setCurrentItemOrArmor(slot, equipment.copy());
        }
        return copy;
    }

    private boolean flag(int flag) { return (dataWatcher.getWatchableObjectByte(VISUAL_FLAGS) & flag) != 0; }

    private void flag(int flag, boolean value) {
        int flags = dataWatcher.getWatchableObjectByte(VISUAL_FLAGS);
        dataWatcher.updateObject(VISUAL_FLAGS, (byte) (value ? flags | flag : flags & ~flag));
    }

    public void sneak(boolean value) {
        setSneaking(value);
        flag(SNEAK, value);
    }

    public void use(boolean value) { flag(USE, value); }

    public void run(boolean value) {
        running = value;
        setSprinting(value);
    }

    void applyProfile(String id, Fileset.CharacterProfile profile) {
        profileId = id;
        title = profile.name == null || profile.name.trim().isEmpty() ? Fileset.title(id) : profile.name;
        if (title.length() > 64) title = title.substring(0, 64);
        nameColor = profile.nameColor;
        chatColor = profile.chatColor;
        refreshTitle();
        invulnerable = profile.invulnerable;
        floating = profile.floating;
        mode = Mode.valueOf(profile.mode.toUpperCase(Locale.ROOT));
        flag(SHOW_NAME, profile.showName);
        scale(profile.scale);
        setVitals(clamp(profile.health, 1, 1024), null);
        getEntityAttribute(SharedMonsterAttributes.movementSpeed).setBaseValue(clamp(profile.speed, 0.02, 1));
        damage = clamp(profile.damage, 0, 100);
        updateSkin(profile.skin == null ? id : profile.skin);
        if (profile.equipment != null) {
            for (String slot : profile.equipment.keySet()) equip(slot, profile.equipment.get(slot));
        }
        if (profile.particles != null) {
            for (String particle : profile.particles) {
                ParticleEffect defaults = ParticleEffect.defaults();
                setParticle(new ParticleEffect(particle, defaults.count, defaults.interval, defaults.radius, defaults.height, 0), true);
            }
        }
    }

    void prepareSpawn(boolean hover) {
        floating |= hover;
        if ((floating || mode == Mode.FLOATING) && particles.isEmpty()) {
            setParticle(ParticleEffect.defaults(), false);
        }
        syncMotion();
    }

    void syncMotion() {
        flag(AIRBORNE, airborne());
        flag(FROZEN, frozen || replaying);
    }

    void setVitals(double maximum, Float current) {
        getEntityAttribute(SharedMonsterAttributes.maxHealth).setBaseValue(maximum);
        setHealth(current == null ? getMaxHealth() : current);
    }

    static double clamp(double value, double min, double max) {
        if (Double.isNaN(value) || Double.isInfinite(value)) return min;
        return Math.max(min, Math.min(max, value));
    }

    static String color(String name) {
        if (name != null) {
            for (EnumChatFormatting format : EnumChatFormatting.values()) {
                if (format.getFriendlyName().equalsIgnoreCase(name)) return format.toString();
            }
        }
        return EnumChatFormatting.WHITE.toString();
    }

    void refreshTitle() {
        dataWatcher.updateObject(TITLE, color(nameColor) + title + EnumChatFormatting.RESET);
    }

    private String skinId = "steve";

    void refreshSkin() { updateSkin(skinId); }

    void updateSkin(String key) {
        skinId = key;
        dataWatcher.updateObject(SKIN_HASH, Fileset.skinHash(key));
    }

    void scale(double value) {
        float size = (float) clamp(value, 0.25, 4);
        dataWatcher.updateObject(SCALE, size);
        setSize(0.6F * size, 1.8F * size);
    }

    boolean canEditInventory(EntityPlayer player) {
        return !ephemeral && !replaying && isEntityAlive() && addedToChunk && worldObj == player.worldObj
                && player.canCommandSenderUseCommand(2, "hb");
    }

    void removeByCommand() {
        HerobrineAI.RECORDINGS.stop(this);
        if (!ephemeral) inventory.dropAll();
        setDead();
    }

    @Override protected void dropEquipment(boolean recentlyHit, int looting) {
        if (!ephemeral) {
            HerobrineAI.RECORDINGS.stop(this);
            inventory.dropAll();
        }
    }

    void equip(String slot, String itemId) {
        if (replaying) throw new IllegalStateException("Wait for playback to finish before changing equipment.");
        List<String> slots = java.util.Arrays.asList("hand", "boots", "legs", "chest", "head");
        int index = slots.indexOf(slot);
        if (index < 0) throw new IllegalArgumentException("Slot: hand, boots, legs, chest, head");
        Item item = "none".equals(itemId) ? null : (Item) Item.itemRegistry.getObject(itemId);
        if (item == null && !"none".equals(itemId)) throw new IllegalArgumentException("Unknown item: " + itemId);
        ItemStack previous = getEquipmentInSlot(index);
        setCurrentItemOrArmor(index, item == null ? null : new ItemStack(item));
        if (previous != null) inventory.stowOrDrop(previous);
    }

    public void setParticle(ParticleEffect effect, boolean append) {
        if (!append) particles.clear();
        if (effect != null) {
            Iterator<ParticleEffect> each = particles.iterator();
            while (each.hasNext()) if (each.next().type.equals(effect.type)) each.remove();
            if (particles.size() >= 4) throw new IllegalArgumentException("Maximum four particle layers");
            particles.add(effect);
        }
        syncParticles();
    }

    private void syncParticles() {
        StringBuilder text = new StringBuilder();
        for (ParticleEffect effect : particles) {
            if (text.length() != 0) text.append(';');
            text.append(effect.serialize());
        }
        dataWatcher.updateObject(EFFECTS, text.toString());
    }

    private void readParticles(String encoded) {
        particles.clear();
        if (!encoded.isEmpty()) {
            for (String record : encoded.split(";")) particles.add(ParticleEffect.parse(record));
        }
    }

    void visibility(boolean visible) {
        if (hidden() == !visible) return;
        burst();
        flag(HIDDEN, !visible);
        setInvisible(!visible);
        if (!visible) stop();
    }

    void burst() {
        if (!(worldObj instanceof WorldServer)) return;
        ((WorldServer) worldObj).func_147487_a("largesmoke", posX, posY + 0.9, posZ, 12, 0.35, 0.65, 0.35, 0.01);
        worldObj.playSoundAtEntity(this, "mob.endermen.portal", 0.7F, 0.95F);
    }

    void stop() {
        moving = false;
        target = "";
        uniqueTarget = null;
        look = "";
        hauntHidden = false;
        getNavigator().clearPathEntity();
        motionX = motionY = motionZ = 0;
        mode = Mode.MANUAL;
    }

    void moveTo(double x, double y, double z) {
        stop();
        moving = true;
        destinationX = x;
        destinationY = y;
        destinationZ = z;
    }

    void pursue(Mode newMode, EntityLivingBase entity) {
        stop();
        mode = newMode;
        if (mode == Mode.FOLLOW || mode == Mode.HOSTILE) {
            frozen = false;
            syncMotion();
        }
        uniqueTarget = entity.getUniqueID();
        target = entity instanceof EntityPlayer ? entity.getCommandSenderName() : "";
    }

    private EntityLivingBase targetEntity() {
        if (!target.isEmpty()) return worldObj.getPlayerEntityByName(target);
        if (uniqueTarget == null) return null;
        for (Actor actor : DirectorCommand.actors(worldObj)) {
            if (uniqueTarget.equals(actor.getUniqueID())) return actor;
        }
        return null;
    }

    private boolean airborne() {
        return worldObj.isRemote ? flag(AIRBORNE) : floating || !gravity || mode == Mode.FLOATING;
    }

    @Override public void moveEntityWithHeading(float strafe, float forward) {
        boolean held = worldObj.isRemote ? flag(FROZEN) : frozen || replaying;
        if (!held && !airborne()) {
            super.moveEntityWithHeading(strafe, forward);
            return;
        }
        if (!held && !worldObj.isRemote && mode != Mode.IDLE) moveEntity(flightX, flightY, flightZ);
        motionX = motionY = motionZ = 0;
        fallDistance = 0;
    }

    void lightning() {
        worldObj.addWeatherEffect(new EntityLightningBolt(worldObj, posX, posY, posZ));
    }

    void explode(float strength, boolean breakBlocks) {
        worldObj.newExplosion(this, posX, posY, posZ, strength, false, breakBlocks);
    }

    void lightningLoop(int interval) {
        lightningInterval = interval;
        nextLightning = worldObj.getTotalWorldTime();
    }

    void explosionLoop(int interval, float strength, boolean breakBlocks) {
        explosionInterval = interval;
        explosionStrength = strength;
        explosionBreaksBlocks = breakBlocks;
        nextExplosion = worldObj.getTotalWorldTime();
    }

    private void tickEffects() {
        if (hidden() || !isEntityAlive()) return;
        long now = worldObj.getTotalWorldTime();
        if (lightningInterval > 0 && now >= nextLightning) {
            nextLightning = now + lightningInterval;
            lightning();
        }
        if (explosionInterval > 0 && now >= nextExplosion) {
            nextExplosion = now + explosionInterval;
            explode(explosionStrength, explosionBreaksBlocks);
        }
    }

    @Override public void onLivingUpdate() {
        if (worldObj.isRemote) {
            float scale = actorScale();
            if (Math.abs(width - 0.6F * scale) > 0.001F) setSize(0.6F * scale, 1.8F * scale);
            String encoded = dataWatcher.getWatchableObjectString(EFFECTS);
            if (!encoded.equals(seenEffects)) {
                seenEffects = encoded;
                readParticles(encoded);
            }
            if (!hidden()) for (ParticleEffect effect : particles) {
                if (ticksExisted % effect.interval == 0) effect.render(this);
            }
        } else {
            if (ticksExisted % 20 == 0 && particles.removeIf(
                    effect -> effect.expires > 0 && worldObj.getTotalWorldTime() >= effect.expires)) syncParticles();
            flightX = flightY = flightZ = 0;
            if (!replaying) direct();
            syncMotion();
        }
        double startX = posX, startZ = posZ;
        super.onLivingUpdate();
        if (!worldObj.isRemote) tickEffects();
        else if (airborne() || flag(FROZEN)) {
            double dx = posX - startX, dz = posZ - startZ;
            float stride = (float) Math.min(1, Math.sqrt(dx * dx + dz * dz) * 4);
            prevLimbSwingAmount = limbSwingAmount;
            limbSwingAmount += (stride - limbSwingAmount) * 0.4F;
            limbSwing += limbSwingAmount;
        }
    }

    private void direct() {
        if (meleeCooldown > 0) meleeCooldown--;
        if (!look.isEmpty()) {
            EntityLivingBase subject = DirectorCommand.findTarget(worldObj, look);
            if (subject != null) face(subject);
        }
        if (frozen || mode == Mode.IDLE) {
            getNavigator().clearPathEntity();
            return;
        }
        if (hidden() && !hauntHidden) return;
        if (moving) {
            if (travel(destinationX, destinationY, destinationZ, airborne() ? 0.006 : 0.45)) moving = false;
            return;
        }
        if (mode != Mode.FOLLOW && mode != Mode.HOSTILE && mode != Mode.AUTONOMOUS) return;
        EntityLivingBase subject = targetEntity();
        if (subject == null && mode == Mode.AUTONOMOUS && uniqueTarget == null) {
            subject = worldObj.getClosestPlayerToEntity(this, 24);
        }
        if (subject == null || subject.isDead) {
            getNavigator().clearPathEntity();
            return;
        }
        face(subject);
        if (mode == Mode.AUTONOMOUS) {
            haunt(subject);
            return;
        }
        if (mode == Mode.FOLLOW) {
            travel(subject.posX, subject.posY, subject.posZ, 2.5);
            return;
        }
        if (travel(subject.posX, subject.posY, subject.posZ, 1.8) && meleeCooldown == 0) {
            swingItem();
            subject.attackEntityFrom(DamageSource.causeMobDamage(this), (float) damage);
            meleeCooldown = 20;
        }
    }

    private void haunt(EntityLivingBase subject) {
        if (ticksExisted % 100 != 0) return;
        if (!hidden() && getDistanceSqToEntity(subject) < 16) {
            visibilityForHaunt(false);
            return;
        }
        if (!hidden() && getDistanceSqToEntity(subject) < 144) {
            worldObj.playSoundAtEntity(this, "ambient.cave.cave", 0.45F, 0.8F);
            return;
        }
        double angle = Math.toRadians(subject.rotationYaw + 160 + rand.nextInt(40));
        double x = subject.posX - Math.sin(angle) * 7;
        double z = subject.posZ + Math.cos(angle) * 7;
        for (int offset = 2; offset >= -4; offset--) {
            int y = net.minecraft.util.MathHelper.floor_double(subject.posY) + offset;
            int blockX = net.minecraft.util.MathHelper.floor_double(x);
            int blockZ = net.minecraft.util.MathHelper.floor_double(z);
            if (worldObj.getBlock(blockX, y - 1, blockZ).getMaterial().blocksMovement()
                    && worldObj.isAirBlock(blockX, y, blockZ) && worldObj.isAirBlock(blockX, y + 1, blockZ)) {
                setPositionAndUpdate(x, y, z);
                visibilityForHaunt(true);
                return;
            }
        }
    }

    private void visibilityForHaunt(boolean visible) {
        burst();
        flag(HIDDEN, !visible);
        setInvisible(!visible);
        hauntHidden = !visible;
    }

    private void face(EntityLivingBase entity) {
        double dx = entity.posX - posX, dz = entity.posZ - posZ;
        double dy = entity.posY + entity.getEyeHeight() - posY - getEyeHeight();
        float yaw = (float) Math.toDegrees(Math.atan2(dz, dx)) - 90;
        float pitch = (float) -Math.toDegrees(Math.atan2(dy, Math.sqrt(dx * dx + dz * dz)));
        if (airborne() || frozen) {
            rotationYaw = rotationYawHead = renderYawOffset = turnToward(rotationYawHead, yaw, 40);
            rotationPitch = turnToward(rotationPitch, pitch, 35);
        }
        getLookHelper().setLookPositionWithEntity(entity, 40, 35);
    }

    private static float turnToward(float current, float target, float maximum) {
        float delta = net.minecraft.util.MathHelper.wrapAngleTo180_float(target - current);
        return current + Math.max(-maximum, Math.min(maximum, delta));
    }

    private boolean travel(double x, double y, double z, double distance) {
        double dx = x - posX, dy = y - posY, dz = z - posZ;
        double length = Math.sqrt(dx * dx + dy * dy + dz * dz);
        if (length <= distance) {
            getNavigator().clearPathEntity();
            return true;
        }
        float speed = running ? 1.55F : 1.0F;
        if (airborne()) {
            double step = Math.min(length, speed * getEntityAttribute(SharedMonsterAttributes.movementSpeed).getAttributeValue());
            flightX = dx * step / length;
            flightY = dy * step / length;
            flightZ = dz * step / length;
            if (Math.abs(dx) + Math.abs(dz) > 0.01) {
                rotationYaw = (float) (Math.atan2(dz, dx) * 180 / Math.PI) - 90;
                if (look.isEmpty() && mode != Mode.FOLLOW && mode != Mode.HOSTILE) rotationYawHead = rotationYaw;
            }
        } else if (ticksExisted % 10 == 0) {
            getNavigator().tryMoveToXYZ(x, y, z, speed);
        }
        return false;
    }

    @Override public boolean writeToNBTOptional(NBTTagCompound tag) {
        return !ephemeral && super.writeToNBTOptional(tag);
    }

    @Override public void writeEntityToNBT(NBTTagCompound tag) {
        ItemStack playbackHand = getHeldItem();
        if (replaying) setCurrentItemOrArmor(0, replayOriginalHand);
        try {
            super.writeEntityToNBT(tag);
        } finally {
            if (replaying) setCurrentItemOrArmor(0, playbackHand);
        }
        inventory.save(tag);
        tag.setString("Profile", profileId);
        tag.setString("Skin", skinId);
        tag.setString("Alias", alias);
        tag.setString("Title", title);
        tag.setString("NameColor", nameColor == null ? "white" : nameColor);
        tag.setString("ChatColor", chatColor == null ? "white" : chatColor);
        tag.setString("Mode", mode.name());
        tag.setString("Target", target);
        tag.setString("Look", look);
        if (uniqueTarget != null) tag.setString("TargetUUID", uniqueTarget.toString());
        tag.setBoolean("Floating", floating);
        tag.setBoolean("Gravity", gravity);
        tag.setBoolean("Frozen", frozen);
        tag.setBoolean("InvulnerableActor", invulnerable);
        tag.setBoolean("Running", running);
        tag.setBoolean("HauntHidden", hauntHidden);
        tag.setBoolean("Moving", moving);
        tag.setDouble("DestinationX", destinationX);
        tag.setDouble("DestinationY", destinationY);
        tag.setDouble("DestinationZ", destinationZ);
        tag.setDouble("Damage", damage);
        tag.setFloat("Scale", actorScale());
        tag.setByte("VisualFlags", dataWatcher.getWatchableObjectByte(VISUAL_FLAGS));
        tag.setString("ParticleLayers", dataWatcher.getWatchableObjectString(EFFECTS));
    }

    @Override public void readEntityFromNBT(NBTTagCompound tag) {
        super.readEntityFromNBT(tag);
        inventory.load(tag);
        if (!tag.hasKey("Profile")) return;
        profileId = tag.getString("Profile");
        alias = tag.getString("Alias");
        title = tag.getString("Title");
        nameColor = tag.getString("NameColor");
        chatColor = tag.getString("ChatColor");
        mode = Mode.valueOf(tag.getString("Mode"));
        target = tag.getString("Target");
        look = tag.getString("Look");
        if (tag.hasKey("TargetUUID")) uniqueTarget = UUID.fromString(tag.getString("TargetUUID"));
        floating = tag.getBoolean("Floating");
        gravity = tag.getBoolean("Gravity");
        frozen = tag.getBoolean("Frozen");
        invulnerable = tag.getBoolean("InvulnerableActor");
        hauntHidden = tag.getBoolean("HauntHidden");
        moving = tag.getBoolean("Moving");
        destinationX = tag.getDouble("DestinationX");
        destinationY = tag.getDouble("DestinationY");
        destinationZ = tag.getDouble("DestinationZ");
        damage = tag.getDouble("Damage");
        dataWatcher.updateObject(VISUAL_FLAGS, tag.getByte("VisualFlags"));
        setInvisible(hidden());
        setSneaking(flag(SNEAK));
        run(tag.getBoolean("Running"));
        refreshTitle();
        scale(tag.getFloat("Scale"));
        updateSkin(tag.getString("Skin"));
        readParticles(tag.getString("ParticleLayers"));
        syncParticles();
        syncMotion();
    }
}
