package io.github.atox07.herobrineai;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import net.minecraft.block.Block;
import net.minecraft.command.CommandException;
import net.minecraft.command.ICommandSender;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.init.Blocks;
import net.minecraft.potion.Potion;
import net.minecraft.potion.PotionEffect;
import net.minecraft.tileentity.TileEntitySign;
import net.minecraft.util.MathHelper;
import net.minecraft.world.World;

final class LegacyEvents {
    static final List<String> COMMANDS = Arrays.asList("burn", "curse", "heads", "bury", "cave", "pyramid", "temple", "graveyard");

    static void execute(ICommandSender sender, String[] arguments) {
        String action = arguments[0];
        DirectorCommand.need(arguments, 2, action + " <player>");
        EntityPlayerMP player = net.minecraft.server.MinecraftServer.getServer().getConfigurationManager().func_152612_a(arguments[1]);
        if (player == null) throw new CommandException("Player is unavailable: " + arguments[1]);
        if ("burn".equals(action)) {
            player.setFire(40);
        } else if ("curse".equals(action)) {
            for (Potion potion : Arrays.asList(Potion.confusion, Potion.blindness, Potion.moveSlowdown, Potion.weakness)) {
                player.addPotionEffect(new PotionEffect(potion.id, 1000, 1));
            }
            player.addPotionEffect(new PotionEffect(Potion.poison.id, 50, 1));
        } else {
            build(action, player);
        }
        DirectorCommand.send(sender, "Event " + action + " — " + player.getCommandSenderName());
    }

    private static void build(String action, EntityPlayerMP player) {
        World world = player.worldObj;
        int x = MathHelper.floor_double(player.posX) + 8;
        int z = MathHelper.floor_double(player.posZ) + 8;
        int y = world.getTopSolidOrLiquidBlock(x, z);
        if (y < 8 || y >= world.getActualHeight() - 10) throw new CommandException("No suitable surface near the player.");
        List<Placement> changes = new ArrayList<>();
        switch (action) {
            case "heads":
                for (int offset : new int[] {-2, 0, 2}) changes.add(new Placement(x + offset, y, z, Blocks.skull, 1));
                break;
            case "bury":
                grave(changes, x, y, z);
                break;
            case "cave":
                for (int dz = 0; dz < 7; dz++) {
                    for (int dx = -1; dx <= 1; dx++) {
                        changes.add(new Placement(x + dx, y - 4, z + dz, Blocks.cobblestone));
                        for (int dy = -3; dy <= -1; dy++) changes.add(new Placement(x + dx, y + dy, z + dz, Blocks.air));
                    }
                }
                changes.add(new Placement(x, y - 3, z + 6, Blocks.redstone_torch, 5));
                break;
            case "pyramid":
                for (int layer = 0; layer < 5; layer++) {
                    int radius = 4 - layer;
                    for (int dx = -radius; dx <= radius; dx++) for (int dz = -radius; dz <= radius; dz++) {
                        if (Math.abs(dx) == radius || Math.abs(dz) == radius) {
                            if (dx == 0 && dz == -4 && layer < 2) continue;
                            changes.add(new Placement(x + dx, y + layer, z + dz, Blocks.sandstone));
                        }
                    }
                }
                break;
            case "temple":
                for (int dx = -3; dx <= 3; dx++) for (int dz = -3; dz <= 3; dz++) {
                    changes.add(new Placement(x + dx, y, z + dz, Blocks.stonebrick));
                    changes.add(new Placement(x + dx, y + 4, z + dz, Blocks.stonebrick));
                }
                for (int dx : new int[] {-3, 3}) for (int dz : new int[] {-3, 3}) {
                    for (int dy = 1; dy <= 3; dy++) changes.add(new Placement(x + dx, y + dy, z + dz, Blocks.stonebrick));
                }
                changes.add(new Placement(x, y + 1, z, Blocks.chest));
                break;
            case "graveyard":
                for (int dx : new int[] {-3, 3}) {
                    for (int dz = 0; dz <= 6; dz += 3) grave(changes, x + dx, y, z + dz);
                }
                break;
            default: throw new IllegalArgumentException("Unknown event: " + action);
        }
        for (Placement change : changes) {
            if (!world.blockExists(change.x, change.y, change.z)
                    || !world.canMineBlock(player, change.x, change.y, change.z)
                    || world.getTileEntity(change.x, change.y, change.z) != null
                    || world.getBlock(change.x, change.y, change.z) == Blocks.bedrock) {
                throw new CommandException("Terrain event needs loaded, editable blocks clear of containers and bedrock.");
            }
        }
        for (Placement change : changes) world.setBlock(change.x, change.y, change.z, change.block, change.metadata, 3);
        if (action.equals("bury") || action.equals("graveyard")) {
            for (Placement change : changes) {
                if (change.block != Blocks.standing_sign) continue;
                if (world.getTileEntity(change.x, change.y, change.z) instanceof TileEntitySign) {
                    TileEntitySign sign = (TileEntitySign) world.getTileEntity(change.x, change.y, change.z);
                    sign.signText[1] = "R.I.P.";
                    sign.signText[2] = action.equals("bury") ? player.getCommandSenderName() : "???";
                    sign.markDirty();
                    world.markBlockForUpdate(change.x, change.y, change.z);
                }
            }
            if (action.equals("bury")) player.playerNetServerHandler.setPlayerLocation(x + 0.5, y - 3, z + 0.5, 0, 0);
            else player.playerNetServerHandler.setPlayerLocation(x + 0.5, y + 1, z + 0.5, 0, 0);
        }
    }

    private static void grave(List<Placement> changes, int x, int y, int z) {
        changes.add(new Placement(x, y - 3, z, Blocks.air));
        changes.add(new Placement(x, y - 2, z, Blocks.air));
        changes.add(new Placement(x, y - 1, z, Blocks.stonebrick, 2));
        changes.add(new Placement(x, y, z, Blocks.standing_sign));
    }

    private static final class Placement {
        final int x, y, z, metadata;
        final Block block;

        Placement(int x, int y, int z, Block block) { this(x, y, z, block, 0); }

        Placement(int x, int y, int z, Block block, int metadata) {
            this.x = x;
            this.y = y;
            this.z = z;
            this.block = block;
            this.metadata = metadata;
        }
    }

    private LegacyEvents() {}
}
