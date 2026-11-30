package com.example.data

import android.content.Context
import com.example.R
import com.example.model.CallSession
import com.example.model.CallStatus
import com.example.model.CallType
import com.example.model.ChatMessage
import com.example.model.ChatRoom
import com.example.model.CodelineGame
import com.example.model.CommunitySpace
import com.example.model.GameMatch
import com.example.model.GameStatus
import com.example.model.GameType
import com.example.model.MAX_SAVED_CONTACTS
import com.example.model.MessageType
import com.example.model.OperationType
import com.example.model.PaymentStatus
import com.example.model.PhoneCodeEntry
import com.example.model.PythonGameMode
import com.example.model.SavedContact
import com.example.model.SpaceCodeEntry
import com.example.model.SpaceMessage
import com.example.model.SpaceMessageKind
import com.example.model.SpaceType
import com.example.model.UserProfile
import com.example.model.buildChatId
import com.example.model.handleFirestoreError
import com.example.model.normalizePhoneCode
import com.google.firebase.Firebase
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

class PulseRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private fun requireUserId(): String {
        return auth.currentUser?.uid
            ?: throw IllegalStateException("User must be signed in with Google before accessing Firestore.")
    }

    private fun <T> wrapStreamErrors(
        flow: Flow<T>,
        uid: String,
        operationType: OperationType,
        path: String
    ): Flow<T> = flow.catch { error ->
        val firestoreError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (firestoreError == null && error is CancellationException) throw error
        val exceptionToLog = firestoreError ?: (error as? Exception)
        if (exceptionToLog != null && auth.currentUser?.uid == uid) {
            handleFirestoreError(exceptionToLog, operationType, path)
        }
        throw error
    }

    // --- Profile & Phone Code ---

    fun observeUserProfile(uid: String): Flow<UserProfile?> = flow {
        val signedInUid = requireUserId()
        check(signedInUid == uid)
        val path = "users/$uid"
        emitAll(
            wrapStreamErrors(
                db.collection("users").document(uid).snapshots().map { snap ->
                    if (!snap.exists()) null
                    else snap.toObject(UserProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                },
                uid,
                OperationType.GET,
                path
            )
        )
    }

    suspend fun saveUserProfile(
        existingProfile: UserProfile?,
        email: String,
        displayName: String,
        profileLogo: String,
        rawPhoneCode: String,
        statusText: String
    ): Result<UserProfile> {
        val uid = auth.currentUser?.uid
            ?: return Result.failure(IllegalStateException("Not signed in"))
        val cleanName = displayName.trim().take(40)
        val cleanPhoneCode = normalizePhoneCode(rawPhoneCode)
        val cleanLogo = profileLogo.ifBlank { "emblem:pulse:cyan" }.take(80000)
        val cleanStatus = statusText.trim().take(80)

        if (cleanName.length < 2) {
            return Result.failure(IllegalArgumentException("Display name must be at least 2 characters"))
        }
        if (cleanPhoneCode.length < 4 || cleanPhoneCode.length > 24) {
            return Result.failure(IllegalArgumentException("Phone code must be 4–24 characters (A-Z, 0-9, +, -)"))
        }

        val userRef = db.collection("users").document(uid)
        return try {
            val phoneRef = db.collection("phone_codes").document(cleanPhoneCode)
            val existingCodeDoc = phoneRef.get().await()
            if (existingCodeDoc.exists() && existingCodeDoc.getString("userId") != uid) {
                return Result.failure(IllegalStateException("Phone code $cleanPhoneCode is already claimed by another user"))
            }

            val batch = db.batch()
            if (existingProfile == null) {
                val userPayload = mapOf(
                    "userId" to uid,
                    "email" to email.take(200),
                    "displayName" to cleanName,
                    "profileLogo" to cleanLogo,
                    "phoneCode" to cleanPhoneCode,
                    "contactCount" to 0L,
                    "statusText" to cleanStatus,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                batch.set(userRef, userPayload)
            } else {
                batch.update(
                    userRef,
                    mapOf(
                        "displayName" to cleanName,
                        "profileLogo" to cleanLogo,
                        "phoneCode" to cleanPhoneCode,
                        "statusText" to cleanStatus,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                if (existingProfile.phoneCode.isNotBlank() && existingProfile.phoneCode != cleanPhoneCode) {
                    batch.delete(db.collection("phone_codes").document(existingProfile.phoneCode))
                }
            }

            if (existingCodeDoc.exists() && existingCodeDoc.getString("userId") == uid) {
                batch.update(
                    phoneRef,
                    mapOf(
                        "displayName" to cleanName,
                        "profileLogo" to cleanLogo,
                        "statusText" to cleanStatus,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            } else {
                batch.set(
                    phoneRef,
                    mapOf(
                        "userId" to uid,
                        "phoneCode" to cleanPhoneCode,
                        "displayName" to cleanName,
                        "profileLogo" to cleanLogo,
                        "statusText" to cleanStatus,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }

            batch.commit().await()
            val saved = (existingProfile ?: UserProfile(id = uid, userId = uid, email = email)).copy(
                displayName = cleanName,
                profileLogo = cleanLogo,
                phoneCode = cleanPhoneCode,
                statusText = cleanStatus
            )
            Result.success(saved)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, userRef.path)
            Result.failure(e)
        }
    }

    // --- Contacts (Max 150) ---

    fun observeContacts(uid: String): Flow<List<SavedContact>> = flow {
        val signedInUid = requireUserId()
        check(signedInUid == uid)
        val path = "users/$uid/contacts"
        emitAll(
            wrapStreamErrors(
                db.collection("users").document(uid).collection("contacts")
                    .snapshots()
                    .map { snap ->
                        snap.toObjects(SavedContact::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                            .sortedBy { it.displayName.lowercase() }
                    },
                uid,
                OperationType.LIST,
                path
            )
        )
    }

    suspend fun lookupPhoneCode(rawPhoneCode: String): Result<PhoneCodeEntry> {
        val code = normalizePhoneCode(rawPhoneCode)
        if (code.length < 4 || code.length > 24) {
            return Result.failure(IllegalArgumentException("Enter a valid 4–24 character phone code"))
        }
        val path = "phone_codes/$code"
        return try {
            requireUserId()
            val snap = db.collection("phone_codes").document(code).get().await()
            if (!snap.exists()) {
                Result.failure(NoSuchElementException("No account found with phone code $code"))
            } else {
                val entry = snap.toObject(PhoneCodeEntry::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    ?: return Result.failure(IllegalStateException("Invalid phone code entry"))
                Result.success(entry)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.GET, path)
            Result.failure(e)
        }
    }

    suspend fun addContactByPhoneCode(
        myProfile: UserProfile,
        rawPhoneCode: String,
        relationTag: String
    ): Result<SavedContact> {
        val uid = auth.currentUser?.uid
            ?: return Result.failure(IllegalStateException("User not signed in"))
        val code = normalizePhoneCode(rawPhoneCode)
        if (code.length < 4 || code.length > 24) {
            return Result.failure(IllegalArgumentException("Phone code must be 4–24 characters"))
        }
        if (myProfile.contactCount >= MAX_SAVED_CONTACTS) {
            return Result.failure(IllegalStateException("Contact limit reached: maximum 150 phone codes can be saved"))
        }
        val cleanRelation = relationTag.trim().ifBlank { "Friend" }.take(30)
        val path = "users/$uid/contacts"
        return try {
            val lookupSnap = db.collection("phone_codes").document(code).get().await()
            if (!lookupSnap.exists()) {
                return Result.failure(NoSuchElementException("No user registered with phone code $code"))
            }
            val target = lookupSnap.toObject(PhoneCodeEntry::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                ?: return Result.failure(IllegalStateException("Unable to read contact directory entry"))
            if (target.userId == uid) {
                return Result.failure(IllegalArgumentException("You cannot add your own phone code"))
            }

            val existingContactSnap = db.collection("users").document(uid)
                .collection("contacts").document(target.userId).get().await()
            if (existingContactSnap.exists()) {
                return Result.failure(IllegalStateException("${target.displayName} is already in your contacts"))
            }

            val chatId = buildChatId(uid, target.userId)
            val members = if (uid <= target.userId) listOf(uid, target.userId) else listOf(target.userId, uid)
            val p1Name = if (uid <= target.userId) myProfile.displayName else target.displayName
            val p2Name = if (uid <= target.userId) target.displayName else myProfile.displayName
            val p1Logo = if (uid <= target.userId) myProfile.profileLogo else target.profileLogo
            val p2Logo = if (uid <= target.userId) target.profileLogo else myProfile.profileLogo

            val chatRef = db.collection("chats").document(chatId)
            val existingChat = chatRef.get().await()

            val batch = db.batch()
            batch.update(
                db.collection("users").document(uid),
                mapOf(
                    "contactCount" to (myProfile.contactCount + 1L),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.set(
                db.collection("users").document(uid).collection("contacts").document(target.userId),
                mapOf(
                    "contactUserId" to target.userId,
                    "phoneCode" to target.phoneCode,
                    "displayName" to target.displayName,
                    "profileLogo" to target.profileLogo,
                    "relationTag" to cleanRelation,
                    "chatId" to chatId,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            if (!existingChat.exists()) {
                batch.set(
                    chatRef,
                    mapOf(
                        "participantOneId" to members[0],
                        "participantTwoId" to members[1],
                        "participantOneName" to p1Name,
                        "participantTwoName" to p2Name,
                        "participantOneLogo" to p1Logo,
                        "participantTwoLogo" to p2Logo,
                        "memberUids" to members,
                        "lastMessageText" to "Connected via phone code ${target.phoneCode}",
                        "lastMessageType" to MessageType.TEXT.name,
                        "lastSenderId" to uid,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }
            batch.commit().await()

            Result.success(
                SavedContact(
                    id = target.userId,
                    contactUserId = target.userId,
                    phoneCode = target.phoneCode,
                    displayName = target.displayName,
                    profileLogo = target.profileLogo,
                    relationTag = cleanRelation,
                    chatId = chatId
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun removeContact(myProfile: UserProfile, contactUid: String): Result<Unit> {
        val uid = auth.currentUser?.uid
            ?: return Result.failure(IllegalStateException("User not signed in"))
        val path = "users/$uid/contacts/$contactUid"
        return try {
            val batch = db.batch()
            batch.delete(db.collection("users").document(uid).collection("contacts").document(contactUid))
            batch.update(
                db.collection("users").document(uid),
                mapOf(
                    "contactCount" to (myProfile.contactCount - 1L).coerceAtLeast(0L),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    // --- Chats & Rich Messages ---

    fun observeChats(uid: String): Flow<List<ChatRoom>> = flow {
        val signedInUid = requireUserId()
        check(signedInUid == uid)
        val path = "chats"
        emitAll(
            wrapStreamErrors(
                db.collection("chats")
                    .whereArrayContains("memberUids", uid)
                    .snapshots()
                    .map { snap ->
                        snap.toObjects(ChatRoom::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                            .sortedByDescending { it.updatedAt ?: it.createdAt ?: Timestamp(0, 0) }
                    },
                uid,
                OperationType.LIST,
                path
            )
        )
    }

    fun observeMessages(chatId: String, uid: String): Flow<List<ChatMessage>> = flow {
        val signedInUid = requireUserId()
        check(signedInUid == uid)
        val path = "chats/$chatId/messages"
        emitAll(
            wrapStreamErrors(
                db.collection("chats").document(chatId).collection("messages")
                    .whereArrayContains("memberUids", uid)
                    .snapshots()
                    .map { snap ->
                        snap.toObjects(ChatMessage::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                            .sortedBy { it.createdAt ?: Timestamp(0, 0) }
                    },
                uid,
                OperationType.LIST,
                path
            )
        )
    }

    suspend fun ensureChatRoom(myProfile: UserProfile, contact: SavedContact): Result<ChatRoom> {
        val uid = auth.currentUser?.uid
            ?: return Result.failure(IllegalStateException("User not signed in"))
        val chatId = contact.chatId.ifBlank { buildChatId(uid, contact.contactUserId) }
        val members = if (uid <= contact.contactUserId) listOf(uid, contact.contactUserId) else listOf(contact.contactUserId, uid)
        val p1Name = if (uid <= contact.contactUserId) myProfile.displayName else contact.displayName
        val p2Name = if (uid <= contact.contactUserId) contact.displayName else myProfile.displayName
        val p1Logo = if (uid <= contact.contactUserId) myProfile.profileLogo else contact.profileLogo
        val p2Logo = if (uid <= contact.contactUserId) contact.profileLogo else myProfile.profileLogo
        val chatRef = db.collection("chats").document(chatId)
        return try {
            val snap = chatRef.get().await()
            if (!snap.exists()) {
                chatRef.set(
                    mapOf(
                        "participantOneId" to members[0],
                        "participantTwoId" to members[1],
                        "participantOneName" to p1Name,
                        "participantTwoName" to p2Name,
                        "participantOneLogo" to p1Logo,
                        "participantTwoLogo" to p2Logo,
                        "memberUids" to members,
                        "lastMessageText" to "Chat started",
                        "lastMessageType" to MessageType.TEXT.name,
                        "lastSenderId" to uid,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            val refreshed = chatRef.get().await()
                .toObject(ChatRoom::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                ?: ChatRoom(
                    id = chatId,
                    participantOneId = members[0],
                    participantTwoId = members[1],
                    participantOneName = p1Name,
                    participantTwoName = p2Name,
                    participantOneLogo = p1Logo,
                    participantTwoLogo = p2Logo,
                    memberUids = members
                )
            Result.success(refreshed)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, chatRef.path)
            Result.failure(e)
        }
    }

    suspend fun sendMessage(
        chatRoom: ChatRoom,
        senderProfile: UserProfile,
        messageType: MessageType,
        textContent: String,
        attachmentTitle: String = "",
        attachmentSub: String = "",
        attachmentPayload: String = "",
        paymentAmountCents: Long = 0L,
        paymentCurrency: String = "",
        paymentStatus: PaymentStatus = PaymentStatus.NONE,
        gameId: String = "",
        gameType: GameType = GameType.NONE
    ): Result<Unit> {
        val uid = auth.currentUser?.uid
            ?: return Result.failure(IllegalStateException("User not signed in"))
        val chatId = chatRoom.id
        if (chatId.isBlank()) return Result.failure(IllegalArgumentException("Missing chatId"))

        val previewText = when (messageType) {
            MessageType.TEXT -> textContent
            MessageType.VOICE -> "Voice message (${attachmentSub.ifBlank { "audio" }})"
            MessageType.CODE -> "Code snippet: ${attachmentTitle.ifBlank { "Source" }}"
            MessageType.PHOTO -> "Shared a photo"
            MessageType.VIDEO -> "Shared video: ${attachmentTitle.ifBlank { "Clip" }}"
            MessageType.LINK -> "Link: ${attachmentTitle.ifBlank { textContent }}"
            MessageType.MODEL_3D -> "3D Model: ${attachmentTitle.ifBlank { "Mesh" }}"
            MessageType.FOLDER -> "Folder: ${attachmentTitle.ifBlank { "Directory" }}"
            MessageType.FILE -> "File: ${attachmentTitle.ifBlank { "Document" }}"
            MessageType.PAYMENT -> "Payment ${paymentStatus.name.lowercase()}: $paymentCurrency ${paymentAmountCents / 100.0}"
            MessageType.GAME_INVITE -> "Game invite: ${gameType.name}"
        }.take(290)

        val msgRef = db.collection("chats").document(chatId).collection("messages").document()
        return try {
            val batch = db.batch()
            val chatRef = db.collection("chats").document(chatId)
            val existingChat = chatRef.get().await()
            if (!existingChat.exists()) {
                batch.set(
                    chatRef,
                    mapOf(
                        "participantOneId" to chatRoom.participantOneId,
                        "participantTwoId" to chatRoom.participantTwoId,
                        "participantOneName" to chatRoom.participantOneName.ifBlank { "User" },
                        "participantTwoName" to chatRoom.participantTwoName.ifBlank { "Contact" },
                        "participantOneLogo" to chatRoom.participantOneLogo.ifBlank { "emblem:pulse:cyan" },
                        "participantTwoLogo" to chatRoom.participantTwoLogo.ifBlank { "emblem:pulse:cyan" },
                        "memberUids" to chatRoom.memberUids,
                        "lastMessageText" to previewText,
                        "lastMessageType" to messageType.name,
                        "lastSenderId" to uid,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            } else {
                batch.update(
                    chatRef,
                    mapOf(
                        "lastMessageText" to previewText,
                        "lastMessageType" to messageType.name,
                        "lastSenderId" to uid,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }

            batch.set(
                msgRef,
                mapOf(
                    "chatId" to chatId,
                    "senderId" to uid,
                    "senderName" to senderProfile.displayName.take(40),
                    "memberUids" to chatRoom.memberUids,
                    "messageType" to messageType.name,
                    "textContent" to textContent.take(8000),
                    "attachmentTitle" to attachmentTitle.take(160),
                    "attachmentSub" to attachmentSub.take(240),
                    "attachmentPayload" to attachmentPayload.take(450000),
                    "paymentAmountCents" to paymentAmountCents.coerceIn(0L, 100000000L),
                    "paymentCurrency" to paymentCurrency.take(10),
                    "paymentStatus" to paymentStatus.name,
                    "gameId" to gameId.take(128),
                    "gameType" to gameType.name,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, msgRef.path)
            Result.failure(e)
        }
    }

    suspend fun settlePaymentMessage(chatId: String, messageId: String): Result<Unit> {
        val path = "chats/$chatId/messages/$messageId"
        return try {
            requireUserId()
            db.collection("chats").document(chatId)
                .collection("messages").document(messageId)
                .update(
                    mapOf(
                        "paymentStatus" to PaymentStatus.PAID.name,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    // --- Calls (Voice, Video, Screen Share) ---

    fun observeCalls(uid: String): Flow<List<CallSession>> = flow {
        val signedInUid = requireUserId()
        check(signedInUid == uid)
        val path = "calls"
        emitAll(
            wrapStreamErrors(
                db.collection("calls")
                    .whereArrayContains("memberUids", uid)
                    .snapshots()
                    .map { snap ->
                        snap.toObjects(CallSession::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                            .sortedByDescending { it.updatedAt ?: it.createdAt ?: Timestamp(0, 0) }
                    },
                uid,
                OperationType.LIST,
                path
            )
        )
    }

    suspend fun startCall(
        caller: UserProfile,
        calleeId: String,
        calleeName: String,
        callType: CallType
    ): Result<CallSession> {
        val uid = auth.currentUser?.uid
            ?: return Result.failure(IllegalStateException("User not signed in"))
        val callRef = db.collection("calls").document()
        val members = if (uid <= calleeId) listOf(uid, calleeId) else listOf(calleeId, uid)
        val isVideo = callType == CallType.VIDEO
        val sharingBy = if (callType == CallType.SCREEN_SHARE) uid else ""
        return try {
            val payload = mapOf(
                "callerId" to uid,
                "callerName" to caller.displayName.take(40),
                "calleeId" to calleeId,
                "calleeName" to calleeName.take(40),
                "memberUids" to members,
                "callType" to callType.name,
                "status" to CallStatus.RINGING.name,
                "callerMuted" to false,
                "calleeMuted" to false,
                "callerVideoOn" to isVideo,
                "calleeVideoOn" to isVideo,
                "screenSharingBy" to sharingBy,
                "liveCaption" to when (callType) {
                    CallType.AUDIO -> "Voice call ringing..."
                    CallType.VIDEO -> "Video call ringing..."
                    CallType.SCREEN_SHARE -> "${caller.displayName} started screen sharing"
                },
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            callRef.set(payload).await()
            Result.success(
                CallSession(
                    id = callRef.id,
                    callerId = uid,
                    callerName = caller.displayName,
                    calleeId = calleeId,
                    calleeName = calleeName,
                    memberUids = members,
                    callType = callType.name,
                    status = CallStatus.RINGING.name,
                    callerVideoOn = isVideo,
                    calleeVideoOn = isVideo,
                    screenSharingBy = sharingBy
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, callRef.path)
            Result.failure(e)
        }
    }

    suspend fun updateCall(callId: String, updates: Map<String, Any>): Result<Unit> {
        val path = "calls/$callId"
        return try {
            requireUserId()
            val payload = updates.toMutableMap().apply {
                put("updatedAt", FieldValue.serverTimestamp())
            }
            db.collection("calls").document(callId).update(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    // --- Multiplayer Chess & Ludo ---

    fun observeGames(uid: String): Flow<List<GameMatch>> = flow {
        val signedInUid = requireUserId()
        check(signedInUid == uid)
        val path = "games"
        emitAll(
            wrapStreamErrors(
                db.collection("games")
                    .whereArrayContains("memberUids", uid)
                    .snapshots()
                    .map { snap ->
                        snap.toObjects(GameMatch::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                            .sortedByDescending { it.updatedAt ?: it.createdAt ?: Timestamp(0, 0) }
                    },
                uid,
                OperationType.LIST,
                path
            )
        )
    }

    suspend fun createGameMatch(
        host: UserProfile,
        opponents: List<SavedContact>,
        gameType: GameType,
        initialBoardState: String,
        chatRoomForInvite: ChatRoom? = null
    ): Result<GameMatch> {
        val uid = auth.currentUser?.uid
            ?: return Result.failure(IllegalStateException("User not signed in"))
        if (opponents.isEmpty()) {
            return Result.failure(IllegalArgumentException("Select at least one contact/relative to play"))
        }
        val selectedOpponents = if (gameType == GameType.CHESS) opponents.take(1) else opponents.take(3)
        val memberUids = listOf(uid) + selectedOpponents.map { it.contactUserId }
        val playerNames = listOf(host.displayName.take(40)) + selectedOpponents.map { it.displayName.take(40) }
        val title = when (gameType) {
            GameType.CHESS -> "Chess: ${host.displayName} vs ${selectedOpponents.first().displayName}"
            GameType.LUDO -> "Ludo (${memberUids.size}P): ${host.displayName} & family"
            GameType.NONE -> "Match"
        }.take(60)

        val gameRef = db.collection("games").document()
        return try {
            val payload = mapOf(
                "gameType" to gameType.name,
                "title" to title,
                "hostId" to uid,
                "hostName" to host.displayName.take(40),
                "memberUids" to memberUids,
                "playerNames" to playerNames,
                "status" to GameStatus.ACTIVE.name,
                "currentTurnIndex" to 0L,
                "winnerId" to "",
                "winnerName" to "",
                "moveCount" to 0L,
                "lastMoveText" to "Match started",
                "boardState" to initialBoardState.take(8000),
                "diceValue" to 0L,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            gameRef.set(payload).await()

            if (chatRoomForInvite != null) {
                sendMessage(
                    chatRoom = chatRoomForInvite,
                    senderProfile = host,
                    messageType = MessageType.GAME_INVITE,
                    textContent = "Invited you to play ${gameType.name.lowercase().replaceFirstChar { it.uppercase() }}!",
                    attachmentTitle = title,
                    attachmentSub = "${memberUids.size} players • Tap to play",
                    gameId = gameRef.id,
                    gameType = gameType
                )
            }

            Result.success(
                GameMatch(
                    id = gameRef.id,
                    gameType = gameType.name,
                    title = title,
                    hostId = uid,
                    hostName = host.displayName,
                    memberUids = memberUids,
                    playerNames = playerNames,
                    status = GameStatus.ACTIVE.name,
                    currentTurnIndex = 0L,
                    moveCount = 0L,
                    lastMoveText = "Match started",
                    boardState = initialBoardState,
                    diceValue = 0L
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, gameRef.path)
            Result.failure(e)
        }
    }

    suspend fun updateGameMatch(
        gameId: String,
        boardState: String,
        currentTurnIndex: Int,
        moveCount: Long,
        lastMoveText: String,
        diceValue: Int = 0,
        status: GameStatus = GameStatus.ACTIVE,
        winnerId: String = "",
        winnerName: String = ""
    ): Result<Unit> {
        val path = "games/$gameId"
        return try {
            requireUserId()
            db.collection("games").document(gameId).update(
                mapOf(
                    "boardState" to boardState.take(8000),
                    "currentTurnIndex" to currentTurnIndex.toLong(),
                    "moveCount" to moveCount,
                    "lastMoveText" to lastMoveText.take(120),
                    "diceValue" to diceValue.coerceIn(0, 6).toLong(),
                    "status" to status.name,
                    "winnerId" to winnerId.take(128),
                    "winnerName" to winnerName.take(40),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    // --- Groups, Channels & Codelines ---

    fun observeSpaces(uid: String): Flow<List<CommunitySpace>> = flow {
        val signedInUid = requireUserId()
        check(signedInUid == uid)
        val path = "spaces"
        emitAll(
            wrapStreamErrors(
                db.collection("spaces")
                    .whereArrayContains("memberUids", uid)
                    .snapshots()
                    .map { snap ->
                        snap.toObjects(CommunitySpace::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                            .sortedByDescending { it.updatedAt ?: it.createdAt ?: Timestamp(0, 0) }
                    },
                uid,
                OperationType.LIST,
                path
            )
        )
    }

    fun observeSpaceMessages(spaceId: String, uid: String): Flow<List<SpaceMessage>> = flow {
        val signedInUid = requireUserId()
        check(signedInUid == uid)
        val path = "spaces/$spaceId/messages"
        emitAll(
            wrapStreamErrors(
                db.collection("spaces").document(spaceId).collection("messages")
                    .snapshots()
                    .map { snap ->
                        snap.toObjects(SpaceMessage::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                            .sortedBy { it.createdAt ?: Timestamp(0, 0) }
                    },
                uid,
                OperationType.LIST,
                path
            )
        )
    }

    fun observeCodelineGames(spaceId: String, uid: String): Flow<List<CodelineGame>> = flow {
        val signedInUid = requireUserId()
        check(signedInUid == uid)
        val path = "spaces/$spaceId/games"
        emitAll(
            wrapStreamErrors(
                db.collection("spaces").document(spaceId).collection("games")
                    .snapshots()
                    .map { snap ->
                        snap.toObjects(CodelineGame::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                            .sortedByDescending { it.updatedAt ?: it.createdAt ?: Timestamp(0, 0) }
                    },
                uid,
                OperationType.LIST,
                path
            )
        )
    }

    suspend fun createSpace(
        owner: UserProfile,
        spaceType: SpaceType,
        title: String,
        description: String,
        rawJoinCode: String,
        initialContacts: List<SavedContact>,
        allowJoinByCode: Boolean = true
    ): Result<CommunitySpace> {
        val uid = auth.currentUser?.uid
            ?: return Result.failure(IllegalStateException("User not signed in"))
        val cleanTitle = title.trim().take(60)
        val cleanDesc = description.trim().take(240)
        val joinCode = normalizePhoneCode(rawJoinCode)

        if (cleanTitle.length < 2) {
            return Result.failure(IllegalArgumentException("Name must be at least 2 characters"))
        }
        if (joinCode.length < 4 || joinCode.length > 24) {
            return Result.failure(IllegalArgumentException("Join code must be 4–24 characters (A-Z, 0-9, +, -)"))
        }

        val uniqueInvitees = initialContacts
            .filter { it.contactUserId.isNotBlank() && it.contactUserId != uid }
            .distinctBy { it.contactUserId }
            .take(149)

        val memberUids = listOf(uid) + uniqueInvitees.map { it.contactUserId }
        val memberNames = listOf(owner.displayName.ifBlank { "Owner" }.take(40)) +
            uniqueInvitees.map { it.displayName.ifBlank { "Member" }.take(40) }

        val spaceRef = db.collection("spaces").document()
        val codeRef = db.collection("space_codes").document(joinCode)
        val initialText = when (spaceType) {
            SpaceType.GROUP -> "Group created by ${owner.displayName}"
            SpaceType.CHANNEL -> "Channel created by ${owner.displayName}"
            SpaceType.CODELINE -> "Codeline created • Paste & play Python games!"
        }.take(290)

        return try {
            val existingCode = codeRef.get().await()
            if (existingCode.exists()) {
                return Result.failure(IllegalStateException("Join code $joinCode is already taken"))
            }

            val batch = db.batch()
            batch.set(
                spaceRef,
                mapOf(
                    "spaceType" to spaceType.name,
                    "title" to cleanTitle,
                    "description" to cleanDesc,
                    "joinCode" to joinCode,
                    "ownerId" to uid,
                    "ownerName" to owner.displayName.ifBlank { "Owner" }.take(40),
                    "memberUids" to memberUids,
                    "memberNames" to memberNames,
                    "allowJoinByCode" to allowJoinByCode,
                    "lastMessageText" to initialText,
                    "lastSenderName" to owner.displayName.ifBlank { "Owner" }.take(40),
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.set(
                codeRef,
                mapOf(
                    "spaceId" to spaceRef.id,
                    "spaceType" to spaceType.name,
                    "joinCode" to joinCode,
                    "title" to cleanTitle,
                    "ownerId" to uid,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.commit().await()

            Result.success(
                CommunitySpace(
                    id = spaceRef.id,
                    spaceType = spaceType.name,
                    title = cleanTitle,
                    description = cleanDesc,
                    joinCode = joinCode,
                    ownerId = uid,
                    ownerName = owner.displayName,
                    memberUids = memberUids,
                    memberNames = memberNames,
                    allowJoinByCode = allowJoinByCode,
                    lastMessageText = initialText,
                    lastSenderName = owner.displayName
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, spaceRef.path)
            Result.failure(e)
        }
    }

    suspend fun joinSpaceByCode(
        myProfile: UserProfile,
        rawJoinCode: String
    ): Result<CommunitySpace> {
        val uid = auth.currentUser?.uid
            ?: return Result.failure(IllegalStateException("User not signed in"))
        val code = normalizePhoneCode(rawJoinCode)
        if (code.length < 4 || code.length > 24) {
            return Result.failure(IllegalArgumentException("Enter a valid 4–24 character join code"))
        }

        val codePath = "space_codes/$code"
        return try {
            val codeSnap = db.collection("space_codes").document(code).get().await()
            if (!codeSnap.exists()) {
                return Result.failure(NoSuchElementException("No Group, Channel, or Codeline found with code $code"))
            }
            val codeEntry = codeSnap.toObject(SpaceCodeEntry::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                ?: return Result.failure(IllegalStateException("Invalid space join code"))

            val spaceRef = db.collection("spaces").document(codeEntry.spaceId)
            val spaceSnap = spaceRef.get().await()
            if (!spaceSnap.exists()) {
                return Result.failure(NoSuchElementException("Space no longer exists"))
            }
            val space = spaceSnap.toObject(CommunitySpace::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                ?: return Result.failure(IllegalStateException("Unable to load space"))

            if (uid in space.memberUids) {
                return Result.success(space)
            }
            if (!space.allowJoinByCode) {
                return Result.failure(IllegalStateException("${space.title} is invite-only"))
            }
            if (space.memberUids.size >= 150) {
                return Result.failure(IllegalStateException("${space.title} has reached the 150-member limit"))
            }

            val updatedUids = space.memberUids + uid
            val updatedNames = space.memberNames + myProfile.displayName.ifBlank { "Member" }.take(40)
            spaceRef.update(
                mapOf(
                    "memberUids" to updatedUids,
                    "memberNames" to updatedNames,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()

            Result.success(
                space.copy(
                    memberUids = updatedUids,
                    memberNames = updatedNames
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, codePath)
            Result.failure(e)
        }
    }

    suspend fun addMembersToSpace(
        space: CommunitySpace,
        contactsToAdd: List<SavedContact>
    ): Result<Int> {
        val uid = auth.currentUser?.uid
            ?: return Result.failure(IllegalStateException("User not signed in"))
        if (space.ownerId != uid) {
            return Result.failure(IllegalStateException("Only the owner can add members directly; others can use the join code"))
        }
        val existingSet = space.memberUids.toSet()
        val freshContacts = contactsToAdd
            .filter { it.contactUserId.isNotBlank() && it.contactUserId !in existingSet }
            .distinctBy { it.contactUserId }
            .take((150 - space.memberUids.size).coerceAtLeast(0))

        if (freshContacts.isEmpty()) {
            return Result.failure(IllegalArgumentException("Select at least one new contact to add"))
        }

        val updatedUids = space.memberUids + freshContacts.map { it.contactUserId }
        val updatedNames = space.memberNames + freshContacts.map { it.displayName.ifBlank { "Member" }.take(40) }
        val path = "spaces/${space.id}"

        return try {
            db.collection("spaces").document(space.id).update(
                mapOf(
                    "memberUids" to updatedUids,
                    "memberNames" to updatedNames,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(freshContacts.size)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun sendSpaceMessage(
        space: CommunitySpace,
        senderProfile: UserProfile,
        messageKind: SpaceMessageKind,
        textContent: String,
        codeTitle: String = "",
        pythonCode: String = "",
        linkedGameId: String = ""
    ): Result<Unit> {
        val uid = auth.currentUser?.uid
            ?: return Result.failure(IllegalStateException("User not signed in"))
        if (space.id.isBlank()) return Result.failure(IllegalArgumentException("Missing spaceId"))
        if (space.spaceType == SpaceType.CHANNEL.name && space.ownerId != uid) {
            return Result.failure(IllegalStateException("Only the Channel owner can broadcast messages"))
        }

        val preview = when (messageKind) {
            SpaceMessageKind.TEXT -> textContent
            SpaceMessageKind.PYTHON_GAME -> "Published Python Game: ${codeTitle.ifBlank { "Game" }}"
            SpaceMessageKind.CODE -> "Python Snippet: ${codeTitle.ifBlank { "Script" }}"
            SpaceMessageKind.LINK -> "Link: ${codeTitle.ifBlank { textContent }}"
        }.take(290)

        val spaceRef = db.collection("spaces").document(space.id)
        val msgRef = spaceRef.collection("messages").document()
        return try {
            val batch = db.batch()
            batch.set(
                msgRef,
                mapOf(
                    "spaceId" to space.id,
                    "senderId" to uid,
                    "senderName" to senderProfile.displayName.ifBlank { "Member" }.take(40),
                    "messageKind" to messageKind.name,
                    "textContent" to textContent.take(8000),
                    "codeTitle" to codeTitle.take(100),
                    "pythonCode" to pythonCode.take(20000),
                    "linkedGameId" to linkedGameId.take(128),
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.update(
                spaceRef,
                mapOf(
                    "lastMessageText" to preview,
                    "lastSenderName" to senderProfile.displayName.ifBlank { "Member" }.take(40),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, msgRef.path)
            Result.failure(e)
        }
    }

    suspend fun publishCodelineGame(
        space: CommunitySpace,
        creator: UserProfile,
        title: String,
        description: String,
        pythonCode: String,
        gameMode: PythonGameMode
    ): Result<CodelineGame> {
        val uid = auth.currentUser?.uid
            ?: return Result.failure(IllegalStateException("User not signed in"))
        if (space.spaceType != SpaceType.CODELINE.name) {
            return Result.failure(IllegalArgumentException("Games can only be published inside a Codeline"))
        }
        val cleanTitle = title.trim().take(60)
        val cleanDesc = description.trim().take(200)
        val cleanCode = pythonCode.trim().take(20000)
        if (cleanTitle.length < 2) {
            return Result.failure(IllegalArgumentException("Game title must be at least 2 characters"))
        }
        if (cleanCode.isEmpty()) {
            return Result.failure(IllegalArgumentException("Paste Python code before publishing"))
        }

        val spaceRef = db.collection("spaces").document(space.id)
        val gameRef = spaceRef.collection("games").document()
        val msgRef = spaceRef.collection("messages").document()

        return try {
            val batch = db.batch()
            batch.set(
                gameRef,
                mapOf(
                    "spaceId" to space.id,
                    "creatorId" to uid,
                    "creatorName" to creator.displayName.ifBlank { "Coder" }.take(40),
                    "title" to cleanTitle,
                    "description" to cleanDesc,
                    "pythonCode" to cleanCode,
                    "gameMode" to gameMode.name,
                    "playCount" to 0L,
                    "topScore" to 0L,
                    "topScorerName" to "",
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.set(
                msgRef,
                mapOf(
                    "spaceId" to space.id,
                    "senderId" to uid,
                    "senderName" to creator.displayName.ifBlank { "Coder" }.take(40),
                    "messageKind" to SpaceMessageKind.PYTHON_GAME.name,
                    "textContent" to cleanDesc.ifBlank { "Tap Play to launch this Python game in Codeline!" },
                    "codeTitle" to cleanTitle,
                    "pythonCode" to cleanCode,
                    "linkedGameId" to gameRef.id,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.update(
                spaceRef,
                mapOf(
                    "lastMessageText" to "New Python Game: $cleanTitle".take(290),
                    "lastSenderName" to creator.displayName.ifBlank { "Coder" }.take(40),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.commit().await()

            Result.success(
                CodelineGame(
                    id = gameRef.id,
                    spaceId = space.id,
                    creatorId = uid,
                    creatorName = creator.displayName,
                    title = cleanTitle,
                    description = cleanDesc,
                    pythonCode = cleanCode,
                    gameMode = gameMode.name
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, gameRef.path)
            Result.failure(e)
        }
    }

    suspend fun recordCodelineGameScore(
        spaceId: String,
        game: CodelineGame,
        playerName: String,
        score: Long
    ): Result<Unit> {
        val path = "spaces/$spaceId/games/${game.id}"
        return try {
            requireUserId()
            val safeScore = score.coerceIn(0L, 10_000_000L)
            val newTopScore = maxOf(game.topScore, safeScore)
            val newTopScorer = if (safeScore > game.topScore) {
                playerName.ifBlank { "Player" }.take(40)
            } else {
                game.topScorerName.take(40)
            }
            db.collection("spaces").document(spaceId)
                .collection("games").document(game.id)
                .update(
                    mapOf(
                        "playCount" to (game.playCount + 1L).coerceAtMost(1_000_000L),
                        "topScore" to newTopScore,
                        "topScorerName" to newTopScorer,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }
}
