package com.telefam.company.app.ui.auth

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Email
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.telefam.company.app.R
import com.telefam.company.app.ui.chat.TelefamChatViewModel
import com.telefam.company.app.ui.theme.InterFontFamily
import com.telefam.company.app.ui.theme.LocalTelefamColors
import com.telefam.company.app.ui.theme.TelefamColors

@Composable
fun TelefamRootScreen(
    viewModel: TelefamAuthViewModel,
    contactsViewModel: TelefamContactsViewModel,
    profileViewModel: TelefamOwnerProfileViewModel,
    otherProfileViewModel: TelefamOtherProfileViewModel,
    preferencesViewModel: TelefamPreferencesViewModel,
    chatViewModel: TelefamChatViewModel,
    modifier: Modifier = Modifier
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    when (state.stage) {
        AuthStage.EMAIL, AuthStage.OTP -> TelefamAuthScreen(
            state = state,
            viewModel = viewModel,
            modifier = modifier
        )
        AuthStage.PROFILE_SETUP -> TelefamProfileSetupScreen(
            state = state,
            viewModel = viewModel,
            modifier = modifier
        )
        AuthStage.HOME -> TelefamHomeScreen(
            state = state,
            viewModel = viewModel,
            contactsViewModel = contactsViewModel,
            profileViewModel = profileViewModel,
            otherProfileViewModel = otherProfileViewModel,
            preferencesViewModel = preferencesViewModel,
            chatViewModel = chatViewModel,
            modifier = modifier
        )
    }
}

@Composable
fun TelefamAuthScreen(
    state: TelefamAuthUiState,
    viewModel: TelefamAuthViewModel,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val tc = LocalTelefamColors.current

    if (state.stage == AuthStage.OTP) {
        BackHandler(enabled = !state.isLoading) {
            viewModel.changeEmail()
        }
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(tc.sheetBackground)
    ) {
        val isCompactWatch = maxWidth < 300.dp

        if (!isCompactWatch) {
            TelefamTopWave(modifier = Modifier.align(Alignment.TopCenter))
            TelefamBottomWave(modifier = Modifier.align(Alignment.BottomCenter))
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.statusBars)
                .windowInsetsPadding(WindowInsets.navigationBars)
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = if (isCompactWatch) 12.dp else 24.dp, vertical = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            if (!isCompactWatch) {
                Spacer(modifier = Modifier.height(24.dp))
            }

            TelefamLogoBadge(
                contentDescriptionText = stringResource(R.string.cd_telefam_logo),
                size = if (isCompactWatch) 48.dp else 72.dp
            )

            Spacer(modifier = Modifier.height(if (isCompactWatch) 8.dp else 12.dp))

            Text(
                text = stringResource(R.string.app_name),
                style = MaterialTheme.typography.displaySmall.copy(
                    fontSize = if (isCompactWatch) 22.sp else 30.sp
                ),
                color = TelefamColors.CrimsonRed,
                textAlign = TextAlign.Center
            )

            Spacer(modifier = Modifier.height(4.dp))

            Text(
                text = stringResource(R.string.telefam_tagline),
                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                color = tc.textSecondary,
                textAlign = TextAlign.Center
            )

            Spacer(modifier = Modifier.height(if (isCompactWatch) 14.dp else 24.dp))

            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 440.dp)
                    .shadow(
                        elevation = 16.dp,
                        shape = RoundedCornerShape(22.dp),
                        ambientColor = TelefamColors.CardShadow,
                        spotColor = TelefamColors.CardShadow
                    ),
                shape = RoundedCornerShape(22.dp),
                color = tc.cardSurface
            ) {
                AnimatedContent(
                    targetState = state.stage,
                    transitionSpec = { fadeIn() togetherWith fadeOut() },
                    label = "telefam_auth_stage"
                ) { stage ->
                    when (stage) {
                        AuthStage.EMAIL -> EmailEntryCardContent(
                            email = state.email,
                            isLoading = state.isLoading,
                            errorMessage = state.errorMessage,
                            onEmailChanged = viewModel::onEmailChanged,
                            onSendOtp = viewModel::sendOtp,
                            onContinueWithGoogle = { viewModel.continueWithGoogle(context) }
                        )

                        AuthStage.OTP -> OtpVerificationCardContent(
                            email = state.email,
                            otpDigits = state.otpDigits,
                            isLoading = state.isLoading,
                            errorMessage = state.errorMessage,
                            canResend = state.canResend,
                            formattedCooldown = state.formattedCooldown,
                            onOtpChanged = viewModel::onOtpChanged,
                            onVerifyOtp = viewModel::verifyOtp,
                            onResendCode = viewModel::resendOtp,
                            onChangeEmail = viewModel::changeEmail
                        )

                        else -> Unit
                    }
                }
            }

            if (!isCompactWatch) {
                Spacer(modifier = Modifier.height(48.dp))
            }
        }
    }
}

@Composable
private fun EmailEntryCardContent(
    email: String,
    isLoading: Boolean,
    errorMessage: String?,
    onEmailChanged: (String) -> Unit,
    onSendOtp: () -> Unit,
    onContinueWithGoogle: () -> Unit
) {
    val keyboardController = LocalSoftwareKeyboardController.current
    val tc = LocalTelefamColors.current
    var isFocused by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 22.dp, vertical = 26.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = stringResource(R.string.auth_enter_email_title),
            style = MaterialTheme.typography.titleLarge,
            color = TelefamColors.CrimsonDeep,
            textAlign = TextAlign.Center
        )

        Spacer(modifier = Modifier.height(6.dp))

        Text(
            text = stringResource(R.string.auth_enter_email_subtitle),
            style = MaterialTheme.typography.bodyMedium,
            color = tc.textSecondary,
            textAlign = TextAlign.Center
        )

        Spacer(modifier = Modifier.height(20.dp))

        Text(
            text = stringResource(R.string.auth_email_label),
            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
            color = tc.textPrimary,
            modifier = Modifier.fillMaxWidth()
        )

        Spacer(modifier = Modifier.height(6.dp))

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
                .border(
                    width = if (isFocused) 1.5.dp else 1.dp,
                    color = if (isFocused) TelefamColors.CrimsonRed else tc.border,
                    shape = RoundedCornerShape(10.dp)
                )
                .background(tc.inputSurface, RoundedCornerShape(10.dp))
                .padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.Outlined.Email,
                contentDescription = stringResource(R.string.cd_email_icon),
                tint = TelefamColors.CrimsonRed,
                modifier = Modifier.size(20.dp)
            )

            Spacer(modifier = Modifier.width(10.dp))

            Box(
                modifier = Modifier.weight(1f),
                contentAlignment = Alignment.CenterStart
            ) {
                if (email.isEmpty()) {
                    Text(
                        text = stringResource(R.string.auth_email_placeholder),
                        style = MaterialTheme.typography.bodyLarge,
                        color = tc.textHint
                    )
                }
                BasicTextField(
                    value = email,
                    onValueChange = onEmailChanged,
                    enabled = !isLoading,
                    singleLine = true,
                    textStyle = MaterialTheme.typography.bodyLarge.copy(color = tc.textPrimary),
                    cursorBrush = SolidColor(TelefamColors.CrimsonRed),
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Email,
                        imeAction = ImeAction.Done
                    ),
                    keyboardActions = KeyboardActions(
                        onDone = {
                            keyboardController?.hide()
                            onSendOtp()
                        }
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .onFocusChanged { isFocused = it.isFocused }
                        .testTag("email_input")
                )
            }
        }

        if (!errorMessage.isNullOrBlank()) {
            Spacer(modifier = Modifier.height(10.dp))
            SanitizedErrorBanner(message = errorMessage)
        }

        Spacer(modifier = Modifier.height(16.dp))

        Button(
            onClick = {
                keyboardController?.hide()
                onSendOtp()
            },
            enabled = !isLoading,
            shape = RoundedCornerShape(10.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = TelefamColors.CrimsonDeep,
                contentColor = TelefamColors.PureWhite,
                disabledContainerColor = TelefamColors.CrimsonDeep.copy(alpha = 0.65f),
                disabledContentColor = TelefamColors.PureWhite
            ),
            contentPadding = PaddingValues(vertical = 12.dp),
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
                .testTag("send_otp_button")
        ) {
            if (isLoading) {
                CircularProgressIndicator(
                    modifier = Modifier.size(20.dp),
                    color = TelefamColors.PureWhite,
                    strokeWidth = 2.dp
                )
            } else {
                Text(
                    text = stringResource(R.string.auth_send_otp),
                    style = MaterialTheme.typography.labelLarge
                )
            }
        }

        Spacer(modifier = Modifier.height(16.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            HorizontalDivider(
                modifier = Modifier.weight(1f),
                color = tc.divider
            )
            Text(
                text = stringResource(R.string.auth_or),
                style = MaterialTheme.typography.bodySmall,
                color = tc.textSecondary,
                modifier = Modifier.padding(horizontal = 12.dp)
            )
            HorizontalDivider(
                modifier = Modifier.weight(1f),
                color = tc.divider
            )
        }

        Spacer(modifier = Modifier.height(16.dp))

        OutlinedButton(
            onClick = onContinueWithGoogle,
            enabled = !isLoading,
            shape = RoundedCornerShape(10.dp),
            border = BorderStroke(1.dp, tc.border),
            colors = ButtonDefaults.outlinedButtonColors(
                containerColor = tc.inputSurface,
                contentColor = tc.textPrimary
            ),
            contentPadding = PaddingValues(vertical = 12.dp, horizontal = 16.dp),
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
                .testTag("google_signin_button")
        ) {
            GoogleGIcon(
                contentDescriptionText = stringResource(R.string.cd_google_logo),
                size = 18.dp
            )
            Spacer(modifier = Modifier.width(10.dp))
            Text(
                text = stringResource(R.string.auth_continue_google),
                style = MaterialTheme.typography.titleMedium.copy(fontSize = 14.sp),
                color = tc.textPrimary
            )
        }
    }
}

@Composable
private fun OtpVerificationCardContent(
    email: String,
    otpDigits: String,
    isLoading: Boolean,
    errorMessage: String?,
    canResend: Boolean,
    formattedCooldown: String,
    onOtpChanged: (String) -> Unit,
    onVerifyOtp: () -> Unit,
    onResendCode: () -> Unit,
    onChangeEmail: () -> Unit
) {
    val keyboardController = LocalSoftwareKeyboardController.current
    val tc = LocalTelefamColors.current
    var otpFocused by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 22.dp, vertical = 26.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = stringResource(R.string.auth_enter_otp_title),
            style = MaterialTheme.typography.titleLarge,
            color = TelefamColors.CrimsonDeep,
            textAlign = TextAlign.Center
        )

        Spacer(modifier = Modifier.height(6.dp))

        Text(
            text = stringResource(R.string.auth_enter_otp_subtitle),
            style = MaterialTheme.typography.bodyMedium,
            color = tc.textSecondary,
            textAlign = TextAlign.Center
        )

        Spacer(modifier = Modifier.height(2.dp))

        Text(
            text = email,
            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold),
            color = tc.textPrimary,
            textAlign = TextAlign.Center
        )

        Spacer(modifier = Modifier.height(4.dp))

        Text(
            text = stringResource(R.string.auth_otp_link_hint),
            style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Normal, fontSize = 11.5.sp),
            color = tc.textSecondary,
            textAlign = TextAlign.Center
        )

        Spacer(modifier = Modifier.height(18.dp))

        Box(
            modifier = Modifier.fillMaxWidth(),
            contentAlignment = Alignment.Center
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                for (index in 0 until 6) {
                    val char = otpDigits.getOrNull(index)
                    val isCurrentBox = otpFocused && (index == otpDigits.length || (otpDigits.length == 6 && index == 5))
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(50.dp)
                            .border(
                                width = if (isCurrentBox) 1.5.dp else 1.dp,
                                color = if (isCurrentBox) TelefamColors.CrimsonRed else tc.border,
                                shape = RoundedCornerShape(10.dp)
                            )
                            .background(tc.inputSurface, RoundedCornerShape(10.dp))
                            .testTag("otp_box_$index"),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = char?.toString() ?: "•",
                            style = TextStyle(
                                fontFamily = InterFontFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = if (char != null) 18.sp else 16.sp,
                                color = if (char != null) tc.textPrimary else tc.textSecondary
                            ),
                            textAlign = TextAlign.Center
                        )
                    }
                }
            }

            BasicTextField(
                value = otpDigits,
                onValueChange = onOtpChanged,
                enabled = !isLoading,
                singleLine = true,
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.NumberPassword,
                    imeAction = ImeAction.Done
                ),
                keyboardActions = KeyboardActions(
                    onDone = {
                        keyboardController?.hide()
                        onVerifyOtp()
                    }
                ),
                cursorBrush = SolidColor(Color.Transparent),
                textStyle = TextStyle(color = Color.Transparent),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .alpha(0.01f)
                    .onFocusChanged { otpFocused = it.isFocused }
                    .testTag("otp_input")
            )
        }

        if (!errorMessage.isNullOrBlank()) {
            Spacer(modifier = Modifier.height(10.dp))
            SanitizedErrorBanner(message = errorMessage)
        }

        Spacer(modifier = Modifier.height(18.dp))

        Button(
            onClick = {
                keyboardController?.hide()
                onVerifyOtp()
            },
            enabled = !isLoading,
            shape = RoundedCornerShape(10.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = TelefamColors.CrimsonDeep,
                contentColor = TelefamColors.PureWhite,
                disabledContainerColor = TelefamColors.CrimsonDeep.copy(alpha = 0.65f),
                disabledContentColor = TelefamColors.PureWhite
            ),
            contentPadding = PaddingValues(vertical = 12.dp),
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
                .testTag("verify_otp_button")
        ) {
            if (isLoading) {
                CircularProgressIndicator(
                    modifier = Modifier.size(20.dp),
                    color = TelefamColors.PureWhite,
                    strokeWidth = 2.dp
                )
            } else {
                Text(
                    text = stringResource(R.string.auth_verify_otp),
                    style = MaterialTheme.typography.labelLarge
                )
            }
        }

        Spacer(modifier = Modifier.height(16.dp))

        val timerText = if (formattedCooldown == "00:00") "00:00" else formattedCooldown
        Text(
            text = buildAnnotatedString {
                withStyle(SpanStyle(color = tc.textSecondary)) {
                    append(stringResource(R.string.auth_resend_in_prefix))
                    append(" ")
                }
                withStyle(SpanStyle(color = TelefamColors.CrimsonRed, fontWeight = FontWeight.Bold)) {
                    append(timerText)
                }
            },
            style = MaterialTheme.typography.bodyMedium.copy(fontSize = 12.5.sp),
            textAlign = TextAlign.Center
        )

        Spacer(modifier = Modifier.height(4.dp))

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            Text(
                text = "${stringResource(R.string.auth_after_prefix)} $timerText ${stringResource(R.string.auth_you_can_prefix)} ",
                style = MaterialTheme.typography.bodyMedium.copy(fontSize = 12.5.sp),
                color = tc.textSecondary
            )
            Text(
                text = stringResource(R.string.auth_resend_code),
                style = MaterialTheme.typography.bodyMedium.copy(
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.SemiBold
                ),
                color = if (canResend) TelefamColors.CrimsonRed else TelefamColors.CrimsonRed.copy(alpha = 0.45f),
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .clickable(
                        enabled = canResend,
                        role = Role.Button,
                        onClick = onResendCode
                    )
                    .padding(horizontal = 2.dp, vertical = 4.dp)
                    .testTag("resend_code_button")
            )
        }

        Spacer(modifier = Modifier.height(8.dp))

        Text(
            text = stringResource(R.string.auth_change_email),
            style = MaterialTheme.typography.bodyMedium.copy(
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold
            ),
            color = TelefamColors.CrimsonRed,
            modifier = Modifier
                .minimumInteractiveComponentSize()
                .clickable(
                    enabled = !isLoading,
                    role = Role.Button,
                    onClick = onChangeEmail
                )
                .padding(horizontal = 12.dp, vertical = 8.dp)
                .testTag("change_email_button")
        )
    }
}

@Composable
private fun SanitizedErrorBanner(message: String) {
    val tc = LocalTelefamColors.current
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = tc.errorSurface,
        modifier = Modifier.fillMaxWidth()
    ) {
        Text(
            text = message,
            style = MaterialTheme.typography.bodySmall,
            color = tc.errorText,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
        )
    }
}
