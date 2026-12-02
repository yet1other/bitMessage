package com.yet1other.bit.ui.screens.onboarding

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.arkivanov.decompose.extensions.compose.subscribeAsState
import com.yet1other.bit.feature.onboarding.OnboardingComponent
import com.yet1other.bit.feature.onboarding.OnboardingComponent.Step
import com.yet1other.bit.feature.onboarding.PreviewOnboardingComponent
import com.yet1other.bit.resources.AppTheme
import com.yet1other.bit.resources.Res
import com.yet1other.bit.resources.*
import com.yet1other.bit.ui.common.FingerprintBlock
import com.yet1other.bit.ui.common.IdentityAvatar
import com.yet1other.bit.ui.common.QrTile
import com.yet1other.bit.ui.common.isApplePlatform
import org.jetbrains.compose.resources.DrawableResource
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource

/** C1 onboarding, as drawn in the design canvas (Onboarding.dc.html). */
@Composable
fun OnboardingContent(component: OnboardingComponent, modifier: Modifier = Modifier) {
    val model by component.model.subscribeAsState()

    Surface(modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().systemBarsPadding().imePadding()) {
            Row(
                modifier = Modifier.fillMaxWidth().height(64.dp).padding(start = 4.dp, end = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (model.canGoBack) {
                    FilledTonalIconButton(onClick = component::onBackClicked) {
                        Icon(painterResource(Res.drawable.ic_arrow_back), stringResource(Res.string.action_back))
                    }
                }
                Spacer(Modifier.weight(1f))
                Text(
                    stringResource(Res.string.ob_step, model.stepNumber),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Column(
                modifier = Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 32.dp, vertical = 16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                when (model.step) {
                    Step.Welcome -> Hero(Res.drawable.ic_radar, Res.string.ob_welcome_title, Res.string.ob_welcome_body)
                    Step.HowItWorks -> HowItWorks()
                    Step.Permissions -> Permissions()
                    Step.BluetoothRefused -> Hero(
                        Res.drawable.ic_bluetooth_disabled,
                        Res.string.ob_refused_title,
                        if (isApplePlatform) Res.string.ob_refused_ios else Res.string.ob_refused_android,
                        error = true,
                    )
                    Step.LocationOff -> Hero(Res.drawable.ic_location_off, Res.string.ob_location_title, Res.string.ob_location_body, error = true)
                    Step.Identity -> Identity(model, component)
                    Step.MyQrCode -> MyQrCode(model)
                }
            }
            Column(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 32.dp, vertical = 16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (model.step == Step.Identity) {
                    OutlinedButton(onClick = component::onSecondaryClicked, modifier = Modifier.fillMaxWidth(), enabled = !model.busy) {
                        Icon(painterResource(Res.drawable.ic_qr_code), null, Modifier.size(18.dp))
                        Spacer(Modifier.size(8.dp))
                        Text(stringResource(Res.string.action_show_qr))
                    }
                }
                Button(onClick = component::onPrimaryClicked, modifier = Modifier.fillMaxWidth(), enabled = !model.busy) {
                    if (model.busy) {
                        CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                    } else {
                        Text(stringResource(primaryLabel(model.step)))
                    }
                }
            }
        }
    }
}

private fun primaryLabel(step: Step): StringResource = when (step) {
    Step.Welcome, Step.HowItWorks -> Res.string.action_continue
    Step.Permissions -> Res.string.action_allow
    Step.BluetoothRefused -> if (isApplePlatform) Res.string.action_open_settings_ios else Res.string.action_open_settings_android
    Step.LocationOff -> Res.string.action_open_location
    Step.Identity, Step.MyQrCode -> Res.string.action_start
}

@Composable
private fun Hero(icon: DrawableResource, title: StringResource, body: StringResource?, error: Boolean = false) {
    val colors = MaterialTheme.colorScheme
    Surface(
        modifier = Modifier.size(64.dp),
        shape = CircleShape,
        color = if (error) colors.errorContainer else colors.primaryContainer,
        contentColor = if (error) colors.onErrorContainer else colors.onPrimaryContainer,
    ) {
        Box(contentAlignment = Alignment.Center) { Icon(painterResource(icon), null, Modifier.size(32.dp)) }
    }
    Text(stringResource(title), style = MaterialTheme.typography.headlineMedium)
    if (body != null) {
        Text(stringResource(body), style = MaterialTheme.typography.bodyLarge, color = colors.onSurfaceVariant)
    }
}

@Composable
private fun HowItWorks() {
    Hero(Res.drawable.ic_route, Res.string.ob_how_title, Res.string.ob_how_body)
    Column(Modifier.padding(top = 8.dp), verticalArrangement = Arrangement.spacedBy(20.dp)) {
        HowRow(Res.drawable.ic_route, Res.string.ob_how_hops)
        HowRow(Res.drawable.ic_outbox, Res.string.ob_how_outbox)
        HowRow(Res.drawable.ic_info, if (isApplePlatform) Res.string.ob_how_ios else Res.string.ob_how_android)
    }
}

@Composable
private fun HowRow(icon: DrawableResource, text: StringResource) {
    Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        Icon(painterResource(icon), null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(stringResource(text), style = MaterialTheme.typography.bodyLarge)
    }
}

/** M2 asks only for Bluetooth: Wi-Fi (fast transfer, M10) and notifications (M8) come with their features. */
@Composable
private fun Permissions() {
    Hero(Res.drawable.ic_bluetooth, Res.string.ob_perm_title, Res.string.ob_perm_body)
    Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        Surface(Modifier.size(40.dp), shape = CircleShape, color = MaterialTheme.colorScheme.surfaceContainerHighest) {
            Box(contentAlignment = Alignment.Center) {
                Icon(painterResource(Res.drawable.ic_bluetooth), null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                stringResource(if (isApplePlatform) Res.string.ob_perm_bt_ios else Res.string.ob_perm_bt_android) +
                    " · " + stringResource(Res.string.ob_perm_required),
                style = MaterialTheme.typography.titleMedium,
            )
            Text(stringResource(Res.string.ob_perm_bt_why), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
    if (!isApplePlatform) {
        Text(stringResource(Res.string.ob_perm_note_android), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun Identity(model: OnboardingComponent.Model, component: OnboardingComponent) {
    Text(stringResource(Res.string.ob_identity_title), style = MaterialTheme.typography.headlineMedium)
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        IdentityAvatar(model.initial, model.colorIndex, size = 72.dp)
        Text(stringResource(Res.string.ob_identity_color), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
    TextField(
        value = model.nickname,
        onValueChange = component::onNicknameChanged,
        label = { Text(stringResource(Res.string.ob_nickname)) },
        isError = model.nicknameError,
        singleLine = true,
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
        supportingText = {
            Text(stringResource(if (model.nicknameError) Res.string.ob_nickname_error else Res.string.ob_nickname_help))
        },
        modifier = Modifier.fillMaxWidth(),
    )
    OutlinedCard {
        Row(Modifier.padding(16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Icon(painterResource(Res.drawable.ic_info), null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(stringResource(Res.string.ob_no_recovery), style = MaterialTheme.typography.bodyMedium)
        }
    }
}

@Composable
private fun ColumnScope.MyQrCode(model: OnboardingComponent.Model) {
    Text(stringResource(Res.string.ob_qr_title), style = MaterialTheme.typography.headlineMedium)
    Text(stringResource(Res.string.ob_qr_body), style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
    QrTile(model.qrText, stringResource(Res.string.ob_qr_label), Modifier.align(Alignment.CenterHorizontally))
    FingerprintBlock(stringResource(Res.string.fingerprint), model.fingerprint, Modifier.fillMaxWidth())
    Text(
        stringResource(Res.string.ob_qr_later),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.align(Alignment.CenterHorizontally),
    )
}

@Preview
@Composable
private fun OnboardingWelcomePreview() {
    AppTheme { OnboardingContent(PreviewOnboardingComponent()) }
}

@Preview
@Composable
private fun OnboardingIdentityPreview() {
    AppTheme { OnboardingContent(PreviewOnboardingComponent(Step.Identity)) }
}
