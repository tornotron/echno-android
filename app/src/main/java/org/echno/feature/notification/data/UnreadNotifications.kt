package org.echno.feature.notification.data

import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.update
import org.echno.core.session.SelectedOrganization

/**
 * The user's unread notification count, as last known, shared by every screen that shows it (the
 * bell on Home, the Notifications screen). Whoever reads the count from the backend, or marks
 * notifications read, tells it here, so the others follow without asking the server again.
 *
 * The count belongs to the organization it was read in: once another is selected, [count] is null
 * until that organization's count is known.
 */
@Singleton
class UnreadNotifications @Inject constructor(private val selectedOrganization: SelectedOrganization) {
    private data class Known(val organizationId: Long?, val count: Long)

    private val known = MutableStateFlow<Known?>(null)

    /** The selected organization's unread count, null while unknown. */
    val count: Flow<Long?> =
        combine(selectedOrganization.id, known) { organizationId, latest ->
            latest?.takeIf { it.organizationId == organizationId }?.count
        }.distinctUntilChanged()

    /** The server's count, just read. */
    fun set(count: Long) {
        known.value = Known(selectedOrganization.id.value, count.coerceAtLeast(0))
    }

    /** [count] notifications were marked read. Nothing to do while the count isn't known. */
    fun markedRead(count: Long) {
        val organizationId = selectedOrganization.id.value
        known.update { current ->
            if (current == null || current.organizationId != organizationId) {
                current
            } else {
                current.copy(count = (current.count - count).coerceAtLeast(0))
            }
        }
    }
}
