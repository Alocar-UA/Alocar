# Deployment (release to the group VM)

The group VM **deti-tqs-04.ua.pt** runs the last **release**, not every commit of `main`.
Merges into `main` during an iteration are built and tested by CI but are not deployed. At the
end of an iteration (or when the team wants the VM updated) someone pushes a version tag on
`main`, and [`.github/workflows/cd.yml`](../.github/workflows/cd.yml) deploys it:

1. **check**: the tag looks like `v0.4` / `v1.0` / `v1.0.1`, points to a commit that is on `main`,
   and the checks `backend`, `frontend` and `smoke-test` passed on that commit.
2. **publish** (GitHub-hosted runner): builds the backend, frontend and fleet simulator images and
   pushes them to GHCR as `ghcr.io/alocar-ua/alocar-backend`, `ghcr.io/alocar-ua/alocar-frontend`
   and `ghcr.io/alocar-ua/alocar-simulator`, tagged with the commit SHA, the version tag and
   `latest`.
3. **deploy** (the self-hosted runner on the VM, the only one in this repository): pulls the images of that commit and
   restarts the stack with `docker-compose.yml` + [`docker-compose.deploy.yml`](../docker-compose.deploy.yml)
   (Compose project `alocar`), waits until every container is healthy, smoke-tests
   `GET /api/v1/hubs` through the frontend proxy and removes older images of this repository.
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
| Health | http://deti-tqs-04.ua.pt:8080/actuator/health |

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

- **Secrets and variables > Actions > New repository secret** `DB_PASSWORD`: a long random
  password (e.g. `openssl rand -base64 24`). It is set on the first deployment, when the database
  volume is created; changing it later also requires changing it inside PostgreSQL (or deleting the
  `alocar_db-data` volume, which erases the data).
  - Optional repository variables `FRONTEND_PORT` (default 80) and `BACKEND_PORT` (default 8080),
    if a port is already taken on the VM.
  - The `deti-vm` environment (Deployments tab, with the app URL) is created by GitHub on the first
    run. Only version tags on `main` are deployed because the **check** job verifies them.
- **Actions > General > Fork pull request workflows from outside collaborators**: *Require approval
  for all external contributors*. The repository is public and has a self-hosted runner, so a
  fork must not be able to run its own workflow on the VM without approval.

### If the publish job fails with `denied` on GHCR

The organization must allow packages: organization Settings > Packages > allow members to
create packages. After the first push the packages appear under the organization and are linked
to this repository (label `org.opencontainers.image.source`), so the deploy job can pull them
with its `GITHUB_TOKEN`.

## Fleet simulator and MQTT broker

The stack also runs an MQTT broker (`mqtt`, Mosquitto 2.0.22) and the fleet simulator
(`simulator`, [`simulator/`](../simulator/README.md)), which sends one reading per scooter every 5 s
with the `alocar.yml` scenario. The broker accepts clients without a password, so its port is
published on the VM's loopback interface only (`127.0.0.1:1883`; set `MQTT_PORT` in the deploy
job's environment if that port is ever taken). Its packages need no extra setup: the
`alocar-simulator` package is created on the first publish, like the other two (see the GHCR note
above if it is denied).

The speeding and theft demo (`simulator-speeding`, profile `demo`) does not run on the VM by
default, because it keeps raising alerts. To show it, start it by hand and stop it afterwards:

```bash
docker compose -p alocar -f docker-compose.yml -f docker-compose.deploy.yml --profile demo up -d simulator-speeding
docker compose -p alocar -f docker-compose.yml -f docker-compose.deploy.yml --profile demo stop simulator-speeding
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
