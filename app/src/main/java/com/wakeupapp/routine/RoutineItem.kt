package com.wakeupapp.routine

data class RoutineItem(
    val id: String = "",
    val label: String = "",
    val offsetMin: Int = 0,
    val vibrate: Boolean = true
)
