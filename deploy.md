# Deployment

All modules are deployed to Maven Central in one go with [JReleaser](https://jreleaser.org/) (see `deploy.gradle`):
every module publishes to a single staging repository (`build/staging-deploy`), which is then deployed by `jreleaserDeploy`.

- **Release versions** (e.g. `0.17.0`) are uploaded as **one** deployment to the Central Portal, validated, and must
  then be published manually on https://central.sonatype.com/publishing.
- **Snapshot versions** (e.g. `0.17.0-SNAPSHOT`) are deployed to https://central.sonatype.com/repository/maven-snapshots/.

Release tags have no "v" prefix (e.g. `0.17.0`), hence the version must be passed explicitly with `-Prelease.version`.


## From GitHub (recommended)
Workflow [deploy.yml](.github/workflows/deploy.yml) runs the complete build (incl. all tests) and then deploys.
The deploy job waits for approval in the environment `maven-central`.

- **Release**: run `just release 0.17.0` on an up-to-date `devel`. It moves the `[Unreleased]` entries of the changelog
  under the new version, commits and creates a signed tag, but does not push. Review the commit, then push both to start
  the deployment: `git push --atomic origin devel 0.17.0`.
  After the deployment has been validated, publish it on https://central.sonatype.com/publishing.
- **Snapshot**: run the workflow manually ("Actions" → "Deploy" → "Run workflow") on the branch to deploy
  and enter a snapshot version, e.g. `0.17.0-SNAPSHOT`, or run `just deploy-snapshot-github 0.17.0-SNAPSHOT [branch]`
  (requires the GitHub CLI, default: current branch as pushed). No tag is needed.
  GitHub only offers manual runs of workflows that exist on the default branch.

### One-time setup
1. Enable snapshots for the namespace `io.github.theborakompanioni` on https://central.sonatype.com/publishing/namespaces
   ("Enable SNAPSHOTs").
2. Generate a Central Portal user token, see https://central.sonatype.org/publish/generate-portal-token/
3. Create a signing key dedicated to CI and publish its public key. It must be a primary key without subkeys: Maven Central
   does not support signatures of subkeys, see https://central.sonatype.org/publish/requirements/gpg/
   ```sh
   gpg --quick-generate-key "<name> (CI signing) <email>" rsa4096 sign 5y
   gpg --keyserver keyserver.ubuntu.com --send-keys <FINGERPRINT>
   ```
4. Create the environment `maven-central` ("Settings" → "Environments") with yourself as required reviewer,
   restrict it to deployment from tags and selected branches, and add these environment secrets:
   - `MAVEN_CENTRAL_USERNAME`: username of the Portal user token
   - `MAVEN_CENTRAL_TOKEN`: password of the Portal user token
   - `SIGNING_KEY`: the ascii-armored private signing key (`gpg --armor --export-secret-keys <FINGERPRINT>`)
   - `SIGNING_PASSWORD`: the passphrase of the signing key

   Create the environment before pushing a release tag: GitHub creates a missing one without any protection rules.


## Locally
Deploy a snapshot:
```sh
./gradlew --no-parallel --no-configuration-cache -Prelease.version=0.17.0-SNAPSHOT \
    clean assemble -PjavadocEnabled \
    publishNebulaPublicationToStagingDeployRepository \
    jreleaserDeploy
```

Deploy a release (notice param `signing.password`):
```sh
./gradlew --no-parallel --no-configuration-cache -Prelease.version=0.17.0 \
    clean assemble -PjavadocEnabled \
    sign -Psigning.password=secret \
    publishNebulaPublicationToStagingDeployRepository \
    jreleaserDeploy
```

Add `--dryrun` to `jreleaserDeploy` to check a deployment without uploading anything (missing signatures are not detected).

In your local `~/.jreleaser/config.properties` you need
```properties
JRELEASER_MAVENCENTRAL_USERNAME=<token username>
JRELEASER_MAVENCENTRAL_TOKEN=<token password>
JRELEASER_NEXUS2_USERNAME=<token username>
JRELEASER_NEXUS2_PASSWORD=<token password>
```
No GitHub token is required: JReleaser neither creates tags nor GitHub releases.

Shortcuts:
- `just deploy-snapshot 0.17.0-SNAPSHOT`: deploy a snapshot
- `just deploy-dry-run <version> [gradle args]`: verify a deployment without uploading anything
- `just install 0.17.0-SNAPSHOT`: install all modules into the local maven repository (`~/.m2`)


## Resources
- JReleaser (Docs): https://jreleaser.org/guide/latest/examples/maven/maven-central.html
- Central Publisher Portal: https://central.sonatype.com/publishing
- Publishing snapshots: https://central.sonatype.org/publish/publish-portal-snapshots/
- Signing in-memory keys: https://docs.gradle.org/current/userguide/signing_plugin.html#sec:in-memory-keys
