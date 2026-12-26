# AGENTS.md

## Repo Layout
- `app/` — Native Android TV app (Kotlin, Jetpack Compose, Media3).
- `web/` — 1:1 React + Vite web UI prototype (`cd web && npm run dev`).

## Workflow Rules
- **Web UI first:** Iterate on UI, layout, icon, or animation changes in `web/` first so the user can preview live, then port approved changes 1:1 to `app/`. Keep both in sync.
- **No local Android build:** There is no local Gradle or emulator. Verify `web/` with `cd web && npm run build`, and after pushing Android changes, watch GitHub Actions (`gh run watch`) to confirm `Lumen.apk` builds cleanly.
- **Never commit or push until asked.**
- **Branching:**
  - Do iterative TV testing and small commits on `development` (pushes to `development` auto-build and publish `Lumen.apk` to the `latest` release for the TV app's in-app Update button).
  - When ready to merge to `main`, squash-merge `development` into `main` as a single clean commit, push `main`, then sync `development` to `main` (`git branch -f development main && git push --force origin development`).
  - Keep `development` around and never rewrite `main`'s existing history.
- **Secrets:** Never hardcode API keys, personal URLs, or signing credentials. Use the gitignored root `.env` (see `.env.example`) locally and GitHub Secrets in CI.
