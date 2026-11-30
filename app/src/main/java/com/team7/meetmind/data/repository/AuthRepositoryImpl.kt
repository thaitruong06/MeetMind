package com.team7.meetmind.data.repository

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.Base64
import java.io.ByteArrayOutputStream
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.UserProfileChangeRequest
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.DocumentReference
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.SetOptions
import com.team7.meetmind.core.suspendRunCatching
import com.team7.meetmind.data.mapper.mapAuthFailure
import com.team7.meetmind.domain.model.SessionState
import com.team7.meetmind.domain.model.User
import com.team7.meetmind.domain.repository.AuthRepository
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

class AuthRepositoryImpl(
    private val auth: FirebaseAuth,
    private val firestore: FirebaseFirestore,
) : AuthRepository {

    init {
        // Email đặt lại mật khẩu của Firebase sẽ gửi bằng tiếng Việt.
        auth.setLanguageCode("vi")
    }

    /**
     * Khi đăng ký, Firebase đăng nhập ngay sau createUser, TRƯỚC khi tên hiển thị được lưu.
     * Cờ này giữ yên trạng thái phiên gửi lên giao diện cho tới khi cả hai bước xong,
     * để Trang chủ không chớp tên cũ (email) rồi mới đổi sang tên thật.
     */
    private val sessionUpdatesPaused = MutableStateFlow(value = false)

    private fun authState(): Flow<FirebaseUser?> = callbackFlow {
        // Listener được gọi ngay một lần khi đăng ký, rồi mỗi khi đăng nhập/đăng xuất.
        val listener = FirebaseAuth.AuthStateListener { trySend(it.currentUser) }
        auth.addAuthStateListener(listener)
        awaitClose { auth.removeAuthStateListener(listener) }
    }

    override fun observeSession(): Flow<SessionState> =
        combine(authState(), sessionUpdatesPaused) { user, paused -> user to paused }
            .filter { (_, paused) -> !paused }
            .flatMapLatest { (user, _) ->
                if (user == null) flowOf(SessionState.Unauthenticated)
                else firestore.collection("users").document(user.uid).addSnapshotListenerFlow()
                    .map { snapshot ->
                        val profileName = snapshot.getString("fullName")
                        SessionState.Authenticated(user.toDomainUser(
                            displayNameOverride = profileName,
                            avatarBase64 = snapshot.getString("avatarBase64")
                        ))
                    }
            }
            .distinctUntilChanged()

    override suspend fun login(email: String, password: String): Result<Unit> =
        suspendRunCatching {
            auth.signInWithEmailAndPassword(email, password).await()
            Unit
        }.mapAuthFailure()

    override suspend fun loginWithGoogle(idToken: String): Result<Unit> =
        suspendRunCatching {
            val credential = GoogleAuthProvider.getCredential(idToken, null)
            val user = auth.signInWithCredential(credential).await().user
                ?: error("Firebase không trả về tài khoản Google")
            val profile = firestore.collection("users").document(user.uid)
            val existing = profile.get().await()
            val data = mutableMapOf<String, Any?>(
                "email" to user.email,
                "fullName" to (user.displayName ?: user.email?.substringBefore('@').orEmpty())
            )
            if (!existing.exists() || !existing.contains("createdAt")) {
                data["createdAt"] = FieldValue.serverTimestamp()
            }
            profile.set(data, SetOptions.merge()).await()
            Unit
        }.mapAuthFailure()

    override suspend fun register(name: String, email: String, password: String): Result<Unit> =
        suspendRunCatching {
            sessionUpdatesPaused.value = true
            try {
                val user = auth.createUserWithEmailAndPassword(email, password).await().user
                    ?: error("Firebase không trả về người dùng sau khi đăng ký")

                // Lưu tên vào hồ sơ Auth. Nếu bước này lỗi thì tài khoản vẫn hợp lệ (hiển thị email thay tên).
                suspendRunCatching {
                    user.updateProfile(UserProfileChangeRequest.Builder().setDisplayName(name).build()).await()
                }

                // Hồ sơ trong Firestore. Không await: Firestore tự xếp hàng và đồng bộ khi có mạng.
                firestore.collection("users").document(user.uid).set(
                    mapOf(
                        "fullName" to name,
                        "email" to email,
                        "createdAt" to FieldValue.serverTimestamp()
                    ),
                    SetOptions.merge()
                )
                Unit
            } finally {
                sessionUpdatesPaused.value = false
            }
        }.mapAuthFailure()

    override suspend fun sendPasswordResetEmail(email: String): Result<Unit> =
        suspendRunCatching {
            auth.sendPasswordResetEmail(email).await()
            Unit
        }.mapAuthFailure()

    override suspend fun logout(): Result<Unit> =
        suspendRunCatching {
            auth.signOut() // xoá phiên ngay trên máy, không cần mạng
        }

    override suspend fun updateAvatar(imageBytes: ByteArray): Result<Unit> = suspendRunCatching {
        val user = auth.currentUser ?: error("Chưa đăng nhập")
        val bitmap = BitmapFactory.decodeByteArray(imageBytes, 0, imageBytes.size)
            ?: error("Ảnh không hợp lệ")
        val scaled = bitmap.scaleWithin(192)
        val bytes = ByteArrayOutputStream().use { output ->
            scaled.compress(Bitmap.CompressFormat.JPEG, 82, output)
            output.toByteArray()
        }
        if (scaled !== bitmap) scaled.recycle()
        bitmap.recycle()
        val encoded = Base64.encodeToString(bytes, Base64.NO_WRAP)
        require(encoded.toByteArray(Charsets.UTF_8).size < 900_000) { "Ảnh vượt quá giới hạn lưu trữ" }
        firestore.collection("users").document(user.uid)
            .set(mapOf("avatarBase64" to encoded), SetOptions.merge()).await()
        Unit
    }.mapAuthFailure()

    private fun FirebaseUser.toDomainUser(
        displayNameOverride: String? = displayName,
        avatarBase64: String? = null
    ): User = User(
        id = uid,
        email = email.orEmpty(),
        displayName = displayNameOverride ?: displayName,
        avatarBase64 = avatarBase64
    )

    private fun Bitmap.scaleWithin(maxSize: Int): Bitmap {
        val factor = minOf(1f, maxSize.toFloat() / maxOf(width, height))
        if (factor == 1f) return this
        return Bitmap.createScaledBitmap(this, (width * factor).toInt().coerceAtLeast(1),
            (height * factor).toInt().coerceAtLeast(1), true)
    }

    private fun DocumentReference.addSnapshotListenerFlow(): Flow<DocumentSnapshot> = callbackFlow {
        val registration = addSnapshotListener { snapshot, error ->
            if (error != null) close(error)
            else if (snapshot != null) trySend(snapshot)
        }
        awaitClose { registration.remove() }
    }
}
