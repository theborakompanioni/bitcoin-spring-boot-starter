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

# deploy a snapshot version (e.g. "0.17.0-SNAPSHOT") from this machine to maven central (see deploy.md)
[group("deployment")]
deploy-snapshot version *args='':
    #!/usr/bin/env bash
    set -euo pipefail
    if [[ ! "{{version}}" =~ ^[0-9]+\.[0-9]+\.[0-9]+-SNAPSHOT$ ]]; then
      echo "error: not a snapshot version: '{{version}}' (expected e.g. '0.17.0-SNAPSHOT')" >&2
      exit 1
    fi
    ./gradlew --no-parallel -Prelease.version="{{version}}" \
      clean assemble -PjavadocEnabled \
      publishNebulaPublicationToStagingDeployRepository \
      jreleaserDeploy {{args}}

# deploy a snapshot version (e.g. "0.17.0-SNAPSHOT") of a pushed branch (default: current branch) via github actions (see deploy.md)
[group("deployment")]
deploy-snapshot-github version ref='':
    #!/usr/bin/env bash
    set -euo pipefail
    ref="{{ref}}"
    ref="${ref:-$(git rev-parse --abbrev-ref HEAD)}"
    if [[ ! "{{version}}" =~ ^[0-9]+\.[0-9]+\.[0-9]+-SNAPSHOT$ ]]; then
      echo "error: not a snapshot version: '{{version}}' (expected e.g. '0.17.0-SNAPSHOT')" >&2
      exit 1
    fi
    echo "Deploying '{{version}}' from branch '$ref' (as pushed to github) - approve the deployment in the workflow run."
    gh workflow run deploy.yml --ref "$ref" -f version="{{version}}"
