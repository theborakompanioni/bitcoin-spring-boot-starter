# This justfile requires https://github.com/casey/just

# run example applications
import 'examples.just'

# Load environment variables from `.env` file.
set dotenv-load
# Fail the script if the env file is not found.
set dotenv-required

project_dir := justfile_directory()

# print available targets
[group("project-agnostic")]
default:
    @just --list --justfile {{justfile()}}

# evaluate and print all just variables
[group("project-agnostic")]
evaluate:
    @just --evaluate

# print system information such as OS and architecture
[group("project-agnostic")]
system-info:
    @echo "architecture: {{arch()}}"
    @echo "os: {{os()}}"
    @echo "os family: {{os_family()}}"

# clean (remove) the build artifacts
[group("development")]
clean:
    @./gradlew clean

# compile the project
[group("development")]
build:
    @./gradlew build -x test

# list dependency tree of this project
[group("development")]
dependencies:
    @./gradlew dependencyTree

# run unit tests
[group("development")]
test:
    @./gradlew test

# run integration tests
[group("development")]
test-integration:
    @./gradlew integrationTest --rerun --no-parallel

# run end-to-end tests
[group("development")]
test-e2e:
    @./gradlew e2eTest --rerun --no-parallel

# run testcontainer tests
[group("development")]
test-testcontainer:
    @./gradlew testcontainerTest --rerun --no-parallel

# run example tests
[group("development")]
test-example:
    @./gradlew exampleTest --rerun --no-parallel

# run all tests
[group("development")]
test-all:
    @./gradlew test integrationTest e2eTest testcontainerTest exampleTest --rerun --no-parallel

# build javadocs
[group("development")]
javadoc:
    @./gradlew javadoc -PjavadocEnabled

# update metadata for dependency verification
[group("development")]
update-verification *args='':
    @./gradlew \
     -Dorg.gradle.caching=false \
     -Dorg.gradle.configureondemand=false \
     -Dorg.gradle.parallel=false \
     dependencies dependencyTree \
     --write-verification-metadata pgp,sha256 --export-keys --write-locks {{args}}

# update metadata for dependency verification and refresh keys
[group("development")]
update-verification-refresh-keys:
    @just update-verification --refresh-keys

# update dependency lockfiles
[group("development")]
update-lockfiles:
    @./gradlew \
     -Dorg.gradle.caching=false \
     -Dorg.gradle.configureondemand=false \
     -Dorg.gradle.parallel=false \
     dependencies dependencyTree \
     --write-locks

# check style
[group("development")]
checkstyle:
    @./gradlew checkstyleMain checkstyleTest checkstyleIntegTest checkstyleE2eTest checkstyleExampleTest checkstyleTestcontainerTest

# spot bugs
[group("development")]
spotbugs:
    @./gradlew spotbugsMain spotbugsTest spotbugsIntegTest spotbugsE2eTest spotbugsExampleTest spotbugsTestcontainerTest

# lint files
[group("development")]
lint:
    @./gradlew autoLintGradle --no-parallel

# prepare a release: update the changelog, commit and tag - nothing is pushed (see deploy.md), e.g. `just release 0.17.0`
[group("release")]
release version:
    #!/usr/bin/env bash
    set -euo pipefail
    fail() { echo "error: $*" >&2; exit 1; }
    version="{{version}}"
    [[ "$version" =~ ^[0-9]+\.[0-9]+\.[0-9]+$ ]] || fail "not a release version: '$version' (expected e.g. '0.17.0')"
    [ "$(git rev-parse --abbrev-ref HEAD)" = "devel" ] || fail "releases are created from branch 'devel'"
    [ -z "$(git status --porcelain)" ] || fail "the working tree is not clean"
    git fetch --quiet --tags origin devel
    [ "$(git rev-parse HEAD)" = "$(git rev-parse FETCH_HEAD)" ] || fail "'devel' differs from 'origin/devel'"
    ! git rev-parse --quiet --verify "refs/tags/$version" > /dev/null || fail "tag '$version' already exists"
    previous="$(sed -nE 's|^\[Unreleased\]: .*/compare/(.+)\.\.\.HEAD$|\1|p' changelog.md)"
    [ -n "$previous" ] || fail "changelog.md has no compare link for [Unreleased]"
    [ "$previous" != "$version" ] && [ "$(printf '%s\n' "$previous" "$version" | sort -V | tail -n 1)" = "$version" ] \
        || fail "'$version' is not newer than '$previous'"
    awk '/^## \[Unreleased\]/ { u = 1; next } /^## \[/ { u = 0 } u && /^- / { found = 1 } END { exit !found }' changelog.md \
        || fail "changelog.md has no entries under [Unreleased]"
    sed -i -E \
        -e "s|^## \[Unreleased\]$|&\n\n## [$version] - $(date +%F)|" \
        -e "s|^\[Unreleased\]: (.*/compare/).+\.\.\.HEAD$|[Unreleased]: \1$version...HEAD\n[$version]: \1$previous...$version|" \
        changelog.md
    git commit --quiet -m "chore(release): v$version" -- changelog.md \
        || fail "commit failed - undo with 'git restore --staged --worktree changelog.md'"
    git tag -s -m "v$version" "$version" \
        || fail "the release is committed, but not tagged - retry with 'git tag -s -m v$version $version'"
    git --no-pager show --format='%h %s' HEAD
    echo
    echo "Review the commit, then start the deployment with: git push --atomic origin devel $version"
    echo "Undo with: git tag -d $version && git reset --hard HEAD~1"

# deploy a snapshot to maven central from this machine (see deploy.md), e.g. `just deploy-snapshot 0.17.0-SNAPSHOT`
[group("release")]
deploy-snapshot version: (_require-snapshot-version version)
    @./gradlew --no-parallel --no-configuration-cache -Prelease.version={{version}} clean assemble -PjavadocEnabled publishNebulaPublicationToStagingDeployRepository jreleaserDeploy

# deploy a snapshot of a pushed branch (default: current branch) via github actions (see deploy.md), e.g. `just deploy-snapshot-github 0.17.0-SNAPSHOT`
[group("release")]
deploy-snapshot-github version branch='': (_require-snapshot-version version)
    #!/usr/bin/env bash
    set -euo pipefail
    branch="{{branch}}"
    branch="${branch:-$(git rev-parse --abbrev-ref HEAD)}"
    if [ "$branch" = "HEAD" ]; then
        echo "error: detached HEAD - pass the branch explicitly, e.g. 'just deploy-snapshot-github {{version}} devel'" >&2
        exit 1
    fi
    echo "Deploying '{{version}}' from branch '$branch' (as pushed to github) - approve the deployment in the workflow run."
    gh workflow run deploy.yml --ref "$branch" -f version="{{version}}"

# verify a deployment without uploading anything, e.g. `just deploy-dry-run 0.17.0 -Psigning.password="$SIGNING_PASSWORD"`
# (artifacts are only signed if signing is configured, see publish.gradle)
[group("release")]
[positional-arguments]
deploy-dry-run version *args:
    #!/usr/bin/env bash
    set -euo pipefail
    shift # the remaining arguments are passed to gradle as given (quoting preserved)
    ./gradlew --no-parallel --no-configuration-cache -Prelease.version="{{version}}" -PjavadocEnabled "$@" clean assemble sign publishNebulaPublicationToStagingDeployRepository jreleaserDeploy --dryrun

# install all modules into the local maven repository (~/.m2), e.g. `just install 0.17.0-SNAPSHOT`
[group("release")]
install version: (_require-snapshot-version version)
    @./gradlew --no-configuration-cache -Prelease.version={{version}} publishNebulaPublicationToMavenLocal

# same versions as accepted by the deploy workflow (.github/workflows/deploy.yml)
_require-snapshot-version version:
    #!/usr/bin/env bash
    [[ "{{version}}" =~ ^[0-9]+\.[0-9]+\.[0-9]+-SNAPSHOT$ ]] || { echo "error: not a snapshot version: '{{version}}' (expected e.g. '0.17.0-SNAPSHOT')" >&2; exit 1; }
