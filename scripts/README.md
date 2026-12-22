# scripts/

Developer and operations scripts. **Empty on purpose for now.**

Planned contents (Step 2 and later):

- `bootstrap` — checks prerequisites, starts local PostgreSQL/MinIO/mail catcher, runs
  migrations, seeds one customer, one verified provider, one admin per subrole and one
  order in each state. Exit criterion for Phase 0: a new machine runs the stack in 30
  minutes.
- `seed` — development fixtures.
- `backup`, `restore` — backup and restore drills (RPO 15 minutes, RTO 4 hours).

The plan calls for a `make bootstrap` target; Windows has no `make` by default, so the
scripts will ship as PowerShell equivalents plus a thin `Makefile` for macOS/Linux/CI.
