package org.echno.feature.roles

import org.echno.feature.people.domain.AccessScope
import org.echno.feature.people.domain.PeopleAccess
import org.echno.feature.roles.domain.BoxState
import org.echno.feature.roles.domain.Grant
import org.echno.feature.roles.domain.RoleDirectory
import org.echno.feature.roles.domain.RoleLock
import org.echno.feature.roles.domain.box
import org.echno.feature.roles.domain.canChange
import org.echno.feature.roles.domain.fullBox
import org.echno.feature.roles.domain.toSend
import org.echno.feature.roles.domain.toggle
import org.echno.feature.roles.domain.toggleFull
import org.echno.feature.roles.domain.withScope
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PermissionsTest {
    private val none = emptySet<Grant>()

    @Test
    fun `ticking any box ticks view with it`() {
        assertEquals(setOf(grant("finance:read"), grant("finance:create")), none.toggle(finance, "create"))
    }

    @Test
    fun `clearing view clears the module, clearing another box leaves view`() {
        val held = setOf(grant("finance:read"), grant("finance:create"), grant("wbs:read"))

        assertEquals(setOf(grant("wbs:read")), held.toggle(finance, "read"))
        assertEquals(setOf(grant("finance:read"), grant("wbs:read")), held.toggle(finance, "create"))
    }

    @Test
    fun `a new permission covers the records view covers`() {
        val held = setOf(grant("wbs:read", AccessScope.AssignedProjects))

        assertEquals(held + grant("wbs:edit", AccessScope.AssignedProjects), held.toggle(wbs, "edit"))
    }

    @Test
    fun `full is on with everything, partly on with some, and off with nothing`() {
        assertEquals(BoxState.Off, none.fullBox(wbs))
        assertEquals(BoxState.Partial, setOf(grant("wbs:read")).fullBox(wbs))
        assertEquals(BoxState.On, setOf(grant("wbs:read"), grant("wbs:edit")).fullBox(wbs))
    }

    @Test
    fun `an action the module doesn't have has no box`() {
        assertEquals(BoxState.Unavailable, none.box(finance, "delete"))
    }

    @Test
    fun `full gives only what the user holds, then clears the module`() {
        // The user doesn't hold finance:configure.
        val given = none.toggleFull(finance, rolesAdmin)

        assertEquals(setOf(grant("finance:read"), grant("finance:create"), grant("finance:approve")), given)
        assertEquals(none, given.toggleFull(finance, rolesAdmin))
    }

    @Test
    fun `changing the records changes every permission in the module`() {
        val held = setOf(grant("wbs:read"), grant("wbs:edit"), grant("finance:read"))

        assertEquals(
            setOf(
                grant("wbs:read", AccessScope.AssignedProjects),
                grant("wbs:edit", AccessScope.AssignedProjects),
                grant("finance:read")
            ),
            held.withScope(wbs, AccessScope.AssignedProjects)
        )
    }

    @Test
    fun `view that another permission brings isn't sent`() {
        val held = setOf(grant("finance:read"), grant("finance:create"), grant("wbs:read"))

        assertEquals(setOf(grant("finance:create"), grant("wbs:read")), held.toSend())
    }

    @Test
    fun `only permissions the user holds can be given or taken`() {
        val projectsOnly = PeopleAccess(5, ME, mapOf("wbs:read" to setOf(AccessScope.AssignedProjects)))

        assertTrue(projectsOnly.canChange(none, setOf(grant("wbs:read", AccessScope.AssignedProjects))))
        assertFalse(projectsOnly.canChange(none, setOf(grant("wbs:read"))))
        assertFalse(projectsOnly.canChange(setOf(grant("finance:read")), none))
    }

    @Test
    fun `a role the user's roles can assign may be changed`() {
        val directory = RoleDirectory(rolesAdmin, listOf(adminRole("clerk"), role("clerk"), role("other")))

        assertNull(directory.lock(directory.role("clerk")!!))
        assertEquals(RoleLock.NotAssignable, directory.lock(directory.role("other")!!))
        assertEquals(RoleLock.SystemRole, directory.lock(directory.role("admin")!!))
    }

    @Test
    fun `a role the user holds keeps its permissions but can be renamed`() {
        val clerk = role("clerk", heldBy = listOf(ME))
        val directory = RoleDirectory(rolesAdmin, listOf(adminRole("clerk"), clerk))

        assertEquals(RoleLock.HeldByYou, directory.lock(clerk))
        assertTrue(directory.canEditDetails(clerk))
        assertFalse(directory.canEditGrants(clerk))
    }

    @Test
    fun `without the permission to change roles everything is read only`() {
        val clerk = role("clerk")
        val directory = RoleDirectory(access("access:read"), listOf(adminRole("clerk"), clerk))

        assertEquals(RoleLock.ViewOnly, directory.lock(clerk))
        assertFalse(directory.canEdit(clerk))
        assertFalse(directory.canAssign(clerk))
        // Inviting asks only that a role of theirs may give it.
        assertTrue(directory.canInviteWith(clerk))
    }

    @Test
    fun `everyone's role needs its own permission and is never assigned or deleted`() {
        val everyone = role("employee", system = true, baseline = true)

        assertFalse(RoleDirectory(rolesAdmin, listOf(adminRole("employee"), everyone)).canEdit(everyone))
        val allowed = RoleDirectory(access("access:edit", "access:edit-employee-role"), listOf(adminRole("employee"), everyone))
        assertTrue(allowed.canEditGrants(everyone))
        assertFalse(allowed.canAssign(everyone))
        assertFalse(allowed.mayBeDeleted(everyone))
    }

    @Test
    fun `a role with permissions the app can't read keeps them`() {
        val newer = role("clerk").copy(hasUnreadableGrants = true)
        val directory = RoleDirectory(rolesAdmin, listOf(adminRole("clerk"), newer))

        assertEquals(RoleLock.UnreadablePermissions, directory.lock(newer))
        assertFalse(directory.canEditGrants(newer))
    }
}
