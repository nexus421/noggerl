# Deployment

Noggerl runs behind a reverse proxy. It only listens on `127.0.0.1` and needs Java 25 or newer. It takes about 150 MB of
memory and up to about 400 MB once photos are uploaded, so plan 512 MB.

## Install with systemd

Every release carries `noggerl.jar` and its SHA-256 sum. The unit and the example config come from `main`:

```bash
cd "$(mktemp -d)"
curl -fL --remote-name-all https://github.com/nexus421/noggerl/releases/latest/download/noggerl.jar{,.sha256} \
  https://raw.githubusercontent.com/nexus421/noggerl/main/{deploy/noggerl.service,config.example.json}
sha256sum -c noggerl.jar.sha256
```

Then install, fill in the config (see [Configuration](configuration.md)) with `"dataDir": "/var/lib/noggerl"` and start:

```bash
sudo install -Dm 0644 noggerl.jar /opt/noggerl/noggerl.jar
sudo install -Dm 0600 config.example.json /etc/noggerl/config.json
sudoedit /etc/noggerl/config.json
sudo install -Dm 0644 noggerl.service /etc/systemd/system/noggerl.service
sudo systemctl daemon-reload
sudo systemctl enable --now noggerl
```

`journalctl -u noggerl` shows the log. systemd does not restart after exit code `64` or `78`, a wrong config has to be
fixed first. An update is a new JAR and `systemctl restart noggerl`, everybody stays signed in.

## Reverse proxy

Noggerl speaks plain HTTP, TLS ends at a reverse proxy on the same machine. Any proxy will do. It has to:

- forward everything to `http://127.0.0.1:8080`,
- pass the `Origin` header on unchanged,
- allow request bodies of 20 MB, for photos.

`publicUrl` has to be the address the browser shows, changes coming from any other origin are refused. Over HTTPS phones
also offer to install Noggerl as an app.

`GET /healthz` answers `200` as long as the data directory is readable.

## Backup and data

Everything is in `dataDir`, so a copy of it is a complete backup, also while Noggerl runs:

```
recipes/<id>/recipe.json, cover.jpg, cover-thumb.jpg
trash/<id>/
favorites.json
```

Files are read at start. After changing one by hand or copying recipes into the folder, restart Noggerl. The files must
belong to the user of the service. A `recipe.json` that cannot be read is named in the log and skipped.
