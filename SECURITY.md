# Security policy

## Supported versions

Security fixes go into the latest release of Flocon Desktop and of the SDKs (FloconKotlin, FloconSwift, FloconFlutter). Older versions are not patched: update to the [latest release](https://github.com/openflocon/Flocon/releases/latest).

## Reporting a vulnerability

**Do not open a public issue for a security problem.**

Report it privately through GitHub: [Security › Report a vulnerability](https://github.com/openflocon/Flocon/security/advisories/new). Include:

- the affected component (Desktop, MCP server, which SDK) and version
- the platform (macOS, Windows, Linux, Android, iOS, Flutter)
- steps to reproduce, and what an attacker gains

Flocon is maintained by volunteers. Expect a first answer within a few days. Once a fix is released, the advisory is published and the reporter is credited unless they ask not to be.

## Scope and design notes

Flocon is a **debug tool**. Some of its behavior is deliberate; please read this before reporting.

- **The SDKs are meant for debug builds only** (`debugImplementation`). Shipping a Flocon SDK in a release build exposes the app's network calls, databases and preferences, and is not a Flocon vulnerability.
- **TLS between the app and the desktop encrypts, it does not authenticate.** The desktop serves a self-signed certificate on ports `9023` (websocket) and `9024` (HTTPS), and the SDKs accept it without verification. See [`internal-docs/protocol/README.md`](internal-docs/protocol/README.md).
- **The MCP server** listens on `localhost:9042` and can read app data, edit databases and preferences, mock calls and send adb commands. It is meant for agents running on the same machine.

Reports are in scope when they show, for example:

- a desktop port or the MCP server reachable or controllable from another machine or a web page when it should not be
- a remote device or page able to run commands on the developer's machine through Flocon (adb, file upload, deeplinks, MCP)
- path traversal or arbitrary file write through file upload or download
- a Flocon SDK doing anything in a build where Flocon is not started
- a vulnerable dependency that is actually reachable in Flocon
