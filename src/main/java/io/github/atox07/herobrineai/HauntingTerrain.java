package io.github.atox07.herobrineai;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import com.mojang.authlib.GameProfile;
import net.minecraft.block.Block;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.init.Blocks;
import net.minecraft.util.ChunkCoordinates;
import net.minecraft.util.MathHelper;
import net.minecraft.world.WorldServer;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.common.util.BlockSnapshot;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.common.util.FakePlayerFactory;
import net.minecraftforge.common.util.ForgeDirection;
import net.minecraftforge.event.ForgeEventFactory;
import net.minecraftforge.event.world.BlockEvent;

final class HauntingTerrain {
    static boolean breakTorch(WorldServer world, EntityPlayerMP player) {
        int radius = MathHelper.clamp_int(Fileset.config().hauntTorchRadius, 1, 8);
        int x = MathHelper.floor_double(player.posX);
        int y = MathHelper.floor_double(player.posY);
        int z = MathHelper.floor_double(player.posZ);
        FakePlayer phantom = phantom(world);
        for (int dy = -radius; dy <= radius; dy++) {
            for (int dx = -radius; dx <= radius; dx++) for (int dz = -radius; dz <= radius; dz++) {
                int px = x + dx, py = y + dy, pz = z + dz;
                if (world.blockExists(px, py, pz) && world.getBlock(px, py, pz) == Blocks.torch
                        && canBreak(world, phantom, px, py, pz, Blocks.torch)) {
                    return world.func_147480_a(px, py, pz, true);
                }
            }
        }
        return false;
    }

    static boolean placeRedstone(WorldServer world, EntityPlayerMP player) {
        FakePlayer phantom = phantom(world);
        int placed = 0;
        for (int attempt = 0; attempt < 8 && placed < 3; attempt++) {
            ChunkCoordinates pos = WorldHaunting.nearbyGround(world, player, 4, 9);
            if (pos == null) break;
            int x = pos.posX, y = pos.posY, z = pos.posZ;
            Block ground = world.getBlock(x, y - 1, z);
            if (ground != Blocks.grass && ground != Blocks.dirt && ground != Blocks.stone
                    && ground != Blocks.sand && ground != Blocks.gravel && ground != Blocks.netherrack) continue;
            if (!world.canMineBlock(phantom, x, y, z) || !ground.canPlaceTorchOnTop(world, x, y - 1, z)) continue;
            BlockSnapshot before = BlockSnapshot.getBlockSnapshot(world, x, y, z);
            if (!world.setBlock(x, y, z, Blocks.redstone_torch, 5, 0)) continue;
            if (ForgeEventFactory.onPlayerBlockPlace(phantom, before, ForgeDirection.UP).isCanceled()) {
                before.restore(true, false);
                continue;
            }
            world.markAndNotifyBlock(x, y, z, null, before.getReplacedBlock(), Blocks.redstone_torch, 3);
            placed++;
        }
        return placed > 0;
    }

    static boolean bareTree(WorldServer world, EntityPlayerMP player) {
        int centerX = MathHelper.floor_double(player.posX);
        int centerY = MathHelper.floor_double(player.posY);
        int centerZ = MathHelper.floor_double(player.posZ);
        FakePlayer phantom = phantom(world);
        for (int radius = 2; radius <= 16; radius++) {
            for (int dx = -radius; dx <= radius; dx++) for (int dz = -radius; dz <= radius; dz++) {
                if (Math.max(Math.abs(dx), Math.abs(dz)) != radius) continue;
                int x = centerX + dx, z = centerZ + dz;
                if (!world.blockExists(x, centerY, z)) continue;
                for (int y = Math.max(1, centerY - 4); y <= Math.min(world.getActualHeight() - 13, centerY + 4); y++) {
                    if (stripTree(world, phantom, x, y, z)) return true;
                }
            }
        }
        return false;
    }

    private static boolean stripTree(WorldServer world, FakePlayer phantom, int x, int y, int z) {
        Block trunk = world.getBlock(x, y, z);
        if (trunk != Blocks.log && trunk != Blocks.log2) return false;
        Block dirt = world.getBlock(x, y - 1, z);
        if (dirt != Blocks.dirt && dirt != Blocks.grass) return false;
        int species = world.getBlockMetadata(x, y, z);
        if ((species & 12) != 0) return false;
        int top = y;
        while (top < y + 9 && world.getBlock(x, top, z) == trunk && world.getBlockMetadata(x, top, z) == species) top++;
        if (top < y + 3 || top >= y + 9) return false;
        Block leaves = trunk == Blocks.log ? Blocks.leaves : Blocks.leaves2;
        List<ChunkCoordinates> canopy = new ArrayList<>();
        for (int yy = Math.max(y + 1, top - 4); yy <= top + 2; yy++) {
            for (int xx = x - 3; xx <= x + 3; xx++) for (int zz = z - 3; zz <= z + 3; zz++) {
                if (!world.blockExists(xx, yy, zz) || world.getBlock(xx, yy, zz) != leaves) continue;
                // Bit 4 marks leaves placed by players rather than generated by a tree.
                if ((world.getBlockMetadata(xx, yy, zz) & 7) == species) canopy.add(new ChunkCoordinates(xx, yy, zz));
            }
        }
        if (canopy.size() < 5) return false;
        for (ChunkCoordinates pos : canopy) {
            if (!canBreak(world, phantom, pos.posX, pos.posY, pos.posZ, leaves)) return false;
        }
        for (ChunkCoordinates pos : canopy) world.setBlockToAir(pos.posX, pos.posY, pos.posZ);
        return true;
    }

    private static boolean canBreak(WorldServer world, FakePlayer phantom, int x, int y, int z, Block block) {
        return world.canMineBlock(phantom, x, y, z)
                && !MinecraftForge.EVENT_BUS.post(new BlockEvent.BreakEvent(x, y, z, world, block,
                        world.getBlockMetadata(x, y, z), phantom));
    }

    private static FakePlayer phantom(WorldServer world) {
        UUID id = UUID.nameUUIDFromBytes(("HerobrineAIHaunting:" + world.provider.dimensionId).getBytes(StandardCharsets.UTF_8));
        return FakePlayerFactory.get(world, new GameProfile(id, "[HerobrineAI]"));
    }

    private HauntingTerrain() {}
}
