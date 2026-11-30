package com.example.game

enum class LudoColor(val label: String) {
    RED("Red"),
    GREEN("Green"),
    YELLOW("Yellow"),
    BLUE("Blue")
}

data class LudoState(
    val tokensByPlayer: List<List<Int>>, // Each player has 4 tokens in -1..56
    val awaitMove: Boolean = false
) {
    fun serialize(): String {
        val pStr = tokensByPlayer.mapIndexed { idx, tokens ->
            "p$idx:${tokens.joinToString(",")}"
        }.joinToString("|")
        return "$pStr|await:${if (awaitMove) 1 else 0}"
    }

    companion object {
        fun initial(playerCount: Int): LudoState {
            val count = playerCount.coerceIn(2, 4)
            return LudoState(
                tokensByPlayer = List(count) { listOf(-1, -1, -1, -1) },
                awaitMove = false
            )
        }

        fun deserialize(raw: String, playerCount: Int): LudoState {
            val count = playerCount.coerceIn(2, 4)
            val segments = raw.split("|")
            val parsed = MutableList(count) { listOf(-1, -1, -1, -1) }
            var await = false
            for (seg in segments) {
                if (seg.startsWith("p")) {
                    val colon = seg.indexOf(':')
                    if (colon > 1) {
                        val idx = seg.substring(1, colon).toIntOrNull()
                        if (idx != null && idx in 0 until count) {
                            val vals = seg.substring(colon + 1).split(",")
                                .mapNotNull { it.toIntOrNull() }
                            if (vals.size == 4) parsed[idx] = vals
                        }
                    }
                } else if (seg.startsWith("await:")) {
                    await = seg.substringAfter("await:") == "1"
                }
            }
            return LudoState(parsed, await)
        }
    }
}

data class LudoMoveResult(
    val nextState: LudoState,
    val nextTurnIndex: Int,
    val moveText: String,
    val winnerPlayerIndex: Int? = null
)

object LudoEngine {
    // 52-tile outer track starting offsets on classic clockwise 15x15 Ludo board
    val startOffsets = listOf(0, 13, 26, 39)
    val safeTrackIndices = setOf(0, 8, 13, 21, 26, 34, 39, 47)

    // 52-cell clockwise outer track coordinates (row, col) on 15x15 grid
    val outerTrackCoords: List<Pair<Int, Int>> = listOf(
        // Red arm top (left->right) starting at (6,1)
        6 to 1, 6 to 2, 6 to 3, 6 to 4, 6 to 5,
        // Up to top-left corner of Green
        5 to 6, 4 to 6, 3 to 6, 2 to 6, 1 to 6, 0 to 6,
        0 to 7, 0 to 8,
        // Down Green right column (Green starts at index 13 -> (1,8))
        1 to 8, 2 to 8, 3 to 8, 4 to 8, 5 to 8,
        // Right into Yellow arm top
        6 to 9, 6 to 10, 6 to 11, 6 to 12, 6 to 13, 6 to 14,
        7 to 14, 8 to 14,
        // Left along Yellow bottom (Yellow starts at index 26 -> (8,13))
        8 to 13, 8 to 12, 8 to 11, 8 to 10, 8 to 9,
        // Down Blue right column
        9 to 8, 10 to 8, 11 to 8, 12 to 8, 13 to 8, 14 to 8,
        14 to 7, 14 to 6,
        // Up Blue left column (Blue starts at index 39 -> (13,6))
        13 to 6, 12 to 6, 11 to 6, 10 to 6, 9 to 6,
        // Left along Red bottom
        8 to 5, 8 to 4, 8 to 3, 8 to 2, 8 to 1, 8 to 0,
        7 to 0, 6 to 0
    )

    val homeStretchCoords: List<List<Pair<Int, Int>>> = listOf(
        listOf(7 to 1, 7 to 2, 7 to 3, 7 to 4, 7 to 5, 7 to 6), // Red (progress 51..56)
        listOf(1 to 7, 2 to 7, 3 to 7, 4 to 7, 5 to 7, 6 to 7), // Green
        listOf(7 to 13, 7 to 12, 7 to 11, 7 to 10, 7 to 9, 7 to 8), // Yellow
        listOf(13 to 7, 12 to 7, 11 to 7, 10 to 7, 9 to 7, 8 to 7)  // Blue
    )

    val yardCoords: List<List<Pair<Float, Float>>> = listOf(
        listOf(1.8f to 1.8f, 3.8f to 1.8f, 1.8f to 3.8f, 3.8f to 3.8f), // Red top-left
        listOf(10.8f to 1.8f, 12.8f to 1.8f, 10.8f to 3.8f, 12.8f to 3.8f), // Green top-right
        listOf(10.8f to 10.8f, 12.8f to 10.8f, 10.8f to 12.8f, 12.8f to 12.8f), // Yellow bottom-right
        listOf(1.8f to 10.8f, 3.8f to 10.8f, 1.8f to 12.8f, 3.8f to 12.8f)  // Blue bottom-left
    )

    fun globalTrackIndex(playerIdx: Int, progress: Int): Int? {
        if (progress !in 0..50) return null
        return (startOffsets[playerIdx] + progress) % 52
    }

    fun tokenBoardCoord(playerIdx: Int, tokenIdx: Int, progress: Int): Pair<Float, Float> {
        if (progress < 0) return yardCoords[playerIdx][tokenIdx]
        if (progress in 0..50) {
            val gIdx = globalTrackIndex(playerIdx, progress)!!
            val (r, c) = outerTrackCoords[gIdx]
            return (c + 0.5f) to (r + 0.5f)
        }
        val stretchIdx = (progress - 51).coerceIn(0, 5)
        val (r, c) = homeStretchCoords[playerIdx][stretchIdx]
        return (c + 0.5f) to (r + 0.5f)
    }

    fun legalTokenIndices(state: LudoState, playerIdx: Int, dice: Int): List<Int> {
        if (dice !in 1..6) return emptyList()
        val tokens = state.tokensByPlayer.getOrNull(playerIdx) ?: return emptyList()
        return tokens.mapIndexedNotNull { idx, pos ->
            when {
                pos == -1 && dice == 6 -> idx
                pos in 0..55 && pos + dice <= 56 -> idx
                else -> null
            }
        }
    }

    fun moveToken(
        state: LudoState,
        playerIdx: Int,
        tokenIdx: Int,
        dice: Int,
        playerName: String
    ): LudoMoveResult {
        val playerCount = state.tokensByPlayer.size
        val mutablePlayers = state.tokensByPlayer.map { it.toMutableList() }.toMutableList()
        val currentPos = mutablePlayers[playerIdx][tokenIdx]
        val newPos = if (currentPos == -1 && dice == 6) 0 else currentPos + dice
        mutablePlayers[playerIdx][tokenIdx] = newPos

        var capturedSomeone = false
        val newGlobal = globalTrackIndex(playerIdx, newPos)
        if (newGlobal != null && newGlobal !in safeTrackIndices) {
            for (otherPlayer in 0 until playerCount) {
                if (otherPlayer == playerIdx) continue
                for (otherToken in 0 until 4) {
                    val oppProgress = mutablePlayers[otherPlayer][otherToken]
                    val oppGlobal = globalTrackIndex(otherPlayer, oppProgress)
                    if (oppGlobal == newGlobal) {
                        mutablePlayers[otherPlayer][otherToken] = -1
                        capturedSomeone = true
                    }
                }
            }
        }

        val won = mutablePlayers[playerIdx].all { it == 56 }
        val reachedGoal = newPos == 56
        val bonusTurn = dice == 6 || capturedSomeone || reachedGoal
        val nextTurn = if (won || bonusTurn) playerIdx else (playerIdx + 1) % playerCount

        val actionDesc = when {
            won -> "$playerName won the Ludo match!"
            currentPos == -1 -> "$playerName deployed token #${tokenIdx + 1} (rolled 6)"
            capturedSomeone -> "$playerName captured an opponent! Bonus roll!"
            reachedGoal -> "$playerName got token #${tokenIdx + 1} home! Bonus roll!"
            dice == 6 -> "$playerName moved token #${tokenIdx + 1} +6 (bonus roll)"
            else -> "$playerName moved token #${tokenIdx + 1} +$dice"
        }

        return LudoMoveResult(
            nextState = LudoState(mutablePlayers, awaitMove = false),
            nextTurnIndex = nextTurn,
            moveText = actionDesc,
            winnerPlayerIndex = if (won) playerIdx else null
        )
    }
}
