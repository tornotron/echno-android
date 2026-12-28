package org.echno.feature.people.domain

/**
 * The departments the web app offers, by the value it stores. The backend keeps a department as plain text,
 * so an employee can have one that isn't here; that is shown as it is.
 */
enum class Department(val apiValue: String) {
    Engineering("engineering"),
    Construction("construction"),
    Safety("safety"),
    Quality("quality"),
    Administration("administration"),
    HumanResources("humanResources"),
    Finance("finance"),
    Procurement("procurement"),
    Planning("planning"),
    Maintenance("maintenance"),
    Security("security"),
    Operations("operations"),
    It("it"),
    Legal("legal"),
    Marketing("marketing");

    companion object {
        /** Those someone can be invited to: the backend refuses a department under three letters, so not IT. */
        val forInvitations: List<Department> = entries - It

        fun of(value: String?): Department? = entries.firstOrNull { it.apiValue == value }
    }
}
