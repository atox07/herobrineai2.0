package io.github.atox07.herobrineai;

import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.inventory.IInventory;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;

final class ActorInventory implements IInventory {
    static final int EQUIPMENT = 5;
    static final int SIZE = EQUIPMENT + 27;
    private final Actor actor;
    private final ItemStack[] storage = new ItemStack[SIZE - EQUIPMENT];

    ActorInventory(Actor actor) { this.actor = actor; }

    @Override public int getSizeInventory() { return SIZE; }

    @Override public ItemStack getStackInSlot(int slot) {
        return slot < EQUIPMENT ? actor.getEquipmentInSlot(slot) : storage[slot - EQUIPMENT];
    }

    @Override public ItemStack decrStackSize(int slot, int amount) {
        ItemStack stack = getStackInSlot(slot);
        if (stack == null) return null;
        if (stack.stackSize <= amount) return getStackInSlotOnClosing(slot);
        return stack.splitStack(amount);
    }

    @Override public ItemStack getStackInSlotOnClosing(int slot) {
        ItemStack stack = getStackInSlot(slot);
        setInventorySlotContents(slot, null);
        return stack;
    }

    @Override public void setInventorySlotContents(int slot, ItemStack stack) {
        if (slot < EQUIPMENT) actor.setCurrentItemOrArmor(slot, stack);
        else storage[slot - EQUIPMENT] = stack;
    }

    @Override public String getInventoryName() { return actor.displayTitle(); }
    @Override public boolean hasCustomInventoryName() { return true; }
    @Override public int getInventoryStackLimit() { return 64; }
    @Override public void markDirty() {} // Entity NBT and equipment are saved and tracked by the world.
    @Override public boolean isUseableByPlayer(EntityPlayer player) { return actor.canEditInventory(player); }
    @Override public void openInventory() {}
    @Override public void closeInventory() {}
    @Override public boolean isItemValidForSlot(int slot, ItemStack stack) { return accepts(actor, slot, stack); }

    static boolean accepts(Entity wearer, int slot, ItemStack stack) {
        return slot == 0 || slot >= EQUIPMENT || stack.getItem().isValidArmor(stack, 4 - slot, wearer);
    }

    void stowOrDrop(ItemStack stack) {
        for (int i = 0; i < storage.length; i++) {
            if (storage[i] == null) {
                storage[i] = stack;
                return;
            }
        }
        actor.entityDropItem(stack, 0);
    }

    void dropAll() {
        for (int i = 0; i < SIZE; i++) {
            ItemStack stack = getStackInSlotOnClosing(i);
            if (stack != null) actor.entityDropItem(stack, 0);
        }
    }

    void save(NBTTagCompound root) {
        NBTTagList list = new NBTTagList();
        for (int i = 0; i < storage.length; i++) {
            if (storage[i] == null) continue;
            NBTTagCompound entry = storage[i].writeToNBT(new NBTTagCompound());
            entry.setByte("Slot", (byte) i);
            list.appendTag(entry);
        }
        root.setTag("Backpack", list);
    }

    void load(NBTTagCompound root) {
        java.util.Arrays.fill(storage, null);
        NBTTagList list = root.getTagList("Backpack", 10);
        for (int i = 0; i < list.tagCount(); i++) {
            NBTTagCompound entry = list.getCompoundTagAt(i);
            int slot = entry.getByte("Slot");
            if (slot >= 0 && slot < storage.length) storage[slot] = ItemStack.loadItemStackFromNBT(entry);
        }
    }
}
