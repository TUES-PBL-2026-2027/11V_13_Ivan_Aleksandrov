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

**Not deployed from this branch yet**, and not part of the pipeline. On the server, Caddy serves HTTPS on
ports 80 and 443, and the app publishes no port of its own.

```sh
docker compose -f docker-compose.yml -f deploy/production/docker-compose.prod.yml up -d
```

Before that, on the server:

- Clone the repository and fill in `.env` with new passwords. Add three lines:
  `DOMAIN=app.interfreight.cloud`, `NOTIFICATION_URL=https://<domain>/graph/notifications` and
  `IMAGE=ivanalexandrov09/intermond:<commit SHA>`, an image that the pipeline tested and pushed.
- Add `https://<domain>/login/oauth2/code/entra` as a redirect URI in Entra.
- Open ports 80 and 443, and point the domain to the server.
- Back up the database of the old Python version. Its tables differ from the new ones.
- Sign in first yourself: the first user becomes the manager.

**Update:** change `IMAGE` in `.env` and run the same command again.
