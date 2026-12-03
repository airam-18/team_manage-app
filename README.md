# Team Management (team_manage-app)

## Run locally

1. Copy `local.properties.example` to `local.properties` and fill in the database
   password and GitHub OAuth client credentials. Keep this file private.
2. Configure the GitHub OAuth app callback URL as
   `http://localhost:8080/login/oauth2/code/github`.
3. From the project root, start the backend with `.\gradlew.bat bootRun`.
4. In another terminal, run `cd frontend`, then `npm install` if dependencies
   are not installed, and `npm run dev`.
5. Open `http://localhost:5173`. Vite forwards API and login requests to the
   backend on port 8080, so both servers need to be running.

If the page reports that the backend is unavailable, check the backend terminal
for startup errors and verify that the database and OAuth settings are present.
The first startup can take a little time while the database connects.

For the Java RMI architecture and connecting a second computer securely, see
[RMI guide](docs/RMI-guide.md).
The editable [design-pattern UML](docs/design-patterns.drawio) can be opened in
draw.io (diagrams.net).

## Preparing for Render

The Dockerfile builds the React frontend into the Spring Boot application, so
the website and API use the same HTTPS origin. `render.yaml` defines one Render
web service. RMI remains on loopback inside the service; browsers use HTTP, not
RMI.

Render builds a committed repository branch, not uncommitted local changes.
To deploy:

1. Connect the repository to Render and create a Blueprint from `render.yaml`.
   Alternatively, create a Docker web service and set `SPRING_PROFILES_ACTIVE`
   to `render` yourself. Select a service plan after checking its price and
   limitations.
2. Provide `DB_URL` (a PostgreSQL JDBC URL), `DB_USERNAME`, `DB_PASSWORD`,
   `GITHUB_CLIENT_ID`, `GITHUB_CLIENT_SECRET` and `APP_GITHUB_INITIAL_ADMIN_ID`
   in Render's environment
   settings. Never commit these values or share them in chat. The database must
   be reachable from Render. Back up existing data before connecting it.
3. Configure a GitHub OAuth app with the service's HTTPS URL as its homepage
   and `https://<your-service>.onrender.com/login/oauth2/code/github` as its
   callback URL. Use a separate OAuth app for local development.
4. Set `APP_GITHUB_INITIAL_ADMIN_ID` to your numeric GitHub account ID, not your
   username. Find it at `https://api.github.com/users/<your-username>` in the
   `id` field. On an empty database, this account must sign in first and becomes
   administrator. For an existing database, use an existing administrator's ID;
   this setting does not change existing roles.
5. Open the Render URL and sign in with GitHub. Anyone with a GitHub account
   can sign in from any computer; new accounts are developers, not administrators.
   Signing in alone does not grant project or team membership.
   The service uses Render's `RENDER_EXTERNAL_URL` as the post-login URL;
   set `FRONTEND_URL` explicitly if using a custom domain.

If Render already has `APP_GITHUB_RESTRICT_SIGN_IN=true`, remove it or set it to
`false` to allow all GitHub accounts. To opt back into an allowlist, set it to
`true` and list approved numeric IDs in `APP_GITHUB_ALLOWED_IDS`, separated by
commas. The configured administrator is always allowed.

The local development profile still makes the first user administrator. Render
requires the configured administrator to sign in first when the database is
empty. The current schema uses automatic updates at startup; review
database changes and backup arrangements before deploying.

## GitHub collaborators and teams

Connecting a repository from the Projects page opens a collaborator review.
Choose whom to add, then confirm the import. Use **Import from GitHub** in
Projects or Tasks to review and refresh it later. All eligible collaborators
are selected by default; deselect anyone you don't want to add. Refreshing the
preview selects everyone again. Existing project and team members are not
removed if deselected. To import only issues and pull requests, clear all
collaborators before confirming. Existing GitHub
issues and pull requests appear in the project's Tasks list after a successful
import. GitHub must allow the signed-in user
to list the repository's collaborators; otherwise the import reports an error.
Only repository collaborators are imported, not contributors; GitHub bot
accounts are excluded. Outside collaborators with repository access are included.
Select the project name to link an existing team or create one. Imported project
members are added to that team, including when a team is linked after import.
Sync only adds members: it never removes existing team members. Administrators
see all teams; other users see teams they belong to or that are linked to a
project they belong to. Unlink a team from all projects before deleting it.

Adding a person to a team alone does not grant project or GitHub access. An app
administrator can select a team member and one linked GitHub project in **Teams**,
choose read or write, and add them to that project while inviting them to the
repository. The signed-in administrator must also have GitHub administrator
access to that repository. GitHub invitations must be accepted by the recipient;
organization policies may prevent them. GitHub personal repositories do not
support read-only collaborator invitations; use write or an organization
repository. Existing collaborators and pending invitations are not deliberately
changed; check their permissions on GitHub. App access is granted after GitHub
accepts the request, even while the invitation is pending. If app membership
cannot be saved after a GitHub request, check GitHub before retrying. Members
must sign in to the app with the selected GitHub account to use their access.

Administrators can also add a registered app user under **Projects → project
name → Members**. The user must sign in first. Adding a project member grants access to the project in this app,
but does not grant access to the GitHub repository. Once added, they appear in
the task assignee list. Existing linked teams are synchronized additively.

## Tasks and notifications

The Tasks page can filter by status, assignee, deadline or search. Open tasks
are shown in deadline order; overdue and due-soon counts use your browser's
local date, with due soon meaning today through seven days from today.
Switch between the board and list views. On the board, use **Move to** to change
a manual task's status; **Edit** opens its details in the list. Manual tasks
can have low, medium or high priority and can be filtered by priority. Existing
tasks without a priority are treated as medium; imported GitHub items have no
app priority and remain read-only.
The calendar view shows filtered tasks on their deadline dates. Use its month
controls to navigate; tasks without a deadline are counted but not plotted.
My work lists your open assignments and lets you change manual task statuses.
GitHub issues and pull requests remain read-only in the task list.

In Messages, choose a member of a shared team or project, or enter their GitHub
login. Direct messages can only be sent to a registered user who shares a team
or project with you. Members who have not signed in cannot receive direct messages.

The Notifications page keeps direct messages and task alerts in a persistent
inbox. Marking an item read or dismissing it also marks the corresponding inbox message read;
read items remain under **All**. Assignment alerts are created for new or
changed assignees, including imported GitHub items when refreshed. The server
checks deadlines every 15 minutes by default and sends one alert when a task
is due within seven days and another when it becomes overdue. The server's
local date is used, and checks run only while the server is running.

While the app is open, it checks for inbox updates every 15 seconds and shows
pop-ups for unread items. Dismissing a pop-up does not mark its item read.
These are in-app notifications, not system notifications; project-channel
messages are not included. They use the HTTP API, not RMI callbacks.
