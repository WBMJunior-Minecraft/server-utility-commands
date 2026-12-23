package net.wbmjunior.serverutilitycommands.inventory;

import net.minecraft.core.NonNullList;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

import java.util.List;

/**
 * Another player's Curios slots in a six-row chest, in Curios's own order. Changes go straight to their
 * slots. Slots past the last Curios slot are spare: anything put there goes back to the viewer on close.
 */
public final class CuriosView implements Container {
    public static final int SIZE = 54;

    private final ServerPlayer target;
    private final ServerPlayer viewer;
    private final List<CuriosAccess.SlotRef> slots;
    private final NonNullList<ItemStack> spare = NonNullList.withSize(SIZE, ItemStack.EMPTY);

    public CuriosView(ServerPlayer target, ServerPlayer viewer, List<CuriosAccess.SlotRef> slots) {
        this.target = target;
        this.viewer = viewer;
        this.slots = slots.size() > SIZE ? slots.subList(0, SIZE) : slots;
    }

    private CuriosAccess.SlotRef ref(int slot) {
        return slot < slots.size() ? slots.get(slot) : null;
    }

    @Override
    public int getContainerSize() {
        return SIZE;
    }

    @Override
    public boolean isEmpty() {
        for (int i = 0; i < SIZE; i++) {
            if (!getItem(i).isEmpty()) return false;
        }
        return true;
    }

    @Override
    public ItemStack getItem(int slot) {
        CuriosAccess.SlotRef ref = ref(slot);
        return ref == null ? spare.get(slot) : ref.get();
    }

    @Override
    public ItemStack removeItem(int slot, int amount) {
        ItemStack stack = getItem(slot);
        if (stack.isEmpty() || amount <= 0) return ItemStack.EMPTY;
        ItemStack rest = stack.copy();
        ItemStack taken = rest.split(amount);
        setItem(slot, rest);
        return taken;
    }

    @Override
    public ItemStack removeItemNoUpdate(int slot) {
        ItemStack stack = getItem(slot);
        setItem(slot, ItemStack.EMPTY);
        return stack;
    }

    @Override
    public void setItem(int slot, ItemStack stack) {
        CuriosAccess.SlotRef ref = ref(slot);
        if (ref == null) {
            spare.set(slot, stack);
        } else {
            ref.set(stack);
        }
    }

    @Override
    public void setChanged() {
    }

    @Override
    public boolean stillValid(Player player) {
        return !target.isRemoved() && !target.hasDisconnected();
    }

    @Override
    public void stopOpen(Player user) {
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
        // Never clear a real player's slots from the view.
    }
}
