package com.runquest.app.data.account

import android.content.Context
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.GetCredentialException
import androidx.credentials.exceptions.NoCredentialException
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.AuthCredential
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.GoogleAuthProvider
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.tasks.await

data class AccountUser(
    val uid: String,
    val email: String?,
    val displayName: String?,
)

class AuthException(message: String, cause: Throwable? = null) : Exception(message, cause)

/**
 * Firebase Authentication + Google 로그인(Credential Manager).
 * google-services.json 없이 빌드하면 Firebase 가 초기화되지 않으므로 [isConfigured] 가 false 이고,
 * 앱은 로그인 없이 "로컬 전용 모드"로 동작한다.
 */
class AuthRepository(private val appContext: Context) {

    val isConfigured: Boolean = FirebaseApp.getApps(appContext).isNotEmpty()

    val auth: FirebaseAuth? = if (isConfigured) FirebaseAuth.getInstance() else null

    private val _currentUser = MutableStateFlow(auth?.currentUser?.toAccountUser())
    val currentUser: StateFlow<AccountUser?> = _currentUser.asStateFlow()

    init {
        auth?.addAuthStateListener { _currentUser.value = it.currentUser?.toAccountUser() }
    }

    /** google-services 플러그인이 만드는 OAuth 웹 클라이언트 ID. 플러그인이 없는 빌드에서도 컴파일되도록 이름으로 찾는다. */
    private fun webClientId(): String? {
        val id = appContext.resources.getIdentifier("default_web_client_id", "string", appContext.packageName)
        return if (id != 0) appContext.getString(id) else null
    }

    /** Google 계정을 고르게 하고 Firebase 에 로그인한다. [activityContext] 는 Activity 여야 계정 선택 창을 띄울 수 있다. */
    suspend fun signInWithGoogle(activityContext: Context): AccountUser {
        val a = auth ?: throw AuthException("Firebase 가 설정되지 않았습니다.")
        val result = a.signInWithCredential(googleCredential(activityContext)).await()
        return result.user?.toAccountUser() ?: throw AuthException("로그인에 실패했습니다.")
    }

    suspend fun signOut() {
        auth?.signOut()
        runCatching { CredentialManager.create(appContext).clearCredentialState(ClearCredentialStateRequest()) }
    }

    /** 계정 삭제 전에 본인 확인(Google 로그인 다시 하기). Firebase 는 최근 로그인을 요구한다. */
    suspend fun reauthenticate(activityContext: Context) {
        val user = auth?.currentUser ?: throw AuthException("로그인 상태가 아닙니다.")
        user.reauthenticate(googleCredential(activityContext)).await()
    }

    suspend fun deleteCurrentUser() {
        val user = auth?.currentUser ?: throw AuthException("로그인 상태가 아닙니다.")
        user.delete().await()
    }

    private suspend fun googleCredential(activityContext: Context): AuthCredential {
        val clientId = webClientId()
            ?: throw AuthException("Google 로그인 설정(웹 클라이언트 ID)이 없습니다. Firebase 콘솔에서 Google 로그인을 켜고 google-services.json 을 다시 받아 주세요.")
        // 버튼을 누르면 바로 "Google로 로그인" 창(계정 선택·추가 화면)을 띄운다.
        // 아래에서 올라오는 계정 목록(GetGoogleIdOption)은 기기에 따라 계정이 있어도 비어 있다고 나올 수 있어 쓰지 않는다.
        val option = GetSignInWithGoogleOption.Builder(clientId).build()
        val request = GetCredentialRequest.Builder().addCredentialOption(option).build()
        val response = try {
            CredentialManager.create(activityContext).getCredential(activityContext, request)
        } catch (e: GetCredentialCancellationException) {
            throw AuthException("로그인이 취소되었습니다.", e)
        } catch (e: NoCredentialException) {
            throw AuthException(
                "Google 계정을 불러오지 못했습니다. 기기에 Google 계정이 있다면 Firebase 프로젝트에 이 앱의 서명 인증서(SHA-1·SHA-256)가 등록되어 있는지 확인해 주세요.",
                e,
            )
        } catch (e: GetCredentialException) {
            throw AuthException("Google 로그인에 실패했습니다 (${e.type}): ${e.message}", e)
        }
        val credential = response.credential
        if (credential is CustomCredential && credential.type == GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
            val token = GoogleIdTokenCredential.createFrom(credential.data).idToken
            return GoogleAuthProvider.getCredential(token, null)
        }
        throw AuthException("지원하지 않는 로그인 방식입니다.")
    }

    private fun FirebaseUser.toAccountUser() = AccountUser(uid, email, displayName)
}
