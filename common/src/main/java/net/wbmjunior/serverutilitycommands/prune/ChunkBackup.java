package net.wbmjunior.serverutilitycommands.prune;

import net.minecraft.nbt.CompoundTag;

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
                ChunkKeys.pack(tag.getIntOr("x", 0), tag.getIntOr("z", 0)),
                tag.getCompound("region").orElse(null),
                tag.getCompound("entities").orElse(null),
                tag.getCompound("poi").orElse(null));
    }
}
