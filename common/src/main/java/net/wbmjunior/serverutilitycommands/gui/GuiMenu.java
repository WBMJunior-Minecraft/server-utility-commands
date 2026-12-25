package net.wbmjunior.serverutilitycommands.gui;

import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.ItemStack;

/**
 * The chest screen behind a {@link Gui}. Nothing can be taken out or put in: every click is turned
 * into a button press, and the client is told the real contents again right after.
 */
public final class GuiMenu extends ChestMenu {
    private final Gui gui;

    GuiMenu(Gui gui, int id, Inventory inventory) {
        super(typeFor(gui.rows()), id, inventory, gui.container(), gui.rows());
        this.gui = gui;
    }

    public Gui gui() {
        return gui;
    }

    private static MenuType<?> typeFor(int rows) {
        return switch (rows) {
            case 1 -> MenuType.GENERIC_9x1;
            case 2 -> MenuType.GENERIC_9x2;
            case 3 -> MenuType.GENERIC_9x3;
            case 4 -> MenuType.GENERIC_9x4;
            case 5 -> MenuType.GENERIC_9x5;
            default -> MenuType.GENERIC_9x6;
        };
    }

    @Override
    public void clicked(int slot, int button, ContainerInput input, Player player) {
        String kind = input.name();
        boolean simpleClick = kind.equals("PICKUP") || kind.equals("QUICK_MOVE");
        if (simpleClick && slot >= 0 && slot < gui.rows() * 9) {
            press(slot, button == 1, kind.equals("QUICK_MOVE"));
        }
        // The client already moved the item on its side, so put everything back as it really is.
        setCarried(ItemStack.EMPTY);
        sendAllDataToRemote();
        // Pressing F moves the icon to the player's other hand on their screen, a slot this menu doesn't have.
        if (kind.equals("SWAP")) player.inventoryMenu.sendAllDataToRemote();
    }

    /** Presses the button in a slot. The build server's self-test calls this directly. */
    public boolean press(int slot, boolean right, boolean shift) {
        return gui.click(slot, right, shift);
    }

    @Override
    public ItemStack quickMoveStack(Player player, int slot) {
        return ItemStack.EMPTY;
    }

    @Override
    public boolean stillValid(Player player) {
        return true;
    }

    @Override
    public void removed(Player player) {
        // Don't let ChestMenu hand the buttons to the container's close logic.
        super.removed(player);
        gui.container().clearContent();
    }
}
