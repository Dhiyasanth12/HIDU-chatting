package com.example.ui.viewmodel

import android.app.Activity
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.model.CountryCodeOption
import com.example.data.model.SupportedCountryCodes
import com.example.data.repository.VibeRepository
import com.google.firebase.Firebase
import com.google.firebase.FirebaseException
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseAuthInvalidCredentialsException
import com.google.firebase.auth.FirebaseAuthUserCollisionException
import com.google.firebase.auth.PhoneAuthCredential
import com.google.firebase.auth.PhoneAuthOptions
import com.google.firebase.auth.PhoneAuthProvider
import com.google.firebase.auth.auth
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import java.util.concurrent.TimeUnit

enum class PhoneOtpMode {
    SIGN_IN,
    LINK_ACCOUNT
}

enum class PhoneOtpStep {
    ENTER_PHONE,
    ENTER_OTP,
    VERIFIED
}

data class PhoneOtpUiState(
    val mode: PhoneOtpMode = PhoneOtpMode.LINK_ACCOUNT,
    val step: PhoneOtpStep = PhoneOtpStep.ENTER_PHONE,
    val selectedCountry: CountryCodeOption = SupportedCountryCodes.first(),
    val phoneDigits: String = "",
    val otpCode: String = "",
    val verificationId: String? = null,
    val resendSecondsRemaining: Int = 0,
    val isLoading: Boolean = false,
    val statusMessage: String? = null,
    val errorMessage: String? = null,
    val verifiedE164: String? = null,
    val smsUnavailableHint: Boolean = false
) {
    val formattedE164: String
        get() = "${selectedCountry.dialCode}${phoneDigits.filter(Char::isDigit)}"

    val formattedDisplay: String
        get() {
            val digits = phoneDigits.filter(Char::isDigit)
            val grouped = if (digits.length == 10) {
                "${digits.substring(0, 5)} ${digits.substring(5)}"
            } else {
                digits
            }
            return "${selectedCountry.dialCode} $grouped".trim()
        }
}

class PhoneOtpViewModel(
    private val repository: VibeRepository,
    private val auth: FirebaseAuth = Firebase.auth
) : ViewModel() {

    private val _uiState = MutableStateFlow(PhoneOtpUiState())
    val uiState: StateFlow<PhoneOtpUiState> = _uiState.asStateFlow()

    private var resendToken: PhoneAuthProvider.ForceResendingToken? = null
    private var cooldownJob: Job? = null

    fun initialize(
        mode: PhoneOtpMode,
        initialCountryCode: String = "+91",
        initialPhoneDigits: String = ""
    ) {
        val matchedCountry = SupportedCountryCodes.firstOrNull { it.dialCode == initialCountryCode }
            ?: SupportedCountryCodes.first()
        _uiState.update { current ->
            if (current.verificationId != null && current.mode == mode) {
                current
            } else {
                current.copy(
                    mode = mode,
                    selectedCountry = matchedCountry,
                    phoneDigits = initialPhoneDigits.filter(Char::isDigit).take(15),
                    errorMessage = null,
                    statusMessage = null
                )
            }
        }
    }

    fun selectCountry(option: CountryCodeOption) {
        _uiState.update {
            it.copy(
                selectedCountry = option,
                errorMessage = null
            )
        }
    }

    fun updatePhoneDigits(input: String) {
        val clean = input.filter(Char::isDigit).take(15)
        _uiState.update {
            it.copy(
                phoneDigits = clean,
                errorMessage = null
            )
        }
    }

    fun updateOtpCode(input: String) {
        val clean = input.filter(Char::isDigit).take(6)
        _uiState.update {
            it.copy(
                otpCode = clean,
                errorMessage = null
            )
        }
    }

    fun editPhoneNumber() {
        cooldownJob?.cancel()
        _uiState.update {
            it.copy(
                step = PhoneOtpStep.ENTER_PHONE,
                otpCode = "",
                verificationId = null,
                resendSecondsRemaining = 0,
                isLoading = false,
                errorMessage = null,
                statusMessage = null
            )
        }
    }

    fun sendOtp(activity: Activity, isResend: Boolean = false) {
        val current = _uiState.value
        val clean = current.phoneDigits.filter(Char::isDigit)
        if (clean.length < 7) {
            _uiState.update { it.copy(errorMessage = "Enter a valid mobile number (at least 7 digits).") }
            return
        }
        if (isResend && current.resendSecondsRemaining > 0) return

        val e164 = "${current.selectedCountry.dialCode}$clean"
        _uiState.update {
            it.copy(
                isLoading = true,
                errorMessage = null,
                smsUnavailableHint = false,
                statusMessage = if (isResend) "Resending SMS OTP to $e164..." else "Sending SMS OTP to $e164..."
            )
        }

        val callbacks = object : PhoneAuthProvider.OnVerificationStateChangedCallbacks() {
            override fun onVerificationCompleted(credential: PhoneAuthCredential) {
                Log.d(TAG, "Instant/auto phone verification completed")
                completeWithCredential(credential, current.selectedCountry.dialCode, clean)
            }

            override fun onVerificationFailed(e: FirebaseException) {
                Log.w(TAG, "Phone verification failed: ${e.message}", e)
                val (msg, configError) = classifyPhoneError(e, current.mode)
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        statusMessage = null,
                        errorMessage = msg,
                        smsUnavailableHint = configError
                    )
                }
            }

            override fun onCodeSent(verId: String, token: PhoneAuthProvider.ForceResendingToken) {
                resendToken = token
                _uiState.update {
                    it.copy(
                        step = PhoneOtpStep.ENTER_OTP,
                        verificationId = verId,
                        otpCode = "",
                        isLoading = false,
                        errorMessage = null,
                        statusMessage = "6-digit SMS code sent to ${it.formattedDisplay}"
                    )
                }
                startResendCooldown()
            }
        }

        try {
            val builder = PhoneAuthOptions.newBuilder(auth)
                .setPhoneNumber(e164)
                .setTimeout(60L, TimeUnit.SECONDS)
                .setActivity(activity)
                .setCallbacks(callbacks)
            if (isResend && resendToken != null) {
                builder.setForceResendingToken(resendToken!!)
            }
            PhoneAuthProvider.verifyPhoneNumber(builder.build())
        } catch (e: Exception) {
            Log.e(TAG, "Failed to invoke verifyPhoneNumber", e)
            val (msg, configError) = classifyPhoneError(e, current.mode)
            _uiState.update {
                it.copy(
                    isLoading = false,
                    statusMessage = null,
                    errorMessage = msg,
                    smsUnavailableHint = configError
                )
            }
        }
    }

    fun verifyEnteredOtp() {
        val current = _uiState.value
        val verId = current.verificationId
        if (verId.isNullOrBlank()) {
            _uiState.update { it.copy(errorMessage = "Request an OTP code first.") }
            return
        }
        val cleanOtp = current.otpCode.filter(Char::isDigit)
        if (cleanOtp.length != 6) {
            _uiState.update { it.copy(errorMessage = "Enter all 6 digits from your SMS code.") }
            return
        }

        val credential = PhoneAuthProvider.getCredential(verId, cleanOtp)
        val cleanPhone = current.phoneDigits.filter(Char::isDigit)
        completeWithCredential(credential, current.selectedCountry.dialCode, cleanPhone)
    }

    private fun completeWithCredential(
        credential: PhoneAuthCredential,
        dialCode: String,
        cleanPhoneDigits: String
    ) {
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isLoading = true,
                    errorMessage = null,
                    statusMessage = "Verifying code & linking to your HIDU identity..."
                )
            }

            try {
                val mode = _uiState.value.mode
                if (mode == PhoneOtpMode.SIGN_IN) {
                    auth.signInWithCredential(credential).await()
                } else {
                    val user = auth.currentUser
                        ?: throw IllegalStateException("Sign in first before linking a mobile number.")
                    val hasPhoneProvider = user.providerData.any { it.providerId == PhoneAuthProvider.PROVIDER_ID }
                    if (hasPhoneProvider || !user.phoneNumber.isNullOrBlank()) {
                        user.updatePhoneNumber(credential).await()
                    } else {
                        user.linkWithCredential(credential).await()
                    }
                }

                // Persist verified mobile number to users/{uid} and synchronize all profile_credentials
                val syncResult = withContext(NonCancellable) {
                    repository.linkVerifiedPhoneToIdentity(
                        phoneCountryCode = dialCode,
                        phoneNumber = cleanPhoneDigits,
                        phoneVerified = true
                    )
                }
                syncResult.onFailure { err ->
                    Log.w(TAG, "Firestore phone sync warning: ${err.message}")
                }

                cooldownJob?.cancel()
                val e164 = "$dialCode$cleanPhoneDigits"
                _uiState.update {
                    it.copy(
                        step = PhoneOtpStep.VERIFIED,
                        isLoading = false,
                        errorMessage = null,
                        verifiedE164 = e164,
                        statusMessage = "Mobile number $e164 verified and linked to your HIDU identity."
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: FirebaseAuthUserCollisionException) {
                Log.w(TAG, "Phone already linked to another identity", e)
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        statusMessage = null,
                        errorMessage = "This mobile number is already linked to another HIDU account identity."
                    )
                }
            } catch (e: FirebaseAuthInvalidCredentialsException) {
                Log.w(TAG, "Invalid OTP credential", e)
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        statusMessage = null,
                        errorMessage = "Invalid or expired 6-digit OTP code. Please check the SMS and try again."
                    )
                }
            } catch (e: Exception) {
                Log.e(TAG, "OTP completion failed", e)
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        statusMessage = null,
                        errorMessage = e.localizedMessage ?: "Verification failed. Please try again."
                    )
                }
            }
        }
    }

    private fun startResendCooldown() {
        cooldownJob?.cancel()
        cooldownJob = viewModelScope.launch {
            for (sec in 60 downTo 0) {
                _uiState.update { it.copy(resendSecondsRemaining = sec) }
                if (sec > 0) delay(1000L)
            }
        }
    }

    private fun classifyPhoneError(e: Exception, mode: PhoneOtpMode): Pair<String, Boolean> {
        val raw = e.localizedMessage.orEmpty()
        val isConfigError = raw.contains("recaptcha", ignoreCase = true) ||
            raw.contains("siteKey", ignoreCase = true) ||
            raw.contains("app verification", ignoreCase = true) ||
            raw.contains("not authorized", ignoreCase = true) ||
            raw.contains("operation is not allowed", ignoreCase = true) ||
            raw.contains("missing", ignoreCase = true)
        val message = if (isConfigError) {
            if (mode == PhoneOtpMode.LINK_ACCOUNT) {
                "Live SMS OTP requires Phone Sign-In & Play Integrity/reCAPTCHA enabled in Firebase Console. You can still save your number below and continue."
            } else {
                "Live SMS OTP requires Phone Sign-In & Play Integrity/reCAPTCHA enabled in Firebase Console. Use Continue with Google on the previous screen for instant access."
            }
        } else {
            raw.ifBlank { "Unable to send SMS OTP right now. Please try again." }
        }
        return message to isConfigError
    }

    override fun onCleared() {
        cooldownJob?.cancel()
        super.onCleared()
    }

    private companion object {
        const val TAG = "PhoneOtpViewModel"
    }
}
