package net.wbmjunior.serverutilitycommands.compat;

import com.mojang.authlib.GameProfile;

import java.util.UUID;

/** A player's id and name. Newer versions of the game have this record; 1.21.1 uses GameProfile for it. */
public record NameAndId(UUID id, String name) {
    public NameAndId(GameProfile profile) {
        this(profile.getId(), profile.getName());
    }

    /** What 1.21.1's player lists (operators, bans, logins) take. */
    public GameProfile profile() {
        return new GameProfile(id, name);
    }
}
