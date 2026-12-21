# Deployment (release to the group VM)

The group VM **deti-tqs-04.ua.pt** runs two environments side by side:

- **production**: the last **release**. At the end of an iteration (or when the team wants it
  updated) someone pushes a version tag on `main`, and
  [`.github/workflows/cd.yml`](../.github/workflows/cd.yml) deploys it (steps below).
- **staging**: every commit of `main` whose CI passed, for the long tests (end-to-end and load
  test). See [Staging](#staging).

Production deployment from a tag:

1. **check**: the tag looks like `v0.4` / `v1.0` / `v1.0.1`, points to a commit that is on `main`,
   and the checks `backend`, `frontend` and `smoke-test` passed on that commit.
2. **publish** (GitHub-hosted runner): builds the backend, frontend and fleet simulator images and
   pushes them to GHCR as `ghcr.io/alocar-ua/alocar-backend`, `ghcr.io/alocar-ua/alocar-frontend`
   and `ghcr.io/alocar-ua/alocar-simulator`, tagged with the commit SHA, the version tag and
   `latest`.
3. **deploy** (the self-hosted runner on the VM, the only one in this repository): pulls the images of that commit and
   restarts the stack with `docker-compose.yml` + [`docker-compose.deploy.yml`](../docker-compose.deploy.yml)
   (Compose project `alocar`), waits until every container is healthy, smoke-tests
   `GET /api/v1/hubs` through the frontend proxy (it must answer **401**: the backend is up and the
   API needs a token) and removes older images of this repository.
4. **release**: creates the GitHub release of the tag, with notes generated from the pull
   requests merged since the previous tag.

## Making a release

Versions follow the iterations: `v0.4` at the end of I4, `v1.0` at the end of I5 (the final
version the course asks for). A fix to a release is `v0.4.1`.

1. Make sure everything for the iteration is merged into `main` and CI on `main` is green.
   Pull requests that add Flyway migrations must be merged in version order (V8 before V9 ...):
   a release that would put V10 on the VM before V8 makes the backend refuse to start.
2. Tag the last commit of `main` and push the tag:

   ```bash
   git switch main && git pull
   git tag -a v0.4 -m "I4"
   git push origin v0.4
   ```

   Or on GitHub: Releases > *Draft a new release* > *Choose a tag* > type `v0.4` > target `main` >
   *Publish release* (the workflow then keeps that release instead of creating one).
3. Follow the run in Actions > **CD**. When it ends, the VM serves the new version.

A tag that is not on `main`, or whose commit did not pass CI, is refused by the **check** job and
nothing is deployed.

The VM is only reachable from the UA network (or the UA VPN), so GitHub-hosted runners cannot reach
it over SSH; the runner on the VM connects out to GitHub instead. No SSH key or UA password is
stored in GitHub.

| What | URL (UA network / VPN) |
| ---- | ---------------------- |
| Application | http://deti-tqs-04.ua.pt/ |
| API docs (Swagger UI) | http://deti-tqs-04.ua.pt:8080/swagger-ui.html |
| Health | inside the VM: `docker compose -p alocar exec backend wget -qO- localhost:8081/actuator/health` (management port, not published) |

A manual redeploy of a release: Actions tab > **CD** > *Run workflow*, field *tag* (e.g. `v0.4`).

## One-time setup

### On the VM

```bash
ssh <ua-user>@deti-tqs-04.ua.pt      # UA universal user; VPN when outside the UA network

# 1. Docker Engine and the Compose plugin (skip what is already installed)
docker version && docker compose version
sudo usermod -aG docker "$USER"       # then log out and in again; `docker ps` must work without sudo

# 2. GitHub Actions runner: GitHub > repository Settings > Actions > Runners > New self-hosted runner
#    > Linux x64. Run its download commands in ~/actions-runner, then configure it:
cd ~/actions-runner
./config.sh --url https://github.com/Alocar-UA/Alocar --token <TOKEN-FROM-THAT-PAGE> \
  --name deti-tqs-04 --unattended
sudo ./svc.sh install "$USER" && sudo ./svc.sh start   # runs as a service, survives logout/reboot
```

The token on the runner page expires after one hour and is only used once; it is not a secret to
keep. The deploy job runs on any runner labelled `self-hosted`; if a second self-hosted runner is
ever added to this repository, give this one a dedicated label and use it in `cd.yml`. Do not change Docker's network settings: the VM already creates Docker networks under
10.139.x.x, and the range 172.18.x.x must not be used (it conflicts with the VPN).

### On GitHub (repository settings, admin)

- **Secrets and variables > Actions > New repository secret** `GRAFANA_ADMIN_PASSWORD`: password of the Grafana `admin` user (required; see [observability.md](observability.md)).
- **Secrets and variables > Actions > New repository secret** `DB_PASSWORD`: a long random
  password (e.g. `openssl rand -base64 24`). It is set on the first deployment, when the database
  volume is created; changing it later also requires changing it inside PostgreSQL (or deleting the
  `alocar_db-data` volume, which erases the data).
- **Environment `deti-vm` > Environment secrets** (Settings > Environments > `deti-vm`; a
  repository secret also works). **Action for the team: create both before the first deployment
  that includes the login (SCRUM-361).**
  - `JWT_SECRET` (**required**): the key that signs the login tokens (HS256), at least 32 bytes of
    random data, e.g. `openssl rand -base64 48`. The backend does not start without it or with a
    shorter one, and the **deploy** job fails early when it is missing. Changing it logs everyone out
    (their tokens stop being valid).
  - `DEMO_PASSWORD` (optional): the password given at startup to the demonstration accounts below.
    It must satisfy the password policy (15 to 64 characters, not a common password), otherwise the
    backend does not start. Without it the demonstration accounts exist but nobody can log in with
    them. It is only given to demonstration accounts that have no password yet (and no pending
    activation link), so changing the secret later has no effect on accounts that already got one.
    To rotate it, clear those hashes (`UPDATE accounts SET password_hash = NULL WHERE demo;` in the
    database container) and restart the backend. Share it with the team outside the repository; it
    is never written in this repository.
- **Optional repository variables** `FRONTEND_PORT` (default 80) and `BACKEND_PORT` (default 8080),
  if a port is already taken on the VM.
- The `deti-vm` environment (Deployments tab, with the app URL) already exists from earlier
  deployments; create the two secrets above in it. Only version tags on `main` are deployed because
  the **check** job verifies them.
- **Actions > General > Fork pull request workflows from outside collaborators**: *Require approval
  for all external contributors*. The repository is public and has a self-hosted runner, so a
  fork must not be able to run its own workflow on the VM without approval.

### Demonstration accounts

The migrations create these accounts without a password; the backend gives them `DEMO_PASSWORD`
when it starts (if set). Log in with `POST /api/v1/auth/login` (or *Authorize* in Swagger UI with the
token it returns).

| Email | Role | Scope |
| ----- | ---- | ----- |
| `franqueador@alocar.demo` | `FRANCHISOR` | the whole network (read only, registers franchises) |
| `franqueado.valedaria@alocar.demo` | `FRANCHISEE` | franchise Vale da Ria |
| `gestor.acacias@alocar.demo` | `MANAGER` | Residencial Quinta das Acácias |
| `tiago.mendes.1@exemplo.pt` | `RESIDENT` | resident Tiago Mendes (Quinta das Acácias) |
| `rita.faria.2@exemplo.pt` | `RESIDENT` | resident Rita Faria (Quinta das Acácias) |
| `hugo.pires.3@exemplo.pt` | `RESIDENT` | resident Hugo Pires (Quinta das Acácias) |

These six are the only demonstration accounts (marked `demo` by the migration, the residents by
their seeded email, not their name); no other account ever gets `DEMO_PASSWORD`, whatever its email.
A demonstration account re-invited to another email stops being one. The migration also gives an account to every other
resident that already existed before this deployment, but without a password: they cannot log in
until a password-reset flow exists (the data on the VM is synthetic).

Until the frontend gets its login page (a separate pull request), the web pages that call the API
receive 401.

### If the publish job fails with `denied` on GHCR

The organization must allow packages: organization Settings > Packages > allow members to
create packages. After the first push the packages appear under the organization and are linked
to this repository (label `org.opencontainers.image.source`), so the deploy job can pull them
with its `GITHUB_TOKEN`.

## Staging

[`.github/workflows/staging.yml`](../.github/workflows/staging.yml) runs when the **CI** workflow ends
successfully on a push to `main` (event `workflow_run`), or by hand (Actions > **Staging** > *Run
workflow*, on `main`, which also chooses the k6 profile). Its jobs:

1. **plan** (VM): logs the VM's CPUs, memory and disk, and decides with
   [`scripts/staging-plan.sh`](../scripts/staging-plan.sh) which of the next steps this commit needs.
   A step runs when a file it depends on changed since the last commit on which that step succeeded
   on staging (kept in `~/alocar-staging/state/` on the VM), so a docs-only merge runs nothing on the
   VM and a failed step is retried by the next merge. A manual run does everything.

   | Step | Runs when this changed (documentation and `src/test/` of backend/simulator never count) |
   | ---- | ---------------------------------------------------------------------------------------- |
   | deploy | `backend/`, `frontend/`, `simulator/`, the compose files, the workflow or the plan script; or staging is not running |
   | e2e | the same, plus `e2e/` |
   | load test | `backend/`, `simulator/`, `load-tests/`, the compose files, the workflow or the plan script |

2. **publish** (GitHub-hosted): builds the three images of the commit and pushes them to GHCR with
   tags `<sha>` and `staging` (`latest` and version tags stay for production).
3. **deploy to staging** (VM, environment `staging`): recreates the Compose project
   `alocar-staging` with an **empty database** and smoke-tests it (401 on `/api/v1/hubs`).
4. **e2e on staging** (VM): Playwright in the `mcr.microsoft.com/playwright` image against the staging
   frontend; results to Xray and, on failure, the `playwright-report` artifact. See
   [`e2e/README.md`](../e2e/README.md).
5. **load test on staging** (VM): k6 (`short` profile, or the one chosen by hand) and SLO3 against the
   staging backend, after the end-to-end tests. Results in the run summary and the `load-test-results`
   artifact. See [load-tests.md](load-tests.md).

The end-to-end tests and the load test only run here, on the VM; CI on GitHub-hosted runners checks
their code only (`e2e-code`, `load-test-code`).

### Staging next to production

| | Production | Staging |
| - | ---------- | ------- |
| Deployed by | `cd.yml`, version tag | `staging.yml`, each commit of `main` with green CI |
| Compose project | `alocar` | `alocar-staging` |
| Files on the VM | runner work folder | `~/alocar-staging/` (copied from the commit; the runner work folder is left to production) |
| Application | http://deti-tqs-04.ua.pt/ | http://deti-tqs-04.ua.pt:8000/ |
| API / Swagger UI | :8080 | :8001 |
| MQTT (VM loopback only) | 127.0.0.1:1883 | 127.0.0.1:1884 |
| Database | volume `alocar_db-data`, kept | volume `alocar-staging_db-data`, recreated on every deploy |
| Prometheus, Grafana | yes | no (saves memory for the tests) |
| Secrets | GitHub secrets (`DB_PASSWORD`, `JWT_SECRET`, ...) | random, made on the VM on the first deploy, in `~/alocar-staging/secrets.env` (mode 600); no GitHub secret needed |

The ports can be changed with the repository variables `STAGING_FRONTEND_PORT`,
`STAGING_BACKEND_PORT` and `STAGING_MQTT_PORT`. To log in to staging by hand, the demonstration
accounts use `DEMO_PASSWORD` from `~/alocar-staging/secrets.env`.

Only one job runs at a time on the VM (one runner), so a production deploy waits for a staging run
in progress (at most about 15 minutes with the `short` profile). The automatic load test is the
1-minute `short` profile so that production shares the VM with a heavy load for as little time as
possible; run the `full` profile by hand when production is not being demonstrated.

Operating staging on the VM:

```bash
cd ~/alocar-staging
docker compose -p alocar-staging -f docker-compose.yml -f docker-compose.deploy.yml ps
docker compose -p alocar-staging -f docker-compose.yml -f docker-compose.deploy.yml logs -f backend
docker compose -p alocar-staging -f docker-compose.yml -f docker-compose.deploy.yml down -v   # stop staging (the next run recreates it)
```

## Fleet simulator and MQTT broker

The stack also runs an MQTT broker (`mqtt`, Mosquitto 2.0.22) and the fleet simulator
(`simulator`, [`simulator/`](../simulator/README.md)), which sends one reading every 5 s for each
scooter of the app and rides the ones that residents pick up. The broker accepts clients without a password, so its port is
published on the VM's loopback interface only (`127.0.0.1:1883`; set `MQTT_PORT` in the deploy
job's environment if that port is ever taken). Its packages need no extra setup: the
`alocar-simulator` package is created on the first publish, like the other two (see the GHCR note
above if it is denied).

The speeding and theft demo (`simulator-speeding`, profile `demo`) does not run on the VM by
default, because it keeps raising alerts. To show it, start it by hand and stop it afterwards:

```bash
# the other simulator leaves TR-006 to the demo one
SIMULATOR_FLEET_EXCEPT=TR-006 docker compose -p alocar -f docker-compose.yml -f docker-compose.deploy.yml --profile demo up -d simulator simulator-speeding
# afterwards: stop the demo and give TR-006 back
docker compose -p alocar -f docker-compose.yml -f docker-compose.deploy.yml --profile demo stop simulator-speeding
docker compose -p alocar -f docker-compose.yml -f docker-compose.deploy.yml up -d simulator
```

A deploy runs `up --remove-orphans` without the profile, which leaves a stopped demo container
alone; remove it with `rm` if it is no longer wanted.

## Operating the stack on the VM

```bash
cd ~/actions-runner/_work/Alocar/Alocar
docker compose -p alocar -f docker-compose.yml -f docker-compose.deploy.yml ps
docker compose -p alocar -f docker-compose.yml -f docker-compose.deploy.yml logs -f backend
docker system df                      # disk space is limited: keep an eye on it
```

Rollback: Actions > **CD** > *Run workflow* with an older tag (e.g. `v0.3`). Its images are still
in GHCR. The database is not rolled back: the older backend runs on the newer schema (Flyway
ignores migrations it does not know), which breaks if a new column is required. When the bad
release added a migration, prefer a fix release (`v0.4.1`).
