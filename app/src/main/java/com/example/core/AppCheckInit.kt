package com.example.core

import android.content.Context
import android.content.Intent
import android.util.Log
import com.example.BuildConfig
import com.google.firebase.FirebaseApp
import com.google.firebase.appcheck.FirebaseAppCheck
import com.google.firebase.appcheck.debug.DebugAppCheckProviderFactory
import com.google.firebase.appcheck.recaptcha.RecaptchaAppCheckProviderFactory
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume

private const val TAG = "AppCheckInit"

private const val DEBUG_TOKEN_EXTRA = "FIREBASE_APPCHECK_DEBUG_TOKEN"
private const val DEBUG_STORE_PREFIX = "com.google.firebase.appcheck.debug.store."
private const val DEBUG_SECRET_KEY = "com.google.firebase.appcheck.debug.DEBUG_SECRET"
private const val RECAPTCHA_SITE_KEY_RES = "recaptcha_site_key"

enum class AppCheckProviderStatus(val label: String) {
    UNINITIALIZED("Sin inicializar"),
    DEBUG_HARNESS_TOKEN("Debug (Token autorizado por Intent)"),
    DEBUG_LOCAL_SECRET("Debug (Token local almacenado)"),
    RELEASE_RECAPTCHA("Release (reCAPTCHA Enterprise)"),
    RELEASE_MISSING_KEY("Release sin recaptcha_site_key"),
    ERROR("Error de inicialización")
}

data class AppCheckStatusReport(
    val status: AppCheckProviderStatus = AppCheckProviderStatus.UNINITIALIZED,
    val isDebugBuild: Boolean = BuildConfig.DEBUG,
    val hasIntentOrStoredToken: Boolean = false,
    val detailMessage: String = ""
)

data class AppCheckVerificationResult(
    val localTokenIssued: Boolean,
    val localMessage: String,
    val providerStatus: AppCheckProviderStatus,
    val serverVerified: Boolean? = null,
    val serverMessage: String = ""
)

object AppCheckDiagnostics {
    const val DEBUG_REGISTRATION_GUIDE: String =
        "Para usar Gemini remoto en una compilación Debug fuera de Firebase Test/AI Studio: " +
            "ejecuta 'adb logcat | grep DebugAppCheckProvider' para ver el UUID temporal en el dispositivo " +
            "y regístralo en Firebase Console > App Check > Apps > Manage debug tokens. " +
            "En compilaciones Release usa Play Integrity / reCAPTCHA Enterprise sin tokens locales."

    private val _reportFlow = MutableStateFlow(AppCheckStatusReport())
    val reportFlow: StateFlow<AppCheckStatusReport> = _reportFlow.asStateFlow()

    var lastReport: AppCheckStatusReport
        get() = _reportFlow.value
        internal set(value) {
            _reportFlow.value = value
        }
}

fun configureAppCheck(context: Context, intent: Intent?) {
    try {
        if (FirebaseApp.getApps(context).isEmpty()) {
            FirebaseApp.initializeApp(context)
        }

        if (BuildConfig.DEBUG) {
            val debugToken = intent?.getStringExtra(DEBUG_TOKEN_EXTRA)
            val persistenceKey = FirebaseApp.getInstance().persistenceKey
            val prefs = context.getSharedPreferences(
                "$DEBUG_STORE_PREFIX$persistenceKey",
                Context.MODE_PRIVATE
            )
            val hasStoredTokenBefore = !prefs.getString(DEBUG_SECRET_KEY, null).isNullOrBlank()
            if (!debugToken.isNullOrEmpty()) {
                // Synchronous commit() ensures DebugAppCheckProviderFactory reads the token immediately.
                prefs.edit()
                    .putString(DEBUG_SECRET_KEY, debugToken)
                    .commit()
                Log.d(TAG, "App Check debug secret configured from launch Intent.")
            } else {
                Log.w(TAG, "No debug token found in Intent extra.")
            }

            FirebaseAppCheck.getInstance().installAppCheckProviderFactory(
                DebugAppCheckProviderFactory.getInstance()
            )
            Log.d(TAG, "DebugAppCheckProviderFactory installed.")

            AppCheckDiagnostics.lastReport = when {
                !debugToken.isNullOrEmpty() -> AppCheckStatusReport(
                    status = AppCheckProviderStatus.DEBUG_HARNESS_TOKEN,
                    isDebugBuild = true,
                    hasIntentOrStoredToken = true,
                    detailMessage = "Token Debug recibido por Intent y almacenado síncronamente."
                )
                hasStoredTokenBefore -> AppCheckStatusReport(
                    status = AppCheckProviderStatus.DEBUG_LOCAL_SECRET,
                    isDebugBuild = true,
                    hasIntentOrStoredToken = true,
                    detailMessage = "Proveedor Debug activo con secreto local. Un token emitido localmente solo será aceptado por Gemini si su UUID está autorizado en Firebase Console (HTTP 403 en caso contrario)."
                )
                else -> AppCheckStatusReport(
                    status = AppCheckProviderStatus.DEBUG_LOCAL_SECRET,
                    isDebugBuild = true,
                    hasIntentOrStoredToken = false,
                    detailMessage = "Proveedor Debug activo sin token externo previo. Si el servidor rechaza con HTTP 403, registra el token Debug en Firebase Console o usa los motores locales sin conexión."
                )
            }
        } else {
            val resId = context.resources.getIdentifier(RECAPTCHA_SITE_KEY_RES, "string", context.packageName)
            if (resId != 0) {
                val siteKey = context.getString(resId)
                if (siteKey.isNotBlank()) {
                    FirebaseAppCheck.getInstance().installAppCheckProviderFactory(
                        RecaptchaAppCheckProviderFactory.getInstance(siteKey)
                    )
                    Log.d(TAG, "RecaptchaAppCheckProviderFactory installed.")
                    AppCheckDiagnostics.lastReport = AppCheckStatusReport(
                        status = AppCheckProviderStatus.RELEASE_RECAPTCHA,
                        isDebugBuild = false,
                        hasIntentOrStoredToken = true,
                        detailMessage = "reCAPTCHA Enterprise App Check activo."
                    )
                } else {
                    Log.e(TAG, "recaptcha_site_key resource string is blank.")
                    AppCheckDiagnostics.lastReport = AppCheckStatusReport(
                        status = AppCheckProviderStatus.RELEASE_MISSING_KEY,
                        isDebugBuild = false,
                        hasIntentOrStoredToken = false,
                        detailMessage = "Falta recaptcha_site_key en release; las funciones locales siguen disponibles."
                    )
                }
            } else {
                Log.e(TAG, "recaptcha_site_key string resource not found in package.")
                AppCheckDiagnostics.lastReport = AppCheckStatusReport(
                    status = AppCheckProviderStatus.RELEASE_MISSING_KEY,
                    isDebugBuild = false,
                    hasIntentOrStoredToken = false,
                    detailMessage = "Recurso recaptcha_site_key no encontrado en release; las funciones locales siguen disponibles."
                )
            }
        }
    } catch (e: Exception) {
        Log.e(TAG, "Failed to initialize Firebase App Check", e)
        AppCheckDiagnostics.lastReport = AppCheckStatusReport(
            status = AppCheckProviderStatus.ERROR,
            isDebugBuild = BuildConfig.DEBUG,
            hasIntentOrStoredToken = false,
            detailMessage = e.localizedMessage ?: "Error al inicializar Firebase App Check"
        )
    }
}

suspend fun verifyAppCheckTokenHealth(): Pair<Boolean, String> = suspendCancellableCoroutine { cont ->
    try {
        FirebaseAppCheck.getInstance().getAppCheckToken(false)
            .addOnSuccessListener { token ->
                if (cont.isActive) {
                    val ok = !token.token.isNullOrBlank()
                    val statusNote = if (BuildConfig.DEBUG) {
                        "Token Debug emitido localmente (requiere registro en Firebase App Check para validación en servidor)."
                    } else {
                        "Token App Check emitido localmente."
                    }
                    cont.resume(ok to if (ok) statusNote else "Token App Check vacío.")
                }
            }
            .addOnFailureListener { e ->
                if (cont.isActive) {
                    cont.resume(false to (e.localizedMessage ?: "No se pudo emitir el token local de App Check."))
                }
            }
    } catch (e: Exception) {
        if (cont.isActive) {
            cont.resume(false to (e.localizedMessage ?: "App Check no disponible en este entorno."))
        }
    }
}
