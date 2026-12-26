package com.music.spotui.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.Popup
import app.myspoti.engine.R
import app.myspoti.host.android.Logbook
import app.myspoti.host.android.LoginFailure
import app.myspoti.host.android.MyspotiRuntime
import com.music.spotui.ui.screens.shareDiagnosticReport
import com.music.spotui.ui.theme.AppAccent
import com.music.spotui.ui.theme.AppSans
import com.music.spotui.ui.theme.AppText

/**
 * A failed sign-in had no way to a diagnostic report: the export lives in the settings, which
 * only a signed-in app reaches (the reported "Oops! Something went wrong" and e-mail loops came
 * with no log at all). What the page shows is noted first, then the usual share sheet.
 */
fun sendLoginReport(context: android.content.Context) {
    MyspotiRuntime.host.noteLoginPage {
        val file = runCatching { Logbook.export(context) }.getOrNull()
        if (file != null) shareDiagnosticReport(context, file)
        else android.widget.Toast.makeText(context, context.getString(R.string.diagnostic_export_failed), android.widget.Toast.LENGTH_SHORT).show()
    }
}

/**
 * "Help" over Spotify's sign-in page. The page is a WebView above the app's screens, so this is a
 * popup (a window of its own, above it), small, in the top corner Spotify's page leaves empty, and
 * not focusable: the keyboard and the form keep working under it.
 */
@Composable
fun LoginHelpButton(onUseCookie: () -> Unit = {}) {
    var open by remember { mutableStateOf(false) }
    val top = WindowInsets.statusBars.getTop(LocalDensity.current)
    val gap = with(LocalDensity.current) { 12.dp.roundToPx() }
    Popup(alignment = Alignment.TopEnd, offset = IntOffset(-gap, top + gap)) {
        Text(
            stringResource(R.string.login_help_button),
            color = AppText, fontFamily = AppSans, fontWeight = FontWeight.Bold, fontSize = 13.sp,
            modifier = Modifier.clip(RoundedCornerShape(50)).background(Color(0xCC2A2A2A))
                .clickable { open = true }.padding(horizontal = 14.dp, vertical = 7.dp),
        )
    }
    if (open) LoginHelpDialog(onClose = { open = false }, onUseCookie = onUseCookie)
}

@Composable
fun LoginHelpDialog(onClose: () -> Unit, onUseCookie: () -> Unit = {}) {
    val ctx = LocalContext.current
    AlertDialog(
        onDismissRequest = onClose,
        containerColor = Color(0xFF242424),
        title = { Text(stringResource(R.string.login_help_title), color = AppText) },
        text = {
            Column {
                Text(stringResource(R.string.login_help_detail), color = AppText.copy(alpha = 0.7f))
                TextButton(onClick = { onClose(); sendLoginReport(ctx) }) {
                    Text(stringResource(R.string.login_help_send), color = AppAccent, fontWeight = FontWeight.SemiBold)
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onClose(); onUseCookie() }) {
                Text(stringResource(R.string.login_help_cookie), color = AppAccent, fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            // A half-finished flow is what Spotify answers "Oops! Something went wrong" to: from nothing.
            TextButton(onClick = {
                onClose()
                MyspotiRuntime.host.clearLoginFailure()
                MyspotiRuntime.host.retryLogin()
            }) {
                Text(stringResource(R.string.login_help_restart), color = AppText)
            }
        },
    )
}

/**
 * The popup shown when a Spotify sign-in fails: says what happened, that the user can retry, or
 * sign in with an `sp_dc` cookie copied from a browser where they are already signed in.
 */
@Composable
fun LoginFailureDialog(
    reason: LoginFailure,
    onUseCookie: () -> Unit,
    onRetry: () -> Unit,
    onDismiss: () -> Unit,
) {
    val title = when (reason) {
        LoginFailure.COOKIE_REJECTED -> stringResource(R.string.login_failure_cookie_rejected_title)
        LoginFailure.COOKIE_UNVERIFIED -> stringResource(R.string.login_failure_cookie_unverified_title)
        LoginFailure.GOOGLE_BLOCKED -> stringResource(R.string.login_failure_google_title)
        else -> stringResource(R.string.login_failure_title)
    }
    val detail = when (reason) {
        LoginFailure.PAGE -> stringResource(R.string.login_failure_page_detail)
        LoginFailure.NOT_SIGNED_IN -> stringResource(R.string.login_failure_not_signed_in_detail)
        LoginFailure.SPOTIFY_ERROR -> stringResource(R.string.login_failure_spotify_detail)
        LoginFailure.GOOGLE_BLOCKED -> stringResource(R.string.login_failure_google_detail)
        LoginFailure.COOKIE_REJECTED -> stringResource(R.string.login_failure_cookie_rejected_detail)
        LoginFailure.COOKIE_UNVERIFIED -> stringResource(R.string.login_failure_cookie_unverified_detail)
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Color(0xFF242424),
        title = { Text(title, color = AppText, fontWeight = FontWeight.Bold) },
        text = {
            Column {
                Text(detail, color = AppText.copy(alpha = 0.75f), fontSize = 15.sp, lineHeight = 21.sp)
                Text(
                    stringResource(R.string.login_failure_cookie_hint),
                    color = AppText.copy(alpha = 0.62f), fontSize = 13.sp, lineHeight = 18.sp,
                    modifier = Modifier.padding(top = 12.dp),
                )
            }
        },
        confirmButton = {
            TextButton(onClick = onUseCookie) {
                Text(stringResource(R.string.login_cookie_button), color = AppAccent, fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            Row {
                TextButton(onClick = onRetry) { Text(stringResource(R.string.login_try_again), color = AppText) }
                TextButton(onClick = onDismiss) { Text(stringResource(R.string.login_not_now), color = AppText.copy(alpha = 0.65f)) }
            }
        },
    )
}

/**
 * The cookie sign-in dialog and validator: paste an `sp_dc` cookie copied from a desktop browser,
 * see how to find it, and watch while Spotify confirms or rejects it. The cookie is installed as a
 * session cookie by the host until the real session is confirmed, then kept for a year; rejected
 * candidates are rolled back before this dialog reopens with the error.
 */
@Composable
fun CookieLoginDialog(
    checking: Boolean,
    notice: LoginFailure?,
    onDismiss: () -> Unit,
    onSubmit: (String) -> Boolean,
) {
    val context = LocalContext.current
    var input by remember { mutableStateOf("") }
    var invalid by remember { mutableStateOf(false) }
    val noticeText = when (notice) {
        LoginFailure.COOKIE_REJECTED -> stringResource(R.string.login_cookie_notice_rejected)
        LoginFailure.COOKIE_UNVERIFIED -> stringResource(R.string.login_cookie_notice_unverified)
        else -> null
    }
    Dialog(
        onDismissRequest = { if (!checking) onDismiss() },
        properties = DialogProperties(dismissOnBackPress = !checking, dismissOnClickOutside = false, usePlatformDefaultWidth = false),
    ) {
        Box(Modifier.fillMaxWidth().imePadding().padding(horizontal = 20.dp, vertical = 24.dp)) {
            Column(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(Color(0xFF242424))
                    .border(1.dp, AppText.copy(alpha = 0.10f), RoundedCornerShape(24.dp))
                    .verticalScroll(rememberScrollState()).padding(22.dp),
            ) {
                Text(stringResource(R.string.login_cookie_title), color = AppText, fontFamily = AppSans,
                    fontWeight = FontWeight.Bold, fontSize = 21.sp)
                noticeText?.let {
                    Text(it, color = Color(0xFFFFB4AB), fontFamily = AppSans, fontSize = 14.sp, lineHeight = 20.sp,
                        modifier = Modifier.padding(top = 10.dp))
                }
                if (checking) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth().padding(top = 28.dp, bottom = 12.dp),
                    ) {
                        CircularProgressIndicator(color = AppAccent, strokeWidth = 2.dp, modifier = Modifier.size(22.dp))
                        Text(stringResource(R.string.login_cookie_checking), color = AppText, fontFamily = AppSans,
                            fontSize = 15.sp, modifier = Modifier.padding(start = 14.dp))
                    }
                    Text(stringResource(R.string.login_cookie_checking_detail), color = AppText.copy(alpha = 0.55f),
                        fontFamily = AppSans, fontSize = 13.sp, lineHeight = 18.sp)
                } else {
                    Text(stringResource(R.string.login_cookie_intro), color = AppText.copy(alpha = 0.78f),
                        fontFamily = AppSans, fontSize = 14.sp, lineHeight = 20.sp, modifier = Modifier.padding(top = 10.dp))
                    Text(stringResource(R.string.login_cookie_steps), color = AppText.copy(alpha = 0.72f),
                        fontFamily = AppSans, fontSize = 13.sp, lineHeight = 19.sp, modifier = Modifier.padding(top = 12.dp))
                    Text(stringResource(R.string.login_cookie_warning), color = Color(0xFFFFD38A),
                        fontFamily = AppSans, fontSize = 13.sp, lineHeight = 18.sp, modifier = Modifier.padding(top = 12.dp))
                    OutlinedTextField(
                        value = input,
                        onValueChange = { input = it; invalid = false },
                        singleLine = true,
                        label = { Text(stringResource(R.string.login_cookie_field)) },
                        placeholder = { Text(stringResource(R.string.login_cookie_placeholder)) },
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedTextColor = AppText, unfocusedTextColor = AppText,
                            focusedBorderColor = AppAccent, cursorColor = AppAccent,
                        ),
                        modifier = Modifier.fillMaxWidth().padding(top = 16.dp),
                    )
                    if (invalid) {
                        Text(stringResource(R.string.login_cookie_invalid), color = Color(0xFFFFB4AB),
                            fontFamily = AppSans, fontSize = 13.sp, modifier = Modifier.padding(top = 6.dp))
                    }
                    TextButton(
                        onClick = {
                            val text = runCatching {
                                val cm = context.getSystemService(android.content.ClipboardManager::class.java)
                                cm?.primaryClip?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.coerceToText(context)?.toString()?.trim()
                            }.getOrNull()
                            if (!text.isNullOrEmpty()) { input = text; invalid = false }
                        },
                        modifier = Modifier.padding(top = 2.dp),
                    ) {
                        Text(stringResource(R.string.login_cookie_paste), color = AppAccent, fontFamily = AppSans,
                            fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                    }
                    Spacer(Modifier.height(6.dp))
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End, verticalAlignment = Alignment.CenterVertically) {
                        TextButton(onClick = onDismiss) {
                            Text(stringResource(R.string.login_cookie_cancel), color = AppText, fontFamily = AppSans)
                        }
                        TextButton(onClick = { if (!onSubmit(input)) invalid = true }) {
                            Text(stringResource(R.string.login_cookie_use), color = AppAccent, fontFamily = AppSans,
                                fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    }
}

/** Under a wait that lasts (the loading screen after the sign-in), the same way to a report. */
@Composable
fun LoginReportLink(modifier: Modifier = Modifier) {
    val ctx = LocalContext.current
    Text(
        stringResource(R.string.login_help_slow),
        color = AppText.copy(alpha = 0.6f), fontFamily = AppSans, fontSize = 14.sp,
        modifier = modifier.clip(RoundedCornerShape(50)).clickable { sendLoginReport(ctx) }.padding(horizontal = 14.dp, vertical = 10.dp),
    )
}
