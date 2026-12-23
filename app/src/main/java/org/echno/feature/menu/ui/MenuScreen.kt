package org.echno.feature.menu.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import org.echno.R
import org.echno.core.designsystem.component.BrandBar
import org.echno.core.designsystem.component.cardBorder
import org.echno.core.designsystem.theme.Atkinson
import org.echno.core.designsystem.theme.EchnoTheme
import org.echno.core.ui.AccountActions
import org.echno.core.ui.TabletPreviews
import org.echno.feature.auth.domain.AccountRole
import org.echno.feature.auth.ui.register.labelRes
import org.echno.feature.organization.domain.Organization
import org.echno.feature.profile.domain.Profile
import org.echno.feature.profile.ui.initials

@Composable
fun MenuScreen(
    account: AccountActions,
    onOpenProjects: () -> Unit,
    onOpenPeople: () -> Unit,
    onOpenFeature: (MenuFeature) -> Unit,
    modifier: Modifier = Modifier,
    viewModel: MenuViewModel = hiltViewModel()
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    MenuContent(
        uiState = uiState,
        account = account,
        onOpenProjects = onOpenProjects,
        onOpenPeople = onOpenPeople,
        onOpenFeature = onOpenFeature,
        modifier = modifier
    )
}

/**
 * The last section of the navigation bar. The brand bar with a Settings gear; a card for you (opening
 * the profile) and one for your organization (switching it, when there is another); then the places
 * to go, grouped under a label with a rule between groups, and signing out last. Places not built
 * yet ([MenuFeature]) open a "Coming soon" page through [onOpenFeature].
 */
@Composable
fun MenuContent(
    uiState: MenuUiState,
    account: AccountActions,
    onOpenProjects: () -> Unit,
    onOpenPeople: () -> Unit,
    onOpenFeature: (MenuFeature) -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(
            modifier =
            Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(bottom = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Column(Modifier.widthIn(max = 680.dp).fillMaxWidth().padding(horizontal = 20.dp)) {
                BrandBar {
                    IconButton(onClick = { onOpenFeature(MenuFeature.Settings) }, modifier = Modifier.offset(x = 12.dp)) {
                        Icon(
                            painterResource(R.drawable.ic_settings),
                            contentDescription = stringResource(R.string.menu_settings),
                            modifier = Modifier.size(26.dp),
                            tint = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
                Column(Modifier.padding(top = 8.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    account.onOpenProfile?.let { ProfileCard(uiState.profile, onOpen = it) }
                    val organization = uiState.profile?.organization
                    if (organization != null || account.canSwitchOrganization) {
                        OrganizationCard(organization, uiState.projectCount, account)
                    }
                }
                Spacer(Modifier.height(20.dp))

                MenuGroup.entries.forEachIndexed { index, group ->
                    if (index > 0) GroupRule()
                    GroupLabel(stringResource(group.labelRes))
                    // Projects and People are built, so they lead their group and open the real screens.
                    if (group == MenuGroup.Workspace) {
                        MenuRow(
                            painterResource(R.drawable.ic_projects),
                            stringResource(R.string.nav_projects),
                            stringResource(R.string.menu_projects_description),
                            tone = MenuTone.Info,
                            onClick = onOpenProjects
                        )
                        MenuRow(
                            painterResource(R.drawable.ic_people),
                            stringResource(R.string.menu_people),
                            stringResource(R.string.menu_people_description),
                            tone = MenuTone.Info,
                            onClick = onOpenPeople
                        )
                    }
                    MenuFeature.inGroup(group).forEach { feature ->
                        MenuRow(
                            painterResource(feature.iconRes),
                            stringResource(feature.titleRes),
                            stringResource(feature.descriptionRes),
                            tone = feature.tone,
                            onClick = { onOpenFeature(feature) }
                        )
                    }
                }
                GroupRule()
                GroupLabel(stringResource(R.string.menu_section_account))
                MenuRow(
                    painterResource(R.drawable.ic_sign_out),
                    stringResource(R.string.action_sign_out),
                    stringResource(R.string.menu_sign_out_description),
                    tone = MenuTone.Danger,
                    onClick = account.onSignOut
                )
            }
        }
    }
}

/**
 * You: initials, name and role, with "View Profile" on the right. Until the profile loads (or if it
 * can't), a plain "Profile" row in its place, so the way to the profile is always there.
 */
@Composable
private fun ProfileCard(profile: Profile?, onOpen: () -> Unit) {
    SummaryCard(
        onClick = onOpen,
        actionLabel = stringResource(R.string.menu_view_profile),
        leading = { Avatar(profile) }
    ) {
        if (profile != null) {
            Text(
                profile.name,
                style = MaterialTheme.typography.titleMedium,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            profile.role?.let { Text(stringResource(it.labelRes()), style = MaterialTheme.typography.bodyMedium) }
        } else {
            Text(stringResource(R.string.profile_title), style = MaterialTheme.typography.titleMedium)
            Text(
                stringResource(R.string.menu_profile_description),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

/**
 * The organization you work in and how many projects it has, with "Switch Organization" on the right
 * when there is another to switch to. Without a name to show, a plain "Switch Organization" row.
 */
@Composable
private fun OrganizationCard(organization: Organization?, projectCount: Long?, account: AccountActions) {
    val switchLabel = stringResource(R.string.action_switch_organization)
    SummaryCard(
        onClick = account.onSwitchOrganization.takeIf { account.canSwitchOrganization },
        // Without a name, the label is already the card's title.
        actionLabel = switchLabel.takeIf { organization != null },
        leading = {
            IconTile(
                painterResource(R.drawable.ic_organization),
                MaterialTheme.colorScheme.primaryContainer,
                MaterialTheme.colorScheme.onPrimaryContainer,
                size = AvatarSize
            )
        }
    ) {
        Text(
            organization?.name ?: switchLabel,
            style = MaterialTheme.typography.titleSmall,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
        val detail =
            when {
                organization == null -> stringResource(R.string.menu_switch_organization_description)
                projectCount != null -> pluralStringResource(R.plurals.menu_organization_projects, projectCount.toInt(), projectCount)
                else -> null
            }
        detail?.let {
            Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

/**
 * A white card: [leading] art, the [content] lines, and, when it does something, a chevron on the
 * right with [actionLabel] before it. The label needs room, so on narrow phones only the chevron
 * shows; TalkBack hears the label either way. The whole card is the touch target.
 */
@Composable
private fun SummaryCard(
    onClick: (() -> Unit)?,
    actionLabel: String?,
    leading: @Composable () -> Unit,
    content: @Composable ColumnScope.() -> Unit
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainerLowest,
        border = cardBorder()
    ) {
        BoxWithConstraints {
            val showLabel = actionLabel != null && maxWidth >= MinWidthForCardLabel
            val clickable =
                if (onClick != null) Modifier.clickable(onClickLabel = actionLabel, role = Role.Button, onClick = onClick) else Modifier
            Row(
                modifier = clickable.fillMaxWidth().heightIn(min = 80.dp).padding(16.dp),
                horizontalArrangement = Arrangement.spacedBy(14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                leading()
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp), content = content)
                if (onClick != null) {
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                        if (showLabel && actionLabel != null) {
                            Text(
                                actionLabel,
                                // Two short lines rather than squeezing the name ("Switch / Organization").
                                modifier = Modifier.widthIn(max = 104.dp),
                                style = MaterialTheme.typography.bodyMedium,
                                textAlign = TextAlign.End
                            )
                        }
                        Chevron()
                    }
                }
            }
        }
    }
}

/** Your initials on the pale disc, or the account icon until the profile is known. */
@Composable
private fun Avatar(profile: Profile?) {
    Surface(
        // The name is read out right beside it, so the initials add nothing for TalkBack.
        modifier = Modifier.size(AvatarSize).clearAndSetSemantics {},
        shape = CircleShape,
        color = EchnoTheme.colors.avatar,
        contentColor = EchnoTheme.colors.onAvatar
    ) {
        Box(contentAlignment = Alignment.Center) {
            if (profile != null) {
                Text(
                    initials(profile.name),
                    fontFamily = Atkinson,
                    fontWeight = FontWeight.Bold,
                    // In dp, like the profile's avatar: the initials keep to the circle at any text size.
                    fontSize = with(LocalDensity.current) { (AvatarSize * 0.36f).toSp() }
                )
            } else {
                Icon(painterResource(R.drawable.ic_account), contentDescription = null, modifier = Modifier.size(26.dp))
            }
        }
    }
}

/** The muted label over a group of rows ("Workspace"). TalkBack reads it as a heading. */
@Composable
private fun GroupLabel(text: String) {
    Text(
        text,
        modifier = Modifier.padding(start = 4.dp, bottom = 4.dp).semantics { heading() },
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )
}

/** The hairline across the page between one group and the next. */
@Composable
private fun GroupRule() {
    HorizontalDivider(Modifier.padding(vertical = 12.dp), color = MaterialTheme.colorScheme.outlineVariant)
}

/**
 * One place to go, straight on the page: a tinted icon tile, the name with a line on what's there,
 * and a chevron. The line follows the name where it fits (tablets, phones on their side) and goes
 * under it where it doesn't. The whole row is the touch target, and TalkBack reads it as one button.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MenuRow(icon: Painter, title: String, description: String, tone: MenuTone, onClick: () -> Unit) {
    val colors = EchnoTheme.colors
    val (tile, tint) =
        when (tone) {
            MenuTone.Info -> colors.infoContainer to colors.info
            MenuTone.Navy -> MaterialTheme.colorScheme.primaryContainer to MaterialTheme.colorScheme.onPrimaryContainer
            MenuTone.Warning -> colors.warningContainer to colors.warning
            MenuTone.Success -> colors.successContainer to colors.success
            MenuTone.Violet -> colors.violetContainer to colors.violet
            MenuTone.Danger -> colors.dangerContainer to colors.danger
        }
    Row(
        modifier =
        Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.medium)
            .clickable(role = Role.Button, onClick = onClick)
            .heightIn(min = 56.dp)
            .padding(horizontal = 8.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        IconTile(icon, tile, tint)
        FlowRow(
            modifier = Modifier.weight(1f),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
            itemVerticalAlignment = Alignment.CenterVertically
        ) {
            Text(title, style = MaterialTheme.typography.titleSmall)
            Text(description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Chevron()
    }
}

@Composable
private fun IconTile(icon: Painter, container: Color, tint: Color, size: Dp = 40.dp) {
    Surface(modifier = Modifier.size(size), shape = MaterialTheme.shapes.extraSmall, color = container, contentColor = tint) {
        Box(contentAlignment = Alignment.Center) {
            Icon(icon, contentDescription = null, modifier = Modifier.size(size * 0.55f))
        }
    }
}

@Composable
private fun Chevron() {
    Icon(
        painterResource(R.drawable.ic_chevron_right),
        contentDescription = null,
        modifier = Modifier.size(20.dp),
        tint = MaterialTheme.colorScheme.onSurfaceVariant
    )
}

private val AvatarSize = 56.dp

/** A card narrower than this (phones under about 380dp) shows only the chevron, keeping room for the name. */
private val MinWidthForCardLabel = 340.dp

private val previewState =
    MenuUiState(
        profile =
        Profile(
            id = 42,
            name = "Asha Menon",
            email = null,
            phone = null,
            role = AccountRole.HrManager,
            gender = null,
            dateOfBirth = null,
            bloodGroup = null,
            address = null,
            emergencyContact = null,
            qualification = null,
            experienceYears = null,
            skills = emptyList(),
            certifications = emptyList(),
            memberSince = null,
            organization = Organization(5, "Tornotron Builders", "Kochi", isActive = true)
        ),
        projectCount = 2
    )

private val previewAccount = AccountActions(canSwitchOrganization = true, onSwitchOrganization = {}, onSignOut = {}, onOpenProfile = {})

@Preview(name = "Light", showSystemUi = true)
@Preview(name = "Dark", showSystemUi = true, uiMode = android.content.res.Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun MenuPreview() {
    EchnoTheme { MenuContent(previewState, previewAccount, onOpenProjects = {}, onOpenPeople = {}, onOpenFeature = {}) }
}

@Preview(name = "Narrow, loading", showSystemUi = true, device = "spec:width=360dp,height=740dp,dpi=420")
@Composable
private fun MenuLoadingPreview() {
    EchnoTheme { MenuContent(MenuUiState(), previewAccount, onOpenProjects = {}, onOpenPeople = {}, onOpenFeature = {}) }
}

@TabletPreviews
@Composable
private fun MenuTabletPreview() {
    EchnoTheme { MenuContent(previewState, previewAccount, onOpenProjects = {}, onOpenPeople = {}, onOpenFeature = {}) }
}
