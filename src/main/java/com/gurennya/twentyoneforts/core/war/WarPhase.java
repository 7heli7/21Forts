package com.gurennya.twentyoneforts.core.war;

public enum WarPhase {
    PENDING,        // Ультиматум объявлен, ждём ответа (до 48 ч)
    PREPARATION,    // Отказ/истечение времени: подготовка (24 ч до ближайшего окна боя), outpost и набор союзников
    ACTIVE,         // Активный бой
    PAUSED_REVIEW,  // Админ-пауза для проверки на читы
    RESOLVED,       // Завершено, условия выполнены
    WITHDRAWN,      // Ультиматум отозван (порождает ответный Casus Belli)
    CANCELLED       // Отменено администратором
}