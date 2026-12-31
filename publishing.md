
# Publishing

Signing artifacts
```sh
./gradlew --no-configuration-cache clean sign -Psigning.password=secret
```

In your local `~/.gradle/gradle.properties` you need
```properties
signing.keyId=ABCDEF01
#signing.password=secret - must be provided via command line
signing.secretKeyRingFile=/home/user/.gnupg/secring.gpg
```

Alternatively, an ascii-armored key can be provided with properties `signingKey` and `signingPassword`,
e.g. via environment variables `ORG_GRADLE_PROJECT_signingKey` and `ORG_GRADLE_PROJECT_signingPassword` (as in CI).


Release tags have no "v" prefix (e.g. `0.16.0`), which nebula does not recognize as versions.
Hence, `-Prelease.useLastTag=true` fails on release tags: pass the version explicitly with `-Prelease.version=<tag>`.


### Local Maven Repository
e.g. to publish to your local maven repository:
```sh
./gradlew --no-configuration-cache publishNebulaPublicationToMavenLocal -Prelease.stage=SNAPSHOT -Prelease.scope=patch
```
```sh
./gradlew --no-configuration-cache publishNebulaPublicationToMavenLocal -Prelease.version=0.16.0
```


### Maven Central
See [deploy.md](deploy.md).

### Jitpack
Publishing on JitPack is done by creating a GitHub Release.


## Resources
- Signing Plugin: https://docs.gradle.org/current/userguide/signing_plugin.html#signing_plugin
- Nebula Publishing Plugin: https://github.com/nebula-plugins/nebula-publishing-plugin
- Maven Central Release Guide: https://central.sonatype.org/publish/release/
- Central Publisher Portal: https://central.sonatype.com/publishing
- Jitpack: https://jitpack.io/docs/#publishing-on-jitpack
- https://discuss.gradle.org/t/how-to-publish-artifacts-signatures-asc-files-using-maven-publish-plugin/7422/24
