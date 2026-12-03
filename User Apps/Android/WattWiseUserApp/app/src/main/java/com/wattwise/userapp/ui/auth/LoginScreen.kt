package com.wattwise.userapp.ui.auth

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import com.wattwise.userapp.ui.theme.LocalSetLightTheme
import com.wattwise.userapp.ui.theme.LocalWattPalette
import com.wattwise.userapp.ui.theme.PlainStatusBar
import com.wattwise.userapp.ui.theme.WattPalette
import com.wattwise.userapp.util.Constants

/**
 * WattWise Native Login Screen.
 *
 * Provides email + password authentication against the FastAPI backend.
 * On success, navigates to the main WebView dashboard.
 *
 * Developer : Mr. Suhas Devmane, Cardiff University, Wales, UK
 * Version   : 4.0.0 (Community Release)
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LoginScreen(
    viewModel: AuthViewModel = hiltViewModel(),
    onLoginSuccess: () -> Unit,
    onNavigateToSignup: () -> Unit,
    onNavigateToForgotPassword: () -> Unit = {},
    onNavigateToSettings: () -> Unit = {}
) {
    val uiState by viewModel.loginState.collectAsState()
    val keyboardController = LocalSoftwareKeyboardController.current
    val focusManager = LocalFocusManager.current
    val passwordFocusRequester = remember { FocusRequester() }
    val palette = LocalWattPalette.current
    val setLightTheme = LocalSetLightTheme.current
    PlainStatusBar(palette.screenTop)

    var email by rememberSaveable { mutableStateOf("") }
    var password by rememberSaveable { mutableStateOf("") }
    var passwordVisible by rememberSaveable { mutableStateOf(false) }
    var visible by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) { visible = true }

    // Navigate on success
    LaunchedEffect(uiState) {
        if (uiState is AuthUiState.Success) {
            onLoginSuccess()
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(palette.screenTop, palette.screenBottom)
                )
            )
    ) {
        AnimatedVisibility(
            visible = visible,
            enter = fadeIn(animationSpec = tween(600)) +
                    slideInVertically(animationSpec = tween(600)) { it / 4 }
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 28.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Spacer(modifier = Modifier.height(72.dp))

                // ── Logo + Header ──
                Text(text = "⚡", fontSize = 60.sp)
                Spacer(modifier = Modifier.height(12.dp))
                Text(
                    text = "WattWise",
                    fontSize = 32.sp,
                    fontWeight = FontWeight.Bold,
                    color = palette.title
                )
                Text(
                    text = Constants.APP_TAGLINE,
                    fontSize = 14.sp,
                    color = palette.subtitle
                )

                Spacer(modifier = Modifier.height(48.dp))

                // ── Card ──
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(20.dp),
                    color = palette.card,
                    tonalElevation = if (palette.isLight) 0.dp else 4.dp,
                    shadowElevation = if (palette.isLight) 2.dp else 0.dp
                ) {
                    Column(
                        modifier = Modifier.padding(24.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        Text(
                            text = "Sign In",
                            fontSize = 22.sp,
                            fontWeight = FontWeight.Bold,
                            color = palette.title
                        )
                        Text(
                            text = "Access your community energy dashboard",
                            fontSize = 13.sp,
                            color = palette.muted
                        )

                        Spacer(modifier = Modifier.height(4.dp))

                        // ── Email field ──
                        OutlinedTextField(
                            value = email,
                            onValueChange = { email = it.trim() },
                            label = { Text("Email address") },
                            leadingIcon = { Icon(Icons.Default.Email, contentDescription = null) },
                            keyboardOptions = KeyboardOptions(
                                keyboardType = KeyboardType.Email,
                                imeAction = ImeAction.Next
                            ),
                            keyboardActions = KeyboardActions(
                                onNext = { passwordFocusRequester.requestFocus() }
                            ),
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                            colors = authTextFieldColors(),
                            shape = RoundedCornerShape(12.dp)
                        )

                        // ── Password field ──
                        OutlinedTextField(
                            value = password,
                            onValueChange = { password = it },
                            label = { Text("Password") },
                            leadingIcon = { Icon(Icons.Default.Lock, contentDescription = null) },
                            trailingIcon = {
                                IconButton(onClick = { passwordVisible = !passwordVisible }) {
                                    Icon(
                                        imageVector = if (passwordVisible) Icons.Default.VisibilityOff
                                                      else Icons.Default.Visibility,
                                        contentDescription = if (passwordVisible) "Hide password" else "Show password"
                                    )
                                }
                            },
                            visualTransformation = if (passwordVisible) VisualTransformation.None
                                                   else PasswordVisualTransformation(),
                            keyboardOptions = KeyboardOptions(
                                keyboardType = KeyboardType.Password,
                                imeAction = ImeAction.Done
                            ),
                            keyboardActions = KeyboardActions(
                                onDone = {
                                    keyboardController?.hide()
                                    focusManager.clearFocus()
                                    if (email.isNotBlank() && password.isNotBlank()) {
                                        if (android.util.Patterns.EMAIL_ADDRESS.matcher(email).matches()) {
                                            viewModel.login(email, password)
                                        } else {
                                            viewModel.setError("Please enter a valid email address")
                                        }
                                    }
                                }
                            ),
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .focusRequester(passwordFocusRequester),
                            colors = authTextFieldColors(),
                            shape = RoundedCornerShape(12.dp)
                        )

                        // ── Error message ──
                        AnimatedVisibility(visible = uiState is AuthUiState.Error) {
                            if (uiState is AuthUiState.Error) {
                                Surface(
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = RoundedCornerShape(8.dp),
                                    color = MaterialTheme.colorScheme.errorContainer
                                ) {
                                    Text(
                                        text = (uiState as AuthUiState.Error).message,
                                        color = MaterialTheme.colorScheme.onErrorContainer,
                                        fontSize = 13.sp,
                                        modifier = Modifier.padding(12.dp)
                                    )
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(4.dp))

                        // ── Forgot password link ──
                        TextButton(
                            onClick = {
                                viewModel.resetLoginState()
                                onNavigateToForgotPassword()
                            },
                            modifier = Modifier.align(Alignment.End)
                        ) {
                            Text(
                                text = "Forgot password?",
                                color = palette.muted,
                                fontSize = 13.sp
                            )
                        }

                        // ── Login button ──
                        Button(
                            onClick = {
                                keyboardController?.hide()
                                focusManager.clearFocus()
                                if (android.util.Patterns.EMAIL_ADDRESS.matcher(email).matches()) {
                                    viewModel.login(email, password)
                                } else {
                                    viewModel.setError("Please enter a valid email address")
                                }
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(52.dp),
                            enabled = email.isNotBlank() && password.isNotBlank() &&
                                      uiState !is AuthUiState.Loading,
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = palette.accentButton,
                                contentColor = Color.White
                            )
                        ) {
                            if (uiState is AuthUiState.Loading) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(22.dp),
                                    color = Color.White,
                                    strokeWidth = 2.dp
                                )
                            } else {
                                Text(
                                    text = "Sign In",
                                    fontSize = 16.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(24.dp))

                // ── Signup link ──
                Row(
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "New to WattWise? ",
                        color = palette.muted,
                        fontSize = 14.sp
                    )
                    TextButton(onClick = onNavigateToSignup) {
                        Text(
                            text = "Create Account",
                            color = palette.accent,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }

                // ── Bright / dark screen, and the server address (needed when sign-in
                //    cannot reach the server) ──
                Row(verticalAlignment = Alignment.CenterVertically) {
                    TextButton(onClick = { setLightTheme(!palette.isLight) }) {
                        Text(
                            text = if (palette.isLight) "🌙 Dark screen" else "☀️ Bright screen",
                            color = palette.muted,
                            fontSize = 13.sp
                        )
                    }
                    TextButton(onClick = onNavigateToSettings) {
                        Text(
                            text = "Server settings",
                            color = palette.muted,
                            fontSize = 13.sp
                        )
                    }
                }

                Spacer(modifier = Modifier.height(20.dp))

                // ── Research credit ──
                Text(
                    text = "PhD Research — ${Constants.RESEARCH_DESCRIPTION}",
                    fontSize = 10.sp,
                    color = palette.faint,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(horizontal = 16.dp)
                )
                Text(
                    text = "${Constants.DEVELOPER_NAME}, ${Constants.DEVELOPER_INSTITUTION}",
                    fontSize = 10.sp,
                    color = palette.faint,
                    textAlign = TextAlign.Center
                )

                Spacer(modifier = Modifier.height(24.dp))
            }
        }
    }
}

/** Consistent text field colours for the sign-in and sign-up forms (dark or bright screen). */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun authTextFieldColors(palette: WattPalette = LocalWattPalette.current) = OutlinedTextFieldDefaults.colors(
    focusedBorderColor     = palette.accent,
    unfocusedBorderColor   = palette.fieldBorder,
    focusedLabelColor      = palette.accent,
    unfocusedLabelColor    = palette.fieldLabel,
    focusedTextColor       = palette.fieldText,
    unfocusedTextColor     = palette.fieldTextIdle,
    focusedLeadingIconColor   = palette.accent,
    unfocusedLeadingIconColor = palette.fieldLabel,
    cursorColor            = palette.accent,
    focusedTrailingIconColor   = palette.fieldLabel,
    unfocusedTrailingIconColor = palette.fieldLabel,
    focusedContainerColor  = palette.fieldContainer,
    unfocusedContainerColor = palette.fieldContainer,
)
