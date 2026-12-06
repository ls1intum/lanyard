# Lanyard

Read the relevant [spec](specs/README.md) before changing behavior. Keep API, tests, and audience documentation in sync. Cite the requirement ID in implementation notes or test names when the connection is unclear. Requirement IDs (`ACC-…`, `TEC-…`), design decisions (`DD-…`) and the GitHub App design are kept in the [Lanyard collection in Outline](https://outline.aet.cit.tum.de/collection/lanyard-GCbYYXv83D), not in the repository.

- Server code is in `server/`. Client code is in `client/`.
- Use precise component names in code, documentation, UI copy, and CI. Refer to the web client, user interface, application server, or the specific service by name.
- Run `cd server && ./gradlew build --warning-mode=fail`.
- Run `cd client && pnpm typecheck && pnpm lint && pnpm lint:css && pnpm test`.
- GitHub changes go through the provisioning outbox. Identity may exchange and revoke the GitHub token used to establish a link.
- Controllers delegate authorization to `PermissionCheck`. Modules use public interfaces.
- For repeatable recipes, see [add an endpoint](.claude/skills/add-endpoint/SKILL.md), [add a migration](.claude/skills/add-migration/SKILL.md), and [add a page](.claude/skills/add-page/SKILL.md).
