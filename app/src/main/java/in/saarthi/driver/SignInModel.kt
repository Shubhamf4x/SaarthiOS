package `in`.saarthi.driver

import androidx.core.content.edit
import android.app.Activity
import android.app.Application
import android.os.SystemClock
import androidx.compose.runtime.*
import androidx.credentials.*
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.NoCredentialException
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.firebase.FirebaseApp
import com.google.firebase.FirebaseException
import com.google.firebase.auth.*
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import java.util.concurrent.TimeUnit

internal fun mobileDigits(value: String): String {
    val digits = value.filter { it in '0'..'9' }
    return if (digits.length == 12 && digits.startsWith("91")) digits.drop(2) else digits.take(10)
}

internal fun otpDigits(value: String) = value.filter { it in '0'..'9' }.take(6)
internal fun completeOtp(value: String) = value.length == 6 && value.all { it in '0'..'9' }

internal fun completeMobile(value: String) = value.length == 10 && value.all { it in '0'..'9' }

data class DriverSession(val uid: String, val label: String)

internal const val LOCAL_SESSION = "active"
internal fun android.content.Context.phoneStore() =
    getSharedPreferences("internal-phone", android.content.Context.MODE_PRIVATE)

internal fun android.content.Context.localDriver(): DriverSession? {
    if (!BuildConfig.TEST_PHONE) return null
    val store = phoneStore()
    val id = store.getString(LOCAL_SESSION, null) ?: return null
    if (!id.startsWith("local-")) return null
    val label = store.getString("label", null) ?: "Driver"
    val masked = if (label.startsWith("+91 ") && label.length == 14) "+91 ••••••" + label.takeLast(4) else label
    if (masked != label) store.edit { putString("label",masked) }
    return DriverSession(id,masked)
}

class SignInModel(app: Application) : AndroidViewModel(app) {
    private val auth = FirebaseApp.getApps(app).firstOrNull { it.name == FirebaseApp.DEFAULT_APP_NAME }
        ?.let { FirebaseAuth.getInstance(it) }
    private val manager = CredentialManager.create(app)
    val configured get() = auth != null
    var session by mutableStateOf(identity())
        private set
    var testCodeStep by mutableStateOf(false)
        private set

    fun continueTest() {
        if (!BuildConfig.TEST_PHONE || busy || session != null) return
        error = ""
        offerAlternate = false
        if (!completeMobile(phone)) {
            error = "Enter a 10-digit mobile number."
        } else if (!testCodeStep) {
            testCodeStep = true
        } else if (!completeOtp(code)) {
            error = "Enter all six digits."
        } else {
            val app = getApplication<Application>()
            val store = app.phoneStore()
            val key = "number-" + java.util.UUID.nameUUIDFromBytes(phone.toByteArray())
            val id = store.getString(key, null)?.takeIf { it.startsWith("local-") } ?: "local-" + java.util.UUID.randomUUID()
            store.edit {
                putString(key,id)
                putString("label","+91 ••••••" + phone.takeLast(4))
                putString(LOCAL_SESSION,id)
            }
            session = identity()
            phone = ""
            editNumber()
        }
    }

    var googlePending by mutableStateOf(false)
        private set
    var offerAlternate by mutableStateOf(false)
        private set
    var phone by mutableStateOf("")
    var code by mutableStateOf("")
    var error by mutableStateOf("")
    var busy by mutableStateOf(false)
        private set
    var verification by mutableStateOf<String?>(null)
        private set
    var resendAt by mutableLongStateOf(0L)
        private set
    private var resendToken: PhoneAuthProvider.ForceResendingToken? = null
    private var attempt = 0
    private var exchanging = false
    private var requestPending = false

    private fun identity() = auth?.currentUser?.let {
        DriverSession(it.uid, it.email ?: it.phoneNumber ?: it.displayName ?: "Driver")
    } ?: getApplication<Application>().localDriver()

    private fun syncSession() {
        session = identity()
        if (session != null) {
            editNumber()
            phone = ""
            offerAlternate = false
        }
    }

    fun editNumber() {
        testCodeStep = false
        requestPending = false
        attempt++
        verification = null
        resendToken = null
        code = ""
        error = ""
        busy = false
    }

    private val listener = FirebaseAuth.AuthStateListener { syncSession() }

    init { auth?.addAuthStateListener(listener) }

    override fun onCleared() {
        auth?.removeAuthStateListener(listener)
    }

    fun signOut() {
        if (BuildConfig.TEST_PHONE) {
            getApplication<Application>().phoneStore().edit {
                remove(LOCAL_SESSION)
                remove("label")
            }
        }
        val firebaseSession = auth?.currentUser != null
        if (firebaseSession) auth.signOut()
        editNumber()
        phone = ""
        session = null
        if (firebaseSession) viewModelScope.launch {
            busy = true
            try {
                manager.clearCredentialState(ClearCredentialStateRequest())
            } catch (_: androidx.credentials.exceptions.ClearCredentialException) {
                error = "Signed out. Google may remember your previous account."
            } finally { busy = false }
        }
    }

    fun google(activity: Activity, alternate: Boolean = false) {
        if (busy || auth == null || session != null) return
        busy = true
        googlePending = true
        error = ""
        viewModelScope.launch { requestGoogleCredential(activity, alternate) }
    }

    private suspend fun requestGoogleCredential(activity: Activity, alternate: Boolean) {
        try {
            val clientId = activity.getString(R.string.default_web_client_id)
            val option = if (alternate) {
                GetGoogleIdOption.Builder().setServerClientId(clientId)
                    .setFilterByAuthorizedAccounts(false)
                    .setAutoSelectEnabled(false)
                    .build()
            } else {
                GetSignInWithGoogleOption.Builder(clientId).build()
            }
            val request = GetCredentialRequest.Builder().addCredentialOption(option).build()
            val credential = manager.getCredential(activity, request).credential
            val token = GoogleIdTokenCredential.createFrom(credential.data).idToken
            exchange(GoogleAuthProvider.getCredential(token, null))
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: GetCredentialCancellationException) {
            error = "Google returned without signing in. Choose an account to continue."
        } catch (_: NoCredentialException) {
            error = "No eligible Google account found. Add an account in Android settings."
        } catch (e: Exception) {
            error = "Google couldn’t open sign-in. Update Google Play services or try the other account picker."
        } finally {
            if (!exchanging) {
                googlePending = false
                busy = false
                offerAlternate = error.isNotEmpty() && !alternate
            }
        }
    }

    fun send(activity: Activity) {
        if (BuildConfig.TEST_PHONE || busy) return
        offerAlternate = false
        error = ""
        if (auth == null) return
        if (!phone.matches(Regex("[6-9][0-9]{9}"))) {
            error = "Enter a valid 10-digit Indian mobile number."
            return
        }
        if (verification != null && SystemClock.elapsedRealtime() < resendAt) return
        requestPending = true
        val request = ++attempt
        busy = true
        val callbacks = object : PhoneAuthProvider.OnVerificationStateChangedCallbacks() {
            override fun onCodeSent(id: String, token: PhoneAuthProvider.ForceResendingToken) {
                if (attempt != request || exchanging) return
                requestPending = false
                resendToken = token
                verification = id
                code = ""
                resendAt = SystemClock.elapsedRealtime() + 60000
                busy = false
            }
            override fun onVerificationCompleted(credential: PhoneAuthCredential) {
                if (attempt == request && !exchanging) exchange(credential)
            }
            override fun onVerificationFailed(e: FirebaseException) {
                if (attempt != request || exchanging) return
                busy = false
                requestPending = false
                error = authMessage(e, "SMS request")
            }
        }
        val options = PhoneAuthOptions.newBuilder(requireNotNull(auth))
            .setPhoneNumber("+91$phone").setTimeout(60,TimeUnit.SECONDS)
            .setActivity(activity).setCallbacks(callbacks)
        resendToken?.let { options.setForceResendingToken(it) }
        try {
            PhoneAuthProvider.verifyPhoneNumber(options.build())
        } catch (_: RuntimeException) {
            busy = false
            requestPending = false
            error = "Unable to start phone verification. Try again."
        }
    }

    fun resumeVerification(activity: Activity) {
        if (busy && !exchanging && requestPending) {
            busy = false
            resendToken = null
            resendAt = 0
            send(activity)
        }
    }

    fun verify() {
        if (BuildConfig.TEST_PHONE) return
        val id = verification ?: return
        if (busy) return
        if (!completeOtp(code)) {
            error = "Enter all six digits."
            return
        }
        if (auth == null) return
        exchange(PhoneAuthProvider.getCredential(id,code))
    }

    private fun exchange(credential: AuthCredential) {
        if (exchanging) return
        requestPending = false
        exchanging = true
        busy = true
        viewModelScope.launch {
            try {
                requireNotNull(auth).signInWithCredential(credential).await()
                syncSession()
                if (session == null) error = "Firebase returned no active session. Please sign in again."
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (e: Exception) {
                error = authMessage(e, if (googlePending) "Google sign-in" else "Phone verification")
                offerAlternate = googlePending
            } finally {
                googlePending = false
                exchanging = false
                busy = false
            }
        }
    }
}

private fun authMessage(error: Exception, action: String): String {
    val code = (error as? FirebaseAuthException)?.errorCode ?: error.javaClass.simpleName
    val detail = error.message.orEmpty().uppercase()
    val explanation = when {
        "BILLING_NOT_ENABLED" in detail || "BILLING" in code ->
            "Firebase billing must be enabled for SMS delivery."
        "SMS_REGION" in detail || "REGION" in code || "SMS NOT SENT TO THIS REGION" in detail ->
            "Firebase has blocked SMS delivery to this region."
        error is com.google.firebase.FirebaseNetworkException ->
            "Check your internet connection and retry."
        error is com.google.firebase.FirebaseTooManyRequestsException || code == "ERROR_QUOTA_EXCEEDED" ->
            "The verification limit was reached. Wait before requesting another code."
        code == "ERROR_INVALID_PHONE_NUMBER" -> "Check the 10-digit Indian phone number."
        code == "ERROR_INVALID_VERIFICATION_CODE" -> "The code is incorrect. Try again."
        code == "ERROR_SESSION_EXPIRED" || code == "ERROR_INVALID_VERIFICATION_ID" ->
            "Request a fresh verification code."
        code == "ERROR_OPERATION_NOT_ALLOWED" -> "This sign-in method is disabled in Firebase."
        code == "ERROR_APP_NOT_AUTHORIZED" || code == "ERROR_INVALID_APP_CREDENTIAL" ->
            "Firebase could not verify this installation."
        code == "ERROR_WEB_CONTEXT_CANCELED" -> "Complete the browser verification to continue."
        code == "ERROR_USER_DISABLED" -> "This account is disabled."
        code == "ERROR_ACCOUNT_EXISTS_WITH_DIFFERENT_CREDENTIAL" ->
            "Use the original sign-in method for this account."
        else -> "Please retry. If this continues, share the error code."
    }
    return "$action failed. $explanation"
}
