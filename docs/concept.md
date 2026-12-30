# Concept

Name: **Noggerl** (technical name `noggerl`, package `bayern.kickner.noggerl`), tagline "Einfach gschmackig."

A small self-hosted recipe collection for a household. What larger recipe managers offer beyond storing recipes (meal
planner, timeline, cookbooks, shopping lists, built-in AI, URL import) is left out: few features, few settings, few
moving parts.

## How it works

### Web pages

Pages are rendered on the server with `kotlinx.html` and optimised for phones. One Gradle module, no JSON API, no client
state, no frontend build.

- One CSS file and one script with at most 120 lines. Everything important works
  without the script, for example adding and moving rows in the form is done by the server.
- No form control looks like a browser default, image upload included.
- Everything is served by the app itself, fonts included. No request goes to another host.

### Design: "Trumpf"

Recipes are cards of a Bavarian Schafkopf deck on the green felt of a tavern table.

- Start page: a hand of five fanned cards that is dealt on load, below it all recipes as cards, sorted by title.
- The hand holds the trumps (favourites) of the signed-in user. With fewer than five, random recipes fill it up, with
  more than five, five are drawn. It is dealt anew on every visit.
- Every card shows one of the four suits: Eichel, Gras, Herz, Schelln. The back has the Bavarian lozenges.
- The suit is pure decoration without a meaning. It is computed from the recipe id and never stored:
  `Suit.entries[id.hashCode().mod(Suit.entries.size)]`. `String.hashCode()` is specified, so a recipe keeps its suit
  across restarts, and because the id never changes also when the title is edited.
- Favourites are trumps: golden cards. The photo itself is never covered by an effect.
- Motion is decoration. Without support for scroll-driven animations, or with `prefers-reduced-motion`, every card lies
  face up and everything stays usable.
- The Content Security Policy forbids inline `style` attributes. The position of a card in the hand comes from CSS rules (`:nth-child`).

### Language

- The website exists in German and English. `language` in the config selects it for the whole instance, there is no
  switch in the UI.
- The default is `de`, and `de` means German with a Bavarian accent ("Was koch ma heid?"). English has to be
  chosen explicitly.
- It covers the UI texts, the `lang` attribute, number formatting (`1,5` or `1.5`) and the offered units (`EL`, `TL` or
  `tbsp`, `tsp`). Noggerl never translates a recipe, everybody writes them in their own language.
- All UI texts live in one place, one Kotlin object per language behind a common interface, so a missing text does not
  compile.

### Ingredient form

One row per ingredient with separate fields: amount (number), unit (choice), name (with suggestions from existing
recipes) and note. No free-text field that is parsed.

## Scope

In scope:

- Recipes with title, one photo, servings, times, tags, structured ingredients, steps, notes, source.
- List with search and tag filter, recipe view with servings scaling, create, edit.
- Trash with exactly two actions per recipe: restore or delete for good.
- Sign-in only through OIDC. Members of configured groups may edit, everybody else who signs in may only read.
- Favourites per user, for everybody who signs in, also without edit rights.
- Import of recipes an LLM has converted to the format of Noggerl, see [Import](#import).
- Installable on a phone as an app (web app manifest and icons). No service worker and no offline mode.

Not in scope:

- Meal planner, shopping list, pantry, cookbooks, timeline, comments, ratings.
- Fetching URLs, reading the formats of other apps, a connection to an LLM.
- Nutrition values.
- Ingredient groups and images per step.
- Unit conversion (grams to cups and similar). Scaling multiplies amounts, units stay as typed.
- Own user accounts, passwords, registration.
- A database.

## Storage

No database. One directory per recipe under `dataDir`, everything about a recipe lives in that directory.

```
<dataDir>/
├── recipes/
│   ├── kaesespaetzle/
│   │   ├── recipe.json
│   │   ├── cover.jpg
│   │   └── cover-thumb.jpg
│   └── tiramisu/
│       └── recipe.json
├── trash/
│   └── old-recipe/
└── favorites.json
```

- The directory name is the recipe id. It is a slug created once from the title (`Käsespätzle` becomes
  `kaesespaetzle`, a number is appended on collision) and never changes, so links stay valid when the title is edited.
  A new id must be free in `recipes/` and in `trash/`, so a restored recipe never collides.
- Writes are atomic: write `recipe.json.tmp`, then `Files.move` with `ATOMIC_MOVE`. One `Mutex` guards all writes.
- On start all recipes are read into memory. The app is the only writer, so the in-memory index is updated on every
  write. No file watcher. A broken `recipe.json` is logged and skipped, it never stops the start.
- Two people editing the same recipe at the same time: the last one wins.
- `favorites.json` maps the user id (`sub`) to a list of recipe ids. Ids without a recipe are ignored.
- Backup is a copy of `dataDir` (restic, rsync, btrfs snapshot of the container).

### Trash

- Delete moves the directory to `trash/<id>` without asking, because it can be undone. Favourites stay, so a restored
  recipe is a favourite again.
- The trash page shows the titles on face-down cards with two buttons each: restore (moves the directory back) and
  delete for good (removes the directory and the id from `favorites.json`). One click each, no further question.
- A recipe in the trash cannot be viewed, searched or edited. Nothing is emptied automatically.

## Data model

`recipe.json`, read and written with `kotlinx.serialization`. Unknown keys are ignored, missing optional keys get
defaults, so the format can grow.

```json
{
  "title": "Käsespätzle",
  "description": "Wie bei Oma.",
  "servings": 4,
  "prepMinutes": 30,
  "cookMinutes": 15,
  "tags": ["Hauptgericht", "vegetarisch"],
  "ingredients": [
    { "amount": 400, "unit": "g", "name": "Mehl" },
    { "amount": 4, "unit": "Stück", "name": "Eier" },
    { "amount": 150, "unit": "ml", "name": "Wasser" },
    { "amount": 1, "unit": "TL", "name": "Salz" },
    { "amount": 200, "unit": "g", "name": "Bergkäse", "note": "gerieben" },
    { "amount": 1.5, "unit": "Stück", "name": "Zwiebeln" },
    { "amount": 1, "unit": "EL", "name": "Butter", "note": "zum Braten" }
  ],
  "steps": [
    "Mehl, Eier, Wasser und Salz zu einem zähen Teig schlagen.",
    "Zwiebeln in Ringe schneiden und in Butter goldbraun braten.",
    "Spätzle schaben und abwechselnd mit Käse schichten."
  ],
  "notes": "Mit Röstzwiebeln obendrauf.",
  "source": "Oma",
  "createdAt": 1766145600000,
  "updatedAt": 1766145600000
}
```

Fields:

| Field | Type | Default | Description |
|---|---|---|---|
| `title` | String | required | Shown everywhere, free to change |
| `description` | String? | `null` | One or two sentences under the title |
| `servings` | Int | `1` | Base amount all ingredient amounts refer to |
| `prepMinutes`, `cookMinutes` | Int? | `null` | Shown when set |
| `tags` | List of String | empty | Free text, filterable in the list. There is no tag management: a tag exists as long as a recipe has it, the form suggests the existing ones |
| `ingredients` | List | empty | In the order of the form |
| `steps` | List of String | empty | Numbered automatically in the view, never in the text |
| `notes`, `source` | String? | `null` | Free text |
| `createdAt`, `updatedAt` | Long | now | Unix milliseconds from the injected clock |

Whether a recipe has a photo is decided by the file `cover.jpg`, not by a field.

Ingredient:

| Field | Type | Description |
|---|---|---|
| `amount` | Double | Required, greater than 0. Always one concrete number, decimals allowed (`1.5`), no ranges |
| `unit` | String | Required, chosen from a fixed list per language (`g`, `ml`, `EL`, `TL`, `Prise`, `Dose`, `Stück`), never converted. A unit that is not in the list (after a change of `language`) stays as it is |
| `name` | String | Required |
| `note` | String? | Shown after the name, "gerieben", "zimmerwarm" |

## Servings scaling

- `factor = wantedServings / servings`. `amount` is multiplied, units stay as they are.
- Display rounding: values below 10 to at most two decimals, from 10 upwards whole numbers, with the decimal
  separator of the configured language (`1,5` or `1.5`). The same rule for every unit, so `1,5 Stück Zwiebeln` is a
  valid result. No thousands separator, and never `0`. At the base servings an amount is shown as it was typed
  (`12,5 ml` stays `12,5 ml`).
- The text of steps is never changed. Amounts mentioned inside a step text do not scale.
- The edit form always shows and stores the base amounts.

## Authentication and authorisation

OIDC only. Works with any provider that has a UserInfo endpoint and sends a groups claim, for example
[Kodic](https://github.com/nexus421/Kodic).

- Authorization code flow with PKCE (`S256`), confidential client with secret. Scopes `openid profile groups`.
- After the token request the app calls the UserInfo endpoint with the access token and reads `sub`, `name` (or
  `preferred_username`) and the groups claim. No JWT library and no ID token validation needed, because the token
  comes straight from the provider over TLS and UserInfo is called directly.
- `canEdit = groups intersects editorGroups` from the config. Everybody else who signs in may only read. The footer greets
  editors as cook and readers as apprentice, with their name if the provider sends one.
- Who may sign in at all is decided in the provider, not here: limit the app there to a group such as `family`.
- Session: a cookie signed with the key from the config, `__Host-` prefix, `HttpOnly`, `Secure`, `SameSite=Lax`, valid for
  30 days. It contains the time of the sign-in and the server checks the age, `Max-Age` alone is only a request to the
  browser. Group changes in the provider take effect at the next sign-in.
- Ktor refuses `Secure` cookies on plain HTTP, and behind the proxy every request is plain HTTP. The cookie is therefore
  written as a raw header.
- Every page requires a session. Without one the app redirects to the provider. Public are only `/healthz`, static
  assets and two pages that never redirect on their own, each with a sign-in button:
  - Signed out: after `POST /auth/logout`. Otherwise the provider, where the session goes on, would sign the user in again
    at once.
  - No access: when the provider answers with an error such as `access_denied`. Otherwise it would be an endless loop.
- All write routes except favourites check `canEdit` on the server, hiding buttons is only cosmetic.
- Write routes are `POST` only and check that `Origin` matches the configured `publicUrl` (CSRF protection without
  tokens).

## Configuration

One `config.json` next to the JAR (or given with `config=<path>`), read once at start into data classes with
defaults. `config.example.json` is versioned, `config.json` is gitignored. An invalid config exits with code `78`.

| Field | Type | Default | Description |
|---|---|---|---|
| `port` | Int | `8080` | HTTP port on `127.0.0.1`, TLS is done by the reverse proxy |
| `publicUrl` | String | required | `https://rezepte.example.com`, used for redirects and the `Origin` check |
| `dataDir` | String | `./data` | See [Storage](#storage) |
| `language` | String | `"de"` | `de` (German with a Bavarian accent) or `en`, see [Language](#language) |
| `sessionSecret` | String | required | At least 32 random bytes as hex, signs the session cookie |
| `oidc.issuer` | String | required | Discovery at `<issuer>/.well-known/openid-configuration` |
| `oidc.clientId` | String | required | |
| `oidc.clientSecret` | String | required | |
| `editorGroups` | List of String | `["admin"]` | Members of any of these groups may edit |

Everything else is a constant in the code: session 30 days, claim `groups`, longest image edge 1600 px, thumbnail 480 px,
20 MB per request.

## Pages and routes

| Route | Who | Purpose |
|---|---|---|
| `GET /` | all | Hand of cards, search field (title, tags, ingredient names, case and umlaut insensitive), tag chips as filter, all recipes. `?q=`, `?tag=` and `?trumps=1` filter on the server, the script filters while typing. A filtered list has no hand |
| `GET /r/{id}` | all | Recipe view, `?servings=n` scales, "keep screen on" toggle (Wake Lock API, in the script) |
| `GET /new`, `POST /new` | editors | Empty form |
| `GET /r/{id}/edit`, `POST /r/{id}` | editors | Same form, filled |
| `GET /import`, `POST /import` | editors | Guide, prompt and field for the answer, then the form or a list, see [Import](#import) |
| `POST /import/save` | editors | Store the chosen recipes of the list |
| `POST /r/{id}/favorite` | all | Add or remove the recipe from the own favourites |
| `POST /r/{id}/delete` | editors | Move to the trash |
| `GET /trash` | editors | Titles of the deleted recipes |
| `POST /trash/{id}/restore`, `POST /trash/{id}/purge` | editors | Restore or delete for good |
| `GET /img/{id}/{file}` | all | Only `cover.jpg` and `cover-thumb.jpg`, no path traversal |
| `GET /auth/login`, `GET /auth/callback`, `POST /auth/logout` | public | OIDC |
| `GET /healthz` | public | `200` when `dataDir` is readable |

The form is one multipart request with all fields and the photo, so a new recipe can have a photo right away and nothing
typed gets lost. Rows for ingredients and steps are added, moved and removed by the script, without it by submit buttons
the server answers with the changed form. In that case a chosen photo has to be chosen again.

Mobile first: the recipe view is mostly used on a phone next to the stove. Large font, ingredients before steps,
no hover-only controls.

## Import

Formats of other apps and websites change and break. Noggerl therefore reads only its own format, and an LLM in a chat of
the user's choice does the converting. Noggerl opens no link and calls no LLM.

The import is linked at the top of every page, next to the button for a new recipe.

1. The user pastes a link or text (at most 10,000 characters) or leaves the field empty when a photo or file will be
   attached in the chat. The script appends it to the prompt, it never reaches the server.
2. "Copy prompt" puts everything into the clipboard. When the browser refuses, and without the script, the prompt can be
   unfolded and copied by hand.
3. The user pastes the answer of the chat into the second field.

The prompt is written in the configured language and explains every field, the units of the form and the existing tags. It
asks the LLM to invent nothing, to say so when it cannot open a link, to translate into the configured language and to
convert foreign units. Things Noggerl cannot store get a fixed rule: "2 to 3" becomes 2 with a note, "salt to taste"
becomes 1 pinch with a note, a missing number of servings is estimated and noted.

Reading the answer:

- One object or an array in the format of `recipe.json`. Text and code blocks around it do not matter.
- Every recipe passes the same checks as the form. `createdAt`, `updatedAt` and unknown keys are ignored.
- If any part of the answer is cut off or broken, nothing is imported. A recipe never gets lost without a word.
- One recipe opens in the form for a new recipe, mistakes on top. There it can be corrected, get a photo and be saved.
- Several recipes become a list to choose from. Recipes with a mistake cannot be chosen, recipes with a title that
  already exists are not chosen from the start.
- Nothing is stored in between: the answer travels along in the list and is checked again when saving.

## Images

- One photo per recipe. Upload accepts JPEG, PNG and WebP. Reading WebP on the JVM needs TwelveMonkeys `imageio-webp`
  (pure Java, read only).
- Every upload is decoded, EXIF orientation applied, scaled down and written as JPEG (quality about 0.85) together with
  a thumbnail. The original is not kept, a new photo replaces the old one.
- The file name never changes, so image URLs carry `?v=<updatedAt>`. A browser then never shows the old photo.
- A recipe without a photo gets a drawn card face, not an empty space.

## Deployment

- systemd unit in `deploy/`, `RestartPreventExitStatus=64 78`.
- Behind any reverse proxy on the same machine, which terminates TLS and forwards to `127.0.0.1`.
- `dataDir` on its own path, a copy of it is the backup.

## Tests

Small and focused, `kotlin.test` plus `ktor-server-test-host`:

- Scaling and number formatting (rounding, decimal comma).
- Slug creation (umlauts, collisions).
- Suit: the same id always gives the same suit.
- `recipe.json` round trip, including unknown keys and missing optional keys.
- Import: text around the JSON, broken answers, numbers as text, mistakes, choice from a list. The example in the prompt
  can be imported.
- Trash: delete, restore, purge, and a new recipe never takes an id that is in the trash.
- Session: a cookie older than 30 days or with a wrong signature is rejected.
- Routes: read-only user gets `403` on every write route except favourites, editor can create, edit, delete and restore.
- Signed out and no access pages do not redirect.
