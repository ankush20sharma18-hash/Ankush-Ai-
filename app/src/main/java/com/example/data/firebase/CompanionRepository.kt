package com.example.data.firebase

import android.content.Context
import com.example.R
import com.example.data.model.ChatMessage
import com.example.data.model.Conversation
import com.example.data.model.LanguagePreference
import com.example.data.model.MemoryCategory
import com.example.data.model.MemoryItem
import com.example.data.model.MemorySource
import com.example.data.model.MessageRole
import com.example.data.model.PersonalityMode
import com.example.data.model.UserProfile
import com.example.data.model.VoiceGender
import com.google.firebase.Firebase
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

class CompanionRepository(private val db: FirebaseFirestore) {

    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private val auth = Firebase.auth

    private fun requireUserId(): String =
        auth.currentUser?.uid
            ?: throw IllegalStateException("Please sign in with Google to access cloud data.")

    private fun userDoc(uid: String) = db.collection("users").document(uid)
    private fun conversationsCol(uid: String) = userDoc(uid).collection("conversations")
    private fun messagesCol(uid: String, conversationId: String) =
        conversationsCol(uid).document(conversationId).collection("messages")
    private fun memoriesCol(uid: String) = userDoc(uid).collection("memories")

    fun observeProfile(expectedUid: String): Flow<UserProfile?> = flow {
        require(expectedUid.isNotBlank()) { "User ID must not be blank" }
        val path = "users/$expectedUid"
        emitAll(
            userDoc(expectedUid)
                .snapshots()
                .map { snapshot ->
                    if (!snapshot.exists()) null
                    else snapshot.toObject(UserProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .catch { error ->
                    logStreamErrorIfActive(expectedUid, error, OperationType.GET, path)
                    throw error
                }
        )
    }

    suspend fun saveInitialProfile(
        displayName: String,
        preferredLanguage: LanguagePreference,
        voiceGender: VoiceGender,
        personalityMode: PersonalityMode,
        autoSpeakReplies: Boolean,
        memoryConsentGranted: Boolean,
        onboardingCompleted: Boolean
    ): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(
            IllegalStateException("Please sign in with Google first.")
        )
        val path = "users/$uid"
        val cleanName = displayName.trim().ifBlank { "Friend" }.take(60)
        return try {
            val docRef = userDoc(uid)
            val existing = docRef.get().await()
            if (existing.exists()) {
                docRef.update(
                    mapOf(
                        "displayName" to cleanName,
                        "preferredLanguage" to preferredLanguage.name,
                        "voiceGender" to voiceGender.name,
                        "personalityMode" to personalityMode.name,
                        "autoSpeakReplies" to autoSpeakReplies,
                        "memoryConsentGranted" to memoryConsentGranted,
                        "onboardingCompleted" to onboardingCompleted,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                val payload = mapOf(
                    "userId" to uid,
                    "displayName" to cleanName,
                    "preferredLanguage" to preferredLanguage.name,
                    "voiceGender" to voiceGender.name,
                    "personalityMode" to personalityMode.name,
                    "autoSpeakReplies" to autoSpeakReplies,
                    "memoryConsentGranted" to memoryConsentGranted,
                    "onboardingCompleted" to onboardingCompleted,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                docRef.set(payload).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun updateProfilePreferences(updates: Map<String, Any>): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(
            IllegalStateException("Please sign in with Google first.")
        )
        val path = "users/$uid"
        val allowedKeys = setOf(
            "displayName", "preferredLanguage", "voiceGender", "personalityMode",
            "autoSpeakReplies", "memoryConsentGranted", "onboardingCompleted"
        )
        val sanitized = updates.filterKeys { it in allowedKeys }.toMutableMap()
        if (sanitized["displayName"] is String) {
            sanitized["displayName"] = (sanitized["displayName"] as String).trim().ifBlank { "Friend" }.take(60)
        }
        sanitized["updatedAt"] = FieldValue.serverTimestamp()
        return try {
            userDoc(uid).update(sanitized).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    fun observeConversations(expectedUid: String): Flow<List<Conversation>> = flow {
        require(expectedUid.isNotBlank()) { "User ID must not be blank" }
        val path = "users/$expectedUid/conversations"
        emitAll(
            conversationsCol(expectedUid)
                .orderBy("updatedAt", Query.Direction.DESCENDING)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(Conversation::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .catch { error ->
                    logStreamErrorIfActive(expectedUid, error, OperationType.LIST, path)
                    throw error
                }
        )
    }

    fun observeMessages(expectedUid: String, conversationId: String): Flow<List<ChatMessage>> = flow {
        require(expectedUid.isNotBlank() && conversationId.isNotBlank())
        val path = "users/$expectedUid/conversations/$conversationId/messages"
        emitAll(
            messagesCol(expectedUid, conversationId)
                .orderBy("createdAt", Query.Direction.ASCENDING)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(ChatMessage::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .catch { error ->
                    logStreamErrorIfActive(expectedUid, error, OperationType.LIST, path)
                    throw error
                }
        )
    }

    suspend fun createConversation(
        firstMessagePreview: String,
        personalityMode: PersonalityMode,
        language: LanguagePreference
    ): Result<String> {
        var path = "users/unauthenticated/conversations"
        return try {
            val uid = requireUserId()
            val docRef = conversationsCol(uid).document()
            path = docRef.path
            val cleanTitle = firstMessagePreview.trim().ifBlank { "New chat" }.take(80)
            val cleanPreview = firstMessagePreview.trim().take(140)
            docRef.set(
                mapOf(
                    "userId" to uid,
                    "title" to cleanTitle,
                    "lastMessagePreview" to cleanPreview,
                    "personalityMode" to personalityMode.name,
                    "language" to language.name,
                    "messageCount" to 0L,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun addMessage(
        conversationId: String,
        role: MessageRole,
        text: String,
        personalityMode: PersonalityMode,
        language: LanguagePreference,
        updateTitleIfFirst: Boolean = false
    ): Result<String> {
        var path = "users/unauthenticated/conversations/$conversationId/messages"
        return try {
            val uid = requireUserId()
            require(conversationId.isNotBlank()) { "Conversation ID must not be blank" }
            val trimmed = text.trim().take(8000)
            require(trimmed.isNotEmpty()) { "Message text must not be empty" }

            val msgRef = messagesCol(uid, conversationId).document()
            val convRef = conversationsCol(uid).document(conversationId)
            path = msgRef.path

            val batch = db.batch()
            batch.set(
                msgRef,
                mapOf(
                    "userId" to uid,
                    "role" to role.name,
                    "text" to trimmed,
                    "personalityMode" to personalityMode.name,
                    "language" to language.name,
                    "createdAt" to FieldValue.serverTimestamp()
                )
            )
            val convUpdates = mutableMapOf<String, Any>(
                "lastMessagePreview" to trimmed.take(140),
                "personalityMode" to personalityMode.name,
                "language" to language.name,
                "messageCount" to FieldValue.increment(1L),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (updateTitleIfFirst && role == MessageRole.USER) {
                convUpdates["title"] = trimmed.take(80)
            }
            batch.update(convRef, convUpdates)
            batch.commit().await()
            Result.success(msgRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteConversation(conversationId: String): Result<Unit> {
        var path = "users/unauthenticated/conversations/$conversationId"
        return try {
            val uid = requireUserId()
            path = "users/$uid/conversations/$conversationId"
            val messages = messagesCol(uid, conversationId).get().await()
            commitBatchedDeletes(messages.documents.map { it.reference })
            conversationsCol(uid).document(conversationId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    suspend fun clearAllConversations(): Result<Unit> {
        var path = "users/unauthenticated/conversations"
        return try {
            val uid = requireUserId()
            path = "users/$uid/conversations"
            val conversations = conversationsCol(uid).get().await()
            for (conv in conversations.documents) {
                val messages = messagesCol(uid, conv.id).get().await()
                commitBatchedDeletes(messages.documents.map { it.reference })
            }
            commitBatchedDeletes(conversations.documents.map { it.reference })
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    fun observeMemories(expectedUid: String): Flow<List<MemoryItem>> = flow {
        require(expectedUid.isNotBlank()) { "User ID must not be blank" }
        val path = "users/$expectedUid/memories"
        emitAll(
            memoriesCol(expectedUid)
                .orderBy("updatedAt", Query.Direction.DESCENDING)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(MemoryItem::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .catch { error ->
                    logStreamErrorIfActive(expectedUid, error, OperationType.LIST, path)
                    throw error
                }
        )
    }

    suspend fun addMemory(
        content: String,
        category: MemoryCategory,
        source: MemorySource
    ): Result<String> {
        var path = "users/unauthenticated/memories"
        return try {
            val uid = requireUserId()
            val clean = content.trim().take(500)
            require(clean.isNotEmpty()) { "Memory text cannot be empty." }
            val docRef = memoriesCol(uid).document()
            path = docRef.path
            docRef.set(
                mapOf(
                    "userId" to uid,
                    "content" to clean,
                    "category" to category.name,
                    "source" to source.name,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateMemory(
        memoryId: String,
        content: String,
        category: MemoryCategory
    ): Result<Unit> {
        var path = "users/unauthenticated/memories/$memoryId"
        return try {
            val uid = requireUserId()
            val clean = content.trim().take(500)
            require(memoryId.isNotBlank() && clean.isNotEmpty())
            val docRef = memoriesCol(uid).document(memoryId)
            path = docRef.path
            docRef.update(
                mapOf(
                    "content" to clean,
                    "category" to category.name,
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

    suspend fun deleteMemory(memoryId: String): Result<Unit> {
        var path = "users/unauthenticated/memories/$memoryId"
        return try {
            val uid = requireUserId()
            path = "users/$uid/memories/$memoryId"
            memoriesCol(uid).document(memoryId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    suspend fun clearAllMemories(): Result<Unit> {
        var path = "users/unauthenticated/memories"
        return try {
            val uid = requireUserId()
            path = "users/$uid/memories"
            val memories = memoriesCol(uid).get().await()
            commitBatchedDeletes(memories.documents.map { it.reference })
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteAllUserData(): Result<Unit> {
        var path = "users/unauthenticated"
        return try {
            val uid = requireUserId()
            path = "users/$uid"
            val conversations = conversationsCol(uid).get().await()
            for (conv in conversations.documents) {
                val messages = messagesCol(uid, conv.id).get().await()
                commitBatchedDeletes(messages.documents.map { it.reference })
            }
            commitBatchedDeletes(conversations.documents.map { it.reference })
            val memories = memoriesCol(uid).get().await()
            commitBatchedDeletes(memories.documents.map { it.reference })
            userDoc(uid).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    private suspend fun commitBatchedDeletes(refs: List<com.google.firebase.firestore.DocumentReference>) {
        if (refs.isEmpty()) return
        refs.chunked(400).forEach { chunk ->
            val batch = db.batch()
            chunk.forEach { batch.delete(it) }
            batch.commit().await()
        }
    }

    private fun logStreamErrorIfActive(
        expectedUid: String,
        error: Throwable,
        operationType: OperationType,
        path: String
    ) {
        val firestoreError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (firestoreError == null && error is CancellationException) return
        val toLog = firestoreError ?: (error as? Exception) ?: return
        if (auth.currentUser?.uid == expectedUid) {
            handleFirestoreError(toLog, operationType, path)
        }
    }
}
