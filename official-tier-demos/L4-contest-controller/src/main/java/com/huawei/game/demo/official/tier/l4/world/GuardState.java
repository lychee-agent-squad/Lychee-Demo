package com.huawei.game.demo.official.tier.l4.world;

public record GuardState(boolean active, String ownerTeamId, int defense) {
    public static GuardState none() {
        return new GuardState(false, null, 0);
    }

    public static GuardState enemy(String ownerTeamId, int defense) {
        return new GuardState(true, ownerTeamId, defense);
    }

    public boolean isEnemyOf(String camp) {
        return active && ownerTeamId != null && !ownerTeamId.equalsIgnoreCase(camp);
    }
}
