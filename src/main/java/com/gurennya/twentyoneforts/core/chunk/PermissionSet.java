package com.gurennya.twentyoneforts.core.chunk;

public record PermissionSet(boolean build, boolean destroy, boolean switchUse, boolean itemUse) {

    public static final PermissionSet NONE = new PermissionSet(false, false, false, false);
    public static final PermissionSet ALL = new PermissionSet(true, true, true, true);
    public static final PermissionSet INTERACT_ONLY = new PermissionSet(false, false, true, true);

    public byte toMask() {
        int mask = 0;
        if (build) mask |= 1;
        if (destroy) mask |= 1 << 1;
        if (switchUse) mask |= 1 << 2;
        if (itemUse) mask |= 1 << 3;
        return (byte) mask;
    }

    public static PermissionSet fromMask(byte mask) {
        return new PermissionSet(
                (mask & 1) != 0,
                (mask & (1 << 1)) != 0,
                (mask & (1 << 2)) != 0,
                (mask & (1 << 3)) != 0
        );
    }
}