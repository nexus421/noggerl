# Deployment

Noggerl runs behind a reverse proxy. It only listens on `127.0.0.1` and needs Java 25 and about 130 MB of memory.

## Install with systemd

Take `noggerl.jar` from the [releases](https://github.com/nexus421/Noggerl/releases), the other two files from this
repository.

```bash
sudo install -Dm 0644 noggerl.jar /opt/noggerl/noggerl.jar
```

```bash
sudo install -Dm 0600 config.example.json /etc/noggerl/config.json
```

```bash
sudo install -Dm 0644 deploy/noggerl.service /etc/systemd/system/noggerl.service
```

Fill in `/etc/noggerl/config.json` (see [Configuration](configuration.md)) with `"dataDir": "/var/lib/noggerl"`, then:

```bash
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
