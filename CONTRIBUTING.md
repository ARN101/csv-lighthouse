# Contributing

## Branches
Never push to `main`. Work on a branch and open a pull request.
Names: `feat/<short-name>`, `fix/<short-name>`, `test/...`, `docs/...`, `ci/...`, `chore/...`.

## Commits: Conventional Commits
Format: `type(scope): short summary in imperative mood`

```text
feat(auth): add JWT login endpoint
fix(rows): return 409 on stale row version
test(cleaning): cover email duplicate strategy
ci: add Testcontainers job to CI
docs(readme): add architecture diagram
```

Types: `feat`, `fix`, `docs`, `test`, `refactor`, `chore`, `ci`, `build`, `perf`, `style`. One logical change per commit.
Checked locally by a husky `commit-msg` hook (run `npm install` once in the repo root) and in CI by the `commitlint` workflow.

## Pull requests
- Fill in the PR template (what, why, how tested, screenshots for UI).
- All checks must be green: `commitlint`, `backend`, `frontend`, `docker`.
- At least 1 approval from a teammate. Squash-merge only.
- Write tests for your own code. Review the others' PRs.

## Code rules
- Backend layering: controller -> service (interface + impl) -> repository. Controllers use DTOs only. Business logic lives in services.
- Check workspace membership on every workspace-scoped request (`MembershipGuard`).
- Never commit secrets. Use environment variables and `.env.example`.
- Keep it simple. No WebSockets: collaboration uses short polling.
