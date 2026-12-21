package com.team7.meetmind.presentation.auth

import android.app.Activity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.NoCredentialException
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.team7.meetmind.R
import com.team7.meetmind.presentation.auth.components.SecondaryOutlinedButton
import kotlinx.coroutines.launch

@Composable
fun GoogleSignInButton(
    loading: Boolean,
    onLoading: () -> Unit,
    onToken: (String) -> Unit,
    onCancelled: () -> Unit,
    onError: (String) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    SecondaryOutlinedButton(
        text = "Tiếp tục với Google",
        loading = loading,
        enabled = !loading,
        leadingContent = {
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.primaryContainer,
                modifier = Modifier.size(24.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Text(
                        text = "G",
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                }
            }
        },
        onClick = {
            val activity = context as? Activity
            if (activity == null) { onError("Không thể mở đăng nhập Google từ màn hình hiện tại"); return@SecondaryOutlinedButton }
            onLoading()
            scope.launch {
                try {
                    val option = GetGoogleIdOption.Builder()
                        .setServerClientId(context.getString(R.string.default_web_client_id))
                        .setFilterByAuthorizedAccounts(false)
                        .build()
                    val request = GetCredentialRequest.Builder().addCredentialOption(option).build()
                    val result = CredentialManager.create(context).getCredential(activity, request)
                    val googleCredential = GoogleIdTokenCredential.createFrom(result.credential.data)
                    onToken(googleCredential.idToken)
                } catch (_: GetCredentialCancellationException) {
                    onCancelled()
                } catch (_: NoCredentialException) {
                    onError("Không tìm thấy tài khoản Google trên thiết bị. Kiểm tra Google Play services rồi thử lại.")
                } catch (error: Exception) {
                    onError(error.localizedMessage ?: "Không thể đăng nhập Google. Kiểm tra mạng và cấu hình SHA-1 trong Firebase.")
                }
            }
        }
    )
}
