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
5. Add teammates' numeric GitHub IDs to `APP_GITHUB_ALLOWED_IDS` in Render,
   separated by commas (for example `123,456`). The administrator ID is always
   allowed. Render must restart the service after changes. Only approved
   accounts can sign in; adding an ID alone does not grant project membership.
6. Open the Render URL and sign in with GitHub. Members use that same URL.
   The service uses Render's `RENDER_EXTERNAL_URL` as the post-login URL;
   set `FRONTEND_URL` explicitly if using a custom domain.

The local development profile still makes the first user administrator. Render
requires the configured administrator to sign in first when the database is
empty. The current schema uses automatic updates at startup; review
database changes and backup arrangements before deploying.

## GitHub collaborators and teams

Connecting a repository from the Projects page starts an import. Use **Import
from GitHub** in Projects or Tasks to retry or refresh it later. Existing GitHub
issues and pull requests appear in the project's Tasks list after a successful
import. GitHub must allow the signed-in user
to list the repository's collaborators; otherwise the import reports an error.
Only repository collaborators are imported, not contributors; GitHub bot
accounts are excluded. Outside collaborators with repository access are included.
Select the project name to link an existing team or create one. Imported project
members are added to that team, including when a team is linked after import.
Sync only adds members: it never removes existing team members. Unlink a team
from all projects before deleting it.

Administrators can also add a registered app user under **Projects → project
name → Members**. The user must sign in first (and be permitted by the Render
allowlist). Adding a project member grants access to the project in this app,
but does not grant access to the GitHub repository. Once added, they appear in
the task assignee list. Existing linked teams are synchronized additively.

## Tasks and notifications

The Tasks page can filter by status, assignee, deadline or search. Open tasks
are shown in deadline order; overdue and due-soon counts use your browser's
local date, with due soon meaning today through seven days from today.
My work lists your open assignments and lets you change manual task statuses.
GitHub issues and pull requests remain read-only in the task list.

In Messages, choose a member of a shared team or project, or enter a GitHub login.
Members who have not signed in cannot receive direct messages; the Render
allowlist also determines who can sign in.

While the app is open, it checks for direct inbox messages every 15 seconds
and assignment or deadline changes every 30 seconds. Pop-ups link to Messages
or My work, including unread direct messages when the app opens. They are
in-app notifications, not system notifications, and do
not cover project-channel messages. They currently use the existing HTTP API,
not RMI callbacks; messages and tasks remain available in their respective views.
