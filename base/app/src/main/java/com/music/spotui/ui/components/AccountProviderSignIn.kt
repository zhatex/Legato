package com.music.spotui.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import app.myspoti.api.account.AccountProviders
import app.myspoti.engine.R
import app.myspoti.ytmusic.Ytm
import app.myspoti.ytmusic.YtmCookies
import com.music.spotui.di.YtmRuntime
import com.music.spotui.ui.theme.AppAccent
import com.music.spotui.ui.theme.AppSans
import com.music.spotui.ui.theme.AppText
import kotlinx.coroutines.launch

/** The name of an account provider, as the service writes it (never translated), or "None". */
@Composable
fun accountProviderLabel(id: String): String = when (id) {
    AccountProviders.SPOTIFY -> "Spotify"
    AccountProviders.YTMUSIC -> "YouTube Music"
    AccountProviders.DEEZER -> "Deezer"
    else -> stringResource(R.string.settings_account_provider_none)
}

/**
 * YouTube Music's own sign-in (Google's web sign-in for YouTube), full screen, for the user to sign in
 * themself. It closes once the flow is back on YouTube Music; the session is then the page's.
 * Google refuses its embedded sign-in on many devices: the page is watched for that refusal (a popup
 * explains and offers the cookie way in), and "Use cookies" is always in the top bar for pasting the
 * Cookie header of a signed-in music.youtube.com session, verified with YouTube Music before it
 * replaces the current session. Shared by both looks' settings and setup.
 */
@Composable
fun YtmSignInDialog(onDismiss: () -> Unit) {
    var showCookies by remember { mutableStateOf(false) }
    var blocked by remember { mutableStateOf(false) }
    var checking by remember { mutableStateOf(false) }
    Dialog(
        onDismissRequest = { if (!checking) onDismiss() },
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false, dismissOnBackPress = !checking),
    ) {
        Column(
            Modifier.fillMaxSize().background(Color(0xFF121212))
                .statusBarsPadding().navigationBarsPadding().imePadding(),
        ) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onDismiss, enabled = !checking) {
                    Icon(Icons.Default.Close, contentDescription = stringResource(R.string.settings_sign_in_close), tint = Color.White)
                }
                Text(
                    stringResource(if (showCookies) R.string.ytm_cookie_title else R.string.settings_ytm_sign_in_title),
                    color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.Bold,
                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                TextButton(
                    onClick = { if (!checking) { blocked = false; showCookies = !showCookies } },
                    enabled = !checking,
                ) {
                    Text(
                        stringResource(if (showCookies) R.string.settings_ytm_back_to_sign_in else R.string.settings_ytm_use_cookies),
                        color = if (checking) Color.White.copy(alpha = 0.4f) else AppAccent,
                        fontFamily = AppSans, fontWeight = FontWeight.Bold, fontSize = 14.sp,
                    )
                }
            }
            if (showCookies) {
                YtmCookieForm(
                    checking = checking,
                    onChecking = { checking = it },
                    onCancel = { if (!checking) showCookies = false },
                    onConnected = onDismiss,
                    modifier = Modifier.fillMaxWidth().weight(1f),
                )
            } else {
                AndroidView(
                    modifier = Modifier.fillMaxWidth().weight(1f),
                    factory = { ctx ->
                        YtmRuntime.host.signInView(
                            ctx, Ytm.SIGN_IN_URL,
                            finished = Ytm::signInDone,
                            signedIn = Ytm::signedIn,
                            onBlocked = { blocked = true },
                        ) { ok ->
                            YtmRuntime.signInFinished(ok)
                            onDismiss()
                        }
                    },
                    onRelease = { it.destroy() },
                )
            }
        }
        if (blocked && !showCookies) {
            AlertDialog(
                onDismissRequest = { blocked = false },
                containerColor = Color(0xFF242424),
                title = { Text(stringResource(R.string.ytm_login_blocked_title), color = AppText, fontWeight = FontWeight.Bold) },
                text = {
                    Text(
                        stringResource(R.string.ytm_login_blocked_detail),
                        color = AppText.copy(alpha = 0.75f), fontFamily = AppSans, fontSize = 15.sp, lineHeight = 21.sp,
                    )
                },
                confirmButton = {
                    TextButton(onClick = { blocked = false; showCookies = true }) {
                        Text(stringResource(R.string.ytm_login_blocked_use_cookie), color = AppAccent, fontFamily = AppSans, fontWeight = FontWeight.Bold)
                    }
                },
                dismissButton = {
                    TextButton(onClick = { blocked = false }) {
                        Text(stringResource(R.string.ytm_login_blocked_not_now), color = AppText.copy(alpha = 0.65f), fontFamily = AppSans)
                    }
                },
            )
        }
    }
}

/** The cookie form inside [YtmSignInDialog]: paste a `Cookie` header, verify it with YouTube Music, connect. */
@Composable
private fun YtmCookieForm(
    checking: Boolean,
    onChecking: (Boolean) -> Unit,
    onCancel: () -> Unit,
    onConnected: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var input by remember { mutableStateOf("") }
    var invalid by remember { mutableStateOf(false) }
    var rejected by remember { mutableStateOf(false) }
    Box(modifier.verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 12.dp)) {
        Column(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(Color(0xFF242424))
                .border(1.dp, AppText.copy(alpha = 0.10f), RoundedCornerShape(24.dp)).padding(22.dp),
        ) {
            if (checking) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth().padding(top = 16.dp, bottom = 12.dp),
                ) {
                    CircularProgressIndicator(color = AppAccent, strokeWidth = 2.dp, modifier = Modifier.size(22.dp))
                    Text(
                        stringResource(R.string.ytm_cookie_checking), color = AppText, fontFamily = AppSans,
                        fontSize = 15.sp, modifier = Modifier.padding(start = 14.dp),
                    )
                }
                Text(
                    stringResource(R.string.ytm_cookie_checking_detail), color = AppText.copy(alpha = 0.55f),
                    fontFamily = AppSans, fontSize = 13.sp, lineHeight = 18.sp,
                )
            } else {
                Text(
                    stringResource(R.string.ytm_cookie_intro), color = AppText.copy(alpha = 0.78f),
                    fontFamily = AppSans, fontSize = 14.sp, lineHeight = 20.sp,
                )
                Text(
                    stringResource(R.string.ytm_cookie_steps), color = AppText.copy(alpha = 0.72f),
                    fontFamily = AppSans, fontSize = 13.sp, lineHeight = 19.sp, modifier = Modifier.padding(top = 12.dp),
                )
                Text(
                    stringResource(R.string.ytm_cookie_warning), color = Color(0xFFFFD38A),
                    fontFamily = AppSans, fontSize = 13.sp, lineHeight = 18.sp, modifier = Modifier.padding(top = 12.dp),
                )
                if (rejected) {
                    Text(
                        stringResource(R.string.ytm_cookie_rejected), color = Color(0xFFFFB4AB),
                        fontFamily = AppSans, fontSize = 13.sp, lineHeight = 18.sp, modifier = Modifier.padding(top = 12.dp),
                    )
                }
                OutlinedTextField(
                    value = input,
                    onValueChange = { input = it; invalid = false; rejected = false },
                    singleLine = false,
                    minLines = 3,
                    maxLines = 6,
                    label = { Text(stringResource(R.string.ytm_cookie_field)) },
                    placeholder = { Text(stringResource(R.string.ytm_cookie_placeholder)) },
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = AppText, unfocusedTextColor = AppText,
                        focusedBorderColor = AppAccent, cursorColor = AppAccent,
                    ),
                    modifier = Modifier.fillMaxWidth().padding(top = 16.dp),
                )
                if (invalid) {
                    Text(
                        stringResource(R.string.ytm_cookie_invalid), color = Color(0xFFFFB4AB),
                        fontFamily = AppSans, fontSize = 13.sp, lineHeight = 18.sp, modifier = Modifier.padding(top = 6.dp),
                    )
                }
                TextButton(
                    onClick = {
                        val text = runCatching {
                            val cm = context.getSystemService(android.content.ClipboardManager::class.java)
                            cm?.primaryClip?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.coerceToText(context)?.toString()?.trim()
                        }.getOrNull()
                        if (!text.isNullOrEmpty()) { input = text; invalid = false; rejected = false }
                    },
                    modifier = Modifier.padding(top = 2.dp),
                ) {
                    Text(
                        stringResource(R.string.ytm_cookie_paste), color = AppAccent, fontFamily = AppSans,
                        fontWeight = FontWeight.SemiBold, fontSize = 14.sp,
                    )
                }
                Spacer(Modifier.height(6.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End, verticalAlignment = Alignment.CenterVertically) {
                    TextButton(onClick = onCancel) {
                        Text(stringResource(R.string.ytm_cookie_cancel), color = AppText, fontFamily = AppSans)
                    }
                    TextButton(
                        onClick = {
                            if (YtmCookies.parse(input) == null) { invalid = true; return@TextButton }
                            invalid = false
                            rejected = false
                            onChecking(true)
                            scope.launch {
                                val ok = runCatching { YtmRuntime.importCookies(input) }.getOrDefault(false)
                                onChecking(false)
                                if (ok) {
                                    android.widget.Toast.makeText(
                                        context, context.getString(R.string.settings_ytm_connected), android.widget.Toast.LENGTH_SHORT,
                                    ).show()
                                    onConnected()
                                } else {
                                    rejected = true
                                }
                            }
                        },
                    ) {
                        Text(
                            stringResource(R.string.ytm_cookie_use), color = AppAccent, fontFamily = AppSans,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                }
            }
        }
    }
}
