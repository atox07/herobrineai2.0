package io.github.atox07.herobrineai;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.inventory.Container;
import net.minecraft.inventory.IInventory;
import net.minecraft.inventory.InventoryBasic;
import net.minecraft.inventory.Slot;
import net.minecraft.item.ItemStack;

public final class ActorContainer extends Container {
    public static final int EQUIPMENT_X = 16, EQUIPMENT_Y = 24, EQUIPMENT_STEP = 31;
    public static final int STORAGE_X = 8, STORAGE_Y = 67;
    public static final int PLAYER_X = 8, PLAYER_Y = 143, HOTBAR_Y = 201;
    private final Actor actor;

    public ActorContainer(EntityPlayer player, Actor actor) {
        this.actor = actor;
        IInventory inventory = player.worldObj.isRemote
                ? new InventoryBasic("HerobrineAI", false, ActorInventory.SIZE) : actor.inventory;
        for (int i = 0; i < ActorInventory.EQUIPMENT; i++) {
            final int slot = i;
            addSlotToContainer(new Slot(inventory, slot, EQUIPMENT_X + slot * EQUIPMENT_STEP, EQUIPMENT_Y) {
                @Override public boolean isItemValid(ItemStack stack) {
                    return ActorInventory.accepts(actor == null ? player : actor, slot, stack);
                }
                @Override public int getSlotStackLimit() { return slot == 0 ? 64 : 1; }
            });
        }
        for (int y = 0; y < 3; y++) for (int x = 0; x < 9; x++) {
            addSlotToContainer(new Slot(inventory, ActorInventory.EQUIPMENT + x + y * 9, STORAGE_X + x * 18, STORAGE_Y + y * 18));
        }
        for (int y = 0; y < 3; y++) for (int x = 0; x < 9; x++) {
            addSlotToContainer(new Slot(player.inventory, x + (y + 1) * 9, PLAYER_X + x * 18, PLAYER_Y + y * 18));
        }
        for (int x = 0; x < 9; x++) addSlotToContainer(new Slot(player.inventory, x, PLAYER_X + x * 18, HOTBAR_Y));
    }

    @Override public boolean canInteractWith(EntityPlayer player) {
        return player.worldObj.isRemote || actor.canEditInventory(player);
    }

    @Override public ItemStack slotClick(int slot, int button, int mode, EntityPlayer player) {
        if (!canInteractWith(player)) return null;
        return super.slotClick(slot, button, mode, player);
    }

    @Override public ItemStack transferStackInSlot(EntityPlayer player, int index) {
        if (!canInteractWith(player) || index < 0 || index >= inventorySlots.size()) return null;
        Slot slot = (Slot) inventorySlots.get(index);
        ItemStack stack = slot.getStack();
        if (stack == null) return null;
        ItemStack original = stack.copy();
        if (index < ActorInventory.SIZE) {
            if (!mergeItemStack(stack, ActorInventory.SIZE, inventorySlots.size(), true)) return null;
        } else {
            for (int i = 1; i < ActorInventory.EQUIPMENT; i++) {
                Slot armor = (Slot) inventorySlots.get(i);
                if (!armor.getHasStack() && armor.isItemValid(stack)) {
                    armor.putStack(stack.splitStack(1));
                    break;
                }
            }
            if (stack.stackSize == original.stackSize
                    && !mergeItemStack(stack, ActorInventory.EQUIPMENT, ActorInventory.SIZE, false)) return null;
        }
        if (stack.stackSize == 0) slot.putStack(null);
        else slot.onSlotChanged();
        slot.onPickupFromSlot(player, stack);
        return original;
    }

    public String title() { return actor == null ? "" : actor.displayTitle(); }
}
