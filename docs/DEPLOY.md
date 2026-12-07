# Deploying the EcoQuest online server

Players install the game on their own PCs. The game talks to a small server that stores
accounts, level progress, shop items and the shared leaderboard. The server and database run on
free plans with no time limit:

| Part | Service | Free plan limits |
|---|---|---|
| Server (`server/`) | [Render](https://render.com) web service | Sleeps after 15 idle minutes. The first request after that takes about 1 minute. |
| Database | [Neon](https://neon.tech) PostgreSQL | 0.5 GB of storage, which is plenty here. Sleeps when idle and wakes in about a second. |

While the game is open it pings the server every 10 minutes, so the server only sleeps when
nobody is playing. Free-plan terms change, so check both sites' pricing pages before you rely
on them.

## 1. Create the database (Neon)

1. Sign up at neon.tech and create a project. Pick the region closest to your players.
2. On the project dashboard, open **Connect** and copy the connection string. It looks like
   `postgresql://user:password@ep-xxxx-pooler.region.aws.neon.tech/neondb?sslmode=require`.
   Either the pooled or the direct string works.
3. Keep the string private. Anyone who has it can read and change every account.

You don't need to create any tables. The server creates them the first time it starts.

## 2. Deploy the server (Render)

Render builds from GitHub, so push `render.yaml`, `.dockerignore`, `server/` and `src/` to the
branch you want to deploy first.

1. Sign up at render.com with your GitHub account.
2. Choose **New > Blueprint** and select this repository and branch. Render reads
   `render.yaml`, which creates one free web service named `ecoquest-server`.
3. When it asks for `DATABASE_URL`, paste the Neon connection string.
4. Wait for the first deploy to finish. It takes a few minutes. The log should end with
   `EcoQuest server listening on port ...`.
5. Copy the service URL, e.g. `https://ecoquest-server.onrender.com`. Opening
   `<URL>/health` in a browser should show `{"service":"ecoquest","ok":true}`.

After that, Render redeploys on every push to that branch. If it doesn't, check the
service's **Auto-Deploy** setting.

## 3. Point the game at the server

In `src/com/ecoquest/net/ServerConfig.java`, set:

```java
public static final String DEFAULT_URL = "https://ecoquest-server.onrender.com";
```

Use your own URL. Then build and share the game as usual. Every copy now uses online accounts.
The address must start with `https://`. The game refuses plain `http://` except for
`localhost`, so passwords are never sent unencrypted.

To force local files for one run anyway, set the environment variable `ECOQUEST_SERVER=local`
before `run.bat`.

Accounts already saved in local files are not copied to the server. Players register again
online.

## Testing on your own PC first

You need Docker Desktop, or any local PostgreSQL.

```cmd
docker run -d --name ecoquest-db -e POSTGRES_PASSWORD=secret -e POSTGRES_DB=ecoquest -p 5432:5432 postgres:17-alpine
set DATABASE_URL=postgres://postgres:secret@localhost:5432/ecoquest
server.bat
```

In a second window:

```cmd
set ECOQUEST_SERVER=http://localhost:8080
run.bat
```

To run the online tests as well: `set ECOQUEST_TEST_SERVER=http://localhost:8080` and `test.bat`.
They register cleaners with random names, so use a throwaway database.

To try the exact image Render builds:

```cmd
docker build -f server/Dockerfile -t ecoquest-server .
docker run -p 8080:8080 -e DATABASE_URL=... ecoquest-server
```

From inside a container, your PC's database is at `host.docker.internal`. Add
`?sslmode=disable` for a local database without SSL. SSL is required for every host except
`localhost`.

## API reference

All requests and responses are JSON. Errors look like `{"error": "...", "kind": "..."}`.

| Request | Auth | Purpose |
|---|---|---|
| `GET /health` | – | Liveness check, also used to wake the server |
| `POST /api/register` | – | `{username, email, password, role}` → `{token, account, progress, inventory}` |
| `POST /api/login` | – | `{identifier, password}`: username or email → same as register |
| `POST /api/reset-password` | – | `{username, email, password}` → `{account}`. Signs out every device. |
| `GET /api/leaderboard` | – | `{cleanliness, entries: [{username, role, score, stars, cleared}]}`, top 500 |
| `GET /api/stats` | – | `{cleanliness}` |
| `POST /api/score` | token | `{scoreEarned, money}`: adds a finished run |
| `POST /api/balance` | token | `{money}`: after a shop purchase |
| `PUT /api/progress` | token | `{stars[5], best[5], tutorial, story}`. Values only ever go up. |
| `PUT /api/inventory` | token | `{owned[], equippedBag, shoes, gloves, stamina, potions, scanners}` |

"token" means an `Authorization: Bearer <token>` header with the token from register or login.
Tokens last 30 days and are stored only as SHA-256 hashes.

## Known limits

- **Scores are trusted.** The game reports its own score and coins. The server rejects
  impossible values: more than 50,000 points in one run, negative or huge balances, more than
  3 stars. Someone who reads the code could still send fake but plausible results.
- **Password reset needs only the cleaner ID and email.** Anyone who knows both can reset the
  password, the same as in the local version. Safe resets would need the server to send a
  confirmation email.
- **Rate limits:** 10 wrong passwords lock that account's logins for 15 minutes. Each network
  address can make 120 account requests per minute.
- **The `developer` login** still works in online mode. It is checked inside the game, never
  reaches the server, and never appears on the leaderboard.
