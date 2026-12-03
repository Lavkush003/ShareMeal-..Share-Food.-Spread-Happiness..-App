package com.sharemeal.app.feature.authentication

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Email
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Restaurant
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.sharemeal.app.R
import com.sharemeal.app.core.ui.Spacing
import com.sharemeal.app.core.ui.components.FeedbackBanner
import com.sharemeal.app.core.ui.components.FeedbackType
import com.sharemeal.app.core.ui.components.InfoBanner
import com.sharemeal.app.core.validation.AuthField
import com.sharemeal.app.domain.model.UserRole

// ShareMeal Login Dark Theme Specification Colors
private val SlateBgStart = Color(0xFF0B1120)
private val SlateBgEnd = Color(0xFF111827)
private val SlateSurfaceCard = Color(0xFF1E293B)
private val SlateBorder = Color(0xFF334155)
private val EmeraldAccent = Color(0xFF10B981)
private val EmeraldBadgeBg = Color(0xFF064E3B)
private val TextCrispWhite = Color(0xFFF8FAFC)
private val TextCoolSlate = Color(0xFF94A3B8)
private val TextMutedIcon = Color(0xFF64748B)
private val ErrorSoftCoral = Color(0xFFF87171)

@Composable
fun LoginScreen(
    onLoggedIn: (UserRole) -> Unit,
    onForgotPassword: () -> Unit,
    onRegister: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: AuthenticationViewModel = hiltViewModel()
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val focusManager = LocalFocusManager.current

    LaunchedEffect(Unit) {
        viewModel.events.collect { event ->
            if (event is AuthenticationEvent.Authenticated) {
                onLoggedIn(event.role)
            }
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(SlateBgStart, SlateBgEnd)
                )
            )
    ) {
        // Ambient Radial Emerald Glow behind Top Brand Header
        Box(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .size(300.dp)
                .blur(80.dp)
                .background(
                    Brush.radialGradient(
                        colors = listOf(
                            EmeraldAccent.copy(alpha = 0.14f),
                            Color.Transparent
                        )
                    )
                )
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = Spacing.xl, vertical = Spacing.lg),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Top Navigation Bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = Spacing.md),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onBack) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = "Back",
                        tint = TextCrispWhite
                    )
                }
            }

            // Brand Hero Section
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = EmeraldBadgeBg,
                border = BorderStroke(1.dp, EmeraldAccent.copy(alpha = 0.3f)),
                modifier = Modifier.size(64.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Rounded.Restaurant,
                        contentDescription = null,
                        tint = EmeraldAccent,
                        modifier = Modifier.size(32.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(Spacing.lg))

            Text(
                text = stringResource(R.string.login_title),
                style = MaterialTheme.typography.headlineMedium.copy(
                    fontSize = 28.sp,
                    fontWeight = FontWeight.Bold
                ),
                color = TextCrispWhite,
                textAlign = TextAlign.Center
            )

            Spacer(modifier = Modifier.height(Spacing.xs))

            Text(
                text = "Sign in to continue sharing or distributing surplus food.",
                style = MaterialTheme.typography.bodyMedium.copy(fontSize = 14.sp),
                color = TextCoolSlate,
                textAlign = TextAlign.Center
            )

            Spacer(modifier = Modifier.height(Spacing.xl))

            // Mock / Demo Notes if enabled
            if (viewModel.isMockMode) {
                InfoBanner(message = stringResource(R.string.login_mock_note))
                Spacer(modifier = Modifier.height(Spacing.sm))
                InfoBanner(message = stringResource(R.string.login_demo_credentials))
                Spacer(modifier = Modifier.height(Spacing.md))
            }

            // Global Error Banner
            state.errorMessageRes?.let { messageRes ->
                FeedbackBanner(
                    message = stringResource(messageRes),
                    type = FeedbackType.ERROR
                )
                Spacer(modifier = Modifier.height(Spacing.md))
            }

            // Interactive Form Container Card
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(20.dp),
                color = SlateSurfaceCard,
                border = BorderStroke(1.dp, SlateBorder),
                shadowElevation = 4.dp
            ) {
                Column(
                    modifier = Modifier.padding(Spacing.lg),
                    verticalArrangement = Arrangement.spacedBy(Spacing.md)
                ) {
                    // Email Field
                    Column {
                        Text(
                            text = "Email address",
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Medium
                            ),
                            color = TextCoolSlate,
                            modifier = Modifier.padding(bottom = 6.dp)
                        )
                        OutlinedTextField(
                            value = state.email,
                            onValueChange = viewModel::onEmailChange,
                            modifier = Modifier.fillMaxWidth(),
                            placeholder = {
                                Text(
                                    text = "you@example.com",
                                    color = TextMutedIcon
                                )
                            },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Rounded.Email,
                                    contentDescription = null,
                                    tint = if (state.email.isNotBlank()) EmeraldAccent else TextMutedIcon
                                )
                            },
                            isError = state.fieldErrors.containsKey(AuthField.EMAIL),
                            enabled = !state.isSubmitting,
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(
                                keyboardType = KeyboardType.Email,
                                imeAction = ImeAction.Next
                            ),
                            shape = RoundedCornerShape(14.dp),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedContainerColor = SlateSurfaceCard,
                                unfocusedContainerColor = SlateSurfaceCard,
                                disabledContainerColor = SlateSurfaceCard,
                                focusedBorderColor = EmeraldAccent,
                                unfocusedBorderColor = SlateBorder,
                                focusedTextColor = TextCrispWhite,
                                unfocusedTextColor = TextCrispWhite,
                                errorBorderColor = ErrorSoftCoral
                            )
                        )
                        state.fieldErrors[AuthField.EMAIL]?.let { errorRes ->
                            Text(
                                text = stringResource(errorRes),
                                style = MaterialTheme.typography.bodySmall,
                                color = ErrorSoftCoral,
                                modifier = Modifier.padding(top = 4.dp, start = 4.dp)
                            )
                        }
                    }

                    // Password Field Header with Forgot Password Link
                    Column {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Password",
                                style = MaterialTheme.typography.labelMedium.copy(
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Medium
                                ),
                                color = TextCoolSlate
                            )
                            Text(
                                text = stringResource(R.string.login_forgot_password),
                                style = MaterialTheme.typography.labelMedium.copy(
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.SemiBold
                                ),
                                color = EmeraldAccent,
                                modifier = Modifier.clickable(
                                    enabled = !state.isSubmitting,
                                    onClick = onForgotPassword
                                )
                            )
                        }

                        Spacer(modifier = Modifier.height(6.dp))

                        OutlinedTextField(
                            value = state.password,
                            onValueChange = viewModel::onPasswordChange,
                            modifier = Modifier.fillMaxWidth(),
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Rounded.Lock,
                                    contentDescription = null,
                                    tint = if (state.password.isNotBlank()) EmeraldAccent else TextMutedIcon
                                )
                            },
                            trailingIcon = {
                                IconButton(onClick = viewModel::togglePasswordVisibility) {
                                    Icon(
                                        imageVector = if (state.isPasswordVisible) {
                                            Icons.Rounded.VisibilityOff
                                        } else {
                                            Icons.Rounded.Visibility
                                        },
                                        contentDescription = if (state.isPasswordVisible) {
                                            stringResource(R.string.cd_hide_password)
                                        } else {
                                            stringResource(R.string.cd_show_password)
                                        },
                                        tint = TextCoolSlate
                                    )
                                }
                            },
                            visualTransformation = if (state.isPasswordVisible) {
                                VisualTransformation.None
                            } else {
                                PasswordVisualTransformation()
                            },
                            isError = state.fieldErrors.containsKey(AuthField.PASSWORD),
                            enabled = !state.isSubmitting,
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(
                                keyboardType = KeyboardType.Password,
                                imeAction = ImeAction.Done
                            ),
                            keyboardActions = KeyboardActions(
                                onDone = {
                                    focusManager.clearFocus()
                                    viewModel.login()
                                }
                            ),
                            shape = RoundedCornerShape(14.dp),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedContainerColor = SlateSurfaceCard,
                                unfocusedContainerColor = SlateSurfaceCard,
                                disabledContainerColor = SlateSurfaceCard,
                                focusedBorderColor = EmeraldAccent,
                                unfocusedBorderColor = SlateBorder,
                                focusedTextColor = TextCrispWhite,
                                unfocusedTextColor = TextCrispWhite,
                                errorBorderColor = ErrorSoftCoral
                            )
                        )
                        state.fieldErrors[AuthField.PASSWORD]?.let { errorRes ->
                            Text(
                                text = stringResource(errorRes),
                                style = MaterialTheme.typography.bodySmall,
                                color = ErrorSoftCoral,
                                modifier = Modifier.padding(top = 4.dp, start = 4.dp)
                            )
                        }
                    }

                    // Remember Me Checkbox Row
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Checkbox(
                            checked = state.rememberSession,
                            onCheckedChange = viewModel::onRememberSessionChange,
                            enabled = !state.isSubmitting,
                            colors = CheckboxDefaults.colors(
                                checkedColor = EmeraldAccent,
                                uncheckedColor = TextMutedIcon,
                                checkmarkColor = SlateBgStart
                            )
                        )
                        Text(
                            text = stringResource(R.string.login_remember),
                            style = MaterialTheme.typography.bodyMedium.copy(fontSize = 14.sp),
                            color = TextCoolSlate
                        )
                    }

                    // Primary Call To Action (Log In Button)
                    Button(
                        onClick = {
                            focusManager.clearFocus()
                            viewModel.login()
                        },
                        enabled = !state.isSubmitting,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(54.dp)
                            .shadow(
                                elevation = 8.dp,
                                shape = RoundedCornerShape(16.dp),
                                ambientColor = EmeraldAccent.copy(alpha = 0.4f),
                                spotColor = EmeraldAccent.copy(alpha = 0.4f)
                            ),
                        shape = RoundedCornerShape(16.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = EmeraldAccent,
                            contentColor = Color.White,
                            disabledContainerColor = EmeraldAccent.copy(alpha = 0.5f),
                            disabledContentColor = Color.White.copy(alpha = 0.7f)
                        )
                    ) {
                        if (state.isSubmitting) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(24.dp),
                                color = Color.White,
                                strokeWidth = 2.5.dp
                            )
                        } else {
                            Text(
                                text = stringResource(R.string.action_login),
                                style = MaterialTheme.typography.titleMedium.copy(
                                    fontWeight = FontWeight.Bold
                                )
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(Spacing.xl))

            // Divider & Quick Access Section
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = Spacing.md),
                verticalAlignment = Alignment.CenterVertically
            ) {
                HorizontalDivider(
                    modifier = Modifier.weight(1f),
                    color = SlateBorder
                )
                Text(
                    text = "or continue with",
                    style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp),
                    color = TextMutedIcon,
                    modifier = Modifier.padding(horizontal = Spacing.md)
                )
                HorizontalDivider(
                    modifier = Modifier.weight(1f),
                    color = SlateBorder
                )
            }

            Spacer(modifier = Modifier.height(Spacing.md))

            // Quick Demo Credentials / Social Sign-In Card
            OutlinedButton(
                onClick = {
                    viewModel.onEmailChange("donor@sharemeal.dev")
                    viewModel.onPasswordChange("ShareMeal123!")
                },
                enabled = !state.isSubmitting,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp),
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, SlateBorder),
                colors = ButtonDefaults.outlinedButtonColors(
                    containerColor = SlateSurfaceCard,
                    contentColor = TextCrispWhite
                )
            ) {
                Icon(
                    imageVector = Icons.Rounded.Restaurant,
                    contentDescription = null,
                    tint = EmeraldAccent,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(modifier = Modifier.width(Spacing.sm))
                Text(
                    text = "Quick Demo Account (Donor)",
                    style = MaterialTheme.typography.bodyMedium.copy(
                        fontWeight = FontWeight.Medium
                    )
                )
            }

            Spacer(modifier = Modifier.height(Spacing.xl))

            // Footer Navigation
            Row(
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(bottom = Spacing.lg)
            ) {
                Text(
                    text = stringResource(R.string.login_no_account) + " ",
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextCoolSlate
                )
                Text(
                    text = stringResource(R.string.login_create_account),
                    style = MaterialTheme.typography.bodyMedium.copy(
                        fontWeight = FontWeight.Bold
                    ),
                    color = EmeraldAccent,
                    modifier = Modifier.clickable(
                        enabled = !state.isSubmitting,
                        onClick = onRegister
                    )
                )
            }
        }
    }
}
