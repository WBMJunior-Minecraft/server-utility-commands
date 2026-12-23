package net.wbmjunior.serverutilitycommands.inventory;

import net.minecraft.core.NonNullList;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

/**
 * Shows another player's inventory in a six-row chest, laid out like the player's own screen:
 * rows 1 to 3 are the main inventory, row 4 is the hotbar, and row 5 holds helmet, chestplate,
 * leggings, boots and offhand. Changes go straight to the real inventory.
 *
 * The other 13 slots don't belong to the player. Anything put there is held by the view and handed
 * back to the viewer when they close the screen, so nothing is ever lost.
 */
public final class PlayerInventoryView implements Container {
    public static final int SIZE = 54;
    private static final int HEAD = 39, CHEST = 38, LEGS = 37, FEET = 36;

    private final ServerPlayer target;
    private final ServerPlayer viewer;
    private final Inventory inventory;
    private final NonNullList<ItemStack> spare = NonNullList.withSize(SIZE, ItemStack.EMPTY);

    public PlayerInventoryView(ServerPlayer target, ServerPlayer viewer) {
        this.target = target;
        this.viewer = viewer;
        this.inventory = target.getInventory();
    }

    /** The real inventory slot shown in a view slot, or -1 for a locked filler slot. */
    public static int toInventorySlot(int viewSlot) {
        if (viewSlot < 27) return viewSlot + 9;   // main inventory
        if (viewSlot < 36) return viewSlot - 27;  // hotbar
        return switch (viewSlot) {
            case 36 -> HEAD;
            case 37 -> CHEST;
            case 38 -> LEGS;
            case 39 -> FEET;
            case 40 -> Inventory.SLOT_OFFHAND;
            default -> -1;
        };
    }

    @Override
    public int getContainerSize() {
        return SIZE;
    }

    @Override
    public boolean isEmpty() {
        return inventory.isEmpty() && spare.stream().allMatch(ItemStack::isEmpty);
    }

    @Override
    public ItemStack getItem(int slot) {
        int real = toInventorySlot(slot);
        return real < 0 ? spare.get(slot) : inventory.getItem(real);
    }

    @Override
    public ItemStack removeItem(int slot, int amount) {
        int real = toInventorySlot(slot);
        if (real >= 0) return inventory.removeItem(real, amount);
        ItemStack stack = spare.get(slot);
        return stack.isEmpty() ? ItemStack.EMPTY : stack.split(amount);
    }

    @Override
    public ItemStack removeItemNoUpdate(int slot) {
        int real = toInventorySlot(slot);
        if (real >= 0) return inventory.removeItemNoUpdate(real);
        ItemStack stack = spare.get(slot);
        spare.set(slot, ItemStack.EMPTY);
        return stack;
    }

    @Override
    public void setItem(int slot, ItemStack stack) {
        int real = toInventorySlot(slot);
        if (real >= 0) {
            inventory.setItem(real, stack);
        } else {
            spare.set(slot, stack);
        }
    }

    @Override
    public void setChanged() {
        inventory.setChanged();
    }

    @Override
    public boolean stillValid(Player viewer) {
        return !target.isRemoved() && !target.hasDisconnected();
    }

    @Override
    public void stopOpen(Player user) {
        // Hand back anything left in the spare slots.
        for (int i = 0; i < SIZE; i++) {
            ItemStack stack = spare.get(i);
            if (stack.isEmpty()) continue;
            spare.set(i, ItemStack.EMPTY);
            if (!viewer.getInventory().add(stack) && !stack.isEmpty()) {
                viewer.level().addFreshEntity(new ItemEntity(viewer.level(), viewer.getX(), viewer.getY(), viewer.getZ(), stack));
            }
        }
    }

    @Override
    public void clearContent() {
        // Never clear a real player's inventory from the view.
    }
}
