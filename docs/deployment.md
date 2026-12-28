# Deployment

First do the [setup](../README.md#setup-with-your-own-accounts), as the app needs a filled `.env`. Run the
commands from the repository root.

## Kubernetes

Enable Kubernetes in Docker Desktop (Settings > Kubernetes). The manifests are in [deploy/k8s](../deploy/k8s).
First deployment, by hand:

```powershell
docker compose build web
kubectl apply -f deploy/k8s/namespace.yaml
kubectl -n intermond create secret generic intermond-secrets --from-env-file=.env
kubectl apply -k deploy/k8s
kubectl -n intermond rollout status deployment/web
```

The app is on http://localhost:30080. After this, every push deploys by itself (see [CI/CD](#cicd)).

| Task | Command |
|---|---|
| Show the pods | `kubectl get pods -n intermond` |
| Watch a rolling update | `kubectl get pods -n intermond -w` |
| Show everything | `kubectl get all,pvc,configmap,secret -n intermond` |
| Follow the app's log | `kubectl logs -f deployment/web -n intermond` |
| Find out why a pod does not start | `kubectl describe pod -l app=web -n intermond` |
| Which version is running | `kubectl get deployment web -n intermond -o wide` |
| Names of the environment variables | `kubectl exec deployment/web -n intermond -- sh -c 'env \| cut -d= -f1 \| sort'` |
| Open the database | `kubectl exec -it postgres-0 -n intermond -- sh -c 'psql -U $POSTGRES_USER -d $POSTGRES_DB'` |
| Restart the app | `kubectl rollout restart deployment/web -n intermond` |
| Go back to the previous version | `kubectl rollout undo deployment/web -n intermond` |
| Public address of the tunnel | `kubectl logs deployment/cloudflared -n intermond` |
| Pause the local app, so that emails are not analysed twice while Hetzner runs | `kubectl scale deployment web cloudflared -n intermond --replicas=0` |
| Start it again (a push does this too) | `kubectl scale deployment web cloudflared -n intermond --replicas=1` |
| Turn the public tunnel off | `kubectl scale deployment cloudflared -n intermond --replicas=0` |

**After changing `.env`**, replace the Secret and restart the app:

```powershell
kubectl delete secret intermond-secrets -n intermond
kubectl -n intermond create secret generic intermond-secrets --from-env-file=.env
kubectl rollout restart deployment/web -n intermond
```

**Prove that the data survives:** delete the database pod, wait for the new one, and reload the page.

```powershell
kubectl delete pod postgres-0 -n intermond
kubectl get pods -n intermond -w
```

`kubectl delete -k deploy/k8s` removes everything, **including the Secret**; create it again before the next deploy.

```mermaid
flowchart LR
    user([Browser]) -->|localhost:30080| websvc
    ms[Microsoft Graph] -->|webhooks| cf
    subgraph ns [namespace intermond]
        websvc[Service web<br>NodePort] --> web[Deployment web]
        cf[Deployment cloudflared<br>public tunnel] --> websvc
        web --> pgsvc[Service postgres<br>ClusterIP] --> pg[StatefulSet postgres]
        pg --> pvc[(PVC + PV)]
        conf[ConfigMap + Secret] -.-> web
        conf -.-> pg
    end
```

## CI/CD

Every push to `main` or `java-rewrite` runs [ci-cd.yml](../.github/workflows/ci-cd.yml):

```mermaid
flowchart LR
    push([git push]) --> test[build-test<br>GitHub runner] --> image[image<br>push to Docker Hub,<br>tag = commit SHA] --> deploy[deploy<br>runner on the PC] --> k8s[Kubernetes<br>rolling update]
    image -->|only main| production[production<br>GitHub runner] --> hetzner[Hetzner<br>app.interfreight.cloud]
```

A pull request runs only the tests.

**Set up once:** in the repository settings under *Secrets and variables > Actions*, add the variable
`DOCKERHUB_USERNAME` and the secret `DOCKERHUB_TOKEN`. Under *Actions > Runners*, add a self-hosted runner
and follow GitHub's steps in the folder `actions-runner` (Git ignores it).

**Every time:** the deploy step waits until the runner is on.

```powershell
cd actions-runner
.\run.cmd
```

Then, in another terminal:

```powershell
git add .
git commit -m "Describe the change"
git push
```

More about the pipeline: [intermond-cicd.pdf](intermond-cicd.pdf).

## Production (Compose + Caddy)

**Every push to `main` deploys to https://app.interfreight.cloud** once the tests pass. The job `production` runs
[deploy.sh](../deploy/production/deploy.sh) on the server. If the new version is not healthy within two minutes,
the script goes back to the old one and the job fails. A migration of the database is not undone; [restore the backup](#backups) for that.

The key in the GitHub secret `PRODUCTION_SSH_KEY` can only run this script, and the script only accepts commits
of `main`. To go back by hand, re-run the `production` job of an older pipeline run.

Caddy serves HTTPS on ports 80 and 443, and the app publishes no port of its own. The app is in `~/intermond`:

| Task, on the server in `~/intermond` | Command |
|---|---|
| Use both Compose files | `export COMPOSE_FILE=docker-compose.yml:deploy/production/docker-compose.prod.yml` |
| Show what runs | `docker compose ps` |
| Follow the app's log | `docker compose logs -f web` |
| Deploy a commit by hand | `bash deploy/production/deploy.sh <commit SHA>` |

### Turn the live site off and on

Run these on your PC. They ask for the passphrase of your SSH key.

| Task | Command |
|---|---|
| Turn it off | `ssh deploy@app.interfreight.cloud "docker compose -p intermond stop"` |
| Turn it on | `ssh deploy@app.interfreight.cloud "docker compose -p intermond start"` |
| Is it on? | `curl.exe https://app.interfreight.cloud/actuator/health` |

The data stays. The site stays off after a restart of the server too, until you turn it on. While it is off there are
no backups, and a push to `main` is not deployed: the job `production` fails. Turn the site on and re-run the job.
Hetzner still charges for the server.

Turn it on before you merge to `main`: a deploy first makes a backup, which needs the running database.

### Backups

The service `backup` saves the database in `~/backups` on the server every day, and before each deploy. If the
backup before a deploy fails, nothing is deployed. Backups are kept for 14 days. They are on the same disk as
the database, so turn on *Backups* for the server in the Hetzner Console too (paid), in case the disk is lost.

| Task, on the server in `~/intermond` | Command |
|---|---|
| Show the backups | `ls -lh ~/backups` |
| Make one now | `docker compose exec backup sh /scripts/backup.sh` |
| See if they work | `docker compose logs backup` |

**Restore.** This replaces the data in the database with the data of the backup:

```sh
docker compose exec backup sh /scripts/backup.sh
docker compose stop web
docker compose exec backup sh -c 'pg_restore --clean --if-exists -d "$PGDATABASE" /backups/<file>'
docker compose start web
```

### A new server

```sh
docker compose -f docker-compose.yml -f deploy/production/docker-compose.prod.yml up -d
```

Before that:

- Clone the repository and fill in `.env` with new passwords. Add three lines:
  `DOMAIN=app.interfreight.cloud`, `NOTIFICATION_URL=https://<domain>/graph/notifications` and
  `IMAGE=ivanalexandrov09/intermond:<commit SHA>`, an image that the pipeline tested and pushed.
- Add `https://<domain>/login/oauth2/code/entra` as a redirect URI in Entra.
- Open ports 80 and 443, and point the domain to the server.
- Back up the database of the old Python version. Its tables differ from the new ones.
- Sign in first yourself: the first user becomes the app-manager, who makes others client-admins.

- For automatic deploys, make a key pair. The private key is the secret `PRODUCTION_SSH_KEY`. The public key goes
  in `~/.ssh/authorized_keys` of `deploy`, on one line that starts with
  `command="bash /home/deploy/intermond/deploy/production/deploy.sh",restrict `.
