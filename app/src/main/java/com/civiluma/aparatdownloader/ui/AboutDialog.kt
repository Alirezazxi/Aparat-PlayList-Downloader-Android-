package com.civiluma.aparatdownloader.ui

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.civiluma.aparatdownloader.R
import com.civiluma.aparatdownloader.ui.theme.LocalSoftwareMePalette

@Composable
fun AboutDialog(onDismiss: () -> Unit) {
    val palette = LocalSoftwareMePalette.current
    val context = LocalContext.current

    fun openUrl(url: String) {
        runCatching {
            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
        }
    }

    Dialog(onDismissRequest = onDismiss) {
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = palette.card,
                border = BorderStroke(1.dp, palette.accent),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Image(
                            painter = painterResource(id = R.drawable.ic_app_logo),
                            contentDescription = "App Logo",
                            modifier = Modifier.size(44.dp)
                        )
                        Column {
                            Text(
                                text = "Aparat PlayList Downloader",
                                fontFamily = FontFamily.Serif,
                                fontWeight = FontWeight.Bold,
                                fontSize = 17.sp,
                                color = palette.textPrimary
                            )
                            Text(
                                text = "Universal Android Edition (v1.0.0)",
                                fontFamily = FontFamily.Serif,
                                fontSize = 12.sp,
                                color = palette.textMuted
                            )
                        }
                    }

                    HorizontalDivider(color = palette.border)

                    Text(
                        text = "Resumable public Aparat video and sequential playlist downloader with HTTP Range verification, integrity checks, and custom destination folder support.",
                        fontFamily = FontFamily.Serif,
                        fontSize = 13.sp,
                        color = palette.textPrimary,
                        lineHeight = 19.sp
                    )

                    Text(
                        text = "Designer: Alireza Abbaszadeh",
                        fontFamily = FontFamily.Serif,
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.sp,
                        color = palette.textPrimary
                    )

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.clickable { openUrl("https://t.me/CivilUMA") }
                    ) {
                        Image(
                            painter = painterResource(id = R.drawable.ic_telegram),
                            contentDescription = "Telegram",
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = "Telegram Group: @CivilUMA",
                            fontFamily = FontFamily.Serif,
                            fontSize = 13.sp,
                            color = palette.accentDark,
                            textDecoration = TextDecoration.Underline
                        )
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.clickable { openUrl("https://t.me/Alirezazxi") }
                    ) {
                        Image(
                            painter = painterResource(id = R.drawable.ic_telegram),
                            contentDescription = "Telegram",
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = "Personal Telegram: @Alirezazxi",
                            fontFamily = FontFamily.Serif,
                            fontSize = 13.sp,
                            color = palette.accentDark,
                            textDecoration = TextDecoration.Underline
                        )
                    }

                    Text(
                        text = "GitHub: github.com/Alirezazxi",
                        fontFamily = FontFamily.Serif,
                        fontSize = 13.sp,
                        color = palette.accentDark,
                        textDecoration = TextDecoration.Underline,
                        modifier = Modifier.clickable { openUrl("https://github.com/Alirezazxi") }
                    )

                    Spacer(modifier = Modifier.height(6.dp))

                    Button(
                        onClick = onDismiss,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = palette.primaryBtnBg,
                            contentColor = palette.primaryBtnText
                        ),
                        modifier = Modifier.align(Alignment.End)
                    ) {
                        Text(
                            text = "Close",
                            fontFamily = FontFamily.Serif,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }
    }
}
