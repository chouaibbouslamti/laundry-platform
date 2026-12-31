# Jenkins CD brief

Give this to your coding agent. The existing `Jenkinsfile` already builds, tests and
smoke-tests, so it only needs deploy stages.

```text
Goal: add deploy stages to the existing Jenkinsfile, main branch only,
after all tests pass.
Repo: chouaibbouslamti/laundry-platform

Backend (Railway)
  Project ID:     2d1edcc3-3b71-430f-89ef-14d5777f3a59
  Environment:    production (8c9875f7-a984-40b5-bed2-ba903b75e7be)
  Service ID:     52080fc1-c580-46af-8ca5-58ca3f43616b
  Deploy:         railway up --ci --service <Service ID>
  Health check:   https://laundry-platform-production.up.railway.app/actuator/health

Frontend (Vercel)
  Site:           https://laundry-platform-five.vercel.app
  Deploy:         Vercel CLI, production

Jenkins credential IDs (values stored only in Jenkins)
  railway-token, vercel-token, vercel-org-id, vercel-project-id
```

## Also tell the agent

- Where Jenkins runs, and its URL. GitHub must be able to reach it to trigger builds by webhook.
- What the build machine has. The `Jenkinsfile` expects JDK 25, Docker, Git and Node 26.

## Secrets

- Railway token: create it in the project's Settings, under Tokens.
- Vercel token: create it in your Vercel account settings.
- The two Vercel IDs are in your Vercel team and project settings.

Put them straight into Jenkins, not into the agent chat or the repo.

## After Jenkins works

Turn off automatic Git deploys on both Railway and Vercel. Otherwise a push to `main`
deploys even when Jenkins tests fail.

## Before the first deploy

The Postgres service was removed to save credits. Recreate it from Railway's Postgres
template, named `Postgres`, before deploying the backend. The backend's variables
reference it by that name:

| Variable | Value |
|---|---|
| `DB_HOST` | `${{Postgres.PGHOST}}` |
| `POSTGRES_PORT` | `${{Postgres.PGPORT}}` |
| `POSTGRES_DB` | `${{Postgres.PGDATABASE}}` |
| `POSTGRES_USER` | `${{Postgres.PGUSER}}` |
| `POSTGRES_PASSWORD` | `${{Postgres.PGPASSWORD}}` |

`DEMO_SEED_ACCOUNTS` is currently `true`, so the demo accounts, with a password that is
written in the code, are recreated on startup. Set it to `false` before real use.
