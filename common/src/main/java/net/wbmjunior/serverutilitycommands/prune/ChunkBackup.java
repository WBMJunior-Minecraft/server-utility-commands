package net.wbmjunior.serverutilitycommands.prune;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;

/** One chunk's saved data as World Prune found it: the terrain, its entities and its points of interest. */
record ChunkBackup(long key, CompoundTag region, CompoundTag entities, CompoundTag poi) {
    CompoundTag toTag() {
        CompoundTag tag = new CompoundTag();
        tag.putInt("x", ChunkKeys.x(key));
        tag.putInt("z", ChunkKeys.z(key));
        if (region != null) tag.put("region", region);
        if (entities != null) tag.put("entities", entities);
        if (poi != null) tag.put("poi", poi);
        return tag;
    }

    static ChunkBackup fromTag(CompoundTag tag) {
        return new ChunkBackup(
                ChunkKeys.pack(tag.getInt("x"), tag.getInt("z")),
                part(tag, "region"),
                part(tag, "entities"),
                part(tag, "poi"));
    }

    private static CompoundTag part(CompoundTag tag, String name) {
        return tag.contains(name, Tag.TAG_COMPOUND) ? tag.getCompound(name) : null;
    }
}
