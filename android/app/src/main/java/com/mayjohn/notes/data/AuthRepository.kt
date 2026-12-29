package com.mayjohn.notes.data

import android.app.Activity
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import java.security.MessageDigest
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.GetCredentialException
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.auth.OAuthProvider
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.SetOptions
import com.mayjohn.notes.BuildConfig
import com.mayjohn.notes.data.model.AuthState
import com.mayjohn.notes.data.model.ThemePreference
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeoutOrNull

class AuthRepository(private val context: Context) {

    private val prefs = context.getSharedPreferences("mj_prefs", Context.MODE_PRIVATE)

    val isFirebaseAvailable: Boolean
        get() = BuildConfig.HAS_GOOGLE_SERVICES && FirebaseApp.getApps(context).isNotEmpty()

    private val _authState = MutableStateFlow<AuthState>(AuthState.Loading)
    val authState: StateFlow<AuthState> = _authState.asStateFlow()

    private val _isSigningIn = MutableStateFlow(false)
    val isSigningIn: StateFlow<Boolean> = _isSigningIn.asStateFlow()

    private val _themePreference = MutableStateFlow(loadThemePreference())
    val themePreference: StateFlow<ThemePreference> = _themePreference.asStateFlow()

    fun getSavedPersona(): String = prefs.getString(KEY_PERSONA, "") ?: ""

    fun setThemePreference(pref: ThemePreference) {
        prefs.edit().putString(KEY_THEME, pref.name).apply()
        _themePreference.value = pref
    }

    private fun loadThemePreference(): ThemePreference {
        val raw = prefs.getString(KEY_THEME, ThemePreference.SYSTEM.name)
        return runCatching { ThemePreference.valueOf(raw ?: "") }.getOrDefault(ThemePreference.SYSTEM)
    }

    suspend fun initialize() {
        if (!isFirebaseAvailable) {
            _authState.value = AuthState.SignedOut()
            return
        }
        val auth = FirebaseAuth.getInstance()
        // Recupera login em andamento caso o Android tenha recriado a Activity ao voltar do navegador
        val pendingTask = auth.pendingAuthResult
        if (pendingTask != null) {
            runCatching {
                val res = pendingTask.await()
                val pendingUser = res.user
                if (pendingUser != null) {
                    verifyAndFinishFirebaseSignIn(pendingUser.uid, pendingUser.email.orEmpty())
                    return
                }
            }
        }
        val user = auth.currentUser
        if (user == null) {
            _authState.value = AuthState.SignedOut()
            return
        }
        verifyAndFinishFirebaseSignIn(user.uid, user.email.orEmpty())
    }

    fun startLocalDemoMode() {
        _authState.value = AuthState.SignedIn(
            uid = "local-demo",
            email = "Modo Local (apenas neste aparelho)",
            isLocalMode = true,
            persona = getSavedPersona()
        )
    }

    suspend fun signInWithGoogle(activity: Activity) {
        if (!isFirebaseAvailable) {
            _authState.value = AuthState.SignedOut(
                "Adicione android/app/google-services.json para ativar o Login Google."
            )
            return
        }

        val webClientIdRes = context.resources.getIdentifier(
            "default_web_client_id",
            "string",
            context.packageName
        )
        if (webClientIdRes == 0) {
            _authState.value = AuthState.SignedOut(
                "default_web_client_id não encontrado no google-services.json. Confira se o Login Google está ativo no Firebase."
            )
            return
        }
        val webClientId = context.getString(webClientIdRes)

        _isSigningIn.value = true
        _authState.value = AuthState.SignedOut(null)
        try {
            val signInWithGoogleOption = GetSignInWithGoogleOption.Builder(webClientId).build()
            val request = GetCredentialRequest.Builder()
                .addCredentialOption(signInWithGoogleOption)
                .build()

            val credentialManager = CredentialManager.create(activity)
            val result = credentialManager.getCredential(activity, request)
            val credential = result.credential

            if (credential is CustomCredential &&
                credential.type == GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
            ) {
                val googleToken = GoogleIdTokenCredential.createFrom(credential.data)
                val firebaseCred = GoogleAuthProvider.getCredential(googleToken.idToken, null)
                val authResult = FirebaseAuth.getInstance().signInWithCredential(firebaseCred).await()
                val user = authResult.user
                if (user != null) {
                    verifyAndFinishFirebaseSignIn(user.uid, user.email.orEmpty())
                } else {
                    _authState.value = AuthState.SignedOut("Falha ao concluir login com Google.")
                }
            } else {
                signInWithGoogleBrowserInternal(activity)
            }
        } catch (e: GetCredentialCancellationException) {
            val detail = e.errorMessage?.toString().orEmpty()
            val shaHint = if (BuildConfig.DEBUG) "\nSHA-1 do APK: ${getAppSha1()}" else ""
            _authState.value = AuthState.SignedOut(
                "O seletor Google foi fechado sem concluir${if (detail.isNotBlank()) " ($detail)" else ""}. Tente novamente ou use \"Entrar pelo navegador\" abaixo.$shaHint"
            )
        } catch (_: GetCredentialException) {
            // Fallback automático via Firebase OAuth (Chrome Custom Tabs) caso Credential Manager falhe
            signInWithGoogleBrowserInternal(activity)
        } catch (e: Exception) {
            _authState.value = AuthState.SignedOut(
                "Falha no Login Google: ${e.localizedMessage ?: "tente novamente."}"
            )
        } finally {
            _isSigningIn.value = false
        }
    }

    suspend fun signInWithGoogleBrowser(activity: Activity) {
        if (!isFirebaseAvailable) {
            _authState.value = AuthState.SignedOut(
                "Adicione android/app/google-services.json para ativar o Login Google."
            )
            return
        }
        _isSigningIn.value = true
        _authState.value = AuthState.SignedOut(null)
        try {
            signInWithGoogleBrowserInternal(activity)
        } finally {
            _isSigningIn.value = false
        }
    }

    private suspend fun signInWithGoogleBrowserInternal(activity: Activity) {
        try {
            val provider = OAuthProvider.newBuilder("google.com")
                .addCustomParameter("prompt", "select_account")
                .build()
            val authResult = FirebaseAuth.getInstance()
                .startActivityForSignInWithProvider(activity, provider)
                .await()
            val user = authResult.user
            if (user != null) {
                verifyAndFinishFirebaseSignIn(user.uid, user.email.orEmpty())
            } else {
                _authState.value = AuthState.SignedOut("Falha ao concluir login com Google.")
            }
        } catch (e: Exception) {
            val msg = e.localizedMessage.orEmpty()
            val shaHint = if (BuildConfig.DEBUG) "\nSHA-1 do APK: ${getAppSha1()}" else ""
            _authState.value = AuthState.SignedOut(
                "Login pelo navegador não concluído: ${msg.ifBlank { "verifique sua conexão e tente novamente." }}$shaHint"
            )
        }
    }

    @Suppress("DEPRECATION")
    private fun getAppSha1(): String = runCatching {
        val pm = context.packageManager
        val sig = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val info = pm.getPackageInfo(context.packageName, PackageManager.GET_SIGNING_CERTIFICATES)
            info.signingInfo?.apkContentsSigners?.firstOrNull()
        } else {
            val info = pm.getPackageInfo(context.packageName, PackageManager.GET_SIGNATURES)
            info.signatures?.firstOrNull()
        } ?: return@runCatching "desconhecido"
        MessageDigest.getInstance("SHA-1")
            .digest(sig.toByteArray())
            .joinToString(":") { "%02X".format(it) }
    }.getOrDefault("erro")

    private suspend fun verifyAndFinishFirebaseSignIn(uid: String, email: String) {
        var persona = getSavedPersona()
        try {
            val snap = withTimeoutOrNull(5_000L) {
                FirebaseFirestore.getInstance()
                    .collection("profiles")
                    .document(uid)
                    .get()
                    .await()
            }
            val cloudPersona = snap?.getString("persona")
            if (cloudPersona == "May" || cloudPersona == "John") {
                persona = cloudPersona
                prefs.edit().putString(KEY_PERSONA, persona).apply()
            }
        } catch (e: FirebaseFirestoreException) {
            if (e.code == FirebaseFirestoreException.Code.PERMISSION_DENIED) {
                signOutWithError("A conta $email não tem permissão nas regras do Firebase. Apenas May e John podem acessar.")
                return
            }
        } catch (_: Exception) {
            // Offline: segue com o cache local normalmente
        }

        _authState.value = AuthState.SignedIn(
            uid = uid,
            email = email,
            isLocalMode = false,
            persona = persona
        )
    }

    suspend fun setPersona(persona: String) {
        if (persona != "May" && persona != "John") return
        prefs.edit().putString(KEY_PERSONA, persona).apply()

        val current = _authState.value
        if (current is AuthState.SignedIn) {
            _authState.value = current.copy(persona = persona)
            if (!current.isLocalMode && isFirebaseAvailable) {
                runCatching {
                    FirebaseFirestore.getInstance()
                        .collection("profiles")
                        .document(current.uid)
                        .set(
                            hashMapOf("persona" to persona, "updatedAt" to System.currentTimeMillis()),
                            SetOptions.merge()
                        )
                        .await()
                }
            }
        }
    }

    fun signOut() {
        if (isFirebaseAvailable) {
            FirebaseAuth.getInstance().signOut()
        }
        _authState.value = AuthState.SignedOut()
    }

    fun signOutWithError(message: String) {
        if (isFirebaseAvailable) {
            FirebaseAuth.getInstance().signOut()
        }
        _authState.value = AuthState.SignedOut(message)
    }

    companion object {
        private const val KEY_PERSONA = "persona"
        private const val KEY_THEME = "theme_pref"
    }
}
