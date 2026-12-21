package net.wbmjunior.serverutilitycommands.mixin;

import com.mojang.brigadier.StringReader;
import net.minecraft.commands.arguments.selector.EntitySelector;
import net.minecraft.commands.arguments.selector.EntitySelectorParser;
import net.wbmjunior.serverutilitycommands.group.GroupSelector;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Lets vanilla commands that take players, like /give and /tp, take SUC lists too: {@code /give #staff diamond}
 * or {@code /tp Bob,Carol ~ ~ ~}. Only words the game would refuse are read this way, so every command,
 * function and command block that worked before reads exactly as it did. A list counts as a selector, so
 * only those allowed to use selectors (operators, command blocks, functions) can use one.
 */
@Mixin(EntitySelectorParser.class)
public abstract class EntitySelectorParserMixin {
    @Shadow @Final private StringReader reader;
    @Shadow @Final private boolean allowSelectors;
    @Shadow private int maxResults;
    @Shadow private boolean includesEntities;
    @Shadow private boolean usesSelectors;

    @Shadow public abstract EntitySelector getSelector();

    @Inject(method = "parse", at = @At("HEAD"), cancellable = true)
    private void serverutilitycommands$lists(CallbackInfoReturnable<EntitySelector> cir) {
        if (!allowSelectors || !reader.canRead()) return;
        String rest = reader.getRemaining();
        int space = rest.indexOf(' ');
        String word = space < 0 ? rest : rest.substring(0, space);
        if (!GroupSelector.isList(word)) return;
        reader.setCursor(reader.getCursor() + word.length());
        maxResults = GroupSelector.single(word) ? 1 : Integer.MAX_VALUE;
        includesEntities = false;
        usesSelectors = true;
        EntitySelector selector = getSelector();
        ((GroupSelector) selector).serverutilitycommands$setList(word);
        cir.setReturnValue(selector);
    }
}
