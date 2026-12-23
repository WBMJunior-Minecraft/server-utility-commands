# Releasing

Releases are built and published by `.github/workflows/release.yml`, which calls the
shared release workflow in [WBMJunior-Minecraft/mod-workflows](https://github.com/WBMJunior-Minecraft/mod-workflows).

## Once: add the Modrinth token

1. On Modrinth, open Settings > Personal access tokens and create a token with the
   **Create versions** scope (nothing else is needed).
2. In this GitHub repo, open Settings > Secrets and variables > Actions > Secrets and add
   `MODRINTH_TOKEN` with that token.

From then on every version tag uploads to Modrinth. Without the token, releases still get
built and attached to a GitHub release, and the Modrinth step only does a dry run that
lists what it would upload. To pause uploads, add the variable `MODRINTH_PUBLISH` with
the value `false`.

## Each release

1. Set `version=` in `gradle.properties` and add a `## <version>` section to `CHANGELOG.md`.
2. Merge to `master`, then tag that commit and push the tag:

   ```
   git tag v1.0.0
   git push origin v1.0.0
   ```

The workflow then waits for the Build workflow on that commit to pass, takes its 8 jars
(Fabric and NeoForge for each 26.x line), makes the GitHub release, and uploads each jar
to Modrinth as its own version, for example `1.0.0+26.4-fabric`. The 26.1 jar is listed
for 26.1, 26.1.1 and 26.1.2. Versions already on Modrinth are skipped, so a failed run
can be re-run.

A tag like `v1.1.0-beta.1` is published as beta on Modrinth and as a pre-release on GitHub.

## Adding a Minecraft version

Add `versions/<mc>.properties` and the version to the matrix in `build.yml`, then raise
`expected_jars` in `release.yml` by 2.

## The 1.21.1 branch

This branch, `1.21.1`, builds Server Utility Commands for Minecraft 1.21.1 on Fabric and NeoForge.
`master` builds 26.x. The two are too far apart to build from the same code, so changes made
on `master` are brought here by hand or with `git cherry-pick`, and both keep the same
`version=`.

Release it after `master`'s release, with a tag that adds `+1.21.1`:

```
gh api repos/WBMJunior-Minecraft/server-utility-commands/git/refs -f ref=refs/tags/v1.1.1+1.21.1 -f sha=<commit on 1.21.1>
```

Its 2 jars join the `v1.1.1` GitHub release and go to Modrinth as `1.1.1+1.21.1-fabric` and
`1.1.1+1.21.1-neoforge`, listed for 1.21.1 only.
