package net.wbmjunior.serverutilitycommands.gui;

import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ItemLore;
import net.minecraft.world.item.component.ResolvableProfile;

import java.util.ArrayList;
import java.util.List;

/** Builds the items that menus use as buttons: a name, and lines of description under it. */
public final class Icon {
    private final ItemStack stack;
    private final List<Component> lore = new ArrayList<>();

    private Icon(ItemStack stack) {
        this.stack = stack;
    }

    public static Icon of(Item item, String name) {
        return of(item, Component.literal(name).withStyle(ChatFormatting.WHITE));
    }

    public static Icon of(Item item, Component name) {
        Icon icon = new Icon(new ItemStack(item));
        icon.stack.set(DataComponents.CUSTOM_NAME, plain(name));
        // A menu icon is a button: the item's own lines, like a head's "When on Head", don't belong on it.
        icon.stack.set(DataComponents.TOOLTIP_DISPLAY, net.minecraft.world.item.component.TooltipDisplay.DEFAULT
                .withHidden(DataComponents.ATTRIBUTE_MODIFIERS, true));
        return icon;
    }

    /** The player's own head, with their skin. */
    public static Icon head(ServerPlayer player, Component name) {
        Icon icon = of(Items.PLAYER_HEAD, name);
        icon.stack.set(DataComponents.PROFILE, ResolvableProfile.createResolved(player.getGameProfile()));
        return icon;
    }

    public Icon line(String text) {
        return line(Component.literal(text).withStyle(ChatFormatting.GRAY));
    }

    public Icon line(String text, ChatFormatting color) {
        return line(Component.literal(text).withStyle(color));
    }

    public Icon line(Component text) {
        lore.add(plain(text));
        return this;
    }

    public Icon blank() {
        lore.add(Component.empty());
        return this;
    }

    /** A hint about what clicking does, like "Click to open". */
    public Icon hint(String text) {
        return line(Component.literal(text).withStyle(ChatFormatting.YELLOW));
    }

    /** Makes the item shimmer, to show that a toggle is on. */
    public Icon glow(boolean glow) {
        if (glow) stack.set(DataComponents.ENCHANTMENT_GLINT_OVERRIDE, true);
        return this;
    }

    public Icon count(int count) {
        stack.setCount(Math.max(1, Math.min(count, stack.getMaxStackSize())));
        return this;
    }

    public ItemStack build() {
        if (!lore.isEmpty()) stack.set(DataComponents.LORE, new ItemLore(List.copyOf(lore)));
        return stack;
    }

    /** Item names and lore are italic unless told otherwise. */
    private static MutableComponent plain(Component text) {
        return Component.empty().withStyle(Style.EMPTY.withItalic(false)).append(text);
    }
}
