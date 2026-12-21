# Contributing to Flocon

Thanks for helping. Issues and pull requests are welcome.

This repository holds **Flocon Desktop** (Compose Multiplatform, JVM) and its **MCP server**. The SDKs live in their own repositories:

| SDK | Repository |
|---|---|
| Android & Kotlin Multiplatform | [openflocon/FloconKotlin](https://github.com/openflocon/FloconKotlin) |
| iOS / macOS (Swift) | [openflocon/FloconSwift](https://github.com/openflocon/FloconSwift) |
| Flutter | [openflocon/FloconFlutter](https://github.com/openflocon/FloconFlutter) |

## Before you start

- **Bugs**: open an issue with the [bug report template](.github/ISSUE_TEMPLATE/bug-report.yml). Include the desktop version, the SDK version and the platform.
- **Features**: open an issue with the [feature template](.github/ISSUE_TEMPLATE/feature-report.yml) and wait for a maintainer's answer before writing a large change. Check the [open pull requests](https://github.com/openflocon/Flocon/pulls) first, someone may already be on it.
- Small fixes (typos, docs, obvious bugs) can go straight to a pull request.

## Project layout

| Module | Contents |
|---|---|
| `composeApp` | Desktop UI, one package per feature under `flocondesktop/features/` |
| `domain` | Models, repository interfaces, use cases, `Protocol.kt` |
| `data:core` | Repository implementations, datasource interfaces |
| `data:local` | Room database (schemas in `composeApp/schemas/`) |
| `data:remote` | Websocket / HTTPS server and wire models |
| `mcp` | MCP server (`localhost:9042/mcp`) and its tools |
| `navigation`, `library:designsystem` | Navigation and shared UI components |
| `docs/` | User documentation, published with MkDocs |
| `internal-docs/protocol/` | Messages exchanged between the SDKs and the desktop |

Dependencies point inward: `composeApp` → `domain` ← `data:*`. Each layer has its own model type with explicit mappers. The full rules are in [`.claude/rules/`](.claude/rules/) (`desktop-app.md`, `compose.md`): read them, they apply to human contributors too.

## Run the desktop app

JDK 21 is required.

```bash
./gradlew :composeApp:run
```

No phone needed: mock mode starts the app with fake devices and data for every plugin.

```bash
./gradlew :composeApp:run --args="--mock=default"   # --mock=list prints the scenarios
```

Mock mode uses its own database (`~/.flocon/mock/`) and never sends commands to a real device. Its MCP server uses port 9042 too, so close the real Flocon Desktop first.

## Checks

While working, run the tests of the module you changed and format the code:

```bash
./gradlew :mcp:allTests          # or :data:core:allTests, :domain:allTests…
./gradlew ktlintFormat
mkdocs build --strict            # when docs/ or mkdocs.yml changed
```

CI runs `./gradlew allTests assemble` on every pull request.

- New behavior gets a test. MCP tools are tested in `mcp/src/desktopTest`.
- Never skip or `@Ignore` a test to get green: fix the cause.
- Changing a Room entity means bumping the database `version` and committing the generated schema. Never edit an existing schema file.

## Code, protocol and docs ship together

- A protocol change updates `domain/.../Protocol.kt`, the matching `Protocol.kt` in FloconKotlin, and `internal-docs/protocol/<plugin>.md`. Keep it backward compatible: new fields are optional, existing fields are not renamed or removed.
- A user-visible change updates the page in `docs/` (and `mkdocs.yml` for a new page). Versions in snippets stay `LAST_VERSION`.
- A new or changed MCP tool updates `docs/mcp.md` and `plugins/flocon/skills/flocon-mcp/SKILL.md`.

## Commits, branches and pull requests

- Branch: `<type>/<feature-kebab>`, for example `feat/device-infos`.
- Commit and PR title: a prefix, an optional `[AREA]` tag, then an imperative summary:
  - `feat: [MCP] list_images tool`
  - `fix: [NETWORK] Clear the list instantly when pressing the trash button`
- Prefixes: `feat`, `fix`, `refact`, `perf`, `docs`, `test`, `chore`.
- One logical change per commit. Keep formatting-only changes apart from behavior changes.
- Never commit secrets, `local.properties`, signing keys or build outputs.
- Open the PR against `main` with the [template](.github/PULL_REQUEST_TEMPLATE/): say what changed, why, and which parts (SDK / Desktop / MCP / docs). Add screenshots for UI changes.
- PRs are squash-merged, so the title becomes the commit message.

## AI agents

The repository ships agent instructions in [`CLAUDE.md`](CLAUDE.md) and [`.claude/`](.claude/) (rules, skills, subagents). Agent-written pull requests follow the same rules as any other.

## License

By contributing, you agree that your contributions are licensed under the [MIT License](LICENSE).
