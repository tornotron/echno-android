package org.echno.feature.roles.domain

import org.echno.feature.people.domain.AccessScope
import org.echno.feature.people.domain.PeopleAccess

/** The actions every area shares, which are the columns of the permission table. */
object CommonAction {
    const val VIEW = "read"
    const val CREATE = "create"
    const val EDIT = "edit"
    const val DELETE = "delete"
    const val APPROVE = "approve"

    /** In the order the table shows them. */
    val columns = listOf(VIEW, CREATE, EDIT, DELETE, APPROVE)
}

/** The area this screen itself is about. The backend never lets the baseline role hold anything on it. */
const val ACCESS_AREA = "access"

/**
 * One module of the app a role can reach, a row of the permission table. [actions] are those the backend
 * checks; giving any other would do nothing, so it isn't offered. [scopes] are the records a permission on
 * it can cover, everything first.
 */
data class PermissionArea(val id: String, val label: String, val actions: Set<String>, val scopes: List<AccessScope>) {
    /** What it offers beyond the table's columns, such as certifying a bill. */
    val moreActions: List<String> get() = actions.filterNot { it in CommonAction.columns }

    val hasMore: Boolean get() = moreActions.isNotEmpty() || scopes.size > 1
}

/** Areas listed together ("Projects", "Money"). */
data class PermissionSection(val name: String, val areas: List<PermissionArea>)

/** A box in the permission table. */
enum class BoxState { Unavailable, Off, Partial, On }

fun PeopleAccess.canGive(grant: Grant): Boolean = grants[grant.permission].orEmpty().let { AccessScope.All in it || grant.scope in it }

/** Whether the user may turn one set of permissions into another: they hold everything added or taken. */
fun PeopleAccess.canChange(before: Set<Grant>, after: Set<Grant>): Boolean =
    (before - after).all { canGive(it) } && (after - before).all { canGive(it) }

fun Set<Grant>.holds(area: PermissionArea, action: String): Boolean = any { it.area == area.id && it.action == action }

/** The records the role reaches in an area; more than one when its permissions there differ. */
fun Set<Grant>.scopesIn(area: PermissionArea): Set<AccessScope> =
    filter { it.area == area.id && it.action in area.actions }.mapTo(mutableSetOf()) { it.scope }

/** How many of the areas the role can do anything in. */
fun Set<Grant>.reached(areas: List<PermissionArea>): Int = areas.count { area -> area.actions.any { holds(area, it) } }

fun Set<Grant>.box(area: PermissionArea, action: String): BoxState = when {
    action !in area.actions -> BoxState.Unavailable
    holds(area, action) -> BoxState.On
    else -> BoxState.Off
}

/** The Full box: on when the role holds all the area offers, partly on when it holds some. */
fun Set<Grant>.fullBox(area: PermissionArea): BoxState {
    val held = area.actions.count { holds(area, it) }
    return when {
        area.actions.isEmpty() -> BoxState.Unavailable
        held == 0 -> BoxState.Off
        held == area.actions.size -> BoxState.On
        else -> BoxState.Partial
    }
}

/**
 * Ticks or clears one box. Any permission brings View with it, as the backend has it, so clearing View
 * clears the area. A new permission covers the same records View does.
 */
fun Set<Grant>.toggle(area: PermissionArea, action: String): Set<Grant> = when {
    !holds(area, action) -> this + newGrants(area, action)
    action == CommonAction.VIEW -> without(area)
    else -> filterNotTo(mutableSetOf()) { it.area == area.id && it.action == action }
}

/** Ticks everything in the area the user may give; when that is already held, clears the area. */
fun Set<Grant>.toggleFull(area: PermissionArea, access: PeopleAccess): Set<Grant> {
    val added = area.actions.filterNot { holds(area, it) }.map { newGrants(area, it) }.filter { access.canChange(this, this + it) }
    return if (added.isEmpty()) without(area) else this + added.flatten()
}

/**
 * Makes everything the role holds in the area cover [scope]. A permission the backend doesn't check yet
 * can't be given again with another scope, and leaving it would keep View on the old one, so it goes.
 */
fun Set<Grant>.withScope(area: PermissionArea, scope: AccessScope): Set<Grant> {
    val kept = filter { it.area == area.id && (it.action in area.actions || it.action == CommonAction.VIEW) }
    return without(area) + kept.map { it.copy(scope = scope) }
}

/** With View beside every other permission, as the backend stores them. */
fun Set<Grant>.withViews(): Set<Grant> = this + map { it.copy(action = CommonAction.VIEW) }

/**
 * What to send. View that another permission brings anyway is left out: the backend adds it, and would
 * refuse it by name in an area where it doesn't check View yet.
 */
fun Set<Grant>.toSend(): Set<Grant> {
    val others = filterNot { it.action == CommonAction.VIEW }
    val implied = others.mapTo(mutableSetOf()) { it.copy(action = CommonAction.VIEW) }
    return others.toSet() + (this - implied)
}

private fun Set<Grant>.without(area: PermissionArea): Set<Grant> = filterNotTo(mutableSetOf()) { it.area == area.id }

private fun Set<Grant>.newGrants(area: PermissionArea, action: String): Set<Grant> {
    val viewed = filter { it.area == area.id && it.action == CommonAction.VIEW && it.scope in area.scopes }.map { it.scope }
    return viewed.ifEmpty { listOf(AccessScope.All) }.flatMapTo(mutableSetOf()) {
        listOf(Grant(area.id, CommonAction.VIEW, it), Grant(area.id, action, it))
    }
}
