package net.wbmjunior.serverutilitycommands.mixin;

import net.minecraft.client.gui.components.ChatComponent;
import net.minecraft.client.GuiMessage;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.gen.Invoker;

import java.util.List;

/** Client side only. What the chat menu needs to work out which chat line is under the mouse. */
@Mixin(ChatComponent.class)
public interface ChatComponentAccessor {
    @Accessor("trimmedMessages")
    List<GuiMessage.Line> serverutilitycommands$lines();

    @Accessor("allMessages")
    List<GuiMessage> serverutilitycommands$messages();

    @Accessor("chatScrollbarPos")
    int serverutilitycommands$scroll();

    @Invoker("getScale")
    double serverutilitycommands$scale();

    @Invoker("getWidth")
    int serverutilitycommands$width();

    @Invoker("getLineHeight")
    int serverutilitycommands$lineHeight();
}
