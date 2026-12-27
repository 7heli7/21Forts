package com.gurennya.twentyoneforts.core.chunk;

public enum Relation {
    STAFF,      // mayor / comayor города-владельца
    RESIDENT,   // обычный житель города-владельца
    NATION,     // игрок из той же нации, но другого города
    ALLY,       // союзник (в т.ч. для outpost)
    OUTSIDER    // посторонний игрок
}