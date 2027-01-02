# Architecture

How the app is organized, how a screen gets its data, and how to add a feature. The Profile feature
(`feature/profile`) is the smallest complete example; read it alongside this page.

## The big picture

```text
Screen (Compose) ──observes──▶ ViewModel ──calls──▶ Repository ──calls──▶ Retrofit API ──HTTP──▶ backend
       ▲                          │                     │
       └──── UiState (StateFlow) ─┘      ApiResult<DomainModel> (never throws)
```

* **One activity.** `MainActivity` hosts all of Compose. Screens are composables, not activities or
  fragments.
* **Unidirectional data flow.** A ViewModel exposes one `StateFlow<…UiState>`; the screen draws it and
  sends user actions back as function calls (`retry()`, `submit()`).
* **Features don't know about each other.** Each one lives in its own package and depends only on
  `core`. Navigation connects them.
* **Dependency injection with Hilt.** Classes ask for what they need in their `@Inject constructor`,
  which makes it easy to swap in fakes in tests.

## Packages

```text
org.echno
├── EchnoApplication, MainActivity, MainViewModel   app entry point; MainViewModel exposes the session state
├── navigation/          EchnoRoutes (every route), EchnoNavDisplay (the navigation host), the main sections and their bar
├── core/
│   ├── auth/            sign-in, tokens, the encrypted session store, SessionManager
│   ├── network/         Retrofit and OkHttp setup, interceptors, ApiResult, AppError, safeApiCall
│   ├── session/         SelectedOrganization, the organization the user works in
│   ├── coroutines/      the application-wide CoroutineScope
│   ├── designsystem/    theme (colours, fonts, type, shapes) and shared components (buttons, headers, cards, fields, states)
│   └── ui/              shared UI pieces: the account menu, LayoutWidth, Call/Email intents, an error message for each AppError
└── feature/<name>/
    ├── data/            <Name>Api (Retrofit), dto/ (wire format), <Name>Repository, <Name>DataModule (Hilt)
    ├── domain/          the models the UI works with
    └── ui/              <Name>Screen, <Name>ViewModel and the UiState
```

## Layers

### Data: API, DTOs and repository

* **`…Api`** is a Retrofit interface of `suspend` functions, one per endpoint.
* **DTOs** (`data/dto`) mirror the backend's JSON exactly, are `@Serializable`, and make nullable
  every field the backend may leave out. They never leave the data layer.
* **The repository** wraps every call in `safeApiCall { … }` and maps DTOs to domain models (a
  `toDomain()` extension). It returns `ApiResult<T>` (`Success(data)` or `Failure(AppError)`) and
  never throws, except for coroutine cancellation.
* Each feature has an interface (`ProfileRepository`) and an implementation
  (`DefaultProfileRepository`), bound in its `…DataModule`. Tests replace the interface with a fake.

### Domain models

Plain Kotlin data classes named after what they mean to the user (`Profile`, `Organization`), with
proper types: enums instead of strings, `LocalDate` instead of ISO text, `null` for "not given"
instead of blank strings.

### UI: ViewModel and screen

* The **ViewModel** (`@HiltViewModel`) holds a `MutableStateFlow` of a sealed `…UiState`
  (`Loading`, `Error(AppError)`, `Loaded(…)`), launches work in `viewModelScope`, and survives
  rotation.
* Each screen has two composables:
  * `ProfileScreen(viewModel = hiltViewModel())` collects the state and passes callbacks;
  * `ProfileContent(uiState, onRetry, …)` is **stateless**: it only draws what it's given. Previews
    and Compose UI tests use it directly, without Hilt or a network.
* Errors are shown with `AppError.messageRes()` (`core/ui/AppErrorMessage.kt`), so every screen
  words the same failure the same way. `LoadingState`, `EmptyState` and `ErrorState` come from the
  design system.

## Networking

`NetworkModule` builds one OkHttp client and one Retrofit instance for the whole app.

| Piece | What it does |
|---|---|
| `AuthInterceptor` | Adds `Authorization: Bearer <access token>`, refreshing it first when it's about to expire |
| `OrganizationInterceptor` | Adds `X-Organization-Id` from `SelectedOrganization`, unless the call sets it itself or asks across all of them |
| `TokenAuthenticator` | On a 401, refreshes the token once and retries. If Keycloak refuses the refresh token, the session ends as expired; a network or server failure leaves it signed in |
| `safeApiCall` | Turns every result into `ApiResult`: HTTP status to `AppError`, using the backend's `ProblemDetail` body |

`AppError` covers what a screen needs to decide: `Network`, `Timeout`, `Unauthorized`, `Forbidden`,
`NotFound`, `Validation` (with per-field errors), `Conflict`, `RateLimited`, `Server` and `Unknown`.

## Sign-in and the session

* **Keycloak, authorization code flow with PKCE.** AppAuth opens Keycloak's login page in a Custom
  Tab and receives the redirect (`org.echno[.dev|.staging]:/oauth2redirect`). The code exchange,
  refresh and revoke are form posts over OkHttp (`KeycloakTokenService`), because AppAuth's own HTTP
  refuses the plain `http://` a local Keycloak uses. Client setup: [keycloak-client.md](keycloak-client.md).
* **Storage.** `SessionStore` keeps the tokens and the selected organization in DataStore, encrypted
  with AES-256-GCM by a key in the Android Keystore (`TokenCipher`). The file is excluded from backups.
  A session that can't be decrypted (the key is gone after a restore) counts as signed out.
* **`SessionManager`** is the single owner of the session. It exposes `SessionState`
  (`Loading`, `SignedOut`, `SignedIn(organizationId)`) as a `StateFlow`, refreshes one request at a
  time when several fail together, and serializes writes to the store so a late write from an old
  session can't overwrite a newer one.
* **Organizations.** The backend decides which organizations the user belongs to; the picker lists them,
  and a single active one is chosen automatically. `MainViewModel` asks again on launch and when the app
  comes back to the front: it offers to switch when there are several, and returns to the picker when the
  selected one is no longer theirs. Both ask `GET /api/v1/user/web` for the user first, without naming an
  organization: that call is also where the backend turns an accepted invitation into an employee. A 404
  from it means an account in no organization yet, so the picker says to ask an admin for an invitation,
  and offers to check again. The access token's `groups` claim (`/org-5/…`) only stands in until the
  backend has answered.

## Navigation

Navigation 3 with a back stack the app owns (`EchnoNavDisplay`). Routes are `@Serializable` objects
or data classes in `EchnoRoutes.kt`.

The **session decides the root**, the screen at the bottom of the stack:

| Session | Root |
|---|---|
| Being read at launch | Splash |
| Signed out | Welcome |
| Signed in, no organization chosen | Organization picker |
| Signed in with an organization | Home |

When the session changes (sign-in, sign-out, an expired session), the whole stack is replaced, so
Back can never return to a screen from the previous session. Other screens are pushed on top with
`backStack.add(route)`. Each entry gets its own ViewModels, cleared when it is popped.

### Main sections

Once in an organization, the app has five main sections, listed in `TopLevelDestination`: Home,
Projects, Scan, People and Menu (a card for you that opens the profile, one for your
organization that switches it, then rows grouped as Workspace, Reporting, My Echno and Settings,
and Sign Out last). While one of them is in view, `EchnoNavigationBar` shows below it, or
`EchnoNavigationRail` beside it on Expanded windows. Scan is `raised`: a round navy button in the
middle of the bar, or at the top of the rail. A screen opened from a section (a project, the
profile) covers the bar and has its own way back.

Choosing a section (`showTopLevel`) keeps Home at the bottom and puts that section on top of it,
so Back from any section returns to Home, and Back from Home leaves the app. The section you leave
is popped, so it loads afresh when you return.

Scan shows `ComingSoonScreen` until its feature is built: replace its `entry<…>` in
`EchnoNavDisplay` with the feature's screen.

**Home** (`feature/home`) is the portfolio dashboard. The backend has no dashboard endpoint, so
`HomeRepository` reads each figure from the endpoint that owns it, all at once, and each figure
(`Stat`, in `core/ui`) loads, fails or is refused (403: not for this role) on its own. The project figures come
from one request for the project summaries and are narrowed on the device to one project or one
worksite (a project's street address; projects at the same address share it). What the backend
can't give yet (a planned baseline, inspection and QC counts by date, requisitions awaiting
approval) shows a `ComingSoonTag` instead of a number. Home stays at the bottom of the back stack,
so its ViewModel survives other sections; it reloads quietly when it comes back into view after a
minute, and on pull to refresh. Quick actions whose workflow isn't built push
`QuickActionComingSoon`; when one lands, send its action to the new route in `EchnoNavDisplay`.

**Notifications** (`feature/notification`), opened from Home's bell (it is not a section: it covers
the bar and has a back arrow), is the signed-in user's inbox from
`/api/v1/notifications`: All or Unread, newest first, a page at a time, grouped under Today,
Yesterday and Earlier. Tapping an unread one marks it read on screen at once, then on the server,
and puts it back if that fails; Mark all read clears the lot. The backend's times are UTC without
saying so; the repository moves them to the device's zone (`utcToLocalDateTimeOrNull`). A 403 means the user has no employee record in the organization, so
no inbox: the screen says so instead of offering a retry. The unread count lives in
`UnreadNotifications`, a singleton keyed by organization: whoever reads the count or marks
notifications read updates it, and Home's bell follows it. Notifications don't open anything yet;
each keeps its `NotificationSubject` (the backend's `entityType` and `entityId`) for when the
screens they point to (leave requests, materials, document reversals) exist.

**People** (`feature/people`) is a main section, also reached from Menu's People row and Home's
Manage Workforce. Its
dashboard reads `GET /api/v1/people/dashboard` (headcount, on leave, on site, today's attendance against
the same day last week and a five-day trend, each section `DENIED` when the role doesn't cover it; a
project manager's figures cover their projects) and `/api/v1/access/web/current-user-access` (the user's
employee id and permissions), then the leave requests that matter to them (everyone's newest for a role
that reads all leave, otherwise those waiting on them, or their own) and their own balances. Add Employee
shows only with `team:invite` across the organization. The section menu and the shortcut tiles open the
employee directory (search and status filter, then a read-only page per employee), the Leaves list,
Attendance and, with `access:read`, Roles & Permissions; the split by workforce is "Coming soon" because
the backend doesn't have it yet. The dashboard reloads quietly after a minute away, like Home.

**Attendance** (`feature/attendance`) is the Attendance part of People, also opened straight to Mark
Attendance by Home's quick action. Marking is for today only, at the device's time: check in, a lunch break
(where the project's settings allow a second cycle) and check out, each a multipart post (`data` JSON plus
the photo). The site photo is taken live with CameraX (no gallery), saved upright, scaled and compressed in
the cache, and deleted once sent. The position comes from Google's fused location provider, and the
platform geocoder names the place. Away from the site the backend answers 422 "Geofence Exception Reason
Required" with the distance; the repository reads a copy of that body and asks for a reason, then sends the
same punch again with it. A role with `team:create` beyond its own records can mark someone on the
project's team, from inside the site and without a photo. Past days go through Request Attendance
(`request-by-date`); My Attendance shows the month's calendar and summary; Approvals lists the off-site days
waiting on the user and, with `leave-regularisation:edit`, correction requests; Team Attendance shows a
project's day for a role that reads attendance across the organization. Camera and location permissions are
asked for only on Mark Attendance.

**Roles & Permissions** (`feature/roles`) is the part of People that says who can do what, from
`/api/v1/access/web/*`. It lists the organization's roles and its people; a person's roles also open from
their employee page. A role is a table, after Zoho Books: a row per module, and Full, View, Create, Edit,
Delete and Approve across it, with what doesn't fit a column (special actions, and which records) under
More Permissions. The rows come from the backend's catalog, and only actions some endpoint checks are
offered. `RoleDirectory` and `Permissions.kt` mirror the backend's rules so the screens offer only what it
accepts: you change the roles your own roles may assign, give or take only permissions you hold, and never
change a role you hold or your own roles; any permission brings View. The backend checks each again. Its
PUTs replace whole sets, so a save first reads the role or person again and stops if someone else changed
them. A role's name, permissions and assignable roles are separate requests: if one fails, what went through
is kept and saving again sends the rest.

**Invitations** (`feature/invitation`) is how someone is added to the organization, by email only, from
`/api/v1/invitations/web`. Add Employee on the People dashboard opens the form; the list of invitations opens
from the employee list, for a role with `team:invite` across the organization, and after sending one. Sending
one makes no employee: the backend emails a link and creates the employee at the person's first sign-in after
they accept (see Organizations under the session, above), with the job and roles from the form and the name
and phone from their own account (so the form doesn't ask for those). The email goes out after the request
answers, so the list says when it hasn't gone yet. Resending an expired invitation gives it a new link. The
roles offered come from `/api/v1/invitations/web/assignable-roles`, which needs `team:invite` only: the roles
of Roles & Permissions need `access:read`, which the backend doesn't give HR Admin by default. Departments are
the web app's list, except IT, which the backend refuses here for being under three letters.

New modules (materials, inspections…) are reached from Menu. Each one not built yet is a `MenuFeature`: its row (or the
Settings gear) pushes the `ComingSoon` route, a `ComingSoonScreen` with a back arrow. When a module
lands, remove it from `MenuFeature` and give its row the module's own route in `MenuScreen`.

## Design system and screen sizes

Screens are built from the theme and the components in `core/designsystem`, never from raw colours
or sizes:

- **Colours** are read by role: `MaterialTheme.colorScheme.primary` is navy, the main action;
  `secondary` is amber, for progress and the section in view; `surfaceContainerLowest` is a white
  card on the cool grey `background`, set off by `cardBorder()`. Colours Material has no role for
  (the logo, and the status colours with their pale tints: `success`, `warning`, `danger`, `info`)
  are in `EchnoTheme.colors`. Light and dark are both defined, so screens need no dark-mode code.
  Wallpaper-based dynamic colour is not used.
- **Type**: page titles (the display and headline styles) are in the system serif, Noto Serif on
  Android; everything else is Atkinson Hyperlegible Next, bundled under the SIL Open Font License
  (`assets/licenses/`). Body text is 17sp and nothing is smaller than 14sp. The one exception is the
  Home dashboard, drawn to its reference design with four figures and five shortcuts across a phone:
  it has its own smaller scale (`DashboardText` in `core/designsystem/component/Dashboard.kt`, shared
  with the People dashboard, down to 11sp), and its grids show fewer across when the
  system text size grows. The column names of the permission table borrow its 12sp label.
- **Components** cover what the designs repeat: `ScreenHeader` (the logo, the account, the serif
  title and an optional back arrow), `PageHeader` (forms), `PrimaryButton` (one per screen),
  `SectionHeader`, `DetailCard`, `Tag` (status pills) and `ComingSoonTag` (in place of what the
  backend can't give yet), `ProgressBar`, `FormField`, `SearchField`, `ChoiceTrack`, `Banner` (what went well or wrong, in place) and the loading, empty and
  error states.

A screen picks its layout from the **window width**, not from the device type. `currentLayoutWidth()`
returns `Compact` (under 600dp), `Medium` (600–840dp) or `Expanded` (840dp and up). Compact and
Medium use the phone layout, capped in width; Expanded gets the tablet layout. Each `…Content`
composable takes `layoutWidth` as a parameter defaulting to the real window, so previews
(`@TabletPreviews`) and tests can choose one.

## Build variants and configuration

The `environment` flavor dimension has `dev`, `staging` and `prod`, each with its own application id,
backend URL and Keycloak issuer, all exposed through `BuildConfig`. See the [README](../README.md#build-variants)
for the values and the `local.properties` overrides. Only `dev` may use plain HTTP, and its network
security config is generated from the configured hosts.

## Testing

| Layer | How | Example |
|---|---|---|
| Repository | MockWebServer serves recorded JSON; assert the domain result and the request sent | `DefaultProfileRepositoryTest` |
| ViewModel | A fake repository and `MainDispatcherRule`; assert the `UiState` sequence | `ProfileViewModelTest` |
| Screen | `createComposeRule()` on the stateless `…Content` with a fixed `layoutWidth`; find nodes by text and click | `ProfileContentTest` |
| Auth and network core | Fakes for the token service and the store | `SessionManagerTest`, `TokenAuthenticatorTest` |

## Adding a feature

1. **Data:** add `feature/<name>/data/<Name>Api.kt`, the DTOs in `data/dto`, the repository interface
   and its `Default…` implementation using `safeApiCall`, and a `<Name>DataModule` that binds the
   repository and creates the API from `Retrofit`.
2. **Domain:** add the models the screen needs, and a `toDomain()` mapping in the data layer.
3. **UI:** add the `UiState`, a `@HiltViewModel`, and the `…Screen` and stateless `…Content`
   composables. Put strings in `res/values/strings.xml`.
4. **Navigation:** add a route to `EchnoRoutes.kt` and an `entry<…>` in `EchnoNavDisplay`, and push it
   from wherever the user starts it.
5. **Tests:** a repository test, a ViewModel test and a Compose UI test, as in the table above.
