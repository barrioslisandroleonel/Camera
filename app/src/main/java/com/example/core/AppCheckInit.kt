package com.example.core

import android.content.Context
import android.content.Intent
import android.util.Log
import com.example.BuildConfig
import com.google.firebase.FirebaseApp
import com.google.firebase.appcheck.FirebaseAppCheck
import com.google.firebase.appcheck.debug.DebugAppCheckProviderFactory
import com.google.firebase.appcheck.recaptcha.RecaptchaAppCheckProviderFactory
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

object AppCheckDiagnostics {
    @Volatile
    var lastReport: AppCheckStatusReport = AppCheckStatusReport()
        internal set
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
                Log.d(TAG, "App Check debug secret configured successfully.")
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
                    detailMessage = "Token Debug recibido por Intent y persistido síncronamente."
                )
                hasStoredTokenBefore -> AppCheckStatusReport(
                    status = AppCheckProviderStatus.DEBUG_LOCAL_SECRET,
                    isDebugBuild = true,
                    hasIntentOrStoredToken = true,
                    detailMessage = "Proveedor Debug activo con secreto local previo. Si falla con HTTP 403 al instalar el APK fuera del entorno autorizado, registra el token Debug en Firebase App Check o usa el motor local."
                )
                else -> AppCheckStatusReport(
                    status = AppCheckProviderStatus.DEBUG_LOCAL_SECRET,
                    isDebugBuild = true,
                    hasIntentOrStoredToken = false,
                    detailMessage = "APK Debug iniciado sin Intent token externo. DebugAppCheckProviderFactory generará un token local (requiere registro en Firebase Console para llamadas remotas Gemini; todas las funciones locales siguen operativas)."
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
                    cont.resume(ok to if (ok) "Token App Check emitido correctamente." else "Token App Check vacío.")
                }
            }
            .addOnFailureListener { e ->
                if (cont.isActive) {
                    cont.resume(false to (e.localizedMessage ?: "No se pudo validar el token de App Check."))
                }
            }
    } catch (e: Exception) {
        if (cont.isActive) {
            cont.resume(false to (e.localizedMessage ?: "App Check no disponible en este entorno."))
        }
    }
}
