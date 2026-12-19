# Configuration

One JSON file, read once at start. Unknown keys are errors, and every problem is reported at once. An invalid config ends
Noggerl with exit code `78`. Start from [config.example.json](../config.example.json).

| Field | Type | Default | Description |
|---|---|---|---|
| `port` | Int | `8080` | HTTP port on `127.0.0.1`. TLS is the reverse proxy's job |
| `publicUrl` | String | required | Address in the browser such as `https://rezepte.example.com`, without path or trailing slash. `http` only works for localhost |
| `dataDir` | String | `./data` | Folder for recipes, trash and favourites |
| `language` | String | `"de"` | `de` is German with a Bavarian accent, `en` is English. Also decides between `1,5` and `1.5` and which units are offered. Recipes are never translated |
| `sessionSecret` | String | required | At least 64 hex characters, create it with `openssl rand -hex 32`. A new one signs everybody out |
| `oidc.issuer` | String | required | Issuer exactly as the provider names it |
| `oidc.clientId` | String | required | |
| `oidc.clientSecret` | String | required | |
| `editorGroups` | List of String | `["admin"]` | Members of any of these groups may create, edit and delete. Everybody else who signs in may read and choose favourites |

Not configurable: a sign-in lasts 30 days, a request may have 20 MB, photos get at most 1600 pixels.

## Identity provider

Noggerl works with every OpenID Connect provider that has a discovery document, a UserInfo endpoint and a `groups`
claim, for example [Kodic](https://github.com/nexus421/Kodic), a small self-hosted provider with passkeys.

1. Register an app with its own server (a "confidential client" with a secret), authorization code flow and PKCE
   (`S256`). In Kodic that is Admin, then Apps.
2. Redirect URI: `<publicUrl>/auth/callback`, for example `https://rezepte.example.com/auth/callback`.
3. Scopes: `openid`, `profile` and `groups`.
4. Limit the app in the provider to the people who may read. Noggerl lets everybody in whom the provider lets in.
5. Create a group for those who may also edit, such as `admin`, and name it in `editorGroups`.

Changed groups take effect at the next sign-in. To lock somebody out at once, change `sessionSecret`, which signs
everybody out.
