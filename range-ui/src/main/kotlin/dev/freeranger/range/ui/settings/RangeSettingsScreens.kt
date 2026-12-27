package dev.freeranger.range.ui.settings

import androidx.annotation.DrawableRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.freeranger.range.ui.R
import dev.freeranger.range.ui.components.RangeBarTitle
import dev.freeranger.range.ui.components.RangeCard
import dev.freeranger.range.ui.components.RangeCardDivider
import dev.freeranger.range.ui.components.RangePropertyRow
import dev.freeranger.range.ui.components.RangeSectionHeader
import dev.freeranger.range.ui.components.RangeTopBar
import dev.freeranger.range.ui.icons.RangeIcons
import dev.freeranger.range.ui.theme.RangeSpace
import dev.freeranger.range.ui.update.RangeUpdatesUi
import dev.freeranger.range.ui.update.UpdateChannel
import dev.freeranger.range.ui.update.UpdateInstall
import dev.freeranger.range.ui.update.UpdateStatus
import dev.freeranger.range.ui.update.isBusy
import dev.freeranger.range.ui.update.rememberRangeUpdates
import dev.freeranger.range.ui.update.text
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** A pushed screen: its title in the bar, and a list under it. */
@Composable
fun RangePage(title: String, onBack: () -> Unit, modifier: Modifier = Modifier, content: LazyListScope.() -> Unit) {
    Scaffold(
        modifier = modifier,
        topBar = { RangeTopBar(onBack = onBack) { RangeBarTitle(title) } },
    ) { padding ->
        LazyColumn(
            Modifier.fillMaxSize().padding(top = padding.calculateTopPadding()),
            contentPadding = PaddingValues(bottom = padding.calculateBottomPadding() + RangeSpace.s8),
        ) {
            content()
        }
    }
}

/** A card of settings [rows] split by hairlines, under its [title] if it has one. */
@Composable
fun RangeSettingsCard(title: String?, rows: List<@Composable () -> Unit>) {
    Column {
        if (title != null) RangeSectionHeader(title) else Spacer(Modifier.height(RangeSpace.s3))
        RangeCard {
            rows.forEachIndexed { index, row ->
                if (index > 0) RangeCardDivider(inset = ROW_TEXT_INSET)
                row()
            }
        }
    }
}

/** Where a row's text starts: past the icon, as in [RangePropertyRow]. */
private val ROW_TEXT_INSET = 52.dp

/** The frame every settings row shares: its icon, its title with an optional [description] under it, and [trailing] at the end. */
@Composable
private fun SettingsRow(
    icon: ImageVector,
    title: String,
    modifier: Modifier = Modifier,
    description: String? = null,
    enabled: Boolean = true,
    trailing: @Composable RowScope.() -> Unit = {},
) {
    val colors = MaterialTheme.colorScheme
    val fade = if (enabled) 1f else 0.38f
    Row(
        modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .padding(start = RangeSpace.s4, end = RangeSpace.s3),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Icon(icon, contentDescription = null, tint = colors.onSurfaceVariant.copy(alpha = fade), modifier = Modifier.size(22.dp))
        Column(Modifier.weight(1f).padding(vertical = 10.dp)) {
            Text(title, style = MaterialTheme.typography.bodyLarge, color = colors.onSurface.copy(alpha = fade))
            if (description != null) {
                Text(description, style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant.copy(alpha = fade))
            }
        }
        trailing()
    }
}

/** A settings row: icon, title and, if it has one, the current [value], opening whatever changes it. Longer words go in a [description] under the title. */
@Composable
fun RangeSettingRow(
    icon: ImageVector,
    title: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    value: String? = null,
    description: String? = null,
) {
    if (value != null && description == null) {
        RangePropertyRow(icon, title, value, onClick, modifier)
    } else {
        SettingsRow(icon, title, modifier.clickable(onClick = onClick), description) {
            Icon(RangeIcons.ChevronRight, contentDescription = null, tint = MaterialTheme.colorScheme.outline, modifier = Modifier.size(18.dp))
        }
    }
}

/** A settings row with a switch; the whole row toggles it. */
@Composable
fun RangeSwitchRow(
    icon: ImageVector,
    title: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    description: String? = null,
    enabled: Boolean = true,
) {
    SettingsRow(
        icon,
        title,
        modifier.toggleable(value = checked, enabled = enabled, role = Role.Switch, onValueChange = onCheckedChange),
        description,
        enabled,
    ) {
        Switch(checked = checked, onCheckedChange = null, enabled = enabled)
    }
}

/**
 * The settings every Range app shares: appearance, updates, language and About. Pass
 * app-specific rows as [content]; they appear above the shared ones, followed by Backup if the
 * app has a [backup]. [updates] is filled in by builds that update themselves.
 */
@Composable
fun RangeSettingsScreen(
    appearance: RangeAppearance,
    onAppearanceChange: (RangeAppearance) -> Unit,
    onBack: () -> Unit,
    onOpenAbout: () -> Unit,
    backup: RangeBackup? = null,
    updates: RangeUpdatesUi? = rememberRangeUpdates(),
    content: LazyListScope.() -> Unit = {},
) {
    val backupActions = rememberBackupActions(backup)
    val context = LocalContext.current
    var language by remember { mutableStateOf(RangeLanguages.current(context)) }
    var choosing by remember { mutableStateOf<Choice?>(null) }
    val systemDefault = stringResource(R.string.range_language_system)
    val themeNames = mapOf(
        ThemeMode.System to stringResource(R.string.range_theme_system),
        ThemeMode.Light to stringResource(R.string.range_theme_light),
        ThemeMode.Dark to stringResource(R.string.range_theme_dark),
    )
    val strings = SettingsStrings(
        appearance = stringResource(R.string.range_appearance),
        theme = stringResource(R.string.range_theme),
        dynamicColor = stringResource(R.string.range_dynamic_color),
        dynamicColorHint = stringResource(R.string.range_dynamic_color_hint),
        pureBlack = stringResource(R.string.range_pure_black),
        pureBlackHint = stringResource(R.string.range_pure_black_hint),
        general = stringResource(R.string.range_general),
        language = stringResource(R.string.range_language),
        about = stringResource(R.string.range_about),
    )
    val languageName = RangeLanguages.supported.firstOrNull { it.first == language }?.second ?: systemDefault

    RangePage(title = stringResource(R.string.range_settings), onBack = onBack) {
        content()
        if (backup != null) {
            item {
                RangeSettingsCard(
                    stringResource(R.string.range_backup),
                    listOf(
                        { RangeSettingRow(RangeIcons.Save, stringResource(R.string.range_backup_export), onClick = backupActions.export) },
                        { RangeSettingRow(RangeIcons.SettingsBackupRestore, stringResource(R.string.range_backup_restore), onClick = backupActions.restore) },
                    ),
                )
            }
        }
        item {
            RangeSettingsCard(
                strings.appearance,
                listOf(
                    {
                        RangeSettingRow(RangeIcons.Brightness6, strings.theme, value = themeNames.getValue(appearance.theme), onClick = { choosing = Choice.Theme })
                    },
                    {
                        RangeSwitchRow(
                            icon = RangeIcons.Palette,
                            title = strings.dynamicColor,
                            description = strings.dynamicColorHint,
                            checked = appearance.dynamicColor,
                            onCheckedChange = { onAppearanceChange(appearance.copy(dynamicColor = it)) },
                        )
                    },
                    {
                        RangeSwitchRow(
                            icon = RangeIcons.DarkMode,
                            title = strings.pureBlack,
                            description = strings.pureBlackHint,
                            checked = appearance.pureBlack,
                            enabled = appearance.theme != ThemeMode.Light,
                            onCheckedChange = { onAppearanceChange(appearance.copy(pureBlack = it)) },
                        )
                    },
                ),
            )
        }
        if (updates != null) item { UpdatesCard(updates, onChoose = { choosing = it }) }
        item {
            RangeSettingsCard(
                strings.general,
                listOfNotNull<@Composable () -> Unit>(
                    if (RangeLanguages.canChoose) {
                        { RangeSettingRow(RangeIcons.Translate, strings.language, value = languageName, onClick = { choosing = Choice.Language }) }
                    } else {
                        null
                    },
                    { RangeSettingRow(RangeIcons.Info, strings.about, onClick = onOpenAbout) },
                ),
            )
        }
    }

    when (choosing) {
        Choice.Theme -> RangeChoiceDialog(
            title = strings.theme,
            options = ThemeMode.entries.map { it to themeNames.getValue(it) },
            selected = appearance.theme,
            onSelect = {
                choosing = null
                onAppearanceChange(appearance.copy(theme = it))
            },
            onDismiss = { choosing = null },
        )
        Choice.Language -> RangeChoiceDialog(
            title = strings.language,
            options = listOf<Pair<String?, String>>(null to systemDefault) + RangeLanguages.supported,
            selected = language,
            onSelect = {
                choosing = null
                language = it
                RangeLanguages.set(context, it)
            },
            onDismiss = { choosing = null },
        )
        Choice.Channel -> if (updates != null) {
            RangeChoiceDialog(
                title = stringResource(R.string.range_updates_channel),
                options = UpdateChannel.entries.map { it to it.label() },
                selected = updates.channel,
                onSelect = {
                    choosing = null
                    updates.onChannelChange(it)
                },
                onDismiss = { choosing = null },
            )
        }
        Choice.Install -> if (updates != null) {
            RangeChoiceDialog(
                title = stringResource(R.string.range_updates_install),
                options = UpdateInstall.entries.map { it to it.label() },
                selected = updates.install,
                onSelect = {
                    choosing = null
                    updates.onInstallChange(it)
                },
                onDismiss = { choosing = null },
            )
        }
        null -> Unit
    }
}

private enum class Choice { Theme, Language, Channel, Install }

/** Which channel, whether to ask before installing, and the installed version with what the updater is doing. */
@Composable
private fun UpdatesCard(updates: RangeUpdatesUi, onChoose: (Choice) -> Unit) {
    val nightlyHint = stringResource(R.string.range_updates_nightly_hint).takeIf { updates.channel == UpdateChannel.Nightly }
    RangeSettingsCard(
        stringResource(R.string.range_updates),
        listOfNotNull<@Composable () -> Unit>(
            {
                RangeSettingRow(
                    RangeIcons.SystemUpdate,
                    stringResource(R.string.range_updates_channel),
                    value = updates.channel.label(),
                    description = nightlyHint,
                    onClick = { onChoose(Choice.Channel) },
                )
            },
            if (updates.channel != UpdateChannel.Off) {
                {
                    RangeSettingRow(
                        RangeIcons.Download,
                        stringResource(R.string.range_updates_install),
                        value = updates.install.label(),
                        onClick = { onChoose(Choice.Install) },
                    )
                }
            } else {
                null
            },
            {
                SettingsRow(RangeIcons.Info, stringResource(R.string.range_version, updates.version), description = updates.status.text()) {
                    when {
                        updates.channel == UpdateChannel.Off -> Unit
                        updates.status is UpdateStatus.Available -> FilledTonalButton(onClick = updates.onUpdate, shape = MaterialTheme.shapes.medium) {
                            Text(stringResource(R.string.range_updates_update))
                        }
                        else -> TextButton(onClick = updates.onCheck, enabled = !updates.status.isBusy) { Text(stringResource(R.string.range_updates_check)) }
                    }
                }
            },
        ),
    )
}

@Composable
private fun UpdateChannel.label(): String = stringResource(
    when (this) {
        UpdateChannel.Off -> R.string.range_updates_off
        UpdateChannel.Stable -> R.string.range_updates_stable
        UpdateChannel.Nightly -> R.string.range_updates_nightly
    },
)

@Composable
private fun UpdateInstall.label(): String = stringResource(
    when (this) {
        UpdateInstall.Ask -> R.string.range_updates_ask
        UpdateInstall.Automatic -> R.string.range_updates_automatic
    },
)

private class SettingsStrings(
    val appearance: String,
    val theme: String,
    val dynamicColor: String,
    val dynamicColorHint: String,
    val pureBlack: String,
    val pureBlackHint: String,
    val general: String,
    val language: String,
    val about: String,
)

/** Material's single-choice dialog: radio buttons, picked on tap. */
@Composable
fun <T> RangeChoiceDialog(
    title: String,
    options: List<Pair<T, String>>,
    selected: T,
    onSelect: (T) -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(Modifier.selectableGroup()) {
                options.forEach { (value, name) ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .selectable(selected = value == selected, role = Role.RadioButton) { onSelect(value) },
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(RangeSpace.s4),
                    ) {
                        RadioButton(selected = value == selected, onClick = null)
                        Text(name, style = MaterialTheme.typography.bodyLarge)
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.range_cancel)) } },
    )
}

/**
 * The About page: the app's icon, name and version, its own licence, and the licences of
 * everything it is built with.
 */
@Composable
fun RangeAboutScreen(
    appName: String,
    @DrawableRes iconBackground: Int,
    @DrawableRes iconForeground: Int,
    onBack: () -> Unit,
    onOpenLicense: (RangeLicense) -> Unit,
    onOpenComponents: () -> Unit,
    appLicense: RangeLicense = RangeLicense.Gpl3,
) {
    val context = LocalContext.current
    val version = remember(context) {
        context.packageManager.getPackageInfo(context.packageName, 0).versionName.orEmpty()
    }
    val licenseTitle = stringResource(R.string.range_license)
    val componentsTitle = stringResource(R.string.range_licenses)
    val versionText = stringResource(R.string.range_version, version)
    val tagline = stringResource(R.string.range_tagline)

    RangePage(title = stringResource(R.string.range_about), onBack = onBack) {
        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = RangeSpace.gutter)
                    .padding(bottom = RangeSpace.s6),
                verticalArrangement = Arrangement.spacedBy(RangeSpace.s1),
            ) {
                RangeAppIcon(
                    background = iconBackground,
                    foreground = iconForeground,
                    modifier = Modifier.padding(bottom = RangeSpace.s4),
                )
                Text(appName, style = MaterialTheme.typography.headlineSmall)
                Text(versionText, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(tagline, modifier = Modifier.padding(top = RangeSpace.s3), style = MaterialTheme.typography.bodyLarge)
            }
        }
        item {
            RangeSettingsCard(
                title = null,
                listOf(
                    { RangeSettingRow(RangeIcons.Description, licenseTitle, description = appLicense.title, onClick = { onOpenLicense(appLicense) }) },
                    { RangeSettingRow(RangeIcons.Info, componentsTitle, onClick = onOpenComponents) },
                ),
            )
        }
    }
}

/**
 * An adaptive launcher icon drawn the way a launcher does: both 108dp layers, with only the
 * middle 72dp showing through a rounded tile.
 */
@Composable
fun RangeAppIcon(@DrawableRes background: Int, @DrawableRes foreground: Int, modifier: Modifier = Modifier, size: Dp = 72.dp) {
    Box(
        modifier = modifier
            .size(size)
            .clip(RoundedCornerShape(size * 0.28f)),
        contentAlignment = Alignment.Center,
    ) {
        val layer = Modifier.requiredSize(size * 1.5f)
        Image(painterResource(background), contentDescription = null, modifier = layer)
        Image(painterResource(foreground), contentDescription = null, modifier = layer)
    }
}

/** Everything the app is built with, each leading to its licence text. */
@Composable
fun RangeComponentsScreen(
    onBack: () -> Unit,
    onOpenLicense: (RangeLicense) -> Unit,
    components: List<RangeComponent> = RangeComponents,
) {
    RangePage(title = stringResource(R.string.range_licenses), onBack = onBack) {
        item {
            RangeSettingsCard(
                title = null,
                components.map {
                    {
                        RangeSettingRow(
                            RangeIcons.Description,
                            it.name,
                            description = stringResource(R.string.range_license_by, it.author, it.license.title),
                            onClick = { onOpenLicense(it.license) },
                        )
                    }
                },
            )
        }
    }
}

/** The full text of a licence, one paragraph per item so long texts scroll smoothly. */
@Composable
fun RangeLicenseScreen(license: RangeLicense, onBack: () -> Unit) {
    val context = LocalContext.current
    val paragraphs by produceState(emptyList<String>(), license) {
        value = withContext(Dispatchers.IO) {
            context.resources.openRawResource(license.text).bufferedReader().use { it.readText() }
                .split(Regex("\\n\\s*\\n"))
                .map { paragraph -> paragraph.lines().joinToString(" ") { it.trim() } }
                .filter { it.isNotBlank() }
        }
    }
    RangePage(title = license.title, onBack = onBack) {
        items(paragraphs) { paragraph ->
            Text(
                paragraph,
                modifier = Modifier.padding(horizontal = RangeSpace.gutter, vertical = RangeSpace.s2),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
