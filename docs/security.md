# Security

To report a security issue, see [SECURITY.md](../SECURITY.md).

## In short

- Noggerl has no accounts and no passwords. Sign-in only works through your OpenID Connect provider, with the
  authorization code flow, PKCE and a client secret.
- Without a sign-in only the sign-in and sign-out pages, `/healthz` and the static files are reachable. Recipes and
  photos are not.
- Everybody who signs in may read everything. Only members of `editorGroups` may create, edit and delete, the server
  checks that on every request.
- Changes are only accepted from Noggerl's own pages: the `Origin` header has to be exactly `publicUrl`.
- A strict Content Security Policy allows only Noggerl's own scripts and styles and forbids showing it in a frame.
- Noggerl listens on `127.0.0.1` only and expects a reverse proxy with TLS in front.

## Sessions

The session is a signed cookie, the server keeps no list of sessions. It is `HttpOnly`, `Secure` and lasts 30 days.
That is simple and survives a restart, but it has consequences:

- The groups are those of the sign-in. Whoever leaves an editor group, or is locked out at the provider, keeps the old
  rights until the next sign-in, at most 30 days.
- Signing out removes the cookie from that browser. A copy of it stays valid until the 30 days are over.
- To end every session at once, change `sessionSecret` and restart. Everybody has to sign in again.

## Photos

- A request may have 20 MB, a photo 50 megapixels. The size is checked before the photo is decoded, and only one photo
  is processed at a time.
- The upload itself is never stored. Noggerl decodes it and writes two new JPEG files without the metadata of the
  original, so the place where a photo was taken is gone as well.
- File names from the browser are not used. A photo is only served for a recipe that exists, under two fixed names.

## Import

- Noggerl opens no link and talks to no AI. It shows a prompt to copy and reads what is pasted back.
- The prompt contains the existing tags. The AI chat it is pasted into gets to see them, along with the recipe.
- A pasted answer is treated like the form: the same checks, only for editors, always shown before anything is stored.

## What you should do

- Limit the app in the provider to the people who may read. Noggerl lets everybody in whom the provider lets in.
- Keep the config readable for root only (`0600`), it holds the client secret and `sessionSecret`. Whoever knows
  `sessionSecret` can sign in as anybody.
- Create `sessionSecret` with `openssl rand -hex 32` and use it nowhere else.
- Protect backups of `dataDir` like the recipes themselves, nothing in it is encrypted.

## The service

The unit uses `DynamicUser`: a user without login that exists only while Noggerl runs. systemd then makes the system
read-only for it, gives it its own `/tmp` and forbids gaining new privileges. Noggerl can write to `/var/lib/noggerl`
only and has no capabilities.
