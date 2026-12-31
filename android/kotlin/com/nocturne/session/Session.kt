package com.nocturne.session

/** Public summary only. Never expose roles, notes or team assignments to the home screen. */
data class Session(
    val active: Boolean,
    val inDraw: Boolean,
    val playerCount: Int,
    val remaining: Int,
    val day: Int,
    val night: Boolean,
    val saved: Int,
    val canArchive: Boolean,
    val recoveryBlocked: Boolean,
    val linked: Boolean
) {
    enum class Action { NEW, RESUME, ARCHIVE, MANAGE, RECOVER, TOWN, IMPORT }
    val primary: Action get() = when {
        recoveryBlocked -> Action.RECOVER
        inDraw || active -> Action.RESUME
        linked -> Action.TOWN
        else -> Action.NEW
    }
    val secondary: Action get() = when {
        recoveryBlocked -> Action.RECOVER
        linked -> Action.TOWN
        active && !canArchive -> Action.MANAGE
        active -> Action.ARCHIVE
        else -> Action.IMPORT
    }
    val summary: String get() = when {
        recoveryBlocked -> "Restore a backup"
        inDraw -> "Draw in progress"
        playerCount > 0 -> (if (night) "Night" else "Day") + " $day  ·  $remaining of $playerCount alive"
        active -> "Setup in progress"
        linked -> "Town connected"
        else -> "New game"
    }
}
