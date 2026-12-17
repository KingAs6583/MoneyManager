# Tag-Based Release Workflow Guide

This project is configured with a fully automated **GitHub Actions Release Workflow**. Whenever you
are ready to publish a new version (e.g., `v1.1.1`), you can simply bump the version in Gradle, push
a Git tag, and GitHub will automatically build and publish the release.

## Step 1: Bump the Version in Gradle

Before tagging, you must ensure the internal Android version numbers match your new tag.

1. Open `app/build.gradle.kts`.
2. Locate the `defaultConfig` block.
3. Update `versionCode` (must be incremented by at least 1 every release for Google Play).
4. Update `versionName` to match your intended tag (e.g., `"1.1.1"`).

```kotlin
defaultConfig {
    applicationId = "com.fidluc.moneymanager"
    minSdk = 24
    targetSdk = 37
    versionCode = 2       // <-- INCREMENT THIS (Integer)
    versionName = "1.1.1" // <-- MATCH THIS TO YOUR TAG (String)
}
```

## Step 2: Commit the Version Bump

Commit your `build.gradle.kts` changes so the tag points to the correct code.

```bash
git add app/build.gradle.kts
git commit -m "chore: bump version to 1.1.1"
git push origin dev  # or main/master
```

## Step 3: Create and Push the Tag

Create a semantic version tag starting with `v` (e.g., `v1.1.1`) and push it to GitHub.

```bash
git tag v1.1.1
git push origin v1.1.1
```

## Step 4: GitHub Actions Takes Over

Once the tag is pushed to GitHub, the `.github/workflows/android-release.yml` workflow will
automatically trigger. It will:

1. Setup Java 21 and Gradle.
2. Run `./gradlew assembleRelease bundleRelease`.
3. Auto-generate release notes based on your commit history.
4. Publish a new Release on your GitHub repository page.
5. Attach the built `.apk` and `.aab` artifacts to the release.

> **Note on Signing**: Currently, the workflow outputs an `unsigned` release APK. Before
> distributing to Google Play, you will need to add your signing Keystore securely to GitHub Secrets
> and configure the signing step in the `.github/workflows/release.yml` file.

---

## Continuous Integration (Lint, Seeder Audits & Unit Tests)

Every `push` or `pull_request` to `main`, `dev`, or `master` (plus manual **Actions → Run
workflow**) triggers [`.github/workflows/ci.yml`](.github/workflows/ci.yml), which:

1. Runs `scripts/audit_seeder_schema.py` and `scripts/verify_seeder_sql_parity.py`.
2. Executes `./gradlew :app:lintDebug :app:testDebugUnitTest --no-configuration-cache --stacktrace`.
3. Publishes a **GitHub Step Summary** (`$GITHUB_STEP_SUMMARY`) with Lint Error/Warning/Info counts
   and top findings, and uploads `lint-and-test-reports` (`retention-days: 5`, keeping the latest 2
   runs).
4. Reports PR/Commit pass/fail status directly in GitHub notifications.
