# Development

```bash
./gradlew build shadowJar
```

The result is `build/libs/noggerl.jar`. Gradle downloads Corretto 25 if it is missing.

```bash
./gradlew devRun
```

`devRun` starts Noggerl on `http://localhost:18100` and a mock provider on `http://localhost:18101` that offers an
editor, a reader and somebody without access. Data is in `build/dev/data`, sample recipes are created when it is empty.
Arguments: `--args="language=en data=/some/folder port=18200"`.

Dependencies are locked in `gradle.lockfile`. After a version change run `./gradlew dependencies --write-locks`.

## Release

Set `version` in `build.gradle.kts`, push, then publish a release on GitHub with the tag `v<version>`. The workflow runs
the tests, builds `noggerl.jar` and attaches it with its SHA-256 sum. A tag that does not match the version fails.

## Layout

| Package | Content |
|---|---|
| `config` | Config classes, loading and validation |
| `recipe` | Model, ids, suits, amounts, search, hand, files on disk, photos. Knows nothing about the web |
| `i18n` | Every text of the website, one object per language |
| `auth` | OIDC client and signed cookies |
| `web` | Guard, routes and views. Routes load a state, views render it and decide nothing |

`Main.kt` loads the config, `Services.kt` wires everything. Static files are in `src/main/resources/static`.

## Routes

| Route | Who | Purpose |
|---|---|---|
| `GET /` | all | Hand, search (`?q=`), tags (`?tag=`), favourites (`?trumps=1`), all recipes |
| `GET /r/{id}` | all | Recipe, `?servings=n` scales |
| `POST /r/{id}/favorite` | all | Toggles the own favourite |
| `GET /img/{id}/{file}` | all | `cover.jpg` and `cover-thumb.jpg` |
| `GET, POST /new` | editors | New recipe |
| `GET /r/{id}/edit`, `POST /r/{id}` | editors | Change a recipe |
| `GET, POST /import`, `POST /import/save` | editors | Import: prompt and answer, choice between several recipes |
| `POST /r/{id}/delete` | editors | Move to the trash |
| `GET /trash`, `POST /trash/{id}/restore`, `POST /trash/{id}/purge` | editors | Trash |
| `GET /auth/login`, `GET /auth/callback`, `POST /auth/logout`, `GET /signed-out` | public | Sign-in |
| `GET /healthz`, `GET /static/...` | public | Monitoring, static files |

## Rules worth knowing

- Every page works without the script. Row buttons in the form are submit buttons, the server answers with the changed
  form. The script sends the same request and swaps the changed part, so it contains no logic of its own.
- The script has at most 120 lines, pages have no inline styles or scripts (the Content Security Policy forbids them) and
  nothing is loaded from another host. `StaticFilesTest` checks all three.
- A change of `Recipe`, `Ingredient` or the units also belongs into the prompt (`importPrompt` in `Texts`).
  `ImportPromptTest` checks that every field is explained and that the example can be imported.
- A new text goes into `Texts` and both languages, otherwise it does not compile.
- `fold()` in `noggerl.js` and `foldForSearch()` in `Search.kt` have to do the same.
- The link of a card (`.face`) never moves, only the `.sheet` inside. A card that tilts or lifts as a whole slips away
  below the mouse and loses the click.
- No page transitions (`@view-transition`): with them Chromium stopped drawing the start page after a search.
- The PNG icons of the installable app are rendered from `static/icons/app.svg` in 180, 192 and 512 pixels.
