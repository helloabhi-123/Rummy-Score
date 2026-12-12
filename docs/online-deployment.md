# Online Rummy deployment and operations

The 1.2.0-preview.2 client also accepts an explicitly confirmed custom HTTPS origin
when no origin is embedded in the build. Enter that origin on Play with friends,
choose a player name, confirm the destination, and create or join a room. Invites
include the service origin and room code. Ship a build with
`-PrummyServerUrl=https://YOUR-DOMAIN` to fix the release to your own service.
Deploy the updated server with this client for lobby limits, final-hand results
and Points rematches. Protocol 2 remains compatible with older room snapshots.

The supplied systemd configuration uses `HOST=127.0.0.1`, `PORT=8080`,
`RUMMY_DATABASE=/var/lib/rummyscore/rummy.db`, and
`RUMMY_TRUST_LOOPBACK_PROXY=true` behind the supplied Caddy proxy. No account
credential or game session token belongs in the APK or invitation link.

Updated on 2026-12-07 for protocol 2, Node 24 (at least 24.14.1), schema 3.
Schema 1/2 databases upgrade in place; back up the stopped or live database with
the snapshot script before upgrading. Profile editing needs the updated server.
These files prepare a **single Linux systemd host**. No server has been purchased,
created or published. GitHub Pages can host a download page, but cannot run this
persistent game service. Hosting cost depends on the provider; no free hosting
claim is made here.

## Install a staging service

1. Select a Linux host with systemd, persistent storage and a public domain you
   control. Use a test environment first. Point the domain's DNS to that host.
2. Install a maintained Node 24 patch release and Caddy through their official
   installation instructions. Confirm `/usr/bin/node --version` is 24.x and at
   least 24.14.1; adjust ExecStart paths if your installation differs.
3. Create a dedicated unprivileged `rummyscore` service user. Copy **only** the
   `server/src`, `server/scripts`, `server/package.json` and deployment files into
   `/opt/rummyscore/server`, owned by root and readable by that service user.
   No npm installation is required. Never copy keystores, .tools, local databases,
   .git, passwords or the Android workspace wholesale to a public server.
4. Install `server/deploy/rummyscore.service` as
   `/etc/systemd/system/rummyscore.service`. `StateDirectory` creates the private
   `/var/lib/rummyscore` directory. Set the host clock to synchronize automatically.
5. Replace `games.example.invalid` and the certificate email in the supplied
   Caddyfile. Validate with `caddy validate --config /etc/caddy/Caddyfile` before
   reloading Caddy. Permit public TCP 80/443 and restrict SSH administration.
   **Never expose port 8080.** The Node service listens only on loopback.
6. Run `systemctl daemon-reload`, then `systemctl enable --now rummyscore` and
   reload Caddy. Test `node server/scripts/healthcheck.mjs https://YOUR-DOMAIN`
   from a different machine. Configure an external monitor to run the same health
   check once per minute and alert the owner after repeated failures. Inspect
   `journalctl -u rummyscore`, disk capacity and backup age; avoid request/body logs.
7. Build a staging Android APK with
   `-PrummyServerUrl=https://YOUR-DOMAIN`. The release origin must be HTTPS;
   no production HTTP exception was added. Use a test device/profile and protect
   existing games before changing application signatures.

Caddy terminates HTTPS and **overwrites** `X-Rummy-Client-IP` with the direct
client address. Node accepts that header only from loopback when the service
explicitly enables `RUMMY_TRUST_LOOPBACK_PROXY=true`. Do not put a CDN or another
proxy in front of Caddy without redesigning and testing this trust boundary.
Other local users on the server can impersonate that loopback proxy: restrict
host access. The default direct-development mode ignores forwarding headers.
See [Caddy reverse proxy documentation](https://caddyserver.com/docs/caddyfile/directives/reverse_proxy).

## Backup and restore

The service database includes private hands and hashed guest session credentials.
Restrict filesystem access and encrypt any off-host backup storage. The scripts
use SQLite's online backup API to include committed WAL data, then check schema,
integrity and foreign keys. They publish a new file without overwriting existing
files. Never copy only a live `.db` file while ignoring its WAL.

From the repository root, with an existing private destination directory:

```text
node server/scripts/snapshot.mjs /var/lib/rummyscore/rummy.db /PRIVATE-DIRECTORY/unique-backup.db
```

Install the supplied backup service and timer in `/etc/systemd/system`, reload
systemd and run `systemctl enable --now rummyscore-backup.timer`. Check a manual
`systemctl start rummyscore-backup.service` and inspect its exit status before
relying on the timer. Backups are written daily into `/var/lib/rummyscore-backups`.
The timer alone does **not** provide off-host copies, encryption, rotation or alerts.
Configure those with the chosen host's private backup service; keep at most 30 days
unless an explicit retention policy requires otherwise. Monitor disk usage.

Restore drill:

1. Stop the game service and protect the current database directory, including
   WAL/SHM files. Record the outage; notify test participants.
2. Create a verified copy into a **new unused path** using the same snapshot tool:
   `node server/scripts/snapshot.mjs /PRIVATE/backup.db /var/lib/rummyscore/restored.db`.
   The tool refuses to overwrite an existing file. Do not start the service on a
   different file until its permissions/owner are correct.
3. Change `RUMMY_DATABASE` in a systemd override to the restored path, reload and
   restart. Check health, guest authentication and room recovery. Startup gives
   eligible active rooms a 90-second grace period. Restoring an older backup loses
   moves accepted since that backup; rollback is not invisible to players.
4. Use a separate staging copy for regular restore drills. Never run two service
   processes against the same game database. Do not use the `Store` constructor
   for a read-only backup inspection: startup intentionally updates active rooms.

## Capacity, retention and release gates

Current safeguards: 16 KiB JSON bodies, 256 KiB Android responses, 240 requests/min
per IP (120 POST, 30 guest creations), two pending polls/player, 256 pending polls
globally, 512 sockets, 20-second long polls, three active rooms/creator and 1,000
recent rooms. Limits are per process and reset on restart. Shared Wi-Fi/mobile
carrier addresses can share IP quotas. This is bounded staging protection, not a
distributed denial-of-service defense or a guarantee of production capacity.

Hourly maintenance removes rooms inactive over 30 days and their receipts/results,
expired sessions and old unreferenced guest identities. Rooms are unavailable after
24 hours without activity; session lifetime is seven days. Backups require separate
retention. No admin dashboard, verified account recovery or money/wagering is
implemented. Local scorekeeper Room data is separate and is not uploaded.

Use one process/host with durable SQLite storage. Do not configure auto-scaling
replicas or ephemeral storage. Before public play, test the actual TLS edge,
backup timer/off-host restore, alert delivery and six physical Android phones on
different networks. Resolve the existing application-ID registration/key issue,
use the original owner signing key and verify the final signed APK on a Redmi
device. No new public APK or release is created by these deployment files.
