# V9 Tested Candidate — 2026-12-18

## Immutable tested build anchor
- Repository: `wwwh56a34m12od-lab/ImamAlMuttaqeenMedicalCenterV9`
- Tested source commit: `6216d4adf433afee4185a7092a5215abcf6e1c12`
- GitHub Actions run: `#176` / `50175250187`
- Workflow: `.github/workflows/temp-v9-full-build.yml`
- APK SHA-256 reported for the installed/tested candidate: `39b0c7787639b1ea27d0ced1ce78b6dd46898ea3eccd8ff7b1a6455e40ad149c`

## What is recorded as tested
- GitHub Actions run #176 completed with conclusion `success` on the exact source commit above.
- User reported installing and trying this APK on the Android phone and described the app as "نوعاً ما مقبول".
- Prior project handoff reports 44/44 JVM unit tests passing. The run's success is verified from GitHub metadata; the APK bytes and SHA-256 are not independently re-hashed by this documentation commit.

## Not claimed as field-verified
The successful CI run and the user's general phone trial do not by themselves prove every clinical workflow. In particular, do not treat lab attachment capture/retrieval, two-device sync, backup/restore recovery, all print layouts, or all role/permission combinations as fully field-tested unless separately evidenced.

## Safe return and work procedure
- Exact tested source: `git switch --detach 6216d4adf433afee4185a7092a5215abcf6e1c12`
- Start a new feature branch from the tested source: `git switch -c feature/v9-your-change 6216d4adf433afee4185a7092a5215abcf6e1c12`
- Or switch to the integration branch: `git switch temp/v9-feature-integration-2026-12-16`
- This backup branch contains this documentation commit; its parent is the exact tested source commit.

## Protected refs and data
At documentation time, `main` remains `d637cf44ff15a2eff24ff6f3ba6a2ab0a55dec26` and `repair/v9-2026-12-13-exact-baseline` remains `25967ca824acc662182e43fb9547c5fb67350615`. No merge was performed. No Room schema or migration change was made by this backup operation.
