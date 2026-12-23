package org.echno.feature.people.domain

import java.time.LocalDate

/** An employee's standing in the organization, as the backend's `EmployeeStatus` names it. */
enum class EmployeeStatus(val apiValue: String) {
    Active("active"),
    Probation("probation"),
    OnLeave("onLeave"),
    Suspended("suspended"),
    Inactive("inactive"),
    Resigned("resigned"),
    Terminated("terminated")
}

/** An employee as the directory lists them. Details the backend left out are null. */
data class Employee(
    val id: Long,
    val name: String,
    /** The code the organization gives them ("EMP-042"). */
    val code: String?,
    val designation: String?,
    val department: String?,
    val status: EmployeeStatus?,
    val photoUrl: String?
)

/** One employee's page: who they are, their work, and how to reach them. */
data class EmployeeDetail(
    val employee: Employee,
    val email: String?,
    val phone: String?,
    val joiningDate: LocalDate?,
    val managerId: Long?,
    val managerName: String?,
    val gender: String?,
    val bloodGroup: String?,
    val qualification: String?,
    val experienceYears: Int?,
    val skills: List<String>
)

/** One page of the directory; [isLast] when there are no more. [totalCount] matches the filters. */
data class EmployeePage(val employees: List<Employee>, val isLast: Boolean, val totalCount: Long)
