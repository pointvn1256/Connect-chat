package com.example.model

import android.util.Log
import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp
import kotlinx.coroutines.CancellationException
import org.json.JSONArray
import org.json.JSONObject

const val MAX_SAVED_CONTACTS = 150

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}

enum class OperationType(val value: String) {
    CREATE("create"),
    UPDATE("update"),
    DELETE("delete"),
    LIST("list"),
    GET("get"),
    WRITE("write"),
}

fun handleFirestoreError(exception: Throwable, operationType: OperationType, path: String?): String {
    val causes = generateSequence(exception) { it.cause }
    val rootError = causes.firstOrNull { it is FirebaseFirestoreException }
        ?: causes.firstOrNull { it !is CancellationException }
        ?: exception

    val auth = FirebaseAuth.getInstance()
    val currentUser = auth.currentUser

    val providerInfoList = currentUser?.providerData?.map { provider ->
        JSONObject().apply {
            put("providerId", provider.providerId)
            put("email", provider.email)
        }
    } ?: emptyList()

    val authInfoJson = JSONObject().apply {
        put("userId", currentUser?.uid)
        put("email", currentUser?.email)
        put("emailVerified", currentUser?.isEmailVerified)
        put("tenantId", currentUser?.tenantId)
        put("providerInfo", JSONArray(providerInfoList))
    }

    val errorInfoJson = JSONObject().apply {
        put("error", rootError.message ?: rootError.toString())
        put("operationType", operationType.value)
        put("path", path)
        put("authInfo", authInfoJson)
    }

    val jsonString = errorInfoJson.toString()
    Log.e("FirestoreError", "Firestore Error: $jsonString")
    return jsonString
}

enum class MessageType {
    TEXT,
    VOICE,
    CODE,
    PHOTO,
    VIDEO,
    LINK,
    MODEL_3D,
    FOLDER,
    FILE,
    PAYMENT,
    GAME_INVITE;

    companion object {
        fun fromRaw(raw: String): MessageType =
            entries.firstOrNull { it.name == raw } ?: TEXT
    }
}

enum class PaymentStatus {
    NONE,
    SENT,
    REQUESTED,
    PAID;

    companion object {
        fun fromRaw(raw: String): PaymentStatus =
            entries.firstOrNull { it.name == raw } ?: NONE
    }
}

enum class CallType {
    AUDIO,
    VIDEO,
    SCREEN_SHARE;

    companion object {
        fun fromRaw(raw: String): CallType =
            entries.firstOrNull { it.name == raw } ?: AUDIO
    }
}

enum class CallStatus {
    RINGING,
    ACTIVE,
    ENDED,
    DECLINED;

    companion object {
        fun fromRaw(raw: String): CallStatus =
            entries.firstOrNull { it.name == raw } ?: ENDED
    }
}

enum class GameType {
    NONE,
    CHESS,
    LUDO;

    companion object {
        fun fromRaw(raw: String): GameType =
            entries.firstOrNull { it.name == raw } ?: NONE
    }
}

enum class GameStatus {
    WAITING,
    ACTIVE,
    FINISHED;

    companion object {
        fun fromRaw(raw: String): GameStatus =
            entries.firstOrNull { it.name == raw } ?: WAITING
    }
}

enum class SpaceType(val label: String) {
    GROUP("Group"),
    CHANNEL("Channel"),
    CODELINE("Codeline");

    companion object {
        fun fromRaw(raw: String): SpaceType =
            entries.firstOrNull { it.name == raw } ?: GROUP
    }
}

enum class SpaceMessageKind {
    TEXT,
    PYTHON_GAME,
    CODE,
    LINK;

    companion object {
        fun fromRaw(raw: String): SpaceMessageKind =
            entries.firstOrNull { it.name == raw } ?: TEXT
    }
}

enum class PythonGameMode(val label: String) {
    CONSOLE("Console"),
    ARCADE("2D Arcade");

    companion object {
        fun fromRaw(raw: String): PythonGameMode =
            entries.firstOrNull { it.name == raw } ?: ARCADE
    }
}

@Keep
@IgnoreExtraProperties
data class UserProfile(
    @DocumentId val id: String = "",
    val userId: String = "",
    val email: String = "",
    val displayName: String = "",
    val profileLogo: String = "emblem:pulse:cyan",
    val phoneCode: String = "",
    val contactCount: Long = 0L,
    val statusText: String = "Ready to connect",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class PhoneCodeEntry(
    @DocumentId val id: String = "",
    val userId: String = "",
    val phoneCode: String = "",
    val displayName: String = "",
    val profileLogo: String = "emblem:pulse:cyan",
    val statusText: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class SavedContact(
    @DocumentId val id: String = "",
    val contactUserId: String = "",
    val phoneCode: String = "",
    val displayName: String = "",
    val profileLogo: String = "emblem:pulse:cyan",
    val relationTag: String = "Friend",
    val chatId: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class ChatRoom(
    @DocumentId val id: String = "",
    val participantOneId: String = "",
    val participantTwoId: String = "",
    val participantOneName: String = "",
    val participantTwoName: String = "",
    val participantOneLogo: String = "emblem:pulse:cyan",
    val participantTwoLogo: String = "emblem:pulse:cyan",
    val memberUids: List<String> = emptyList(),
    val lastMessageText: String = "",
    val lastMessageType: String = MessageType.TEXT.name,
    val lastSenderId: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun partnerId(myUid: String): String =
        if (participantOneId == myUid) participantTwoId else participantOneId

    fun partnerName(myUid: String): String =
        if (participantOneId == myUid) participantTwoName else participantOneName

    fun partnerLogo(myUid: String): String =
        if (participantOneId == myUid) participantTwoLogo else participantOneLogo
}

@Keep
@IgnoreExtraProperties
data class ChatMessage(
    @DocumentId val id: String = "",
    val chatId: String = "",
    val senderId: String = "",
    val senderName: String = "",
    val memberUids: List<String> = emptyList(),
    val messageType: String = MessageType.TEXT.name,
    val textContent: String = "",
    val attachmentTitle: String = "",
    val attachmentSub: String = "",
    val attachmentPayload: String = "",
    val paymentAmountCents: Long = 0L,
    val paymentCurrency: String = "",
    val paymentStatus: String = PaymentStatus.NONE.name,
    val gameId: String = "",
    val gameType: String = GameType.NONE.name,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class CallSession(
    @DocumentId val id: String = "",
    val callerId: String = "",
    val callerName: String = "",
    val calleeId: String = "",
    val calleeName: String = "",
    val memberUids: List<String> = emptyList(),
    val callType: String = CallType.AUDIO.name,
    val status: String = CallStatus.RINGING.name,
    val callerMuted: Boolean = false,
    val calleeMuted: Boolean = false,
    val callerVideoOn: Boolean = false,
    val calleeVideoOn: Boolean = false,
    val screenSharingBy: String = "",
    val liveCaption: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class GameMatch(
    @DocumentId val id: String = "",
    val gameType: String = GameType.CHESS.name,
    val title: String = "",
    val hostId: String = "",
    val hostName: String = "",
    val memberUids: List<String> = emptyList(),
    val playerNames: List<String> = emptyList(),
    val status: String = GameStatus.ACTIVE.name,
    val currentTurnIndex: Long = 0L,
    val winnerId: String = "",
    val winnerName: String = "",
    val moveCount: Long = 0L,
    val lastMoveText: String = "",
    val boardState: String = "",
    val diceValue: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class CommunitySpace(
    @DocumentId val id: String = "",
    val spaceType: String = SpaceType.GROUP.name,
    val title: String = "",
    val description: String = "",
    val joinCode: String = "",
    val ownerId: String = "",
    val ownerName: String = "",
    val memberUids: List<String> = emptyList(),
    val memberNames: List<String> = emptyList(),
    val allowJoinByCode: Boolean = true,
    val lastMessageText: String = "",
    val lastSenderName: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class SpaceCodeEntry(
    @DocumentId val id: String = "",
    val spaceId: String = "",
    val spaceType: String = SpaceType.GROUP.name,
    val joinCode: String = "",
    val title: String = "",
    val ownerId: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class SpaceMessage(
    @DocumentId val id: String = "",
    val spaceId: String = "",
    val senderId: String = "",
    val senderName: String = "",
    val messageKind: String = SpaceMessageKind.TEXT.name,
    val textContent: String = "",
    val codeTitle: String = "",
    val pythonCode: String = "",
    val linkedGameId: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class CodelineGame(
    @DocumentId val id: String = "",
    val spaceId: String = "",
    val creatorId: String = "",
    val creatorName: String = "",
    val title: String = "",
    val description: String = "",
    val pythonCode: String = "",
    val gameMode: String = PythonGameMode.ARCADE.name,
    val playCount: Long = 0L,
    val topScore: Long = 0L,
    val topScorerName: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

fun buildChatId(uidA: String, uidB: String): String =
    if (uidA <= uidB) "${uidA}__${uidB}" else "${uidB}__${uidA}"

fun normalizePhoneCode(raw: String): String =
    raw.trim().uppercase().replace(" ", "").filter { it in 'A'..'Z' || it in '0'..'9' || it == '+' || it == '-' }

fun generateDefaultPhoneCode(uid: String): String {
    val clean = uid.uppercase().filter { it in 'A'..'Z' || it in '0'..'9' }
    val suffix = clean.takeLast(6).padStart(6, '7')
    return "PC-$suffix"
}

fun generateDefaultSpaceCode(spaceType: SpaceType): String {
    val prefix = when (spaceType) {
        SpaceType.GROUP -> "GR"
        SpaceType.CHANNEL -> "CH"
        SpaceType.CODELINE -> "CL"
    }
    val chars = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"
    val suffix = (1..4).map { chars.random() }.joinToString("")
    return "$prefix-$suffix"
}

