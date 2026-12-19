# CLAUDE.md

Guidance for Claude Code in this repository.

## Project state

Noggerl works and is complete for what [docs/concept.md](docs/concept.md) describes. The concept is the source of every
decision, read it before changing behaviour and update it in the same change. [docs/development.md](docs/development.md)
has the layout, the routes and the rules worth knowing.

```bash
./gradlew build
```

```bash
./gradlew devRun
```

Check changed pages in a browser at phone and desktop width, as editor and as reader. Tests do not see the CSS.

## Conventions

This project follows the `bayern.kickner` conventions documented in
[DemoAiProject](https://github.com/nexus421/DemoAiProject) (README.md and CLAUDE.md there). Clone or fetch it and
read both before starting. In short: Amazon Corretto 25 toolchain pinned, Gradle wrapper, Kotlin JVM, Ktor on CIO,
`kotlinx.serialization`, Klogger for logging, one JSON config file, exit code `78` for a bad config, fat JAR plus a
systemd unit, KDoc on every public declaration, the code style rules listed there (`.not()`, `runCatching`, sealed
types for expected outcomes, no em dashes, en dashes or semicolons in any text).

[Kodic](https://github.com/nexus421/Kodic) is the closest existing example for a web app with server-rendered pages
(`kotlinx.html`, one CSS file, one small script, strict Content Security Policy) and for OIDC on the provider side.
Use it as reference for layout, CSS and security headers.

Always check for the latest versions of every library before adding it.

## Language

- Code, KDoc, comments, README, docs and commit messages: English.
- Chat with the owner: German, unless he asks for something else.
- UI texts: German with a Bavarian accent by default, English when the config sets `"language": "en"`. Keep both in one
  place, see "Language" in docs/concept.md.

## Scope discipline

KISS is the main requirement. The non-goals in docs/concept.md are final. When a feature seems to need something not
in the concept (a database, a JS framework, a new dependency, a new config field), ask first.

## Documentation

README and docs are written for people who use or build Noggerl. They say what it does and how to run it. Discussions,
rejected alternatives, internal conventions and anything about private servers or domains stay out of the repository,
also out of comments and KDoc. A reason belongs there only when a reader needs it to use or change the code.
