package com.example.ui.screens

import android.app.Activity
import android.app.Application
import android.content.Context
import android.content.ContextWrapper
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Sms
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.R
import com.example.data.model.CountryCodeOption
import com.example.data.model.SupportedCountryCodes
import com.example.data.repository.VibeRepository
import com.example.ui.theme.CyberCyan
import com.example.ui.theme.ElectricPurple
import com.example.ui.theme.EmeraldCloseFriend
import com.example.ui.theme.HotMagenta
import com.example.ui.theme.MidnightBlack
import com.example.ui.theme.NeonViolet
import com.example.ui.viewmodel.PhoneOtpMode
import com.example.ui.viewmodel.PhoneOtpStep
import com.example.ui.viewmodel.PhoneOtpUiState
import com.example.ui.viewmodel.PhoneOtpViewModel
import com.google.firebase.firestore.FirebaseFirestore

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PhoneOtpVerificationScreen(
    mode: PhoneOtpMode,
    initialCountryCode: String = "+91",
    initialPhoneDigits: String = "",
    stepBadgeText: String? = null,
    showBackButton: Boolean = true,
    allowUnverifiedFallback: Boolean = false,
    onBack: () -> Unit = {},
    onVerifiedComplete: (dialCode: String, phoneDigits: String, verified: Boolean) -> Unit,
    onSignOutClick: (() -> Unit)? = null
) {
    val context = LocalContext.current
    val viewModel: PhoneOtpViewModel = viewModel(
        key = "phone_otp_${mode.name}",
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY]) as Application
                val db = FirebaseFirestore.getInstance(app.getString(R.string.firestore_database_id))
                PhoneOtpViewModel(repository = VibeRepository(db))
            }
        }
    )

    LaunchedEffect(mode, initialCountryCode, initialPhoneDigits) {
        viewModel.initialize(
            mode = mode,
            initialCountryCode = initialCountryCode,
            initialPhoneDigits = initialPhoneDigits
        )
    }

    val state by viewModel.uiState.collectAsStateWithLifecycle()
    var showCountrySheet by remember { mutableStateOf(false) }

    BackHandler(enabled = showBackButton || state.step == PhoneOtpStep.ENTER_OTP) {
        if (state.step == PhoneOtpStep.ENTER_OTP) {
            viewModel.editPhoneNumber()
        } else if (showBackButton) {
            onBack()
        }
    }

    val backgroundColor = MaterialTheme.colorScheme.background
    val glowPrimary = ElectricPurple.copy(alpha = 0.28f)
    val glowSecondary = CyberCyan.copy(alpha = 0.16f)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(backgroundColor)
            .drawBehind {
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(glowPrimary, Color.Transparent),
                        center = Offset(size.width * 0.85f, size.height * 0.12f),
                        radius = size.maxDimension * 0.52f
                    )
                )
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(glowSecondary, Color.Transparent),
                        center = Offset(size.width * 0.12f, size.height * 0.82f),
                        radius = size.maxDimension * 0.44f
                    )
                )
            }
            .systemBarsPadding()
            .imePadding()
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Top bar
            Row(
                modifier = Modifier
                    .widthIn(max = 560.dp)
                    .fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (showBackButton || state.step == PhoneOtpStep.ENTER_OTP) {
                        IconButton(
                            onClick = {
                                if (state.step == PhoneOtpStep.ENTER_OTP) {
                                    viewModel.editPhoneNumber()
                                } else {
                                    onBack()
                                }
                            },
                            modifier = Modifier.testTag("phone_otp_back_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = "Back"
                            )
                        }
                    }
                    Surface(
                        color = ElectricPurple.copy(alpha = 0.18f),
                        shape = RoundedCornerShape(50),
                        modifier = Modifier.border(
                            1.dp,
                            NeonViolet.copy(alpha = 0.45f),
                            RoundedCornerShape(50)
                        )
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Default.VerifiedUser,
                                contentDescription = null,
                                tint = CyberCyan,
                                modifier = Modifier.size(14.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = stepBadgeText ?: when (state.step) {
                                    PhoneOtpStep.ENTER_PHONE -> "HIDU Mobile Verification"
                                    PhoneOtpStep.ENTER_OTP -> "Enter 6-Digit SMS Code"
                                    PhoneOtpStep.VERIFIED -> "Identity Linked"
                                },
                                style = MaterialTheme.typography.labelMedium,
                                color = CyberCyan,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }

                if (onSignOutClick != null) {
                    TextButton(
                        onClick = onSignOutClick,
                        modifier = Modifier.testTag("phone_otp_sign_out")
                    ) {
                        Text("Sign Out", color = HotMagenta)
                    }
                }
            }

            Spacer(Modifier.height(18.dp))

            // Step progress indicator pills
            Row(
                modifier = Modifier
                    .widthIn(max = 560.dp)
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                StepPill(
                    active = true,
                    completed = state.step != PhoneOtpStep.ENTER_PHONE,
                    modifier = Modifier.weight(1f)
                )
                StepPill(
                    active = state.step == PhoneOtpStep.ENTER_OTP || state.step == PhoneOtpStep.VERIFIED,
                    completed = state.step == PhoneOtpStep.VERIFIED,
                    modifier = Modifier.weight(1f)
                )
                StepPill(
                    active = state.step == PhoneOtpStep.VERIFIED,
                    completed = state.step == PhoneOtpStep.VERIFIED,
                    modifier = Modifier.weight(1f)
                )
            }

            Spacer(Modifier.height(22.dp))

            // Main glassmorphic verification card
            Surface(
                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.94f),
                shape = RoundedCornerShape(28.dp),
                tonalElevation = 4.dp,
                modifier = Modifier
                    .widthIn(max = 560.dp)
                    .fillMaxWidth()
                    .border(
                        width = 1.dp,
                        brush = Brush.linearGradient(
                            listOf(
                                NeonViolet.copy(alpha = 0.45f),
                                CyberCyan.copy(alpha = 0.25f)
                            )
                        ),
                        shape = RoundedCornerShape(28.dp)
                    )
            ) {
                AnimatedContent(
                    targetState = state.step,
                    transitionSpec = {
                        (fadeIn(spring(stiffness = Spring.StiffnessMediumLow)) + slideInHorizontally { it / 8 }) togetherWith
                            (fadeOut(spring(stiffness = Spring.StiffnessMediumLow)) + slideOutHorizontally { -it / 8 })
                    },
                    label = "phone_otp_step_transition"
                ) { step ->
                    when (step) {
                        PhoneOtpStep.ENTER_PHONE -> EnterPhoneStepContent(
                            state = state,
                            allowUnverifiedFallback = allowUnverifiedFallback,
                            onOpenCountryPicker = { showCountrySheet = true },
                            onPhoneDigitsChange = viewModel::updatePhoneDigits,
                            onSendOtp = {
                                val activity = context.findHostActivity()
                                if (activity != null) {
                                    viewModel.sendOtp(activity, isResend = false)
                                }
                            },
                            onSaveWithoutOtp = {
                                val clean = state.phoneDigits.filter(Char::isDigit)
                                if (clean.length >= 7) {
                                    onVerifiedComplete(state.selectedCountry.dialCode, clean, false)
                                } else {
                                    viewModel.updatePhoneDigits(state.phoneDigits)
                                    val activity = context.findHostActivity()
                                    if (activity != null) viewModel.sendOtp(activity, isResend = false)
                                }
                            }
                        )

                        PhoneOtpStep.ENTER_OTP -> EnterOtpStepContent(
                            state = state,
                            onOtpChange = { code ->
                                viewModel.updateOtpCode(code)
                                if (code.length == 6 && !state.isLoading) {
                                    viewModel.verifyEnteredOtp()
                                }
                            },
                            onEditNumber = viewModel::editPhoneNumber,
                            onVerifyOtp = viewModel::verifyEnteredOtp,
                            onResendOtp = {
                                val activity = context.findHostActivity()
                                if (activity != null) {
                                    viewModel.sendOtp(activity, isResend = true)
                                }
                            }
                        )

                        PhoneOtpStep.VERIFIED -> VerifiedSuccessStepContent(
                            state = state,
                            onContinue = {
                                onVerifiedComplete(
                                    state.selectedCountry.dialCode,
                                    state.phoneDigits.filter(Char::isDigit),
                                    true
                                )
                            }
                        )
                    }
                }
            }

            Spacer(Modifier.height(18.dp))

            // Footer trust indicator
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center,
                modifier = Modifier.padding(horizontal = 16.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.Lock,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(14.dp)
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    text = "One verified mobile identity powers all your HIDU profiles via Firebase Phone Auth.",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )
            }
        }
    }

    if (showCountrySheet) {
        CountryPickerSheet(
            selected = state.selectedCountry,
            onSelect = {
                viewModel.selectCountry(it)
                showCountrySheet = false
            },
            onDismiss = { showCountrySheet = false }
        )
    }
}

@Composable
private fun StepPill(
    active: Boolean,
    completed: Boolean,
    modifier: Modifier = Modifier
) {
    val barColor = when {
        completed -> EmeraldCloseFriend
        active -> CyberCyan
        else -> MaterialTheme.colorScheme.surfaceVariant
    }
    Box(
        modifier = modifier
            .height(4.dp)
            .clip(RoundedCornerShape(50))
            .background(barColor)
    )
}

@Composable
private fun EnterPhoneStepContent(
    state: PhoneOtpUiState,
    allowUnverifiedFallback: Boolean,
    onOpenCountryPicker: () -> Unit,
    onPhoneDigitsChange: (String) -> Unit,
    onSendOtp: () -> Unit,
    onSaveWithoutOtp: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(22.dp)
    ) {
        Box(
            modifier = Modifier
                .size(56.dp)
                .clip(RoundedCornerShape(18.dp))
                .background(
                    Brush.linearGradient(
                        listOf(ElectricPurple, HotMagenta.copy(alpha = 0.85f))
                    )
                ),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Default.PhoneAndroid,
                contentDescription = "Mobile phone verification",
                tint = Color.White,
                modifier = Modifier.size(28.dp)
            )
        }

        Spacer(Modifier.height(16.dp))

        Text(
            text = if (state.mode == PhoneOtpMode.SIGN_IN) {
                "Sign in with Mobile Number"
            } else {
                "Verify & Link Your Mobile"
            },
            style = MaterialTheme.typography.headlineMedium,
            fontWeight = FontWeight.Bold
        )

        Spacer(Modifier.height(6.dp))

        Text(
            text = if (state.mode == PhoneOtpMode.SIGN_IN) {
                "We will send a 6-digit SMS OTP via Firebase Phone Auth to verify your identity without requiring an email."
            } else {
                "Verify your mobile number once via SMS OTP to link it to your HIDU account identity and unlock multi-profile recovery."
            },
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        Spacer(Modifier.height(20.dp))

        // Country Selector + Phone Field
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Surface(
                color = MaterialTheme.colorScheme.surfaceVariant,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .height(56.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .border(
                        1.dp,
                        MaterialTheme.colorScheme.outline.copy(alpha = 0.55f),
                        RoundedCornerShape(14.dp)
                    )
                    .clickable(onClick = onOpenCountryPicker)
                    .testTag("country_code_selector")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "${state.selectedCountry.flag} ${state.selectedCountry.dialCode}",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    Spacer(Modifier.width(2.dp))
                    Icon(
                        imageVector = Icons.Default.KeyboardArrowDown,
                        contentDescription = "Select country code",
                        modifier = Modifier.size(20.dp)
                    )
                }
            }

            OutlinedTextField(
                value = state.phoneDigits,
                onValueChange = onPhoneDigitsChange,
                label = { Text("Mobile Number") },
                placeholder = { Text("9876543210") },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                trailingIcon = {
                    if (state.phoneDigits.isNotEmpty()) {
                        IconButton(onClick = { onPhoneDigitsChange("") }) {
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = "Clear number",
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                },
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.Phone,
                    imeAction = ImeAction.Done
                ),
                keyboardActions = KeyboardActions(onDone = { onSendOtp() }),
                modifier = Modifier
                    .weight(1f)
                    .testTag("phone_number_input")
            )
        }

        AnimatedVisibility(visible = state.phoneDigits.length >= 7) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Default.Sms,
                    contentDescription = null,
                    tint = CyberCyan,
                    modifier = Modifier.size(15.dp)
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    text = "SMS OTP will be sent to ${state.formattedDisplay}",
                    style = MaterialTheme.typography.labelMedium,
                    color = CyberCyan
                )
            }
        }

        Spacer(Modifier.height(18.dp))

        Button(
            onClick = onSendOtp,
            enabled = !state.isLoading && state.phoneDigits.length >= 7,
            shape = RoundedCornerShape(16.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = ElectricPurple,
                contentColor = Color.White
            ),
            modifier = Modifier
                .fillMaxWidth()
                .height(54.dp)
                .testTag("send_otp_button")
        ) {
            if (state.isLoading) {
                CircularProgressIndicator(
                    modifier = Modifier.size(22.dp),
                    color = Color.White,
                    strokeWidth = 2.dp
                )
                Spacer(Modifier.width(10.dp))
                Text("Sending OTP...", style = MaterialTheme.typography.titleMedium)
            } else {
                Icon(
                    imageVector = Icons.Default.Sms,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = "Send Verification OTP",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }

        StatusAndErrorBanners(
            statusMessage = state.statusMessage,
            errorMessage = state.errorMessage
        )

        if (allowUnverifiedFallback) {
            Spacer(Modifier.height(12.dp))
            OutlinedButton(
                onClick = onSaveWithoutOtp,
                enabled = !state.isLoading,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("save_phone_continue_button")
            ) {
                Text(
                    text = if (state.smsUnavailableHint) {
                        "Save ${state.selectedCountry.dialCode} Number & Continue"
                    } else {
                        "Save Number & Verify Later"
                    }
                )
            }
        }
    }
}

@Composable
private fun EnterOtpStepContent(
    state: PhoneOtpUiState,
    onOtpChange: (String) -> Unit,
    onEditNumber: () -> Unit,
    onVerifyOtp: () -> Unit,
    onResendOtp: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(22.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            modifier = Modifier
                .size(56.dp)
                .clip(RoundedCornerShape(18.dp))
                .background(
                    Brush.linearGradient(
                        listOf(CyberCyan.copy(alpha = 0.9f), ElectricPurple)
                    )
                ),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Default.Sms,
                contentDescription = "OTP verification",
                tint = Color.White,
                modifier = Modifier.size(28.dp)
            )
        }

        Spacer(Modifier.height(16.dp))

        Text(
            text = "Enter Verification Code",
            style = MaterialTheme.typography.headlineMedium,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center
        )

        Spacer(Modifier.height(6.dp))

        Text(
            text = "Enter the 6-digit SMS code sent to",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )

        Spacer(Modifier.height(8.dp))

        Surface(
            color = MaterialTheme.colorScheme.surfaceVariant,
            shape = RoundedCornerShape(50),
            modifier = Modifier
                .clip(RoundedCornerShape(50))
                .clickable(onClick = onEditNumber)
                .testTag("edit_phone_number_chip")
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "${state.selectedCountry.flag} ${state.formattedDisplay}",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = CyberCyan
                )
                Spacer(Modifier.width(8.dp))
                Icon(
                    imageVector = Icons.Default.Edit,
                    contentDescription = "Edit mobile number",
                    tint = NeonViolet,
                    modifier = Modifier.size(16.dp)
                )
            }
        }

        Spacer(Modifier.height(22.dp))

        // Segmented 6-cell OTP input
        OtpPinCodeField(
            otpValue = state.otpCode,
            onOtpValueChange = onOtpChange,
            onComplete = onVerifyOtp,
            modifier = Modifier.fillMaxWidth()
        )

        Spacer(Modifier.height(20.dp))

        Button(
            onClick = onVerifyOtp,
            enabled = !state.isLoading && state.otpCode.length == 6,
            shape = RoundedCornerShape(16.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = CyberCyan,
                contentColor = MidnightBlack
            ),
            modifier = Modifier
                .fillMaxWidth()
                .height(54.dp)
                .testTag("verify_otp_button")
        ) {
            if (state.isLoading) {
                CircularProgressIndicator(
                    modifier = Modifier.size(22.dp),
                    color = MidnightBlack,
                    strokeWidth = 2.dp
                )
                Spacer(Modifier.width(10.dp))
                Text("Verifying...", fontWeight = FontWeight.Bold)
            } else {
                Icon(
                    imageVector = Icons.Default.VerifiedUser,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = if (state.mode == PhoneOtpMode.SIGN_IN) {
                        "Verify & Sign In"
                    } else {
                        "Verify & Link to HIDU"
                    },
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
            }
        }

        Spacer(Modifier.height(14.dp))

        // Resend timer row
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            if (state.resendSecondsRemaining > 0) {
                Text(
                    text = "Resend code in 00:${state.resendSecondsRemaining.toString().padStart(2, '0')}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                TextButton(
                    onClick = onResendOtp,
                    enabled = !state.isLoading,
                    modifier = Modifier.testTag("resend_otp_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.Refresh,
                        contentDescription = null,
                        tint = NeonViolet,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text("Resend SMS OTP", color = NeonViolet, fontWeight = FontWeight.SemiBold)
                }
            }
        }

        StatusAndErrorBanners(
            statusMessage = state.statusMessage,
            errorMessage = state.errorMessage
        )
    }
}

@Composable
private fun OtpPinCodeField(
    otpValue: String,
    onOtpValueChange: (String) -> Unit,
    onComplete: () -> Unit,
    modifier: Modifier = Modifier
) {
    BasicTextField(
        value = otpValue,
        onValueChange = { raw ->
            onOtpValueChange(raw.filter(Char::isDigit).take(6))
        },
        keyboardOptions = KeyboardOptions(
            keyboardType = KeyboardType.NumberPassword,
            imeAction = ImeAction.Done
        ),
        keyboardActions = KeyboardActions(
            onDone = { if (otpValue.length == 6) onComplete() }
        ),
        singleLine = true,
        textStyle = TextStyle(color = Color.Transparent, fontSize = 1.sp),
        cursorBrush = SolidColor(Color.Transparent),
        modifier = modifier.testTag("otp_code_input"),
        decorationBox = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                repeat(6) { index ->
                    val char = otpValue.getOrNull(index)?.toString().orEmpty()
                    val isFocused = otpValue.length == index || (otpValue.length == 6 && index == 5)
                    val isFilled = char.isNotEmpty()
                    val borderWidth by animateDpAsState(
                        targetValue = if (isFocused) 2.dp else 1.dp,
                        animationSpec = spring(stiffness = Spring.StiffnessMedium),
                        label = "otp_cell_border"
                    )
                    val borderColor = when {
                        isFocused -> CyberCyan
                        isFilled -> ElectricPurple
                        else -> MaterialTheme.colorScheme.outline.copy(alpha = 0.55f)
                    }
                    val cellBg = when {
                        isFilled -> ElectricPurple.copy(alpha = 0.16f)
                        isFocused -> CyberCyan.copy(alpha = 0.08f)
                        else -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f)
                    }

                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(58.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(cellBg)
                            .border(borderWidth, borderColor, RoundedCornerShape(14.dp)),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = if (isFilled) char else if (isFocused) "—" else "",
                            style = MaterialTheme.typography.headlineMedium,
                            fontWeight = FontWeight.Bold,
                            color = if (isFilled) MaterialTheme.colorScheme.onSurface else CyberCyan.copy(alpha = 0.65f)
                        )
                    }
                }
            }
        }
    )
}

@Composable
private fun VerifiedSuccessStepContent(
    state: PhoneOtpUiState,
    onContinue: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            modifier = Modifier
                .size(72.dp)
                .clip(CircleShape)
                .background(EmeraldCloseFriend.copy(alpha = 0.18f))
                .border(1.5.dp, EmeraldCloseFriend, CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Default.CheckCircle,
                contentDescription = "Mobile verified",
                tint = EmeraldCloseFriend,
                modifier = Modifier.size(40.dp)
            )
        }

        Spacer(Modifier.height(16.dp))

        Text(
            text = "Mobile Number Verified",
            style = MaterialTheme.typography.headlineMedium,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center
        )

        Spacer(Modifier.height(8.dp))

        Surface(
            color = EmeraldCloseFriend.copy(alpha = 0.14f),
            shape = RoundedCornerShape(50)
        ) {
            Text(
                text = "${state.selectedCountry.flag} ${state.formattedDisplay}",
                style = MaterialTheme.typography.titleMedium,
                color = EmeraldCloseFriend,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)
            )
        }

        Spacer(Modifier.height(12.dp))

        Text(
            text = "Your mobile number is now cryptographically verified with Firebase Phone Auth and linked to your HIDU account identity.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )

        Spacer(Modifier.height(22.dp))

        Button(
            onClick = onContinue,
            shape = RoundedCornerShape(16.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = ElectricPurple,
                contentColor = Color.White
            ),
            modifier = Modifier
                .fillMaxWidth()
                .height(54.dp)
                .testTag("otp_verified_continue_button")
        ) {
            Text(
                text = "Continue to HIDU",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

@Composable
private fun StatusAndErrorBanners(
    statusMessage: String?,
    errorMessage: String?
) {
    if (!statusMessage.isNullOrBlank()) {
        Spacer(Modifier.height(12.dp))
        Surface(
            color = CyberCyan.copy(alpha = 0.12f),
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(
                text = statusMessage,
                style = MaterialTheme.typography.bodyMedium,
                color = CyberCyan,
                modifier = Modifier.padding(12.dp)
            )
        }
    }

    if (!errorMessage.isNullOrBlank()) {
        Spacer(Modifier.height(12.dp))
        Surface(
            color = MaterialTheme.colorScheme.error.copy(alpha = 0.16f),
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(
                text = errorMessage,
                style = MaterialTheme.typography.bodyMedium,
                color = Color(0xFFFF8FA3),
                modifier = Modifier.padding(12.dp)
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CountryPickerSheet(
    selected: CountryCodeOption,
    onSelect: (CountryCodeOption) -> Unit,
    onDismiss: () -> Unit
) {
    var searchQuery by remember { mutableStateOf("") }
    val filtered = remember(searchQuery) {
        if (searchQuery.isBlank()) SupportedCountryCodes
        else SupportedCountryCodes.filter {
            it.name.contains(searchQuery, ignoreCase = true) ||
                it.dialCode.contains(searchQuery, ignoreCase = true)
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp)
        ) {
            Text(
                text = "Select Country Code",
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold
            )
            Spacer(Modifier.height(12.dp))
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = { Text("Search country or dial code") },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(12.dp))
            LazyColumn(
                verticalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                items(filtered, key = { "${it.name}_${it.dialCode}" }) { option ->
                    val isPicked = option.name == selected.name && option.dialCode == selected.dialCode
                    Surface(
                        color = if (isPicked) ElectricPurple.copy(alpha = 0.2f) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .clickable { onSelect(option) }
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(option.flag, fontSize = 20.sp)
                                Spacer(Modifier.width(12.dp))
                                Text(
                                    text = option.name,
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = if (isPicked) FontWeight.Bold else FontWeight.Medium
                                )
                            }
                            Text(
                                text = option.dialCode,
                                style = MaterialTheme.typography.titleMedium,
                                color = CyberCyan,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }
        }
    }
}

private tailrec fun Context.findHostActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findHostActivity()
    else -> null
}
