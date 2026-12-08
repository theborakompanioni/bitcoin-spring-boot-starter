
# Publishing

Signing artifacts
```sh
./gradlew clean sign -Psigning.password=secret
```

In your local `~/.gradle/gradle.properties` you need
```properties
signing.keyId=ABCDEF01
#signing.password=secret - must be provided via command line
signing.secretKeyRingFile=/home/user/.gnupg/secring.gpg
```


Release tags have no "v" prefix (e.g. `0.16.0`), which nebula does not recognize as versions.
Hence, `-Prelease.useLastTag=true` fails on release tags: pass the version explicitly with `-Prelease.version=<tag>`.


### Local Maven Repository
e.g. to publish to your local maven repository:
```sh
./gradlew publishNebulaPublicationToMavenLocal -Prelease.stage=SNAPSHOT -Prelease.scope=patch
```
```sh
./gradlew publishNebulaPublicationToMavenLocal -Prelease.version=0.16.0
```


### Maven Central
```sh
./gradlew -Dorg.gradle.parallel=false -Prelease.version=0.16.0 \
    clean assemble -PjavadocEnabled \
    sign -Psigning.password=secret \
    publishAllPublicationsToMavenRepository -PossrhPassword=secret
```

Afterwards, transfer the uploaded artifacts to the Central Portal (must be run from the same IP address as the upload)
and release them on https://central.sonatype.com/publishing:
```sh
./gradlew uploadToCentralPortal -PossrhPassword=secret
```
Snapshots are published to https://central.sonatype.com/repository/maven-snapshots/ (must be enabled for the namespace).

e.g. publishing an individual module to Maven Central (notice params `signing.password` and `ossrhPassword`):
```sh
./gradlew -p bitcoin-jsonrpc-client/bitcoin-jsonrpc-client-core \
    -Dorg.gradle.parallel=false -Prelease.version=0.16.0 \
    clean assemble -PjavadocEnabled \
    sign -Psigning.password=secret \
    publishAllPublicationsToMavenRepository -PossrhPassword=secret
```

In your local `~/.gradle/gradle.properties` you need
```
# Central Portal user token, see https://central.sonatype.org/publish/generate-portal-token/
ossrhUsername=your-token-username
#ossrhPassword=your-token-password - must be provided via command line
```

### Jitpack
Publishing on JitPack is done by creating a GitHub Release.


## Resources
- Signing Plugin: https://docs.gradle.org/current/userguide/signing_plugin.html#signing_plugin
- Nebula Publishing Plugin: https://github.com/nebula-plugins/nebula-publishing-plugin
- Maven Central Publish Guide: https://central.sonatype.org/publish/publish-portal-ossrh-staging-api/
- Maven Central Release Guide: https://central.sonatype.org/publish/release/
- Central Publisher Portal: https://central.sonatype.com/publishing
- Jitpack: https://jitpack.io/docs/#publishing-on-jitpack
- https://discuss.gradle.org/t/how-to-publish-artifacts-signatures-asc-files-using-maven-publish-plugin/7422/24
