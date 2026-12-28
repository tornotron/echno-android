package org.echno.feature.attendance.ui.mark

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.core.net.toUri
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import java.io.File
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import org.echno.R
import org.echno.core.designsystem.component.Banner
import org.echno.core.designsystem.component.BannerKind
import org.echno.core.designsystem.component.ChoiceTrack
import org.echno.core.designsystem.component.EmptyState
import org.echno.core.designsystem.component.ErrorState
import org.echno.core.designsystem.component.LoadingState
import org.echno.core.designsystem.component.OptionSheet
import org.echno.core.designsystem.component.OutlineButton
import org.echno.core.designsystem.component.PrimaryButton
import org.echno.core.designsystem.component.ScreenHeader
import org.echno.core.designsystem.component.SheetOption
import org.echno.core.designsystem.component.Tag
import org.echno.core.designsystem.component.TagTone
import org.echno.core.designsystem.component.cardBorder
import org.echno.core.designsystem.component.formFieldColors
import org.echno.core.designsystem.theme.EchnoTheme
import org.echno.core.ui.Stat
import org.echno.core.ui.explained
import org.echno.core.ui.messageRes
import org.echno.feature.attendance.device.LocationProblem
import org.echno.feature.attendance.domain.AttendanceDay
import org.echno.feature.attendance.domain.AttendanceRules
import org.echno.feature.attendance.domain.ClockEventType
import org.echno.feature.attendance.domain.DeviceLocation
import org.echno.feature.attendance.ui.actionRes
import org.echno.feature.attendance.ui.distanceText
import org.echno.feature.attendance.ui.doneRes
import org.echno.feature.attendance.ui.formatCoordinate
import org.echno.feature.attendance.ui.formatTime
import org.echno.feature.attendance.ui.iconRes
import org.echno.feature.attendance.ui.labelRes
import org.echno.feature.attendance.ui.overview.OffSiteDecisionNote
import org.echno.feature.attendance.ui.tone

@Composable
fun MarkAttendanceScreen(
    startTab: AttendanceTab,
    requestDate: LocalDate?,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: MarkAttendanceViewModel =
        hiltViewModel<MarkAttendanceViewModel, MarkAttendanceViewModel.Factory>(creationCallback = { it.create(startTab, requestDate) })
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    fun granted(permission: String) = ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED

    var cameraPermitted by remember { mutableStateOf(granted(Manifest.permission.CAMERA)) }
    // Once refused, asking again shows nothing; the user is sent to the app's settings instead.
    var cameraRefused by rememberSaveable { mutableStateOf(false) }
    val cameraLauncher =
        rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
            cameraPermitted = ok
            cameraRefused = !ok
        }
    var locationRefused by rememberSaveable { mutableStateOf(false) }
    val locationLauncher =
        rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { results ->
            if (results.values.any { it }) {
                viewModel.locate()
            } else {
                locationRefused = true
                viewModel.locationRefused()
            }
        }
    val requestLocation = {
        if (granted(Manifest.permission.ACCESS_FINE_LOCATION) || granted(Manifest.permission.ACCESS_COARSE_LOCATION)) {
            viewModel.locate()
        } else {
            locationLauncher.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION))
        }
    }
    // Every punch carries where the device is, so the position is read as soon as marking can start.
    LaunchedEffect(uiState.setup, uiState.tab) {
        val canMark = uiState.setup == MarkSetup.Ready && uiState.tab == AttendanceTab.Mark
        if (canMark && uiState.location == LocationState.Idle) requestLocation()
    }
    val openSettings = {
        context.startActivity(
            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, "package:${context.packageName}".toUri())
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        )
    }
    val hasCamera = remember { context.packageManager.hasSystemFeature(PackageManager.FEATURE_CAMERA_ANY) }

    MarkAttendanceContent(
        uiState = uiState,
        actions =
        MarkAttendanceActions(
            onBack = onBack,
            onSelectTab = viewModel::selectTab,
            onRetrySetup = viewModel::retrySetup,
            onForTeam = viewModel::setForTeam,
            onSelectProject = viewModel::selectProject,
            onSelectMember = viewModel::selectMember,
            onRetryToday = viewModel::retryToday,
            onSelectAction = viewModel::selectAction,
            onPhotoTaken = viewModel::setPhoto,
            onRetakePhoto = viewModel::retakePhoto,
            onRemarks = viewModel::setRemarks,
            onOffSiteReason = viewModel::setOffSiteReason,
            onLocate = requestLocation,
            onSave = viewModel::save,
            onRequestDate = viewModel::setRequestDate,
            onRequestProject = viewModel::setRequestProject,
            onClockIn = viewModel::setClockIn,
            onClockOut = viewModel::setClockOut,
            onReason = viewModel::setReason,
            onSendRequest = viewModel::sendRequest
        ),
        camera =
        CameraAccess(
            available = hasCamera,
            permitted = cameraPermitted,
            refused = cameraRefused,
            locationRefused = locationRefused,
            onAllow = { cameraLauncher.launch(Manifest.permission.CAMERA) },
            onOpenSettings = openSettings
        ),
        modifier = modifier
    )
}

/** Draws the live viewfinder: calls back with the photo taken, or when the camera fails. */
typealias LiveCamera = @Composable (onCaptured: (File) -> Unit, onFailed: () -> Unit, modifier: Modifier) -> Unit

/** Everything the user can do on the screen, one callback each. */
data class MarkAttendanceActions(
    val onBack: () -> Unit,
    val onSelectTab: (AttendanceTab) -> Unit,
    val onRetrySetup: () -> Unit,
    val onForTeam: (Boolean) -> Unit,
    val onSelectProject: (Long) -> Unit,
    val onSelectMember: (Long) -> Unit,
    val onRetryToday: () -> Unit,
    val onSelectAction: (ClockEventType) -> Unit,
    val onPhotoTaken: (File) -> Unit,
    val onRetakePhoto: () -> Unit,
    val onRemarks: (String) -> Unit,
    val onOffSiteReason: (String) -> Unit,
    val onLocate: () -> Unit,
    val onSave: () -> Unit,
    val onRequestDate: (LocalDate) -> Unit,
    val onRequestProject: (Long) -> Unit,
    val onClockIn: (LocalTime) -> Unit,
    val onClockOut: (LocalTime?) -> Unit,
    val onReason: (String) -> Unit,
    val onSendRequest: () -> Unit
) {
    companion object {
        val None =
            MarkAttendanceActions(
                {}, {}, {}, {}, {}, {}, {}, {}, {}, {}, {}, {}, {}, {}, {}, {}, {}, {}, {}, {}
            )
    }
}

/**
 * Whether the camera can be used: the device has one, the user allowed it (or refused it, in which case
 * only the settings can change that), and whether location was refused, which also needs the settings.
 * [live] draws the viewfinder; tests and previews replace it, since they have no camera.
 */
data class CameraAccess(
    val available: Boolean,
    val permitted: Boolean,
    val refused: Boolean,
    val locationRefused: Boolean,
    val onAllow: () -> Unit,
    val onOpenSettings: () -> Unit,
    val live: LiveCamera = { onCaptured, onFailed, modifier -> SitePhotoCamera(onCaptured, onFailed, modifier) }
) {
    companion object {
        /** For previews and tests: a camera that is allowed, drawing a grey frame. */
        val Fake =
            CameraAccess(
                available = true,
                permitted = true,
                refused = false,
                locationRefused = false,
                onAllow = {},
                onOpenSettings = {},
                live = { _, _, modifier -> Box(modifier) }
            )
    }
}

/**
 * Mark Attendance and Request Attendance, drawn to the check-in reference design: the two tabs, then the
 * form. Marking: for whom (when the role may mark for others), today's date, the project, the person, what
 * to punch next, the live site photo, the position, any remarks, and Save. Requesting: the past day, the
 * project, the times worked and the reason.
 */
@Composable
fun MarkAttendanceContent(
    uiState: MarkAttendanceUiState,
    actions: MarkAttendanceActions,
    camera: CameraAccess,
    modifier: Modifier = Modifier
) {
    Surface(modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            ScreenHeader(
                stringResource(R.string.attendance_title),
                modifier = Modifier.widthIn(max = MaxWidth),
                subtitle = stringResource(R.string.attendance_subtitle),
                onBack = actions.onBack
            ) {
                TabSwitch(uiState.tab, actions.onSelectTab)
            }
            Box(Modifier.weight(1f).widthIn(max = MaxWidth)) {
                when (val setup = uiState.setup) {
                    MarkSetup.Loading -> LoadingState()
                    is MarkSetup.Failed ->
                        ErrorState(
                            title = stringResource(R.string.attendance_error_title),
                            message = stringResource(setup.error.messageRes()),
                            onRetry = actions.onRetrySetup
                        )
                    MarkSetup.NoEmployee ->
                        EmptyState(title = stringResource(R.string.attendance_no_employee), modifier = Modifier.navigationBarsPadding())
                    MarkSetup.Ready ->
                        if (uiState.projects.isEmpty()) {
                            EmptyState(
                                title = stringResource(R.string.attendance_project_none),
                                modifier = Modifier.navigationBarsPadding()
                            )
                        } else {
                            Column(
                                Modifier
                                    .fillMaxSize()
                                    .verticalScroll(rememberScrollState())
                                    .navigationBarsPadding()
                                    .padding(start = 20.dp, end = 20.dp, bottom = 24.dp),
                                verticalArrangement = Arrangement.spacedBy(18.dp)
                            ) {
                                when (uiState.tab) {
                                    AttendanceTab.Mark -> MarkSection(uiState, actions, camera)
                                    AttendanceTab.Request -> RequestFormContent(uiState, actions)
                                }
                            }
                        }
                }
            }
        }
    }
}

/** "Mark Attendance" and "Request Attendance" side by side; the one in view filled navy. */
@Composable
private fun TabSwitch(selected: AttendanceTab, onSelect: (AttendanceTab) -> Unit) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.small,
        color = MaterialTheme.colorScheme.surfaceContainerLowest,
        border = cardBorder()
    ) {
        Row(Modifier.padding(3.dp).selectableGroup()) {
            TabButton(stringResource(R.string.attendance_mark), R.drawable.ic_approvals, selected == AttendanceTab.Mark) {
                onSelect(AttendanceTab.Mark)
            }
            TabButton(stringResource(R.string.attendance_request), R.drawable.ic_calendar, selected == AttendanceTab.Request) {
                onSelect(AttendanceTab.Request)
            }
        }
    }
}

@Composable
private fun RowScope.TabButton(text: String, icon: Int, selected: Boolean, onClick: () -> Unit) {
    Surface(
        modifier =
        Modifier
            .weight(1f)
            .clip(MaterialTheme.shapes.extraSmall)
            .selectable(selected = selected, role = Role.Tab, onClick = onClick),
        shape = MaterialTheme.shapes.extraSmall,
        color = if (selected) MaterialTheme.colorScheme.primary else Color.Transparent,
        contentColor = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface
    ) {
        Row(
            Modifier.heightIn(min = 48.dp).padding(horizontal = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(painterResource(icon), contentDescription = null, modifier = Modifier.size(20.dp))
            Text(text, style = MaterialTheme.typography.labelMedium, maxLines = 1)
        }
    }
}

// Marking

@Composable
private fun MarkSection(uiState: MarkAttendanceUiState, actions: MarkAttendanceActions, camera: CameraAccess) {
    val mark = uiState.mark
    var picking by rememberSaveable { mutableStateOf<Picker?>(null) }

    if (uiState.canMarkForOthers) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            FieldLabel(stringResource(R.string.attendance_for))
            ChoiceTrack(
                options = listOf(false, true),
                selected = mark.forTeam,
                onSelect = actions.onForTeam,
                label = { stringResource(if (it) R.string.attendance_for_team else R.string.attendance_for_myself) },
                enabled = !mark.saving
            )
        }
    }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        FieldLabel(stringResource(R.string.attendance_date))
        PickerField(uiState.today.format(longDate()), R.drawable.ic_calendar, onClick = null)
    }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        FieldLabel(stringResource(R.string.attendance_project))
        PickerField(
            uiState.projects.firstOrNull { it.id == mark.projectId }?.name ?: stringResource(R.string.attendance_project_choose),
            R.drawable.ic_projects,
            onClick = { picking = Picker.Project },
            enabled = !mark.saving
        )
    }
    if (mark.forTeam) MemberField(mark, onPick = { picking = Picker.Member }, onRetry = actions.onRetryToday)

    CaptureSection(mark, actions)

    if (!mark.forTeam && mark.action != null) PhotoSection(mark, actions, camera)
    if (mark.action != null) LocationSection(uiState.location, mark.rules, camera, actions.onLocate)

    mark.offSite?.let { offSite ->
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Banner(
                if (offSite.distanceMeters != null && offSite.radiusMeters != null) {
                    stringResource(
                        R.string.attendance_off_site_message,
                        distanceText(offSite.distanceMeters),
                        distanceText(offSite.radiusMeters.toDouble())
                    )
                } else {
                    stringResource(R.string.attendance_off_site_message_plain)
                },
                BannerKind.Warning,
                icon = R.drawable.ic_location
            )
            TextArea(
                value = mark.offSiteReason,
                onValueChange = actions.onOffSiteReason,
                label = stringResource(R.string.attendance_off_site_reason),
                hint = null,
                max = MarkAttendanceViewModel.OFF_SITE_REASON_MAX
            )
        }
    }

    if (mark.action != null) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            FieldLabel(stringResource(R.string.attendance_remarks), stringResource(R.string.attendance_optional))
            TextArea(
                value = mark.remarks,
                onValueChange = actions.onRemarks,
                label = stringResource(R.string.attendance_remarks),
                hint = stringResource(R.string.attendance_remarks_hint),
                max = MarkAttendanceViewModel.REMARKS_MAX
            )
        }
    }

    mark.problem?.let { Banner(markProblemText(it), BannerKind.Problem, icon = R.drawable.ic_warning) }
    val saved = mark.saved
    val savedAt = mark.savedAt
    if (saved != null && savedAt != null) {
        Banner(
            stringResource(R.string.attendance_saved, stringResource(saved.actionRes()), formatTime(savedAt)),
            BannerKind.Good,
            icon = R.drawable.ic_approvals
        )
    }
    if (mark.action != null) {
        PrimaryButton(
            stringResource(R.string.attendance_save),
            onClick = actions.onSave,
            modifier = Modifier.fillMaxWidth(),
            enabled = !(mark.forTeam && mark.memberId == null),
            loading = mark.saving
        )
    }

    when (picking) {
        Picker.Project ->
            OptionSheet(
                title = stringResource(R.string.attendance_project_choose),
                options = uiState.projects.map { SheetOption(it.id, it.name) },
                selected = mark.projectId,
                onSelect = {
                    actions.onSelectProject(it)
                    picking = null
                },
                onDismiss = { picking = null }
            )
        Picker.Member -> {
            val team = (mark.team as? Stat.Ready)?.value.orEmpty()
            OptionSheet(
                title = stringResource(R.string.attendance_member_choose),
                options = team.map { SheetOption(it.id, it.name, it.designation) },
                selected = mark.memberId,
                onSelect = {
                    actions.onSelectMember(it)
                    picking = null
                },
                onDismiss = { picking = null }
            )
        }
        null -> Unit
    }
}

private enum class Picker { Project, Member }

@Composable
private fun MemberField(mark: MarkForm, onPick: () -> Unit, onRetry: () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        FieldLabel(stringResource(R.string.attendance_member))
        when (val team = mark.team) {
            Stat.Loading -> SmallSpinner()
            Stat.NoAccess -> Note(stringResource(R.string.attendance_team_no_access))
            is Stat.Failed -> RetryNote(stringResource(team.error.messageRes()), onRetry)
            is Stat.Ready ->
                if (team.value.isEmpty()) {
                    Note(stringResource(R.string.attendance_member_none))
                } else {
                    PickerField(
                        team.value.firstOrNull { it.id == mark.memberId }?.name ?: stringResource(R.string.attendance_member_choose),
                        R.drawable.ic_account,
                        onClick = onPick,
                        enabled = !mark.saving
                    )
                }
        }
    }
}

/** The day so far, then the punches that can come next, as cards to choose from. */
@Composable
private fun CaptureSection(mark: MarkForm, actions: MarkAttendanceActions) {
    if (mark.forTeam && mark.memberId == null) return
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        FieldLabel(stringResource(R.string.attendance_capture))
        when (val today = mark.today) {
            Stat.Loading -> SmallSpinner()
            Stat.NoAccess -> Note(stringResource(R.string.attendance_team_no_access))
            is Stat.Failed -> RetryNote(stringResource(today.error.messageRes()), actions.onRetryToday)
            is Stat.Ready -> {
                today.value?.let { DaySoFar(it) }
                val available = mark.available
                if (available.isEmpty()) {
                    Note(stringResource(R.string.attendance_day_done))
                } else {
                    Row(Modifier.selectableGroup(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        available.forEach { type ->
                            CaptureOption(
                                label = stringResource(type.actionRes()),
                                icon = type.iconRes(),
                                selected = type == mark.action,
                                onSelect = { actions.onSelectAction(type) },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
            }
        }
    }
}

/** "Checked in 09:02 · Break started 13:00", the day's status, and where an off-site decision stands. */
@Composable
private fun DaySoFar(day: AttendanceDay) {
    Surface(shape = MaterialTheme.shapes.small, color = MaterialTheme.colorScheme.surfaceContainerLowest, border = cardBorder()) {
        Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                val punches =
                    day.events.mapNotNull { event ->
                        val time = event.time ?: return@mapNotNull null
                        stringResource(R.string.attendance_event_at, stringResource(event.type.doneRes()), formatTime(time))
                    }
                Text(punches.joinToString(" · "), modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                day.status?.let { Tag(stringResource(it.labelRes()), tone = it.tone()) }
            }
            day.offSiteDecision?.let { OffSiteDecisionNote(it) }
        }
    }
}

/**
 * The live site photo, in a 4:3 frame: the viewfinder with its shutter, or the photo taken with Retake. Until
 * the camera is allowed, a way to allow it (or, once refused, the settings).
 */
@Composable
private fun PhotoSection(mark: MarkForm, actions: MarkAttendanceActions, camera: CameraAccess) {
    var failed by remember { mutableStateOf(false) }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        FieldLabel(
            stringResource(R.string.attendance_photo_title),
            stringResource(if (mark.photoRequired) R.string.attendance_required else R.string.attendance_optional)
        )
        val frame =
            Modifier
                .fillMaxWidth()
                .aspectRatio(4f / 3f)
                .clip(MaterialTheme.shapes.medium)
        val photo = mark.photo
        when {
            !camera.available -> Note(stringResource(R.string.attendance_photo_no_camera))
            photo != null ->
                Box(frame) {
                    SitePhotoPreview(photo, Modifier.fillMaxSize())
                    OutlineButton(
                        stringResource(R.string.attendance_photo_retake),
                        onClick = actions.onRetakePhoto,
                        modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 12.dp),
                        height = 44.dp,
                        contentColor = MaterialTheme.colorScheme.onSurface,
                        icon = painterResource(R.drawable.ic_camera)
                    )
                }
            camera.permitted ->
                Box(frame) {
                    camera.live(
                        { file ->
                            failed = false
                            actions.onPhotoTaken(file)
                        },
                        { failed = true },
                        Modifier.fillMaxSize()
                    )
                }
            else ->
                Surface(frame, color = MaterialTheme.colorScheme.surfaceVariant) {
                    Column(
                        Modifier.fillMaxSize().padding(20.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterVertically),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Icon(painterResource(R.drawable.ic_camera), contentDescription = null, modifier = Modifier.size(36.dp))
                        Text(
                            stringResource(R.string.attendance_camera_permission),
                            style = MaterialTheme.typography.bodyMedium,
                            textAlign = TextAlign.Center
                        )
                        OutlineButton(
                            stringResource(if (camera.refused) R.string.attendance_open_settings else R.string.attendance_allow),
                            onClick = if (camera.refused) camera.onOpenSettings else camera.onAllow,
                            height = 44.dp
                        )
                    }
                }
        }
        if (failed) Banner(stringResource(R.string.attendance_photo_failed), BannerKind.Problem)
        Banner(stringResource(R.string.attendance_photo_hint), BannerKind.Good, icon = R.drawable.ic_location)
    }
}

/** Where the punch will say it was taken: finding it, the coordinates and place, or why it isn't known. */
@Composable
private fun LocationSection(location: LocationState, rules: AttendanceRules, camera: CameraAccess, onLocate: () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        FieldLabel(
            stringResource(R.string.attendance_location_title),
            stringResource(if (rules.locationRequired) R.string.attendance_required else R.string.attendance_auto)
        )
        Surface(shape = MaterialTheme.shapes.small, color = EchnoTheme.colors.infoContainer.copy(alpha = 0.5f)) {
            Row(
                Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(horizontal = 12.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(painterResource(R.drawable.ic_location), contentDescription = null, modifier = Modifier.size(22.dp))
                when (location) {
                    LocationState.Idle, LocationState.Finding -> {
                        Text(
                            stringResource(R.string.attendance_location_finding),
                            modifier = Modifier.weight(1f),
                            style = MaterialTheme.typography.bodyMedium
                        )
                        CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
                    }
                    is LocationState.Found -> {
                        FoundLocation(location.location, location.place, Modifier.weight(1f))
                        GeotaggedChip()
                    }
                    is LocationState.Failed -> {
                        Text(
                            stringResource(
                                when (location.problem) {
                                    LocationProblem.NoPermission -> R.string.attendance_location_permission
                                    LocationProblem.Unavailable -> R.string.attendance_location_unavailable
                                    LocationProblem.NoPlayServices -> R.string.attendance_location_no_play
                                }
                            ),
                            modifier = Modifier.weight(1f),
                            style = MaterialTheme.typography.bodyMedium
                        )
                        when {
                            location.problem == LocationProblem.NoPlayServices -> Unit
                            location.problem == LocationProblem.NoPermission && camera.locationRefused ->
                                TextButton(onClick = camera.onOpenSettings) { Text(stringResource(R.string.attendance_open_settings)) }
                            else -> TextButton(onClick = onLocate) { Text(stringResource(R.string.action_retry)) }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun FoundLocation(location: DeviceLocation, place: String?, modifier: Modifier) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
            stringResource(R.string.attendance_location_value, formatCoordinate(location.latitude), formatCoordinate(location.longitude)),
            style = MaterialTheme.typography.bodyMedium
        )
        val detail =
            listOfNotNull(place, location.accuracyMeters?.let { stringResource(R.string.attendance_location_accuracy, it.toInt()) })
                .joinToString(" · ")
        if (detail.isNotEmpty()) {
            Text(detail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun GeotaggedChip() {
    Tag(stringResource(R.string.attendance_geotagged), tone = TagTone.Success)
}

@Composable
private fun markProblemText(problem: MarkProblem): String = when (problem) {
    MarkProblem.PhotoMissing -> stringResource(R.string.attendance_photo_missing)
    MarkProblem.LocationMissing -> stringResource(R.string.attendance_location_missing)
    MarkProblem.ReasonMissing -> stringResource(R.string.attendance_reason_missing)
    is MarkProblem.Failed -> stringResource(R.string.attendance_save_error, problem.error.explained())
}

// Shared bits

/** A several-line text field with a counter under it, as the design draws Remarks. */
@Composable
internal fun TextArea(value: String, onValueChange: (String) -> Unit, label: String, hint: String?, max: Int) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        OutlinedTextField(
            value = value,
            onValueChange = onValueChange,
            modifier = Modifier.fillMaxWidth().heightIn(min = 96.dp).semantics { contentDescription = label },
            placeholder =
            if (hint != null) {
                { Text(hint, style = MaterialTheme.typography.bodyLarge) }
            } else {
                null
            },
            textStyle = MaterialTheme.typography.bodyLarge,
            shape = MaterialTheme.shapes.small,
            colors = formFieldColors()
        )
        Text(
            stringResource(R.string.attendance_counter, value.length, max),
            modifier = Modifier.fillMaxWidth(),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.End
        )
    }
}

@Composable
internal fun Note(text: String) {
    Text(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

@Composable
internal fun RetryNote(text: String, onRetry: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(
            text,
            modifier = Modifier.weight(1f),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        TextButton(onClick = onRetry) { Text(stringResource(R.string.action_retry)) }
    }
}

@Composable
internal fun SmallSpinner() {
    Box(Modifier.fillMaxWidth().heightIn(min = 52.dp), contentAlignment = Alignment.Center) {
        CircularProgressIndicator(Modifier.size(24.dp), strokeWidth = 2.5.dp)
    }
}

/** "23 Dec 2026" in the device's language. */
internal fun longDate(): DateTimeFormatter = DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM)

private val MaxWidth = 640.dp

@Preview(showSystemUi = true, heightDp = 1500)
@Composable
private fun MarkAttendancePreview() {
    EchnoTheme {
        MarkAttendanceContent(
            MarkAttendanceUiState(
                today = LocalDate.of(2026, 12, 23),
                tab = AttendanceTab.Mark,
                setup = MarkSetup.Ready,
                projects = listOf(ProjectOption(1, "Riverside Housing Project")),
                location = LocationState.Found(DeviceLocation(10.217, 76.4195, 8.0, null), "Kakkanad, Kerala"),
                mark = MarkForm(projectId = 1, today = Stat.Ready(null), action = ClockEventType.CheckIn),
                request = RequestForm(date = LocalDate.of(2026, 12, 22))
            ),
            MarkAttendanceActions.None,
            CameraAccess.Fake
        )
    }
}
