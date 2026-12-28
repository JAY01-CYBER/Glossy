package com.jay.glossy.shared.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.Typography
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.jay.glossy.shared.SharedPlatform
import glossy.shared.generated.resources.Res
import glossy.shared.generated.resources.glossy_app_name
import com.jay.glossy.ui.component.SeaGlassPanel
import com.jay.glossy.ui.theme.GlossyColors
import com.jay.glossy.ui.theme.GlossyPalette
import com.jay.glossy.ui.theme.LocalGlossyColors
import com.jay.glossy.ui.theme.glossyDarkColorScheme
import com.jay.glossy.ui.theme.glossTypography
import org.jetbrains.compose.resources.stringResource

@Composable
fun GlossyApp() {
    val colors = GlossyColors.Figma
    CompositionLocalProvider(LocalGlossyColors provides colors) {
        MaterialTheme(
            colorScheme = glossyDarkColorScheme(colors),
            typography = glossTypography(Typography()),
        ) {
            Surface(
                modifier = Modifier.fillMaxSize(),
                color = GlossyPalette.Page,
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(GlossyPalette.Page),
                    contentAlignment = Alignment.Center,
                ) {
                    SeaGlassPanel(
                        modifier = Modifier.padding(24.dp),
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 28.dp, vertical = 22.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Text(
                                text = stringResource(Res.string.glossy_app_name),
                                style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.SemiBold),
                                color = GlossyPalette.TextPrimary,
                            )
                            Text(
                                text = SharedPlatform.name,
                                style = MaterialTheme.typography.labelMedium,
                                color = GlossyPalette.TextSecondary,
                            )
                        }
                    }
                }
            }
        }
    }
}
