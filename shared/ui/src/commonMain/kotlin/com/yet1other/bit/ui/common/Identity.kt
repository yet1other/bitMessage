package com.yet1other.bit.ui.common

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.yet1other.bit.resources.IdentityColors
import com.yet1other.bit.resources.LocalDarkTheme
import io.github.alexzhirkevich.qrose.rememberQrCodePainter

/** The identity circle: initial on the identity colour (fingerprint[0] mod 8), neutral before the key exists. */
@Composable
internal fun IdentityAvatar(initial: String, colorIndex: Int?, size: Dp, modifier: Modifier = Modifier) {
    val colors = colorIndex?.let { IdentityColors.of(it, LocalDarkTheme.current) }
    Surface(
        modifier = modifier.size(size).clearAndSetSemantics { },
        shape = CircleShape,
        color = colors?.container ?: MaterialTheme.colorScheme.surfaceContainerHighest,
        contentColor = colors?.onContainer ?: MaterialTheme.colorScheme.onSurfaceVariant,
    ) {
        Box(contentAlignment = Alignment.Center) {
            Text(initial, style = if (size >= 64.dp) MaterialTheme.typography.headlineMedium else MaterialTheme.typography.titleMedium)
        }
    }
}

/** QR of [text] on a light tile (dark modules on light ground in both themes, so cameras read it). */
@Composable
internal fun QrTile(text: String, description: String, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .size(248.dp)
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(16.dp))
            .background(Color.White, RoundedCornerShape(16.dp))
            .padding(16.dp),
        contentAlignment = Alignment.Center,
    ) {
        if (text.isNotEmpty()) Image(rememberQrCodePainter(text), contentDescription = description, modifier = Modifier.size(216.dp))
    }
}

/** "Fingerprint" and its 8 groups in mono. */
@Composable
internal fun FingerprintBlock(label: String, fingerprint: String, modifier: Modifier = Modifier) {
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(
            fingerprint,
            style = MaterialTheme.typography.titleMedium.copy(fontFamily = FontFamily.Monospace),
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(horizontal = 24.dp),
        )
    }
}
