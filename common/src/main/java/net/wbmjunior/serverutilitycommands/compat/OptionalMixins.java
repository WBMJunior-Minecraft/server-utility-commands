package net.wbmjunior.serverutilitycommands.compat;

import org.objectweb.asm.tree.ClassNode;
import org.spongepowered.asm.mixin.MixinEnvironment;
import org.spongepowered.asm.mixin.extensibility.IMixinConfigPlugin;
import org.spongepowered.asm.mixin.extensibility.IMixinInfo;

import java.util.List;
import java.util.Set;

/**
 * Turns on the map-mod mixins only when that map mod is installed. Listing them in the mixin config
 * made the game look for the map mod's classes at startup and log "Error loading class" when it wasn't
 * there. This plugin looks for the class file instead, which loads nothing, and adds the mixin only when
 * the file is found. Used by the xaero and voxelmap mixin configs.
 */
public final class OptionalMixins implements IMixinConfigPlugin {
    private List<String> mixins = List.of();

    @Override
    public void onLoad(String mixinPackage) {
        if (MixinEnvironment.getCurrentEnvironment().getSide() != MixinEnvironment.Side.CLIENT) return;
        if (mixinPackage.endsWith(".xaero.mixin") && present("xaero/map/gui/GuiMap.class")) {
            mixins = List.of("GuiMapMixin");
        } else if (mixinPackage.endsWith(".voxelmap.mixin") && present("com/mamiyaotaru/voxelmap/persistent/GuiPersistentMap.class")) {
            mixins = List.of("GuiPersistentMapMixin");
        }
    }

    /** Whether a class file is on the game's class path, without loading the class. */
    public static boolean present(String classFile) {
        ClassLoader own = OptionalMixins.class.getClassLoader();
        if (own != null && own.getResource(classFile) != null) return true;
        ClassLoader context = Thread.currentThread().getContextClassLoader();
        return context != null && context.getResource(classFile) != null;
    }

    @Override
    public List<String> getMixins() {
        return mixins;
    }

    @Override
    public String getRefMapperConfig() {
        return null;
    }

    @Override
    public boolean shouldApplyMixin(String targetClassName, String mixinClassName) {
        return true;
    }

    @Override
    public void acceptTargets(Set<String> myTargets, Set<String> otherTargets) {}

    @Override
    public void preApply(String targetClassName, ClassNode targetClass, String mixinClassName, IMixinInfo mixinInfo) {}

    @Override
    public void postApply(String targetClassName, ClassNode targetClass, String mixinClassName, IMixinInfo mixinInfo) {}
}
