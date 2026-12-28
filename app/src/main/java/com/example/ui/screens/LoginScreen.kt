package com.example.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.PopupProperties
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.minimumInteractiveComponentSize
import com.example.R
import com.example.data.PRIMARY_PORTAL_URL
import com.example.data.PortalBookmark
import com.example.data.PortalPreferencesRepository
import com.example.data.SavedLoginAccount
import com.example.ui.components.LoginVideoBackdrop
import com.example.ui.theme.AppIcons
import com.example.ui.theme.PlusJakartaSansFontFamily
import com.example.ui.theme.SpaceGroteskFontFamily

private val LoginBg = Color(0xFF0A0D14)
private val LoginFieldBg = Color(0x9E101520)
private val LoginMenuBg = Color(0xFF1F232C)
private val LoginBorderIdle = Color(0xFF475063)
private val LoginCrimson = Color(0xFFE52D27)
private val LoginCyan = Color(0xFF00E5C3)
private val LoginMutedText = Color(0xFFAEB6C7)

@Composable
fun LoginScreen(
    initialGatewayUrl: String,
    initialEmail: String,
    initialRememberMe: Boolean,
    isSigningIn: Boolean,
    loginError: String?,
    onClearError: () -> Unit,
    onSignIn: (gatewayUrl: String, email: String, password: String, rememberMe: Boolean) -> Unit,
    onStartDemo: (gatewayUrl: String) -> Unit = {},
    onOpenWebPortal: (gatewayUrl: String) -> Unit,
    onOpenDeviceGps: () -> Unit = {},
    isBangla: Boolean = false,
    savedAccounts: List<SavedLoginAccount> = emptyList(),
    savedPortals: List<PortalBookmark> = emptyList(),
    webPortalFallbackUrl: String? = null,
    onDeleteSavedAccount: (SavedLoginAccount) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current

    val normalizedInitialGateway = remember(initialGatewayUrl) {
        PortalPreferencesRepository.normalizeUrl(initialGatewayUrl)
            ?.takeUnless { PortalPreferencesRepository.isRemovedServerUrl(it) }
            ?: PRIMARY_PORTAL_URL
    }
    val hasCustomInitialGateway = remember(normalizedInitialGateway) {
        !normalizedInitialGateway.equals(PRIMARY_PORTAL_URL, ignoreCase = true)
    }

    var email by rememberSaveable { mutableStateOf(initialEmail) }
    var password by rememberSaveable { mutableStateOf("") }
    var passwordVisible by rememberSaveable { mutableStateOf(false) }
    var rememberMe by rememberSaveable { mutableStateOf(initialRememberMe) }
    var emailDirty by rememberSaveable { mutableStateOf(false) }
    var rememberMeDirty by rememberSaveable { mutableStateOf(false) }

    var serverUrl by rememberSaveable {
        mutableStateOf(if (hasCustomInitialGateway) normalizedInitialGateway else "")
    }
    var showServerField by rememberSaveable {
        mutableStateOf(hasCustomInitialGateway)
    }
    var serverDirty by rememberSaveable { mutableStateOf(false) }

    LaunchedEffect(initialEmail) {
        if (!emailDirty && initialEmail.isNotBlank() && email.isBlank()) {
            email = initialEmail
        }
    }
    LaunchedEffect(initialRememberMe) {
        if (!rememberMeDirty) {
            rememberMe = initialRememberMe
        }
    }
    LaunchedEffect(normalizedInitialGateway, hasCustomInitialGateway) {
        if (!serverDirty && hasCustomInitialGateway && serverUrl.isBlank()) {
            serverUrl = normalizedInitialGateway
            showServerField = true
        }
    }

    var showSavedAccountsMenu by remember { mutableStateOf(false) }
    var wasEmailFocused by remember { mutableStateOf(false) }

    val activeGatewayForLogin = remember(showServerField, serverUrl) {
        if (showServerField && serverUrl.isNotBlank()) serverUrl.trim() else PRIMARY_PORTAL_URL
    }

    val recentCustomServers = remember(savedAccounts, savedPortals) {
        val urls = LinkedHashSet<String>()
        savedAccounts.forEach { acc ->
            PortalPreferencesRepository.normalizeUrl(acc.gatewayUrl)?.let { normalized ->
                if (!normalized.equals(PRIMARY_PORTAL_URL, ignoreCase = true) &&
                    !PortalPreferencesRepository.isRemovedServerUrl(normalized)
                ) {
                    urls.add(normalized)
                }
            }
        }
        savedPortals.forEach { bm ->
            PortalPreferencesRepository.normalizeUrl(bm.url)?.let { normalized ->
                if (!normalized.equals(PRIMARY_PORTAL_URL, ignoreCase = true) &&
                    !PortalPreferencesRepository.isRemovedServerUrl(normalized)
                ) {
                    urls.add(normalized)
                }
            }
        }
        urls.toList()
    }

    val fieldColors = OutlinedTextFieldDefaults.colors(
        focusedTextColor = Color.White,
        unfocusedTextColor = Color(0xFFE5E7EB),
        focusedContainerColor = LoginFieldBg,
        unfocusedContainerColor = LoginFieldBg,
        focusedBorderColor = LoginCrimson,
        unfocusedBorderColor = LoginBorderIdle,
        focusedLabelColor = LoginCrimson,
        unfocusedLabelColor = LoginMutedText,
        focusedLeadingIconColor = Color(0xFFD1D5DB),
        unfocusedLeadingIconColor = LoginMutedText,
        focusedTrailingIconColor = Color(0xFFD1D5DB),
        unfocusedTrailingIconColor = LoginMutedText,
        cursorColor = LoginCrimson
    )

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(LoginBg)
    ) {
        LoginVideoBackdrop(
            modifier = Modifier.matchParentSize()
        )

        Box(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .imePadding(),
            contentAlignment = Alignment.Center
        ) {
            Column(
                modifier = Modifier
                    .widthIn(max = 460.dp)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp, vertical = 18.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Spacer(modifier = Modifier.height(8.dp))

                Box(
                    modifier = Modifier
                        .size(76.dp)
                        .shadow(
                            elevation = 22.dp,
                            shape = RoundedCornerShape(20.dp),
                            ambientColor = LoginCrimson.copy(alpha = 0.55f),
                            spotColor = LoginCyan.copy(alpha = 0.65f)
                        )
                        .clip(RoundedCornerShape(20.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    Image(
                        painter = painterResource(id = R.drawable.ic_launcher_art),
                        contentDescription = stringResource(R.string.app_name),
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                }

                Spacer(modifier = Modifier.height(16.dp))

                Text(
                    text = stringResource(R.string.login_brand_title),
                    fontFamily = SpaceGroteskFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 28.sp,
                    letterSpacing = 1.6.sp,
                    color = Color.White,
                    textAlign = TextAlign.Center
                )

                Spacer(modifier = Modifier.height(2.dp))

                Text(
                    text = stringResource(R.string.brand_scrutiny_subtitle),
                    fontFamily = PlusJakartaSansFontFamily,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 11.5.sp,
                    letterSpacing = 0.85.sp,
                    color = Color(0xFFE2E8F0),
                    textAlign = TextAlign.Center,
                    modifier = Modifier.testTag("login_brand_scrutiny")
                )

                Spacer(modifier = Modifier.height(4.dp))

                Text(
                    text = if (isBangla) {
                        "স্মার্ট জিপিএস ফ্লিট ও গাড়ি ট্র্যাকিং"
                    } else {
                        stringResource(R.string.login_brand_subtitle)
                    },
                    fontFamily = PlusJakartaSansFontFamily,
                    fontSize = 13.sp,
                    color = Color(0xFFD5DCE8),
                    textAlign = TextAlign.Center
                )

                Spacer(modifier = Modifier.height(20.dp))

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("login_form_container"),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {

            Box(modifier = Modifier.fillMaxWidth()) {
                OutlinedTextField(
                    value = email,
                    onValueChange = {
                        emailDirty = true
                        email = it
                        onClearError()
                    },
                    label = {
                        Text(
                            if (isBangla) "ইউজার আইডি / মোবাইল নম্বর / জিমেইল"
                            else stringResource(R.string.login_email_label)
                        )
                    },
                    placeholder = {
                        Text(
                            text = if (isBangla) {
                                "ইউজার আইডি, মোবাইল নম্বর বা জিমেইল লিখুন"
                            } else {
                                stringResource(R.string.login_email_hint)
                            },
                            color = LoginMutedText.copy(alpha = 0.65f)
                        )
                    },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Filled.Person,
                            contentDescription = null
                        )
                    },
                    trailingIcon = if (savedAccounts.isNotEmpty()) {
                        {
                            IconButton(
                                onClick = { showSavedAccountsMenu = !showSavedAccountsMenu },
                                modifier = Modifier
                                    .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                                    .testTag("login_saved_accounts_toggle")
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.ArrowDropDown,
                                    contentDescription = stringResource(R.string.login_saved_accounts)
                                )
                            }
                        }
                    } else null,
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Text,
                        imeAction = ImeAction.Next
                    ),
                    shape = RoundedCornerShape(12.dp),
                    colors = fieldColors,
                    modifier = Modifier
                        .fillMaxWidth()
                        .onFocusChanged { focusState ->
                            val isNowFocused = focusState.isFocused
                            if (isNowFocused && !wasEmailFocused && savedAccounts.isNotEmpty()) {
                                showSavedAccountsMenu = true
                            } else if (!isNowFocused && wasEmailFocused) {
                                showSavedAccountsMenu = false
                            }
                            wasEmailFocused = isNowFocused
                        }
                        .testTag("login_email_input")
                )

                DropdownMenu(
                    expanded = showSavedAccountsMenu && savedAccounts.isNotEmpty(),
                    onDismissRequest = { showSavedAccountsMenu = false },
                    properties = PopupProperties(focusable = false),
                    containerColor = LoginMenuBg,
                    border = BorderStroke(1.dp, LoginBorderIdle),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .widthIn(min = 260.dp, max = 380.dp)
                        .testTag("login_saved_accounts_menu")
                ) {
                    Text(
                        text = if (isBangla) "সংরক্ষিত আইডি সমূহ" else stringResource(R.string.login_saved_accounts),
                        fontFamily = PlusJakartaSansFontFamily,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 12.sp,
                        color = LoginMutedText,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                    )
                    HorizontalDivider(color = LoginBorderIdle.copy(alpha = 0.45f))

                    savedAccounts.forEachIndexed { index, account ->
                        val isCustomHost = !account.gatewayUrl.equals(PRIMARY_PORTAL_URL, ignoreCase = true)
                        val hostSubtitle = remember(account.gatewayUrl) {
                            runCatching { Uri.parse(account.gatewayUrl).host ?: account.gatewayUrl }
                                .getOrDefault(account.gatewayUrl)
                        }
                        DropdownMenuItem(
                            onClick = {
                                emailDirty = true
                                serverDirty = true
                                email = account.email
                                password = account.password
                                if (isCustomHost) {
                                    serverUrl = account.gatewayUrl
                                    showServerField = true
                                } else {
                                    serverUrl = ""
                                    showServerField = false
                                }
                                showSavedAccountsMenu = false
                                onClearError()
                            },
                            leadingIcon = {
                                Image(
                                    painter = painterResource(id = R.drawable.ic_launcher_art),
                                    contentDescription = null,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier
                                        .size(28.dp)
                                        .clip(RoundedCornerShape(7.dp))
                                )
                            },
                            text = {
                                Column {
                                    Text(
                                        text = account.email,
                                        fontFamily = PlusJakartaSansFontFamily,
                                        fontWeight = FontWeight.SemiBold,
                                        fontSize = 14.sp,
                                        color = Color.White,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    if (isCustomHost) {
                                        Text(
                                            text = hostSubtitle,
                                            fontFamily = PlusJakartaSansFontFamily,
                                            fontSize = 11.sp,
                                            color = LoginMutedText,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            },
                            trailingIcon = {
                                IconButton(
                                    onClick = { onDeleteSavedAccount(account) },
                                    modifier = Modifier
                                        .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                                        .testTag("login_remove_account_$index")
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Close,
                                        contentDescription = if (isBangla) "সংরক্ষিত আইডি মুছুন" else stringResource(R.string.login_remove_saved_account),
                                        tint = LoginMutedText,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            },
                            modifier = Modifier.testTag("login_saved_account_item_$index")
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            OutlinedTextField(
                value = password,
                onValueChange = {
                    password = it
                    onClearError()
                },
                label = {
                    Text(
                        if (isBangla) "পাসওয়ার্ড"
                        else stringResource(R.string.login_password_label)
                    )
                },
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Filled.Lock,
                        contentDescription = null
                    )
                },
                trailingIcon = {
                    IconButton(
                        onClick = { passwordVisible = !passwordVisible },
                        modifier = Modifier
                            .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                            .testTag("login_password_toggle")
                    ) {
                        Icon(
                            imageVector = if (passwordVisible) {
                                AppIcons.VisibilityOff
                            } else {
                                AppIcons.Visibility
                            },
                            contentDescription = if (isBangla) {
                                if (passwordVisible) "পাসওয়ার্ড লুকান" else "পাসওয়ার্ড দেখুন"
                            } else {
                                stringResource(
                                    if (passwordVisible) R.string.login_hide_password
                                    else R.string.login_show_password
                                )
                            }
                        )
                    }
                },
                visualTransformation = if (passwordVisible) {
                    VisualTransformation.None
                } else {
                    PasswordVisualTransformation()
                },
                singleLine = true,
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.Password,
                    imeAction = if (showServerField) ImeAction.Next else ImeAction.Done
                ),
                keyboardActions = KeyboardActions(
                    onDone = {
                        if (!isSigningIn && !showServerField) {
                            onSignIn(activeGatewayForLogin, email, password, rememberMe)
                        }
                    }
                ),
                shape = RoundedCornerShape(12.dp),
                colors = fieldColors,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("login_password_input")
            )

            Spacer(modifier = Modifier.height(10.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.Start
            ) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = if (showServerField || serverUrl.isNotBlank()) {
                        LoginCrimson.copy(alpha = 0.14f)
                    } else {
                        LoginFieldBg
                    },
                    border = BorderStroke(
                        1.dp,
                        if (showServerField || serverUrl.isNotBlank()) {
                            LoginCrimson.copy(alpha = 0.45f)
                        } else {
                            LoginBorderIdle.copy(alpha = 0.7f)
                        }
                    ),
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .sizeIn(minHeight = 48.dp)
                        .clickable {
                            serverDirty = true
                            showServerField = !showServerField
                            onClearError()
                        }
                        .testTag("login_toggle_server_button")
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
                    ) {
                        Icon(
                            imageVector = AppIcons.Public,
                            contentDescription = null,
                            tint = if (showServerField || serverUrl.isNotBlank()) LoginCrimson else LoginMutedText,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = if (isBangla) {
                                if (showServerField) "সার্ভার লিংক লুকান (ঐচ্ছিক)"
                                else "অন্য সার্ভার লিংক দিন (ঐচ্ছিক)"
                            } else {
                                if (showServerField) "Hide Server Link (Optional)"
                                else "Use Custom Server Link (Optional)"
                            },
                            fontFamily = PlusJakartaSansFontFamily,
                            fontWeight = FontWeight.Medium,
                            fontSize = 13.sp,
                            color = if (showServerField || serverUrl.isNotBlank()) Color.White else LoginMutedText
                        )
                    }
                }
            }

            AnimatedVisibility(
                visible = showServerField,
                enter = fadeIn() + expandVertically(),
                exit = fadeOut() + shrinkVertically()
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    if (recentCustomServers.isNotEmpty()) {
                        Spacer(modifier = Modifier.height(8.dp))
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            recentCustomServers.forEachIndexed { idx, url ->
                                val hostLabel = remember(url) {
                                    runCatching { Uri.parse(url).host ?: url }.getOrDefault(url)
                                }
                                val isSelected = serverUrl.trim().equals(url, ignoreCase = true)
                                Surface(
                                    shape = RoundedCornerShape(9.dp),
                                    color = if (isSelected) LoginCrimson.copy(alpha = 0.22f) else LoginFieldBg,
                                    border = BorderStroke(
                                        1.dp,
                                        if (isSelected) LoginCrimson.copy(alpha = 0.7f) else LoginBorderIdle.copy(alpha = 0.7f)
                                    ),
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .heightIn(min = 48.dp)
                                        .clip(RoundedCornerShape(9.dp))
                                        .clickable {
                                            serverDirty = true
                                            serverUrl = url
                                            onClearError()
                                        }
                                        .testTag("login_saved_server_chip_$idx")
                                ) {
                                    Box(
                                        contentAlignment = Alignment.Center,
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                                    ) {
                                        Text(
                                            text = hostLabel,
                                            fontFamily = PlusJakartaSansFontFamily,
                                            fontSize = 12.sp,
                                            fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
                                            color = if (isSelected) Color.White else LoginMutedText
                                        )
                                    }
                                }
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    OutlinedTextField(
                        value = serverUrl,
                        onValueChange = {
                            serverDirty = true
                            serverUrl = it
                            onClearError()
                        },
                        label = {
                            Text(
                                if (isBangla) "সার্ভার লিংক (যেকোনো সার্ভার)"
                                else "Server Link (Any Server URL)"
                            )
                        },
                        placeholder = {
                            Text(
                                text = if (isBangla) {
                                    "যেমন: track.example.com বা http://ip:port"
                                } else {
                                    stringResource(R.string.login_gateway_hint)
                                },
                                color = LoginMutedText.copy(alpha = 0.65f)
                            )
                        },
                        supportingText = {
                            Text(
                                text = if (isBangla) {
                                    "যেকোনো জিপিএস সার্ভারের ডোমেইন, আইপি বা /login লিংক দিন; খালি রাখলে ডিফল্ট সার্ভারে লগইন হবে"
                                } else {
                                    "Enter any GPS server domain, IP:port, or web link. Leave empty for default server."
                                },
                                fontFamily = PlusJakartaSansFontFamily,
                                fontSize = 11.5.sp,
                                color = LoginMutedText
                            )
                        },
                        leadingIcon = {
                            Icon(
                                imageVector = AppIcons.Public,
                                contentDescription = null
                            )
                        },
                        trailingIcon = if (serverUrl.isNotBlank()) {
                            {
                                IconButton(
                                    onClick = {
                                        serverDirty = true
                                        serverUrl = ""
                                        onClearError()
                                    },
                                    modifier = Modifier.sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Close,
                                        contentDescription = stringResource(R.string.close)
                                    )
                                }
                            }
                        } else null,
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Uri,
                            imeAction = ImeAction.Done
                        ),
                        keyboardActions = KeyboardActions(
                            onDone = {
                                if (!isSigningIn) {
                                    onSignIn(activeGatewayForLogin, email, password, rememberMe)
                                }
                            }
                        ),
                        shape = RoundedCornerShape(12.dp),
                        colors = fieldColors,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("login_gateway_input")
                    )

                    if (serverUrl.isNotBlank()) {
                        Spacer(modifier = Modifier.height(8.dp))
                        androidx.compose.material3.OutlinedButton(
                            onClick = { onOpenWebPortal(activeGatewayForLogin) },
                            enabled = !isSigningIn,
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, LoginCyan.copy(alpha = 0.6f)),
                            colors = ButtonDefaults.outlinedButtonColors(
                                containerColor = Color(0x4D0D232A),
                                contentColor = Color(0xFF99F6E4)
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("login_open_web_portal_button")
                        ) {
                            Icon(
                                imageVector = AppIcons.Public,
                                contentDescription = null,
                                modifier = Modifier.size(17.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = if (isBangla) {
                                    "এই সার্ভারের ওয়েব পোর্টালে লগইন করুন"
                                } else {
                                    "Open Server Web Portal"
                                },
                                fontFamily = PlusJakartaSansFontFamily,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 13.sp
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(6.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .sizeIn(minHeight = 48.dp)
                        .clickable {
                            rememberMeDirty = true
                            rememberMe = !rememberMe
                        }
                        .padding(end = 8.dp)
                ) {
                    Checkbox(
                        checked = rememberMe,
                        onCheckedChange = {
                            rememberMeDirty = true
                            rememberMe = it
                        },
                        colors = CheckboxDefaults.colors(
                            checkedColor = LoginCrimson,
                            uncheckedColor = LoginMutedText,
                            checkmarkColor = Color.White
                        ),
                        modifier = Modifier.testTag("login_remember_checkbox")
                    )
                    Text(
                        text = if (isBangla) "মনে রাখুন" else stringResource(R.string.login_remember_me),
                        fontFamily = PlusJakartaSansFontFamily,
                        fontSize = 14.sp,
                        color = Color.White
                    )
                }

                Text(
                    text = if (isBangla) "পাসওয়ার্ড ভুলে গেছেন?" else stringResource(R.string.login_forgot_password),
                    fontFamily = PlusJakartaSansFontFamily,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 14.sp,
                    color = LoginCrimson,
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .sizeIn(minHeight = 48.dp)
                        .clickable {
                            val base = PortalPreferencesRepository.normalizeUrl(activeGatewayForLogin)
                                ?: PRIMARY_PORTAL_URL
                            val remindUrl = "$base/password/remind"
                            val launchedExternal = runCatching {
                                context.startActivity(
                                    Intent(Intent.ACTION_VIEW, Uri.parse(remindUrl))
                                )
                                true
                            }.getOrDefault(false)
                            if (!launchedExternal) {
                                onOpenWebPortal(remindUrl)
                            }
                        }
                        .padding(horizontal = 8.dp, vertical = 12.dp)
                        .testTag("login_forgot_password")
                )
            }

            if (!loginError.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(12.dp))
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = LoginCrimson.copy(alpha = 0.16f),
                    border = BorderStroke(1.dp, LoginCrimson.copy(alpha = 0.5f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = loginError,
                            fontFamily = PlusJakartaSansFontFamily,
                            fontSize = 13.sp,
                            color = Color(0xFFFFB4B0)
                        )
                        if (!webPortalFallbackUrl.isNullOrBlank()) {
                            Button(
                                onClick = { onOpenWebPortal(webPortalFallbackUrl) },
                                shape = RoundedCornerShape(9.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = LoginCyan.copy(alpha = 0.2f),
                                    contentColor = Color(0xFFA7F3D0)
                                ),
                                border = BorderStroke(1.dp, LoginCyan.copy(alpha = 0.65f)),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .testTag("login_error_web_portal_button")
                            ) {
                                Icon(
                                    imageVector = AppIcons.Public,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = if (isBangla) {
                                        "ওয়েব পোর্টালে লগইন করুন"
                                    } else {
                                        "Open Web Portal Login"
                                    },
                                    fontFamily = PlusJakartaSansFontFamily,
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 13.sp
                                )
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(20.dp))

            Button(
                onClick = { onSignIn(activeGatewayForLogin, email, password, rememberMe) },
                enabled = !isSigningIn,
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = LoginCrimson,
                    contentColor = Color.White,
                    disabledContainerColor = LoginCrimson.copy(alpha = 0.6f),
                    disabledContentColor = Color.White
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(54.dp)
                    .testTag("login_sign_in_button")
            ) {
                if (isSigningIn) {
                    CircularProgressIndicator(
                        color = Color.White,
                        strokeWidth = 2.5.dp,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Text(
                        text = if (isBangla) "সাইন ইন হচ্ছে..." else stringResource(R.string.login_signing_in),
                        fontFamily = SpaceGroteskFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 15.sp,
                        letterSpacing = 1.sp
                    )
                } else {
                    Text(
                        text = if (isBangla) "সাইন ইন" else stringResource(R.string.login_sign_in),
                        fontFamily = SpaceGroteskFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 15.sp,
                        letterSpacing = 1.sp
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            androidx.compose.material3.OutlinedButton(
                onClick = { onStartDemo(activeGatewayForLogin) },
                enabled = !isSigningIn,
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.2.dp, Color(0xFF00E5C3).copy(alpha = 0.72f)),
                colors = ButtonDefaults.outlinedButtonColors(
                    containerColor = Color(0x660B1C22),
                    contentColor = Color(0xFFA7F3D0)
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .testTag("login_demo_button")
            ) {
                Icon(
                    imageVector = Icons.Filled.PlayArrow,
                    contentDescription = null,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = if (isBangla) "লাইভ ডেমো দেখুন (পাসওয়ার্ড ছাড়া)" else stringResource(R.string.login_demo_button),
                    fontFamily = SpaceGroteskFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 14.sp,
                    letterSpacing = 0.6.sp
                )
            }
                }
            }
        }
    }
}
