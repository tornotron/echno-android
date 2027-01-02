# People Module: Discovery and Backend Gap Analysis

**Date:** 2026-12-16
**Status:** discovery only. Nothing was implemented; implementation waits for approval of the scope
and answers to the questions in §12.
**Reference design:** `Echno People Workforce Dashboard.png` (and `Echno Attendance Site Check-In.png`)
from the Echno Mobile UI set.

I read the code in four repos: `echno-android` (branch `peoples-module`, the same as `development`),
`echno-backend` (`development`), `echno-web`, and the `echno-core` client the web app uses. The local
`echno-core` checkout is at 9.0.0 but the web app pins 11.3.0, so I read the 11.3.0 copy in
`echno-web/node_modules`.

Path shorthand: **AND/** = `echno-android/app/src/main/java/org/echno/`,
**BE/** = `echno-backend/src/main/java/org/tornotron/echno_backend/`, **WEB/** = `echno-web/`.

---

## 1. Executive summary

**What already exists in the backend and works:**

- **Employees:** list (paged, with search, status and department filters), detail, update with
  field-level rules, delete, reporting manager, org roles.
- **Adding people:** by invite code.
- **Attendance:** check-in/out with photo and GPS, regularization, settings, shifts, approvals,
  monthly summary per employee.
- **Leave:** this is the most complete part. Policies, balances (stored, with accrual), requests, a
  multi-step approval chain, calendar, on-leave count, holidays and notifications.

The web app already runs all of this under **Workforce → Employees / Employee Leave** and
**My Attendance**.

**What is missing entirely:**

- **Employee groups:** no entity, table, endpoint or web screen.
- **Workforce categories** (Site / Office / Contractors / Others): no field anywhere.
- **Contracts** (for employment), **Training**, and **Workforce Reports**. The web "Learning" page is
  a hidden mock with hardcoded courses.
- **Configurable roles and permissions:** there is a draft spec, but no code.
- **Org-wide attendance figures:** no daily summary, no headcount "as of" a date, no history and no
  week-over-week comparison.

**What needs changing:**

- **A security defect:** an HR admin can grant themselves `system-admin`
  (`EmployeeService.assignOrgRole` doesn't check the role being granted).
- **On-leave count:** restricted to system-admin and HR admin, while the employee count is also open
  to project managers.
- **Two places say whether someone is on leave, and only one is used.** `EmployeeStatus.onLeave` is
  never set; approved leave is only written to `leave_calendar`.
- **Absent days are never recorded.** The `autoMarkAbsentAfterHours` setting has no job behind it,
  and `AttendanceService.markLeave` is never called.

**Can the current backend feed the dashboard?** About half of it:

| Figure | Supported today? |
|---|---|
| Total Employees | Yes |
| On Leave | Yes |
| Leave Requests | Yes |
| Leave Balance | Yes |
| On Site | No |
| Workforce Overview | No |
| Today's Attendance (%, present/total, vs last week) | No |
| Employee Groups | No |

**On Android:** no People code exists yet. People is a "Coming soon" row in the Menu
(`MenuFeature.People`).

---

## 2. Reference screenshot breakdown

| # | Element | What it shows | Notes |
|---|---|---|---|
| 1 | App header | Echno logo; bell with an amber unread dot; "AR" initials avatar | Already built on Android: `ScreenHeader` (core/designsystem/component/Header.kt), Home's `NotificationBell` (private in feature/home/ui/HomeScreen.kt:260), the account avatar menu |
| 2 | Page title | Serif "People"; subtitle "Manage employees, attendance, leaves" (cut off by the dropdown) | |
| 3 | Section dropdown | Shown **open**, "Employees" ticked; 9 options with icons: Employees, Groups, Attendance, Leaves, Organisation, Roles & Permissions, Contracts, Training, Workforce Reports | An overlay menu anchored under the pill |
| 4 | Add Employee | Navy pill with a plus icon, top right | The backend has no direct create (see §6.1) |
| 5 | Figure cards | Total Employees 214, On Site 187, **one card hidden behind the dropdown**, On Leave 12 (red icon) | The hidden card's contents can't be read |
| 6 | Shortcut tiles | Employees (selected, tinted), Attendance, **at least one hidden tile**, Leaves, Groups | |
| 7 | Workforce Overview | Doughnut with 214 in the centre; legend Site Workforce 112, Office Staff 56, Contractors 28, Others 18 | |
| 8 | Today's Attendance | 87%, "Present (187 / 214)", "↑ 3% vs. last week", 5-bar green mini chart | What the 5 bars mean isn't defined |
| 9 | Leave Requests | 3 rows: initials, name, leave type · dates, status pill (Pending amber, Approved green); "View All" | |
| 10 | Leave Balance (This Year) | Chevron; 4 rows with icon, type, "used / total days" and a bar | **This can't be one real person's balance.** The default policies give Maternity only to FEMALE and Paternity only to MALE employees (`LeavePolicyDefaultsSeeder`), so no one has both. The card is illustrative. |
| 11 | Employee Groups | 5 tiles: icon, name, count (Site 112, Office 56, Contractors 28, Consultants 10, Vendors 8); "View All" | The example numbers line up with the doughnut: Consultants + Vendors = 18 = "Others". That **suggests** the overview is the top 3 groups plus "Others", but nothing in code establishes it (question Q2). |
| 12 | Bottom bar | Home, Projects, raised Scan, Notifications, Menu; **no tab selected**; no back arrow | **This conflicts with the current Android rule** that a screen opened from a section covers the bar and has a back arrow. The Attendance check-in mockup shows both a back arrow and the bar (question Q11). |

The example numbers are consistent with each other (112+56+28+18 = 214; 187/214 = 87.4%), but none
of them should be hardcoded.

---

## 3. Existing Android architecture

**Structure** (documented in `docs/architecture.md`): one activity, Compose with Material 3,
Navigation 3 with a back stack the app owns, Hilt, Retrofit + kotlinx.serialization, `safeApiCall`
returning `ApiResult<T>`, and a sealed `UiState` per screen. Each feature has `data/`, `domain/` and
`ui/` packages; the Profile feature is the reference example.

**Navigation:**

- **Routes and host:** all routes are in AND/navigation/EchnoRoutes.kt; the host is
  AND/navigation/EchnoNavDisplay.kt.
- **Main sections:** listed in `TopLevelDestination`. `showTopLevel` keeps Home at the bottom of the
  stack.
- **How People is reached today:** Menu → `MenuFeature.People` → `ComingSoon(feature)`. The
  documented procedure when a module lands is to remove it from `MenuFeature` and give its row the
  real route.

**Other places that should open People:**

- Home quick actions `ManageWorkforce`, `MarkAttendance` and `RequestLeave`
  (AND/feature/home/ui/QuickAction.kt) currently open `QuickActionComingSoon`.
- Notifications keep a `NotificationSubject` (backend `entityType`/`entityId`) for leave
  notifications. These should open the leave request detail screen.

**Networking:**

- `AuthInterceptor`, `OrganizationInterceptor` (sets `X-Organization-Id`), `TokenAuthenticator`,
  and `PageDto`.
- Calling `/web` paths is an established practice where those are the only paths that exist (see
  the comments in `HomeApi`).

**Patterns to reuse:**

- `Stat<T>` with Loading / Ready / NoAccess (403) / Failed, per figure
  (AND/feature/home/ui/HomeViewModel.kt:33). This fits a dashboard whose figures depend on role. It
  is internal to Home today; it should move to `core/ui` when People uses it.
- Pull-to-refresh, plus a quiet reload when the screen returns after more than a minute
  (HomeScreen).
- `ComingSoonTag` / `SmallComingSoonTag` for figures the backend can't give yet.
- Small Home helpers to promote to shared code: `FillBar`, `IconTile`, `SectionTitle`, `LinkText`,
  `FigureChip` (HomeStyle.kt).
- Design-system pieces: `Tag`, `ProgressBar`, `SectionHeader`, `DetailCard`, `FormField`,
  `ChoiceTrack`, `PrimaryButton`, and the Loading/Empty/Error state views.
- `currentLayoutWidth()` for phone versus tablet layouts.

**What's missing on Android:**

- **The signed-in user's employee record and org roles.** Android currently relies on 403 responses
  only. The backend endpoint for this is `GET /api/v1/user/web/employees`; pick the record whose
  organization is the selected one. That is how the web client's `useCurrentUserEmployee` works.
- **Multipart uploads, camera and location.** The manifest only requests INTERNET. These are needed
  for marking attendance.
- **Charts.** There is no chart library; the doughnut and bar chart would be drawn with Compose
  `Canvas`, which needs no new dependency.
- **Images.** There is no image loading library; `profilePictureUrl` would need one, such as Coil.

**Live updates:** there is no push, WebSocket or SSE for these domains (the backend's SSE is
chat-only). Home uses polling on resume plus pull-to-refresh; People should do the same.

---

## 4. Existing web implementation

| Area | Web? | What users can do | Calls (all through `echno-core`) | Rules worth keeping |
|---|---|---|---|---|
| **Employees** | Yes: `/workforce/employees` (overview + charts), `employee-management` list, `[id]` detail, `[id]/edit` | Overview figures (by status, department, tenure, growth); list; detail; edit; assign or remove manager; assign org roles (Assign Role dialog); delete | `/employee/web`, `/employee/web/paginated`, `/employee/web/{id}`, `/employee/web/managers`, `…/subordinates`, `/employee/web/{id}/roles` | The overview is computed in the browser from `GET /employee/web` (at most 500 rows). Departments come from a fixed 15-value list in core (`Department`). The roles offered come from `WEB/lib/rbac/assignable-org-roles.ts`, which holds back ORG_MANAGER and QA_ENGINEER. |
| **Add employee** | Yes: `/workforce/employees/invitations/new` (`features/invitation/components/invitation-form.tsx`) | Create an invite code (+ QR) carrying employee code, name, email, phone, designation, department, salary, manager, shift, status, max uses, validity | `POST /invitation/web/generateCode/organizationId/{id}`; invited person redeems with `POST /invitation/web/validate/userId/{userId}` | **There is no direct create.** Android already redeems invite codes (feature/organization/ui/join). |
| **Groups** | No | n/a | n/a | n/a |
| **Attendance** | Yes: My Attendance (`mark`, `history`, `regularizations`, Away From Site `approvals`, `settings` for admins only) | Check in/out with photo and GPS, history, regularization requests, away-from-site approvals, settings | `/attendance/web/*`, `/attendance-regularizations/web/*`, `/attendance-settings/web`, `/shift-timings/web` | Away From Site deliberately has no role gate, because a manager with no admin role can still be the approver |
| **Leaves** | Yes: My Leaves + Apply (everyone); Employee Leave (Requests, Calendar, Balance, Policies, Holidays) for managers and admins | Apply, withdraw, cancel; approve, reject, delegate; adjust balances; manage policies and holidays | `/leave-*/web/*` | Three dashboards (Employee / Manager / Admin) chosen by role tier. **Balance shown as used / (annualQuota + carryForwardFromPrevious)**, per `WEB/features/leave/lib/leave-balance-figures.ts`. PENDING_APPROVAL is shown as "Pending" (`leave-status-label.ts`). |
| **Organisation** | Partly: `/organizations/[id]` has an employee hierarchy tree (`EmployeeTreeNode`) built from `managerId` | View and edit the organization; see the reporting tree | `/organization…`, employee list | Departments are not entities |
| **Roles & Permissions** | Partly: the Assign Role dialog on the employee detail page | Add or remove backend org roles | `/employee/web/{id}/roles`, `/keycloakGroup/web/assignRole` | No permission matrix on this branch |
| **Contracts** | No (employment). `/third-party/sub-contracts` and finance billing contracts are vendor and client contracts, not employment | n/a | n/a | n/a |
| **Training** | Mock only: `/learning` is hidden from the sidebar and uses hardcoded data. Toolbox Talks (safety talks with attendees) is real. | n/a | `/toolbox-talks/web` | n/a |
| **Workforce Reports** | No (only the in-browser charts on the Employee overview) | n/a | n/a | n/a |
| **Labour** | Yes: `/third-party/labour` | CRUD for site workers who don't have accounts | `/labour/web` | Separate from `Employee`; has no attendance |

**Where the web app and backend disagree:**

1. **Two different "OrgRole" lists.** echno-core's `OrgRole` has about 45 job families (MASON,
   CONTRACTOR, CONSULTANT, VENDOR, DIRECTOR, SITE_MANAGER…), but the backend `OrgRole`
   (BE/common/enums/OrgRole.java) has 9. The backend can only store those 9, so "Contractors",
   "Consultants" and "Vendors" can't be represented as roles.
2. **Role tiers differ.** On the web, "admin" means SYSTEM_ADMIN or DIRECTOR, and HR_ADMIN counts as
   "manager". On the backend, `hr-admin` is a full personnel and leave admin (org-wide requests,
   policies, balances). DIRECTOR and SITE_MANAGER don't exist on the backend at all.
3. **Department** is free text (3–50 characters) on the backend but a fixed list on the web.
4. **Bulk employee import:** the spec `docs/specs/2026-10-23-bulk-employee-onboarding.md` says
   "implemented", but the code is only on the **unmerged local branch `feat/bulk-employee-creation`**.

---

## 5. Backend feature inventory

| Feature | Status | Existing implementation | Action |
|---|---|---|---|
| Employee listing | Complete | `GET /api/v1/employee/web/paginated?search&status&department` (name order; system-admin, hr-admin, project-manager); `GET /api/v1/employee` (paged); `GET /employee/web/lookup` (safe fields for pickers, any member) | None. Small fix: an invalid `status` hits `EmployeeStatus.valueOf` (EmployeeService.java:317) → error instead of an empty result or 400 |
| Employee detail | Complete | `GET /api/v1/employee/{id}` (the employee themself, or system-admin / hr-admin / project-manager). Salary only shown to admins and to the employee themself (`EmployeeDto.getSalary`) | None |
| Employee creation | **Partial** | `POST /api/v1/employee` is `denyAll()` (#675). Invite code: `POST /api/v1/invitation/web/generateCode/organizationId/{orgId}` (system-admin, hr-admin). `joinOrganization` needs an existing user | Decide (Q14). Direct create = merge or finish the `feat/bulk-employee-creation` onboarding service |
| Employee update | Complete | `PATCH /api/v1/employee/{id}`: a person can change their own name, phone, email and date of birth; other fields need system-admin or hr-admin (`EmployeePatchFieldScope`) | None |
| Deactivate / terminate | Partial | Set `status` via PATCH (terminated, resigned, inactive, suspended…). `DELETE` is a hard delete plus removal from the Keycloak group. No exit date. | Recommend deactivation over delete on mobile; consider `exit_date` (§8) |
| Reporting line | Complete | `PUT/DELETE /employee/web/employeeId/{id}/manager…`, `GET …/managerId/{id}/subordinates`, `GET /employee/web/managers` | None |
| Org role assignment | Complete, **with a security defect** | `POST/DELETE /employee/web/{id}/roles` (system-admin, hr-admin); `/keycloakGroup/web/assignRole` (system-admin) | **Fix**: an HR admin can grant `system-admin` (spec 2026-10-27 §2.1) |
| Groups | **Missing** | none | Implement after Q1 |
| Workforce category | **Missing** | none (department, designation and `Labour.employmentType` are separate things) | Implement after Q2 |
| Attendance records | Complete | `POST /attendance/check-in`, `/clock-event` (multipart: `data` JSON + photo); `GET /attendance/employee/{id}?startDate&endDate` (paged); `GET /attendance/project/{id}?date&status&approvalStatus&search` (paged; system-admin, hr-admin, project-manager); `POST /{id}/approve`; `/pending-approvals[/count]`; `/mark-absent`; `DELETE` | None for record screens |
| Attendance summary | Partial | `GET /attendance/summary/{employeeId}?month&year` (one employee) | **Org-wide daily and history figures missing** |
| Regularization | Complete | `/attendance-regularizations/{request, request-by-date, calendar, {id}/process, pending}` | None |
| Shifts / settings / movements | Complete | `/shift-timings`, `/attendance-settings`, `/movement-records` | None |
| Leave policies (types) | Complete | `/leave-policies` CRUD (create is system-admin only), `/employee/{id}` returns the policies that apply to that employee (gender and length of service) | None |
| Leave balances | Complete | `GET /leave-balances/employee/{id}/summary?year` (`leaveSecurity.canViewEmployeeBalances`: self, admins, people in the approval chain); stored `leave_balance` rows with opening, accrued, used, pending, carry-forward; transactions; adjust; recalculate | None |
| Leave requests | Complete | `POST /leave-requests?employeeId` (draft, or submit straight away); `GET /request-id/{requestId}` (service checks who may read it); `GET /employee-id/{employeeId}` (self only); `GET /organization-id/{organizationId}` (system-admin, hr-admin; newest first; **no status filter**); `/pending-approvals[/count]`; submit, cancel, withdraw; `/conflicts`; `/calculate-days` | Optional: status filter on the org listing |
| Leave approvals | Complete | `/leave-approvals/requests/{id}/{approve, reject, delegate, history, chain, can-approve}`; chain = reporting manager → HR admin → system admin depending on policy (`LeaveApproverRole`) | None |
| Leave calendar / on-leave count | Complete | `/leave-calendar/{organization, department, employee/{id}, team, grouped}`, `GET /leave-calendar/count?date` → `{"count":n}` (system-admin, hr-admin) | Consider opening the count to project-managers (Q17) |
| Leave validation | Complete | Start ≤ end, advance notice, how far ahead, min/max days, half-day allowed, balance, overlaps, all-non-working-days (`LeaveRequestValidator`) | **`requiresAttachment` / `attachmentRequiredAfterDays` are stored but I found no enforcement** (only in policy CRUD); confirm before relying on it |
| Holidays / working week | Complete | `/holidays/year/{y}`, `/holidays/working-week` | None |
| Notifications (leave) | Complete | `NotificationType` LEAVE_* events; Android already shows them | Deep-link only |
| Organisation | Partial | Organization CRUD; hierarchy derivable from `manager_id`; department is free text | Departments as entities: optional |
| Roles & Permissions (configurable) | **Missing** (spec draft: `docs/specs/2026-10-27-roles-and-permissions-backend.md`, "No code written") | 9-value enum, about 457 role-based guards | Out of scope for People v1; read-only view and role assignment are possible now |
| Contracts (employment) | **Missing** | Only vendor sub-contracts and `Labour.employmentType=CONTRACT` | Implement after Q12 |
| Training | **Missing** | Toolbox Talks (safety talks + attendees) only | Implement after Q13 |
| Workforce Reports | **Missing** | Per-employee monthly attendance summary only; PDF engine exists (`pdfGeneration`) | Implement after Q16 |
| Dashboard aggregation | **Missing** | Home does the same thing by calling several endpoints | New endpoint (§7.1) |
| Labour (workers without accounts) | Complete CRUD | `/api/v1/labour` (system-admin, hr-admin); no attendance or leave | Decide whether it counts towards People (Q3) |

---

## 6. Missing backend requirements

### 6.1 Add Employee (the button on the dashboard)

- **Today:** invite codes only. The admin creates a code with the person's details; the person signs
  up, then redeems the code (Android's Join Organization screen already does this).
- **What Android needs either way:** a form matching `InviteCodeGenerationDto`. Required: designation
  and department (3–50 characters), status. Also: manager (required unless the org has no active
  employee; must be an active employee holding a manager role). Optional: shift, salary, employee
  code, name, email, phone, maxUses (1–1000), validityDays (1–365). Show the code with a share sheet;
  a QR code would need a library.
- **If you want true direct creation:** the onboarding service on `feat/bulk-employee-creation`
  creates the Keycloak user with a pending password; it needs merging and a single-employee endpoint.
  That's a new endpoint, and the branch carries a migration (`employee_import_batch`). Business
  decision: Q14.

### 6.2 Employee Groups (dashboard, Groups screen)

- **Missing:** the group entity, membership, the CRUD endpoint, member listing, and counts per group.
- **Needs:** new tables (§8) and endpoints (§7.3).
- **Rules to settle (Q1):** what a group means, whether one employee can be in several groups,
  whether groups carry permissions, and who manages them.
- **Recommendation:** groups should **not** carry permissions in v1, because authorization is
  org-role based and a second permission source would conflict with the configurable-roles spec.

### 6.3 Workforce Overview categories

- **Missing:** a classification field.
- **Two ways to model it:**
  - (a) Derive it from groups (top N + "Others"). Only works if each employee is in exactly one group.
  - (b) A dedicated single-valued `workforce_category` on `employee` (SITE / OFFICE / CONTRACTOR /
    OTHER), separate from groups.
- Also decide whether `Labour` rows count as Site Workforce (Q3).
- Either way, the dashboard endpoint should do the counting.

### 6.4 On Site / Present / attendance %

- **The data exists:** clock events record type, time, `isWithinGeofence` and project. There is one
  row per employee, project and day.
- **What's missing:**
  1. An org-wide count for a date.
  2. Counting each person once across projects.
  3. The headcount used as the denominator.
  4. History.
- **Things that affect the definitions:**
  - **Status during the day is misleading.** Until enough hours are logged, someone who has checked
    in has status `PENDING_REGULARIZATION` (AttendanceCalculationService.java:122). So "present" has
    to mean "has a `MORNING_CLOCK_IN` on the date", not `status == PRESENT`.
  - **Every record starts as `approvalStatus = PENDING`** (AttendanceService.java:338). Decide whether
    pending days count (Q6).
  - **Absent and on-leave days are not recorded as attendance rows.** There is no auto-absent job,
    and `markLeave` is never called. So absent = active headcount − present − on leave.
  - **"On Site"** could be "clocked in and not clocked out, inside the geofence". It is not the same
    as "present" (Q5).

### 6.5 Week-over-week and the mini chart

- **Missing:** daily history.
- **Can't be rebuilt today.** Past headcounts can't be reconstructed: there is no exit date, status
  changes aren't stored for employees, and deletes are hard deletes.
- **Options:** compute "present" from history (possible from `attendance`) but take the denominator
  from today's headcount (inaccurate), **or** add a daily snapshot table (§8, recommended if this
  figure matters).
- **Rule to settle (Q7):** same weekday last week, or 7-day average? And what are the 5 bars?

### 6.6 Leave dashboard cards

- **Requests:** existing endpoints cover each role. Optional: a `status` filter and `sort` on
  `GET /leave-requests/organization-id/{organizationId}`.
- **Balance:** the existing summary endpoint covers it. Rules to settle: whose balance (Q8), and
  which number is the denominator. Recommendation: the web's annualQuota + carryForward.

### 6.7 Authorization fixes

1. **Must fix:** validate which roles a caller may grant in `EmployeeService.assignOrgRole`, refuse
   grants to oneself, and always keep one system-admin (spec §2.1). Do this before Android exposes
   role assignment.
2. **Optional:** allow project-managers to read `GET /leave-calendar/count` and the new dashboard's
   on-leave figure, so a manager's dashboard isn't half empty (Q17).

### 6.8 Contracts, Training, Reports

All three are greenfield. Each needs a domain model, Liquibase changesets, endpoints and web parity
first. Recommendation: show them as Coming soon in the dropdown for People v1.

---

## 7. Proposed API contracts (proposals only)

### 7.1 People dashboard

`GET /api/v1/people/dashboard?date=2026-12-16` (plus a `/web` twin)

- **Who can call it:** any member of the organization (`isMemberOfCurrentTenant`). Each section is
  filled in only when the caller's role allows it, and is otherwise returned as
  `{"access":"DENIED"}`. One call then serves every role, and Android maps each section onto its
  existing `Stat` states.
- **`date`:** the site-local date. The backend stores dates without a time zone, so the client sends
  "today".

```json
{
  "date": "2026-12-16",
  "headcount": { "access": "OK", "total": 214, "countedStatuses": ["active","probation"] },
  "onLeave":   { "access": "OK", "count": 12 },
  "onSite":    { "access": "OK", "count": 187, "asOf": "2026-12-16T10:42:00" },
  "attendance": {
    "access": "OK",
    "present": 187, "expected": 214, "percentage": 87.4,
    "previousPeriodPercentage": 84.4, "changePoints": 3.0,
    "trend": [ {"date":"2026-12-10","percentage":82.1}, {"date":"2026-12-11","percentage":85.0},
               {"date":"2026-12-12","percentage":86.2}, {"date":"2026-12-15","percentage":84.9},
               {"date":"2026-12-16","percentage":87.4} ]
  },
  "workforceMix": {
    "access": "OK", "total": 214,
    "categories": [ {"key":"SITE","label":"Site Workforce","count":112},
                    {"key":"OFFICE","label":"Office Staff","count":56},
                    {"key":"CONTRACTOR","label":"Contractors","count":28},
                    {"key":"OTHER","label":"Others","count":18} ]
  },
  "groups": { "access": "OK", "items": [ {"id":"…","name":"Site","icon":"HARD_HAT","memberCount":112} ] },
  "pendingLeaveApprovals": { "access": "OK", "count": 2 }
}
```

- **Left out on purpose:** leave requests and the caller's balance. Both already have role-correct,
  paged endpoints; folding them in would duplicate the leave security checks.
- **Implementation notes:** grouped count queries (`COUNT(DISTINCT employee_id)`) over `attendance`
  joined to `clock_event`, and a headcount by status. Read-only, with a short cache (Redis is already
  set up) keyed by organization and date.

### 7.2 Optional changes to existing endpoints

- `GET /api/v1/leave-requests/organization-id/{organizationId}`: add `status` (repeatable) and `from`/`to`.
- `GET /api/v1/employee/web/paginated`: add `groupId`, `category`, `managerId`; return 400 on an
  unknown status.
- `GET /api/v1/leave-calendar/count`: add `project-manager` if Q17 says yes.

### 7.3 Groups (if approved)

| Method | Path | Who | Body / params |
|---|---|---|---|
| GET | `/api/v1/employee-groups` | member | `?includeInactive` → `[{id,name,description,icon,memberCount,active,displayOrder}]` |
| POST | `/api/v1/employee-groups` | system-admin, hr-admin | `{name (2–50, unique per org, case-insensitive), description ≤255, icon (enum), displayOrder}` |
| PATCH | `/api/v1/employee-groups/{id}` | system-admin, hr-admin | partial fields |
| DELETE | `/api/v1/employee-groups/{id}` | system-admin, hr-admin | deactivates |
| GET | `/api/v1/employee-groups/{id}/members` | system-admin, hr-admin, project-manager | paged; `EmployeeLookupDto` rows |
| PUT | `/api/v1/employee-groups/{id}/members` | system-admin, hr-admin | `{add:[employeeId], remove:[employeeId]}`; must be same-org employees |

### 7.4 Current employee (Android convenience)

`GET /api/v1/user/web/employees` already works. Optional: a mobile twin `GET /api/v1/employee/me`,
returning `EmployeeDto` for the current organization, so the app doesn't have to filter the list
itself.

---

## 8. Database changes

**Mandatory (only if the feature is approved):**

| Change | Why | Depends on it |
|---|---|---|
| `employee_group` (id UUID, organization_id FK NOT NULL, name, description, icon, display_order, is_active, created/updated audit); unique `(organization_id, lower(name))`; index `(organization_id)` | Groups | Groups screen, dashboard tiles |
| `employee_group_member` (group_id FK, employee_id FK, organization_id, added_at); PK `(group_id, employee_id)`; index `(employee_id)`; cascade on employee delete | Membership | Same |
| `employee.workforce_category` VARCHAR + CHECK, nullable, index `(organization_id, workforce_category)` (**only if Q2 picks the dedicated field**) | Doughnut | Workforce Overview |
| Index `attendance (organization_id, attendance_date)` STORING `(employee_id)` | Daily counts across the org; today there are only separate `org` and `(project, date)` indexes | Dashboard attendance figures |
| Index `employee (organization_id, status)` | Headcount; today only a `status` index exists | Total Employees |

**Optional improvements:**

- `attendance_daily_snapshot` (organization_id, date, headcount, present, on_site, on_leave; unique
  `(org, date)`), written by a nightly job. Gives accurate history and week-over-week figures.
- `employee.exit_date` (filled when status becomes terminated or resigned) for "headcount as of a
  date". Prefer deactivation over `DELETE`.
- Department as an entity, which would make the web's fixed list real data.
- Contracts and Training tables, once Q12 and Q13 are answered.

The newest changeset is `v4.0/137-…`, so new files would continue from 138, included from
`db.changelog-master.xml`. New tenant entities need `organization_id` plus the `orgFilter` (see
`TenantScopedEntity`).

---

## 9. Android screens

**A. Dashboard, v1 (works with today's backend plus Coming soon):**

- **People Dashboard:**
  - Header, title, dropdown, and the Add Employee button (shown only to system-admin or hr-admin,
    based on the employee's `orgRoles`).
  - Total Employees: count from `paginated?status=active&pageSize=1`.
  - On Leave: `/leave-calendar/count?date=today`.
  - On Site, Workforce Overview, Today's Attendance and Groups: Coming soon until §7.1 exists.
  - Leave Requests by role: admin → org list (newest 3); manager → pending approvals; employee →
    own requests.
  - Leave Balance: the signed-in employee's `/leave-balances/employee/{id}/summary`, measured as
    used / (annualQuota + carryForward).
  - Each figure loads, gets refused (403 → hidden or "Not available") or fails on its own.
  - Pull to refresh and reload on return, like Home.
  - No employee record (403 on the leave endpoints) → the same message Notifications uses.

**B. Submodules (complete implementation):**

| Screen | What it does | Backend |
|---|---|---|
| Employees list | Search, status and department filters, paging, avatar/name/designation/status | `/employee/web/paginated` |
| Employee detail | Profile, manager, roles, shift, salary (if visible), projects | `/employee/{id}` |
| Edit employee | Fields depend on role (`EmployeePatchFieldScope`) | `PATCH /employee/{id}` |
| Add employee (invite) | Form → code → share; list of invites | `/invitation/web/*` |
| Leaves: requests list and detail | Tabs by role; approve, reject, delegate; history and chain | `/leave-requests/*`, `/leave-approvals/*` |
| Apply for leave | Policy picker, dates and half-days, day calculation, conflicts, draft or submit | `/leave-policies/employee/{id}`, `/calculate-days`, `/conflicts`, `POST /leave-requests` |
| My balance and transactions | Bars by policy, history | `/leave-balances/*` |
| Leave calendar | Org / team / department | `/leave-calendar/*` |
| Attendance: my history and month summary | | `/attendance/employee/{id}`, `/summary/{id}` |
| Attendance: approvals (away from site) and regularizations | | `/attendance/pending-approvals`, `/attendance-regularizations/*` |
| Mark attendance (check-in mockup) | Camera, GPS, multipart, "Team member" marking | `/attendance/check-in`, `/clock-event`. **Needs camera and location permissions and multipart; a separate, larger scope.** |
| Organisation | Reporting tree from `managerId`, departments as filters | employee list + `/managers` |
| Roles & Permissions | Read-only roles per employee; assign or remove only after the §6.7 fix | `/employee/web/{id}/roles` |
| Groups | List, detail, members | §7.3 (new) |
| Contracts / Training / Workforce Reports | Coming soon | none |

**Navigation:**

- **Routes:** `People` (dashboard) and one route per section (`PeopleEmployees`,
  `EmployeeDetail(id)`, `LeaveRequestDetail(id)`, `ApplyLeave`, …).
- **Dropdown:** replaces the current People section on the stack (so Back still returns to Menu).
  Sections that aren't built open the existing `ComingSoon` pattern.
- **Wiring:** the Menu row, the Home quick actions and leave notifications all point at these routes.

---

## 10. Dependencies and implementation order

1. **Decisions:** Q1–Q8, Q11 and Q14 block the design.
2. **Backend prerequisites:** the role-grant fix (§6.7). Optionally the leave-listing filters.
3. **Android foundation:** current employee and roles (`/user/web/employees`), People routes and
   dropdown, move `Stat` and the dashboard helpers to `core`, wire Menu/Home/notification links.
4. **Dashboard v1** with existing endpoints plus Coming soon. This can be done in parallel with
   step 5.
5. **Backend:** groups and category tables, then the dashboard aggregation endpoint and indexes, then
   the optional snapshot job.
6. **Android: Leaves** (the richest backend; matches the dashboard cards), then **Employees** (list,
   detail, edit, invite).
7. **Android: Attendance** (history, approvals, then marking with camera and GPS).
8. Organisation, Roles (read-only, then assignment), Groups UI once the step 5 backend lands; fill in
   the remaining dashboard figures.
9. Contracts, Training, Reports: backend design first.

---

## 11. Testing requirements

- **Backend unit tests:** dashboard counts (each person counted once across projects; pending versus
  approved; half-day; the hidden-section rules); group rules (unique names, same-org members,
  deactivation); the role-grant matrix.
- **Backend integration tests:** Liquibase on CockroachDB; tenant isolation (another org's group or
  employee → 404); `EndpointAuthorizationTest` coverage for each new route; the dashboard for each
  role (admin, HR admin, project manager, plain member, a member with no employee record).
- **API validation tests:** group payloads; unknown status → 400; date handling without a time zone.
- **Android repository tests** (MockWebServer): each new API, `access: DENIED` mapping, 403 →
  `NoAccess`.
- **Android ViewModel tests:** per-figure states, refresh keeps earlier figures on partial failure,
  role-based visibility of the Add Employee button and section entries.
- **Android Compose tests:** dashboard sections on phone and tablet, dropdown navigation, Coming soon
  tags, empty, error and loading states, approve and reject flows.
- **End-to-end:** invite → join on Android → appears in the list; apply leave → manager approves on
  Android → On Leave count and balance change; check in → present count rises.

Gradle tasks to run: `testStagingDebugUnitTest`, `connectedStagingDebugAndroidTest`, `ktlintCheck`,
`lint`.

---

## 12. Outstanding questions

1. **Groups:** what is a group (workforce category, department, employment type, crew, or a
   free-form team)? Can an employee be in more than one? Are groups just labels, or do they carry
   permissions? Who manages them?
2. **Workforce Overview:** are its categories the groups (top 3 + "Others") or a separate
   single-valued classification? If separate, what is the fixed list?
3. **Labour:** should `Labour` records (site workers without accounts, and no attendance) count in
   People headcount or Site Workforce?
4. **Total Employees:** which statuses count? Active only, or also probation, suspended and onLeave?
5. **On Site:** "clocked in now, not clocked out" (and inside the geofence?), or "checked in at all
   today"? Is it a different figure from Present?
6. **Attendance %:** does a pending-approval day count as present? Does a half day? Is the
   denominator all active employees, or only those due to work that day (excluding leave, weekly off
   and holidays)?
7. **"vs last week" and the 5 bars:** same weekday last week, or the previous 7-day average? Are the
   bars the last 5 working days? Is a daily snapshot table acceptable, so the history is accurate?
8. **Leave Balance card:** whose balance? I recommend the signed-in user's own, which matches the
   web's My Leaves. What should show for users with no employee record?
9. **Leave Requests card:** per role (admin = newest org-wide, manager = waiting on me, employee =
   mine)? Which statuses?
10. **Hidden items:** what are the hidden fourth figure card and the hidden shortcut tile(s) behind
    the dropdown?
11. **Bottom bar:** should People screens show the bottom bar (as both mockups do) instead of the
    current "covers the bar, back arrow" rule? If yes, should any tab be highlighted?
12. **Contracts:** employment contracts (type, start and end, renewal, documents), or a view of
    labour and sub-contract agreements?
13. **Training:** should we build a training backend (programmes, assignments, completion,
    certificates)? How does it relate to Toolbox Talks and employee certifications?
14. **Add Employee on mobile:** keep the invite-code flow (works today), or finish and merge direct
    creation from `feat/bulk-employee-creation`? Is a QR code needed on Android?
15. **Roles & Permissions on mobile:** read-only, or assign and remove too? (Assignment waits for the
    HR-admin grant fix.)
16. **Workforce Reports:** which reports, which filters, and is PDF or CSV export expected on mobile?
17. **Project managers:** should they see the People dashboard and org-wide on-leave and attendance
    figures? The backend gives them the employee list but not the on-leave count. Should figures be
    limited to their projects?
