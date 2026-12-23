package org.echno.feature.people.ui.employees

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter
import org.echno.R
import org.echno.core.designsystem.component.EmptyState
import org.echno.core.designsystem.component.ErrorState
import org.echno.core.designsystem.component.LoadingState
import org.echno.core.designsystem.component.OutlineButton
import org.echno.core.designsystem.component.ScreenHeader
import org.echno.core.designsystem.component.Tag
import org.echno.core.designsystem.component.cardBorder
import org.echno.core.designsystem.component.formFieldColors
import org.echno.core.designsystem.theme.EchnoTheme
import org.echno.core.network.AppError
import org.echno.core.ui.LayoutWidth
import org.echno.core.ui.currentLayoutWidth
import org.echno.core.ui.messageRes
import org.echno.feature.people.domain.Employee
import org.echno.feature.people.domain.EmployeeStatus
import org.echno.feature.people.ui.InitialsAvatar
import org.echno.feature.people.ui.labelRes
import org.echno.feature.people.ui.tone

@Composable
fun EmployeeListScreen(
    onBack: () -> Unit,
    onOpenEmployee: (Long) -> Unit,
    modifier: Modifier = Modifier,
    viewModel: EmployeeListViewModel = hiltViewModel()
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    EmployeeListContent(
        uiState = uiState,
        onBack = onBack,
        onQueryChange = viewModel::setQuery,
        onStatusChange = viewModel::setStatus,
        onRetry = viewModel::retry,
        onRefresh = viewModel::refresh,
        onLoadMore = viewModel::loadMore,
        onOpenEmployee = onOpenEmployee,
        modifier = modifier
    )
}

/**
 * The employee directory: a search by name and a row of status filters over the employees, each with
 * their initials, name, job and status. The next page loads as the list nears its end; pulling down
 * refreshes. Tapping an employee opens their page.
 */
@Composable
fun EmployeeListContent(
    uiState: EmployeeListUiState,
    onBack: () -> Unit,
    onQueryChange: (String) -> Unit,
    onStatusChange: (EmployeeStatus?) -> Unit,
    onRetry: () -> Unit,
    onRefresh: () -> Unit,
    onLoadMore: () -> Unit,
    onOpenEmployee: (Long) -> Unit,
    modifier: Modifier = Modifier,
    layoutWidth: LayoutWidth = currentLayoutWidth()
) {
    val maxWidth = if (layoutWidth == LayoutWidth.Expanded) 840.dp else 640.dp
    Surface(modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            ScreenHeader(
                stringResource(R.string.people_section_employees),
                modifier = Modifier.widthIn(max = maxWidth),
                subtitle = stringResource(R.string.people_employees_subtitle),
                onBack = onBack
            ) {
                SearchField(uiState.query, onQueryChange)
                StatusFilters(uiState.status, onStatusChange)
            }
            Box(Modifier.weight(1f).widthIn(max = maxWidth)) {
                when (val results = uiState.results) {
                    EmployeeResults.Loading -> LoadingState()
                    EmployeeResults.NoAccess ->
                        EmptyState(
                            title = stringResource(R.string.people_employees_no_access_title),
                            message = stringResource(R.string.people_employees_no_access_message),
                            modifier = Modifier.navigationBarsPadding()
                        )
                    is EmployeeResults.Error ->
                        ErrorState(
                            title = stringResource(R.string.people_employees_error_title),
                            message = stringResource(results.error.messageRes()),
                            onRetry = onRetry
                        )
                    is EmployeeResults.Loaded -> {
                        val filtered = uiState.query.isNotBlank() || uiState.status != null
                        LoadedEmployees(results, filtered, onRefresh, onLoadMore, onOpenEmployee)
                    }
                }
            }
        }
    }
}

/** A search box with a clear button once something is typed. Searching happens as the user types. */
@Composable
private fun SearchField(query: String, onQueryChange: (String) -> Unit) {
    val label = stringResource(R.string.people_employees_search)
    OutlinedTextField(
        value = query,
        onValueChange = onQueryChange,
        modifier = Modifier.fillMaxWidth().semantics { contentDescription = label },
        placeholder = { Text(label, style = MaterialTheme.typography.bodyLarge) },
        trailingIcon =
        if (query.isNotEmpty()) {
            { ClearButton(onClick = { onQueryChange("") }) }
        } else {
            null
        },
        singleLine = true,
        textStyle = MaterialTheme.typography.bodyLarge,
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        shape = MaterialTheme.shapes.small,
        colors = formFieldColors()
    )
}

@Composable
private fun ClearButton(onClick: () -> Unit) {
    IconButton(onClick = onClick) {
        Icon(painterResource(R.drawable.ic_close), contentDescription = stringResource(R.string.people_employees_clear_search))
    }
}

/** "All", then each status, in a row that scrolls sideways. One is chosen at a time. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun StatusFilters(selected: EmployeeStatus?, onSelect: (EmployeeStatus?) -> Unit) {
    val options = listOf<EmployeeStatus?>(null) + EmployeeStatus.entries
    Row(
        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).selectableGroup(),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        options.forEach { status ->
            FilterChip(
                selected = status == selected,
                onClick = { onSelect(status) },
                label = {
                    Text(
                        stringResource(status?.labelRes() ?: R.string.people_employees_filter_all),
                        style = MaterialTheme.typography.labelMedium
                    )
                },
                modifier = Modifier.heightIn(min = 40.dp),
                colors =
                FilterChipDefaults.filterChipColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
                    selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                    selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
                )
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun LoadedEmployees(
    results: EmployeeResults.Loaded,
    filtered: Boolean,
    onRefresh: () -> Unit,
    onLoadMore: () -> Unit,
    onOpenEmployee: (Long) -> Unit
) {
    PullToRefreshBox(isRefreshing = results.refreshing, onRefresh = onRefresh, modifier = Modifier.fillMaxSize()) {
        if (results.employees.isEmpty()) {
            // Scrolls, so pulling it down refreshes too.
            EmptyState(
                title = stringResource(R.string.people_employees_empty_title),
                message =
                stringResource(if (filtered) R.string.people_employees_empty_filtered else R.string.people_employees_empty_message),
                modifier = Modifier.navigationBarsPadding()
            )
        } else {
            EmployeeColumn(results, onLoadMore, onOpenEmployee)
        }
    }
}

@Composable
private fun EmployeeColumn(results: EmployeeResults.Loaded, onLoadMore: () -> Unit, onOpenEmployee: (Long) -> Unit) {
    val listState = rememberLazyListState()
    // Asks for the next page once the last few rows come into view. Restarts after each page, so a page too
    // short to fill the screen still leads to the next one. A failed page waits for its Retry button.
    val autoLoad = results.canLoadMore && results.loadMoreError == null
    LaunchedEffect(listState, autoLoad, results.employees.size) {
        if (!autoLoad) return@LaunchedEffect
        snapshotFlow {
            val layout = listState.layoutInfo
            val lastVisible = layout.visibleItemsInfo.lastOrNull()?.index ?: return@snapshotFlow false
            lastVisible >= layout.totalItemsCount - LOAD_AHEAD
        }
            .distinctUntilChanged()
            .filter { it }
            .collect { onLoadMore() }
    }
    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item(contentType = "count") {
            Text(
                pluralStringResource(R.plurals.people_employees_count, results.totalCount.toQuantity(), results.totalCount),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        items(results.employees, key = { it.id }) { employee -> EmployeeRow(employee, onOpen = { onOpenEmployee(employee.id) }) }
        if (results.loadingMore || results.loadMoreError != null) {
            item(contentType = "footer") { LoadMoreFooter(results.loadMoreError, onRetry = onLoadMore) }
        }
    }
}

/**
 * Initials, the name, the job and department, and the status. Tapping it opens the employee's page.
 * TalkBack reads it as one item and says "double-tap to View Details".
 */
@Composable
private fun EmployeeRow(employee: Employee, onOpen: () -> Unit) {
    Surface(
        modifier =
        Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.large)
            .clickable(onClickLabel = stringResource(R.string.people_employee_action_view), role = Role.Button, onClick = onOpen),
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainerLowest,
        border = cardBorder()
    ) {
        Row(
            Modifier.heightIn(min = 72.dp).padding(horizontal = 16.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            InitialsAvatar(employee.name, size = 44.dp)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(employee.name, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                listOfNotNull(employee.designation, employee.department).joinToString(" · ").ifEmpty { null }?.let {
                    Text(
                        it,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            employee.status?.let { Tag(stringResource(it.labelRes()), tone = it.tone()) }
        }
    }
}

/** Under the last row: a spinner while the next page loads, or why it didn't and a way to try again. */
@Composable
private fun LoadMoreFooter(error: AppError?, onRetry: () -> Unit) {
    Box(Modifier.fillMaxWidth().heightIn(min = 72.dp).navigationBarsPadding(), contentAlignment = Alignment.Center) {
        if (error == null) {
            CircularProgressIndicator(Modifier.size(32.dp), color = MaterialTheme.colorScheme.primary)
        } else {
            Column(
                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                verticalArrangement = Arrangement.spacedBy(10.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    stringResource(R.string.people_employees_load_more_error, stringResource(error.messageRes())),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlineButton(stringResource(R.string.action_retry), onClick = onRetry, height = 48.dp)
            }
        }
    }
}

/** A count as a plural quantity: Android's plurals take an Int. */
private fun Long.toQuantity(): Int = coerceIn(0, Int.MAX_VALUE.toLong()).toInt()

/** How many rows before the end the next page is asked for. */
private const val LOAD_AHEAD = 5

private val previewEmployees =
    listOf(
        Employee(1, "Arjun Joseph", "EMP-001", "Site Engineer", "Civil", EmployeeStatus.Active, null),
        Employee(2, "Sneha Menon", "EMP-002", "HR Executive", "Human Resources", EmployeeStatus.OnLeave, null),
        Employee(3, "Rakesh Kumar", null, "Foreman", null, EmployeeStatus.Probation, null),
        Employee(4, "anil@example.com", null, null, null, null, null)
    )

@Preview(name = "Light", showSystemUi = true)
@Preview(name = "Dark", showSystemUi = true, uiMode = android.content.res.Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun EmployeeListPreview() {
    EchnoTheme {
        EmployeeListContent(
            EmployeeListUiState(
                status = EmployeeStatus.Active,
                results = EmployeeResults.Loaded(previewEmployees, totalCount = 214, canLoadMore = true, loadMoreError = AppError.Network)
            ),
            onBack = {},
            onQueryChange = {},
            onStatusChange = {},
            onRetry = {},
            onRefresh = {},
            onLoadMore = {},
            onOpenEmployee = {}
        )
    }
}
