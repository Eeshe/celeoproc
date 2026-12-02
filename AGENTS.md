# Tech Stack:
- Java (programming language)
- PostgreSQL (database, initialized through docker compose)

# General Structure
- A main bot class that contains all other instances such as configs, services, repositories, etc.
- AppSecrets, which holds the sensible configurations fetched from environment variables
- AppSettings, which holds configurations fetched from `settings.json` file
- AppMessages, which holds the configurable messages fetched from `messages.json` file

# Conventions
- Always use PreparedStatement for JDBC operations

# Useful documentation:

JDA (Discord Bot API): https://docs.jda.wiki/index.html

# Common Agent Roadblocks

- **Why does chart rendering crash with a `HeadlessException`?** JFreeChart
  renders through AWT, which needs `java.awt.headless=true` set *before* any
  AWT class loads. `CeleoprocApp.main` sets it first, and the Gradle `test`
  task sets it as a system property; any new entry point must do the same.
- **Where are the raw intervals behind the outage stats?** `PowerOutageStats`
  carries `serverLogs` (the server-scoped `PowerOutageLog`s), not just the
  aggregated `OutageStats`. `PowerOutageLogServiceImpl.getWithinRange` already
  filters them; stats alone hold no `Instant`/interval data, so graph or any
  time-based feature must use `serverLogs()`.
- **JFreeChart legend NPEs on a `null` series key.** `XYPlot.getLegendItems`
  calls `getSeriesKey(series).toString()`, so any dataset series key (used as
  the combined chart's user label) must be non-null. `NicknameResolver`
  implementations — including the shared test double — must therefore never
  return `null`; `JDANicknameResolver` falls back to the user id.
- **Why do interactions fail with `10062 Unknown interaction`?** JDA dispatches
  listeners on the gateway event thread, and Discord requires an
  acknowledgment within 3 seconds. Any handler that runs JDBC, a nickname
  lookup, or a `RestAction.submit()`/`join()` (e.g.
  `UserElectricityStatusServiceImpl` waiting on the electricity registry
  messages) must acknowledge first — `event.deferEdit()` / `event.replyModal()`
  — and offload the slow work to the executor `Bot` creates
  (`interactionExecutor`, virtual threads, shut down first in `Bot.shutdown()`).
  After deferring, validation errors are sent as ephemeral follow-ups through
  `event.getHook()` / the queued hook, not `event.reply(...)`.
- **Why must `ElectricityRegistryServiceImpl` snapshot registry rows before
  going async?** `editRegistryMessages`/`deleteRegistryMessages` read
  `powerOutageRegistryMessageService.getByPowerOutageLogId(...)` synchronously
  and only then submit the channel/nickname lookups and REST calls to
  `Bot.interactionExecutor`. The snapshot is mandatory because
  `power_outage_registry_message.power_outage_log_id` is
  `REFERENCES power_outage_log(id) ON DELETE CASCADE`:
  `PowerOutageManagementListener` deletes the log right after calling
  `deleteRegistryMessages`, so a fully asynchronous row read would race the
  cascade and silently skip the message deletions.
- **Why isn't `setDefaultPermissions` enough to lock down a slash command?**
  Discord's `default_member_permissions` only sets a *default* that guild
  moderators can override, and members with `ADMINISTRATOR` always bypass it.
  `Bot.computeCommandData` applies
  `DefaultMemberPermissions.enabledFor(command.requiredPermissions())` at
  registration to hide commands by default, but
  `CommandRegistryImpl.runCommand` performs the authoritative runtime
  `member.hasPermission(...)` check (replying with `Message.NO_PERMISSION`)
  before dispatching. Both are needed; neither replaces the other.
- **Why does the component-interaction permission guard take `IReplyCallback`?**
  `net.dv8tion.jda.api.interactions.Interaction` exposes `getMember()` but not
  `reply(...)`; `reply` lives on `IReplyCallback`, which both
  `ButtonInteractionEvent` and `ModalInteractionEvent` implement. So
  `PowerOutageManagementListener.ensurePermission(Member, IReplyCallback)` takes
  the member and the callback separately. Check permission *before*
  `deferEdit()`/`deferReply(true)`: once deferred, an unauthorized click can no
  longer answer with a direct ephemeral `Message.NO_PERMISSION`, only through
  the deferred hook.
- **Where do slash command names/descriptions/parameters come from?** Flat
  `command_*` keys in `messages.json` (e.g. `command_poststats_name`,
  `command_poststats_option_start_date_name`), declared as `Message` enum
  entries so `AppMessages` validates presence, non-blank, max length
  (`CommandData`/`OptionData` constants), Discord name format
  (`[a-z0-9_-]{1,32}`) and duplicate command names. There are no hardcoded
  `NAME` constants: `CommandRegistryImpl` indexes each `BotCommand` by
  `createCommandData().getName()` once at startup.
  Adding a command means adding its `command_*` keys to all four message files
  (`languages/messages.en.json`, `languages/messages.es.json`,
  `app/src/main/resources/messages.json`, and the gitignored
  `config/messages.json`) or startup validation fails.
- **Why does JDA throw `InsufficientPermissionException` from a listener even
  when the operation is queued?** JDA performs channel permission checks
  synchronously while building the action (`sendMessage`, `sendMessageEmbeds`,
  `editMessageById`, ...), before the `queue`/`submit` failure callback exists.
  So a missing `MESSAGE_SEND`/`MESSAGE_EMBED_LINKS` escapes as an uncaught
  exception instead of reaching the REST callback. Outbound channel operations
  must pre-check with `BotPermissions.canSendMessages` /
  `canSendEmbeds` (`channel.canTalk()` plus `MESSAGE_EMBED_LINKS`) and still
  catch `InsufficientPermissionException` for permission races. Registry sends
  collect skipped `SkippedChannel(channelId, guildId)` entries in
  `RegistrySendResult`; `ElectricityStatusEmbedListener` reports only the
  skipped channels from the interaction's guild through an ephemeral follow-up.
- **Why do all Postgres vars use the `POSTGRES_*` prefix?** `AppSecrets` reads
  `POSTGRES_DB` / `POSTGRES_USER` / `POSTGRES_PASSWORD` / `POSTGRES_HOST` /
  `POSTGRES_PORT`. Only the first three are consumed by the official `postgres`
  image; `POSTGRES_HOST` / `POSTGRES_PORT` are app-only (the image defines
  neither and always listens on 5432). The secrets live in two files: `.env.db`
  (provisioning, `env_file` on the `db` service) and `.env.bot` (bot-only), and
  the `bot` service lists both under `env_file` — no interpolation and no root
  `.env` is involved. `docker-compose.yml` still overrides `POSTGRES_HOST: db`
  for the container because `.env.bot` keeps `localhost` for `./gradlew run`
  (the Gradle `run` task loads both files). Two consequences: keep the published
  port bound `127.0.0.1:5432:5432` with the literal container port so
  `POSTGRES_PORT` stays client-side, and because none of these are libpq names
  `psql` inside `db` still needs explicit `-U`/`-d` (the healthcheck uses
  `$$POSTGRES_USER`/`$$POSTGRES_DB`).
- **Why does `PowerOutageLogServiceImpl` depend on
  `UserElectricityStatusRepository` instead of `UserElectricityStatusService`?**
  Editing a log must keep the edited user's `UserElectricityStatus` in sync
  (newest log only, compared by `electricity_out` *before* the edit is
  persisted, per `isLatestPowerOutageLog`). The obvious collaborator would be
  `UserElectricityStatusService`, but `UserElectricityStatusServiceImpl` already
  takes `PowerOutageLogService` in its constructor, so that edge would close a
  cycle. The repository is therefore the correct dependency. Consequences:
  `syncElectricityStatus` has to do the embed refresh itself
  (`getByParticipantId` + `updateElectricityStatusEmbed`, both non-blocking),
  a missing status row is only logged as a warning, and only
  `updatePowerOutage` runs this sync — `update(...)` (used to complete a log from
  `setUserElectricityIn`) and `delete(...)` must never touch the status.
