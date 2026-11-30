package com.example.game

import kotlin.math.abs

enum class ChessColor {
    WHITE, BLACK;
    fun opposite(): ChessColor = if (this == WHITE) BLACK else WHITE
}

enum class ChessPieceType(val symbolWhite: String, val symbolBlack: String) {
    PAWN("♙", "♟"),
    KNIGHT("♘", "♞"),
    BISHOP("♗", "♝"),
    ROOK("♖", "♜"),
    QUEEN("♕", "♛"),
    KING("♔", "♚")
}

data class ChessPiece(
    val color: ChessColor,
    val type: ChessPieceType
) {
    fun toChar(): Char {
        val c = when (type) {
            ChessPieceType.PAWN -> 'P'
            ChessPieceType.KNIGHT -> 'N'
            ChessPieceType.BISHOP -> 'B'
            ChessPieceType.ROOK -> 'R'
            ChessPieceType.QUEEN -> 'Q'
            ChessPieceType.KING -> 'K'
        }
        return if (color == ChessColor.WHITE) c else c.lowercaseChar()
    }

    fun unicode(): String = if (color == ChessColor.WHITE) type.symbolWhite else type.symbolBlack

    companion object {
        fun fromChar(c: Char): ChessPiece? {
            if (c == '.') return null
            val color = if (c.isUpperCase()) ChessColor.WHITE else ChessColor.BLACK
            val type = when (c.uppercaseChar()) {
                'P' -> ChessPieceType.PAWN
                'N' -> ChessPieceType.KNIGHT
                'B' -> ChessPieceType.BISHOP
                'R' -> ChessPieceType.ROOK
                'Q' -> ChessPieceType.QUEEN
                'K' -> ChessPieceType.KING
                else -> return null
            }
            return ChessPiece(color, type)
        }
    }
}

data class ChessMove(
    val from: Int,
    val to: Int,
    val promotion: ChessPieceType? = null,
    val isCastleKingSide: Boolean = false,
    val isCastleQueenSide: Boolean = false,
    val isEnPassant: Boolean = false
) {
    fun algebraic(): String {
        if (isCastleKingSide) return "O-O"
        if (isCastleQueenSide) return "O-O-O"
        return "${squareName(from)} → ${squareName(to)}"
    }
}

fun squareName(idx: Int): String {
    val file = 'a' + (idx % 8)
    val rank = 8 - (idx / 8)
    return "$file$rank"
}

data class ChessState(
    val board: List<ChessPiece?>,
    val turn: ChessColor,
    val castling: String = "KQkq",
    val enPassantSquare: Int = -1
) {
    fun serialize(): String {
        val b = board.joinToString("") { (it?.toChar() ?: '.').toString() }
        val t = if (turn == ChessColor.WHITE) "w" else "b"
        val c = castling.ifBlank { "-" }
        val ep = if (enPassantSquare in 0..63) squareName(enPassantSquare) else "-"
        return "$b|$t|$c|$ep"
    }

    companion object {
        const val INITIAL_SERIALIZED =
            "rnbqkbnrpppppppp................................PPPPPPPPRNBQKBNR|w|KQkq|-"

        fun deserialize(raw: String): ChessState {
            val parts = raw.split("|")
            if (parts.isEmpty() || parts[0].length != 64) {
                return deserialize(INITIAL_SERIALIZED)
            }
            val board = parts[0].map { ChessPiece.fromChar(it) }
            val turn = if (parts.getOrNull(1) == "b") ChessColor.BLACK else ChessColor.WHITE
            val castling = parts.getOrNull(2)?.takeIf { it != "-" } ?: ""
            val epRaw = parts.getOrNull(3) ?: "-"
            val ep = if (epRaw.length == 2 && epRaw[0] in 'a'..'h' && epRaw[1] in '1'..'8') {
                val col = epRaw[0] - 'a'
                val row = 8 - (epRaw[1] - '0')
                row * 8 + col
            } else -1
            return ChessState(board, turn, castling, ep)
        }
    }
}

object ChessEngine {

    fun legalMovesFrom(state: ChessState, fromSquare: Int): List<ChessMove> {
        val piece = state.board.getOrNull(fromSquare) ?: return emptyList()
        if (piece.color != state.turn) return emptyList()
        return pseudoMovesForSquare(state, fromSquare).filter { move ->
            val next = applyMoveUnchecked(state, move)
            !isKingInCheck(next, piece.color)
        }
    }

    fun allLegalMoves(state: ChessState): List<ChessMove> {
        val moves = mutableListOf<ChessMove>()
        for (i in 0 until 64) {
            if (state.board[i]?.color == state.turn) {
                moves.addAll(legalMovesFrom(state, i))
            }
        }
        return moves
    }

    fun isKingInCheck(state: ChessState, color: ChessColor): Boolean {
        val kingSq = state.board.indexOfFirst { it?.color == color && it.type == ChessPieceType.KING }
        if (kingSq == -1) return false
        return isSquareAttacked(state.board, kingSq, color.opposite())
    }

    fun applyMove(state: ChessState, move: ChessMove): ChessState {
        return applyMoveUnchecked(state, move)
    }

    private fun applyMoveUnchecked(state: ChessState, move: ChessMove): ChessState {
        val nextBoard = state.board.toMutableList()
        val moving = nextBoard[move.from] ?: return state
        nextBoard[move.from] = null

        if (move.isEnPassant) {
            val capturedRow = move.from / 8
            val capturedCol = move.to % 8
            nextBoard[capturedRow * 8 + capturedCol] = null
        }

        if (move.isCastleKingSide) {
            val row = move.from / 8
            nextBoard[row * 8 + 5] = nextBoard[row * 8 + 7]
            nextBoard[row * 8 + 7] = null
        } else if (move.isCastleQueenSide) {
            val row = move.from / 8
            nextBoard[row * 8 + 3] = nextBoard[row * 8 + 0]
            nextBoard[row * 8 + 0] = null
        }

        val placedPiece = if (move.promotion != null) {
            ChessPiece(moving.color, move.promotion)
        } else if (moving.type == ChessPieceType.PAWN && (move.to / 8 == 0 || move.to / 8 == 7)) {
            ChessPiece(moving.color, ChessPieceType.QUEEN)
        } else {
            moving
        }
        nextBoard[move.to] = placedPiece

        var castling = state.castling
        if (moving.type == ChessPieceType.KING) {
            castling = if (moving.color == ChessColor.WHITE) {
                castling.replace("K", "").replace("Q", "")
            } else {
                castling.replace("k", "").replace("q", "")
            }
        }
        if (move.from == 63 || move.to == 63) castling = castling.replace("K", "")
        if (move.from == 56 || move.to == 56) castling = castling.replace("Q", "")
        if (move.from == 7 || move.to == 7) castling = castling.replace("k", "")
        if (move.from == 0 || move.to == 0) castling = castling.replace("q", "")

        val nextEp = if (moving.type == ChessPieceType.PAWN && abs(move.to / 8 - move.from / 8) == 2) {
            (move.from + move.to) / 2
        } else -1

        return ChessState(
            board = nextBoard,
            turn = state.turn.opposite(),
            castling = castling,
            enPassantSquare = nextEp
        )
    }

    private fun isSquareAttacked(board: List<ChessPiece?>, sq: Int, byColor: ChessColor): Boolean {
        val r = sq / 8
        val c = sq % 8

        // Pawns
        val pawnDir = if (byColor == ChessColor.WHITE) 1 else -1
        for (dc in listOf(-1, 1)) {
            val pr = r + pawnDir
            val pc = c + dc
            if (pr in 0..7 && pc in 0..7) {
                val p = board[pr * 8 + pc]
                if (p?.color == byColor && p.type == ChessPieceType.PAWN) return true
            }
        }

        // Knights
        val knightOffsets = listOf(-2 to -1, -2 to 1, -1 to -2, -1 to 2, 1 to -2, 1 to 2, 2 to -1, 2 to 1)
        for ((dr, dc) in knightOffsets) {
            val nr = r + dr
            val nc = c + dc
            if (nr in 0..7 && nc in 0..7) {
                val p = board[nr * 8 + nc]
                if (p?.color == byColor && p.type == ChessPieceType.KNIGHT) return true
            }
        }

        // King
        for (dr in -1..1) {
            for (dc in -1..1) {
                if (dr == 0 && dc == 0) continue
                val kr = r + dr
                val kc = c + dc
                if (kr in 0..7 && kc in 0..7) {
                    val p = board[kr * 8 + kc]
                    if (p?.color == byColor && p.type == ChessPieceType.KING) return true
                }
            }
        }

        // Orthogonals (Rook / Queen)
        for ((dr, dc) in listOf(-1 to 0, 1 to 0, 0 to -1, 0 to 1)) {
            var cr = r + dr
            var cc = c + dc
            while (cr in 0..7 && cc in 0..7) {
                val p = board[cr * 8 + cc]
                if (p != null) {
                    if (p.color == byColor && (p.type == ChessPieceType.ROOK || p.type == ChessPieceType.QUEEN)) return true
                    break
                }
                cr += dr
                cc += dc
            }
        }

        // Diagonals (Bishop / Queen)
        for ((dr, dc) in listOf(-1 to -1, -1 to 1, 1 to -1, 1 to 1)) {
            var cr = r + dr
            var cc = c + dc
            while (cr in 0..7 && cc in 0..7) {
                val p = board[cr * 8 + cc]
                if (p != null) {
                    if (p.color == byColor && (p.type == ChessPieceType.BISHOP || p.type == ChessPieceType.QUEEN)) return true
                    break
                }
                cr += dr
                cc += dc
            }
        }

        return false
    }

    private fun pseudoMovesForSquare(state: ChessState, from: Int): List<ChessMove> {
        val board = state.board
        val piece = board[from] ?: return emptyList()
        val r = from / 8
        val c = from % 8
        val moves = mutableListOf<ChessMove>()

        when (piece.type) {
            ChessPieceType.PAWN -> {
                val dir = if (piece.color == ChessColor.WHITE) -1 else 1
                val startRow = if (piece.color == ChessColor.WHITE) 6 else 1
                val promoRow = if (piece.color == ChessColor.WHITE) 0 else 7

                val oneStepRow = r + dir
                if (oneStepRow in 0..7 && board[oneStepRow * 8 + c] == null) {
                    val to = oneStepRow * 8 + c
                    moves.add(ChessMove(from, to, promotion = if (oneStepRow == promoRow) ChessPieceType.QUEEN else null))
                    val twoStepRow = r + dir * 2
                    if (r == startRow && twoStepRow in 0..7 && board[twoStepRow * 8 + c] == null) {
                        moves.add(ChessMove(from, twoStepRow * 8 + c))
                    }
                }
                for (dc in listOf(-1, 1)) {
                    val nr = r + dir
                    val nc = c + dc
                    if (nr in 0..7 && nc in 0..7) {
                        val targetIdx = nr * 8 + nc
                        val target = board[targetIdx]
                        if (target != null && target.color != piece.color) {
                            moves.add(ChessMove(from, targetIdx, promotion = if (nr == promoRow) ChessPieceType.QUEEN else null))
                        } else if (targetIdx == state.enPassantSquare) {
                            moves.add(ChessMove(from, targetIdx, isEnPassant = true))
                        }
                    }
                }
            }
            ChessPieceType.KNIGHT -> {
                val offsets = listOf(-2 to -1, -2 to 1, -1 to -2, -1 to 2, 1 to -2, 1 to 2, 2 to -1, 2 to 1)
                for ((dr, dc) in offsets) {
                    val nr = r + dr
                    val nc = c + dc
                    if (nr in 0..7 && nc in 0..7) {
                        val to = nr * 8 + nc
                        if (board[to]?.color != piece.color) moves.add(ChessMove(from, to))
                    }
                }
            }
            ChessPieceType.BISHOP -> addSlidingMoves(board, from, piece.color, listOf(-1 to -1, -1 to 1, 1 to -1, 1 to 1), moves)
            ChessPieceType.ROOK -> addSlidingMoves(board, from, piece.color, listOf(-1 to 0, 1 to 0, 0 to -1, 0 to 1), moves)
            ChessPieceType.QUEEN -> addSlidingMoves(
                board, from, piece.color,
                listOf(-1 to -1, -1 to 1, 1 to -1, 1 to 1, -1 to 0, 1 to 0, 0 to -1, 0 to 1),
                moves
            )
            ChessPieceType.KING -> {
                for (dr in -1..1) {
                    for (dc in -1..1) {
                        if (dr == 0 && dc == 0) continue
                        val nr = r + dr
                        val nc = c + dc
                        if (nr in 0..7 && nc in 0..7) {
                            val to = nr * 8 + nc
                            if (board[to]?.color != piece.color) moves.add(ChessMove(from, to))
                        }
                    }
                }
                // Castling
                if (!isSquareAttacked(board, from, piece.color.opposite())) {
                    if (piece.color == ChessColor.WHITE && from == 60) {
                        if ('K' in state.castling && board[61] == null && board[62] == null &&
                            board[63]?.type == ChessPieceType.ROOK && board[63]?.color == ChessColor.WHITE &&
                            !isSquareAttacked(board, 61, ChessColor.BLACK) &&
                            !isSquareAttacked(board, 62, ChessColor.BLACK)
                        ) {
                            moves.add(ChessMove(60, 62, isCastleKingSide = true))
                        }
                        if ('Q' in state.castling && board[59] == null && board[58] == null && board[57] == null &&
                            board[56]?.type == ChessPieceType.ROOK && board[56]?.color == ChessColor.WHITE &&
                            !isSquareAttacked(board, 59, ChessColor.BLACK) &&
                            !isSquareAttacked(board, 58, ChessColor.BLACK)
                        ) {
                            moves.add(ChessMove(60, 58, isCastleQueenSide = true))
                        }
                    } else if (piece.color == ChessColor.BLACK && from == 4) {
                        if ('k' in state.castling && board[5] == null && board[6] == null &&
                            board[7]?.type == ChessPieceType.ROOK && board[7]?.color == ChessColor.BLACK &&
                            !isSquareAttacked(board, 5, ChessColor.WHITE) &&
                            !isSquareAttacked(board, 6, ChessColor.WHITE)
                        ) {
                            moves.add(ChessMove(4, 6, isCastleKingSide = true))
                        }
                        if ('q' in state.castling && board[3] == null && board[2] == null && board[1] == null &&
                            board[0]?.type == ChessPieceType.ROOK && board[0]?.color == ChessColor.BLACK &&
                            !isSquareAttacked(board, 3, ChessColor.WHITE) &&
                            !isSquareAttacked(board, 2, ChessColor.WHITE)
                        ) {
                            moves.add(ChessMove(4, 2, isCastleQueenSide = true))
                        }
                    }
                }
            }
        }
        return moves
    }

    private fun addSlidingMoves(
        board: List<ChessPiece?>,
        from: Int,
        color: ChessColor,
        dirs: List<Pair<Int, Int>>,
        out: MutableList<ChessMove>
    ) {
        val r = from / 8
        val c = from % 8
        for ((dr, dc) in dirs) {
            var nr = r + dr
            var nc = c + dc
            while (nr in 0..7 && nc in 0..7) {
                val to = nr * 8 + nc
                val target = board[to]
                if (target == null) {
                    out.add(ChessMove(from, to))
                } else {
                    if (target.color != color) out.add(ChessMove(from, to))
                    break
                }
                nr += dr
                nc += dc
            }
        }
    }
}
