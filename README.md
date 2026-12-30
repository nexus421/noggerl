<p align="center">
  <img src="src/main/resources/static/favicon.svg" width="96" alt="Noggerl logo: three dumplings">
</p>

<h1 align="center">Noggerl</h1>

<p align="center">
  <b>Einfach gschmackig. A small recipe collection you host yourself.</b><br>
  Your recipes are cards of a Bavarian deck, dealt anew on every visit.
</p>

<p align="center">
  <img src="docs/images/start.jpg" width="900" alt="Start page: five recipe cards fanned out on green felt below the headline Was koch ma heid?">
  <br>
  <img src="docs/images/recipe.jpg" width="900" alt="Recipe page: card, title, ingredients with a dial for the servings, and the steps on cards">
</p>

Noggerl stores recipes for a household and does nothing else: no meal planner, no shopping lists, no cookbooks, no
built-in AI. Few features, few settings, few moving parts.

The website speaks German with a Bavarian accent. That is on purpose. English is there as well, but you have to ask for
it: `"language": "en"`.

## Import from almost anywhere

A link, a copied text, a photo of grandma's handwritten card or the export of another app: if an AI chat can read it,
Noggerl can import it. Noggerl writes the prompt, you paste it into the chat of your choice and paste the answer back.
Foreign units and languages are converted along the way.

No API key, no subscription, no connection to an AI. Noggerl checks the format of every answer, and you look it over
before you save, because an AI can make mistakes.

## Features

- A hand of five cards on the start page, dealt anew on every visit: your favourites ("trumps"), filled up with chance
- Servings scaling, search that ignores case and umlauts, free tags without any management
- Amounts are numbers with a unit, so scaling always works
- One photo per recipe from JPEG, PNG or WebP, turned upright and scaled down
- A trash with two buttons: restore or delete for good
- Sign-in through OpenID Connect, for example with [Kodic](https://github.com/nexus421/Kodic). Groups decide who is cook
  and may edit, everybody else is an apprentice and may read
- Installable on the phone as an app, with a switch that keeps the screen on while you cook
- No database: one directory per recipe with a readable `recipe.json`, a backup is a copy
- Works without JavaScript, one script of 120 lines adds comfort

## Scope

Noggerl follows KISS and should stay small, in the code and in daily use: as little configuration as possible, as much
as needed. So new features are not ruled out, but most requests will be declined, good ideas included.

Noggerl will not get:

- Meal planner, shopping list, pantry or cookbooks
- Comments or ratings
- Fetching recipes from URLs or reading the formats of other apps, the import takes only its own format
- A connection to an AI, the import only prepares a prompt to copy
- Nutrition values or unit conversion
- Ingredient groups or images per step
- Own user accounts, sign-in is the job of your identity provider
- A database

If you need these, a larger tool like Mealie is a better fit. Bug reports are always welcome. Report security issues
privately, see [SECURITY.md](SECURITY.md). Please open an issue before you send a pull request for a new feature.

## Quick start

You need Java 25 or newer. Download `noggerl.jar` from the [releases](https://github.com/nexus421/Noggerl/releases).

Copy [config.example.json](config.example.json) to `config.json`, fill it in, then:

```bash
java -jar noggerl.jar config=config.json
```

To look around without an identity provider, with sample recipes and a mock sign-in:

```bash
./gradlew devRun
```

Open `http://localhost:18100` and choose a user.

## Command line

| Argument | Description |
|---|---|
| `config=<path>` | Config file, default `config.json` |
| `config=-` | Reads the config from standard input, used by the systemd unit |

| Exit code | Meaning |
|---|---|
| `0` | Stopped |
| `1` | The server could not start, for example because the port is taken |
| `64` | Unknown argument |
| `78` | Config or data directory rejected, a restart cannot fix it |

## Documentation

- [Configuration](docs/configuration.md): every field, and how to connect an identity provider
- [Deployment](docs/deployment.md): systemd, reverse proxy, backup
- [Security](docs/security.md): who may do what, sessions, photos and what you should do
- [Development](docs/development.md): build, tests, project layout, routes
- [Concept](docs/concept.md): how Noggerl works in detail

## Why Noggerl

It replaced Mealie, which does far more than I need: I only want to store recipes and cook from them.

Noggerl is named after my favourite dish.

## Credits

The fonts [Grenze Gotisch](https://github.com/Omnibus-Type/Grenze-Gotisch) and
[Hanken Grotesk](https://github.com/marcologous/hanken-grotesk) are part of the JAR under the SIL Open Font License,
see `src/main/resources/static/fonts`. Noggerl is written with AI: code, tests and documentation were created with
Claude by Anthropic, directed and tested by the author.

## License

[MIT](LICENSE), Copyright 2026 Marvin Kickner. The fonts keep their own license, see above.
