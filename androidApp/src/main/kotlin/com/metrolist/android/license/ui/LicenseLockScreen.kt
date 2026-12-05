/**
 * MetroSpot Project (C) 2026
 * Licensed under GPL-3.0 | See git history for contributors
 */

package com.metrolist.android.license.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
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
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.metrolist.android.license.LicenseCrypto
import com.metrolist.android.license.LicenseManager
import com.metrolist.android.license.LicenseValidationResult
import com.metrolist.shared.ui.icons.MetrolistIcons
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

private val BgDark = Color(0xFF000000)
private val SurfaceDark = Color(0xFF121212)
private val BorderDark = Color(0xFF282828)
private val SpotifyGreen = Color(0xFF1ED760)
private val TextWhite = Color(0xFFFFFFFF)
private val TextGray = Color(0xFFA7A7A7)
private val ErrorRed = Color(0xFFFF5252)

@Composable
fun LicenseLockScreen(
    licenseManager: LicenseManager,
    statusMessage: String? = null,
    onUnlocked: () -> Unit,
) {
    val context = LocalContext.current
    val clipboard =
        remember(context) {
            context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        }
    val androidId = remember { licenseManager.getAndroidId() }

    var codeInput by remember { mutableStateOf("") }
    var errorMessage by remember(statusMessage) { mutableStateOf(statusMessage) }
    var isChecking by remember { mutableStateOf(false) }

    val attemptUnlock: () -> Unit = {
        if (codeInput.isBlank()) {
            errorMessage = "Por favor ingresa un código de activación"
        } else {
            isChecking = true
            errorMessage = null

            val result = licenseManager.activate(codeInput)
            isChecking = false

            when (result) {
                is LicenseValidationResult.Valid -> {
                    val expDate =
                        Instant
                            .ofEpochMilli(result.expiresAtEpochMs)
                            .atZone(ZoneId.systemDefault())
                            .format(DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm", Locale.getDefault()))
                    Toast
                        .makeText(
                            context,
                            "¡Activado! Plan ${result.plan.displayName} (vence: $expDate)",
                            Toast.LENGTH_LONG,
                        ).show()
                    onUnlocked()
                }

                is LicenseValidationResult.Invalid -> {
                    errorMessage = result.message
                }
            }
        }
    }

    Box(
        modifier =
            Modifier
                .fillMaxSize()
                .background(BgDark)
                .systemBarsPadding()
                .imePadding()
                .padding(24.dp),
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
            modifier =
                Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState()),
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier =
                    Modifier
                        .size(80.dp)
                        .clip(CircleShape)
                        .background(SurfaceDark)
                        .border(2.dp, SpotifyGreen, CircleShape),
            ) {
                Icon(
                    imageVector = MetrolistIcons.Rounded.Lock,
                    contentDescription = null,
                    tint = SpotifyGreen,
                    modifier = Modifier.size(38.dp),
                )
            }

            Spacer(modifier = Modifier.height(20.dp))

            Text(
                text = "MetroSpot Premium",
                fontSize = 24.sp,
                fontWeight = FontWeight.Bold,
                color = TextWhite,
                textAlign = TextAlign.Center,
            )

            Spacer(modifier = Modifier.height(8.dp))

            Text(
                text = "Esta versión requiere un código de activación temporal para su uso.",
                fontSize = 14.sp,
                color = TextGray,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(horizontal = 16.dp),
            )

            Spacer(modifier = Modifier.height(24.dp))

            Column(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(SurfaceDark)
                        .border(1.dp, BorderDark, RoundedCornerShape(16.dp))
                        .padding(14.dp),
            ) {
                Text(
                    text = "ID DE TU DISPOSITIVO",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = SpotifyGreen,
                    letterSpacing = 1.sp,
                )

                Spacer(modifier = Modifier.height(6.dp))

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = androidId,
                        fontSize = 13.sp,
                        fontFamily = FontFamily.Monospace,
                        color = TextWhite,
                        fontWeight = FontWeight.Medium,
                    )

                    IconButton(
                        onClick = {
                            clipboard?.setPrimaryClip(ClipData.newPlainText("Android ID", androidId))
                            Toast.makeText(context, "ID copiado al portapapeles", Toast.LENGTH_SHORT).show()
                        },
                        modifier = Modifier.size(32.dp),
                    ) {
                        Icon(
                            imageVector = MetrolistIcons.Outlined.ContentCopy,
                            contentDescription = "Copiar ID",
                            tint = SpotifyGreen,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(20.dp))

            OutlinedTextField(
                value = codeInput,
                onValueChange = { raw ->
                    val clean = LicenseCrypto.cleanInput(raw).take(LicenseCrypto.CODE_LENGTH)
                    codeInput = clean.chunked(5).joinToString("-")
                    errorMessage = null
                },
                label = { Text("Código de activación (MS1...)") },
                placeholder = { Text("MS1XX-XXXXX-XXXXX...") },
                singleLine = true,
                keyboardOptions =
                    KeyboardOptions(
                        capitalization = KeyboardCapitalization.Characters,
                        autoCorrectEnabled = false,
                        imeAction = ImeAction.Done,
                    ),
                keyboardActions =
                    KeyboardActions(
                        onDone = { if (!isChecking) attemptUnlock() },
                    ),
                trailingIcon = {
                    IconButton(
                        onClick = {
                            val clipText = clipboard?.primaryClip?.getItemAt(0)?.coerceToText(context)?.toString()
                            if (!clipText.isNullOrBlank()) {
                                val clean = LicenseCrypto.cleanInput(clipText).take(LicenseCrypto.CODE_LENGTH)
                                if (clean.isNotEmpty()) {
                                    codeInput = clean.chunked(5).joinToString("-")
                                    errorMessage = null
                                }
                            }
                        },
                    ) {
                        Icon(
                            imageVector = MetrolistIcons.Outlined.ContentCopy,
                            contentDescription = "Pegar",
                            tint = SpotifyGreen,
                        )
                    }
                },
                colors =
                    OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = SpotifyGreen,
                        unfocusedBorderColor = BorderDark,
                        focusedTextColor = TextWhite,
                        unfocusedTextColor = TextWhite,
                        cursorColor = SpotifyGreen,
                        focusedLabelColor = SpotifyGreen,
                        unfocusedLabelColor = TextGray,
                    ),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth(),
            )

            AnimatedVisibility(visible = errorMessage != null) {
                Box(
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .padding(top = 12.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(Color(0xFF331010))
                            .border(1.dp, Color(0xFF6B2222), RoundedCornerShape(12.dp))
                            .padding(12.dp),
                ) {
                    Text(
                        text = errorMessage ?: "",
                        color = ErrorRed,
                        fontSize = 13.sp,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }

            Spacer(modifier = Modifier.height(24.dp))

            Button(
                onClick = attemptUnlock,
                enabled = !isChecking,
                colors =
                    ButtonDefaults.buttonColors(
                        containerColor = SpotifyGreen,
                        contentColor = Color.Black,
                    ),
                shape = RoundedCornerShape(14.dp),
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .height(50.dp),
            ) {
                if (isChecking) {
                    CircularProgressIndicator(
                        color = Color.Black,
                        strokeWidth = 2.dp,
                        modifier = Modifier.size(20.dp),
                    )
                } else {
                    Icon(
                        imageVector = MetrolistIcons.Rounded.LockOpen,
                        contentDescription = null,
                        tint = Color.Black,
                        modifier = Modifier.size(20.dp),
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "Desbloquear Premium",
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                    )
                }
            }
        }
    }
}
