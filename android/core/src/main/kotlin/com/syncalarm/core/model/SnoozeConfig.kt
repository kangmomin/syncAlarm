package com.syncalarm.core.model

/** 스누즈 설정. enabled=false면 UI에서 스누즈 숨김. Windows SnoozeConfig.cs 미러. */
data class SnoozeConfig(
    val enabled: Boolean = false,
    val intervalMin: Int = 5,
    val maxCount: Int = 3,
)
