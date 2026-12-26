# Publishing and Local Maven Consumption

> Language: **English** · [简体中文](zh-CN/publishing.md)

## 1. Publication status — read first

- **Source repository**: `https://github.com/uahz/AndroidLiquidGlass` (public GitHub repository, MIT license; pushed and CI-verified).
- **Version**: `0.1.0-alpha01` — an **alpha pre-release**, never label it stable (`1.0` / `release`).
- **License**: MIT — [`LICENSE`](../LICENSE) (`Copyright (c) 2026 uahz`), also declared in both library POMs via `<licenses>`.
- **Online availability**: **`0.1.0-alpha01` is NOT published to Maven Central, Google Maven, or any remote Maven repository.** There is no public `io.github.androidliquidglass:glass-compose:0.1.0-alpha01` URL you can download today. Do not write `implementation("io.github.androidliquidglass:glass-compose:0.1.0-alpha01")` in a project expecting `mavenCentral()` alone to resolve it — it will fail until a remote release is actually performed and verified.
- What works **right now**:
  1. Source module inclusion (`implementation(project(":glass-compose"))` in a composite/included build).
  2. **Local Maven** via `./gradlew publishToMavenLocal` into `~/.m2/repository`, resolved with `mavenLocal()`.

Maven coordinates (defaults, configurable via Gradle properties):

- `io.github.androidliquidglass:glass-core:0.1.0-alpha01`
- `io.github.androidliquidglass:glass-compose:0.1.0-alpha01` (declares `api(project(":glass-core"))` and Compose `ui`/`foundation`/`ui-graphics` in its POM dependencies)

---

## 2. Publishing to local Maven (`mavenLocal()`)

### 2.1 Build and install into `~/.m2/repository`

Both libraries apply `maven-publish` and configure:

- `publishing { singleVariant("release") { withSourcesJar() } }` — publishes release AAR + `-sources.jar` + POM.
- Top-level `group` and `version` on both library projects are set to `POM_GROUP_ID` (default `"io.github.androidliquidglass"`) and `POM_VERSION` (default `"0.1.0-alpha01"`), so Gradle's `ProjectDependency` metadata for `api(project(":glass-core"))` also resolves to concrete coordinates.
- `MavenPublication("mavenRelease") { from(components["release"]) ... }`
  - `groupId` = `project.group` (from `POM_GROUP_ID` or default).
  - `artifactId` = `"glass-core"` / `"glass-compose"`.
  - `version` = `project.version` (from `POM_VERSION` or default).
  - `pom.name`, `pom.description` are set, and `pom.url` = `POM_URL` Gradle property or `"https://github.com/uahz/AndroidLiquidGlass"`.

Commands (run from repo root):

```bash
./gradlew :glass-core:publishToMavenLocal :glass-compose:publishToMavenLocal

# Custom group/version if you do not want the default io.github.androidliquidglass namespace:
./gradlew :glass-core:publishToMavenLocal :glass-compose:publishToMavenLocal \
  -PPOM_GROUP_ID=io.github.YOUR_GITHUB_USERNAME -PPOM_VERSION=0.1.0-alpha01
```

Expected files under `~/.m2/repository/io/github/androidliquidglass/`:
- `glass-core/0.1.0-alpha01/glass-core-0.1.0-alpha01.aar`
- `glass-core/0.1.0-alpha01/glass-core-0.1.0-alpha01-sources.jar`
- `glass-core/0.1.0-alpha01/glass-core-0.1.0-alpha01.pom`
- `glass-compose/0.1.0-alpha01/glass-compose-0.1.0-alpha01.aar` (and `-sources.jar`, `.pom`)
- Maven metadata XMLs under `maven-metadata-local.xml`.

Verify the generated `glass-compose-0.1.0-alpha01.pom` contains `glass-core` with a **concrete** `groupId` and `version` (not `unspecified`) before relying on transitive resolution:

```bash
grep -A3 "<artifactId>glass-core</artifactId>" \
  ~/.m2/repository/io/github/androidliquidglass/glass-compose/0.1.0-alpha01/glass-compose-0.1.0-alpha01.pom
```

**Verified locally (Gradle `mavenLocal()` publication executed on this repo):**
- `publishToMavenLocal` completed with `BUILD SUCCESSFUL`; both `glass-compose-0.1.0-alpha01.pom` and `glass-compose-0.1.0-alpha01.module` were generated with concrete coordinates:
  ```xml
  <dependency>
    <groupId>io.github.androidliquidglass</groupId>
    <artifactId>glass-core</artifactId>
    <version>0.1.0-alpha01</version>
    <scope>compile</scope>
  </dependency>
  ```
- A standalone external Android app project (separate directory, `mavenLocal()` declared in `dependencyResolutionManagement.repositories`) resolved `implementation("io.github.androidliquidglass:glass-compose:0.1.0-alpha01")` together with the dependencies below, compiled a `MainActivity` calling `LiquidGlassTheme`, `GlassBackdrop`, `Modifier.liquidGlass`, and `GlassFloatingTabBar` with `BUILD SUCCESSFUL`, and produced an `app-debug.apk` that contains `assets/shaders/liquid_glass.agsl` inside the archive.
- Note on dependency scopes: `glass-compose` exposes `glass-core`, Compose `ui`, `foundation`, and `ui-graphics` as `api`, but keeps `material3`, `activity-compose`, and `ui-tooling-preview` as `implementation`. Consequently an app must declare its own `androidx.activity:activity-compose` (for `ComponentActivity` / `setContent`) and `androidx.compose.material3:material3` (for Material3 widgets like `Text` in app code) as shown in Section 2.2.

### 2.2 Consume from a separate app project

In the consuming app's `settings.gradle.kts`:

```kotlin
dependencyResolutionManagement {
    repositories {
        google()
        mavenCentral()
        mavenLocal() // MUST be declared; Gradle does not search ~/.m2 by default
    }
}
```

In the consuming app's `app/build.gradle.kts`:

```kotlin
android {
    compileSdk = 35
    defaultConfig { minSdk = 34; targetSdk = 35 }
    buildFeatures { compose = true }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
}

dependencies {
    implementation("io.github.androidliquidglass:glass-compose:0.1.0-alpha01")
    implementation(platform("androidx.compose:compose-bom:2024.12.01"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.activity:activity-compose:1.9.3")
}
```

Troubleshooting local Maven:
- **"Could not find io.github.androidliquidglass:glass-core:..."**: `glass-compose` depends transitively on `glass-core`. Always publish **both** modules with the **same** `-PPOM_GROUP_ID` and `-PPOM_VERSION`.
- **Stale artifact after editing code**: re-run `publishToMavenLocal` (SNAPSHOT caching does not apply to fixed versions; use `--refresh-dependencies` in the consumer or bump `-PPOM_VERSION` when iterating).
- **AGSL shader asset missing**: `shaders/liquid_glass.agsl` lives in `glass-core/src/main/assets/`. Android's AAR packaging merges library `assets/` into the consuming app's APK/AAB automatically — do not move it to `res/raw` or rename it (path is part of `GlassShaderContract`).

### 2.3 Source module inclusion (alternative to local Maven)

In a project that includes this repo via `includeBuild` or directly in `settings.gradle.kts`:

```kotlin
include(":glass-core", ":glass-compose")
project(":glass-core").projectDir = file("../AndroidLiquidGlass/glass-core")
project(":glass-compose").projectDir = file("../AndroidLiquidGlass/glass-compose")
```

```kotlin
dependencies {
    implementation(project(":glass-compose")) // brings :glass-core transitively via api()
}
```

---

## 3. Remote publishing (steps to perform — NOT yet executed)

This section describes how to publish a real release to **Maven Central** via the **Sonatype Central Portal** (`central.sonatype.com`). **None of these steps have been executed for this repository.** Do not tell users artifacts are online until a remote `publish` + Portal release and public Maven Central URL check succeed.

### 3.1 Prerequisites you must confirm before remote publishing

1. **License confirmed by the repository owner (done)**: MIT (`LICENSE` file present, copyright `(c) 2026 uahz`), and POM `<licenses>` is configured. Maven Central **requires** `<licenses>` in POM metadata.
2. **GitHub owner & namespace ownership**:
   - The group `io.github.<name>` on Maven Central requires proving ownership of GitHub account/org `<name>` via Central Portal namespace verification.
   - The verified GitHub repository owner for this repo is **`uahz`**. If you publish to Maven Central under that GitHub username, pass `-PPOM_GROUP_ID=io.github.uahz` consistently for **both** `glass-core` and `glass-compose`. The default `io.github.androidliquidglass` is kept per project specification; using it on Maven Central requires controlling GitHub account/org `androidliquidglass` and verifying that namespace in Central Portal.
3. **GitHub repository target**: public `https://github.com/uahz/AndroidLiquidGlass` (never force-push over an existing repository).

### 3.2 POM metadata required by Maven Central (configured)

Current POM blocks in `glass-core/build.gradle.kts` and `glass-compose/build.gradle.kts` already set:
- `name`, `description`, and `url` (`POM_URL` property or default `"https://github.com/uahz/AndroidLiquidGlass"`).
- `licenses { ... }` (`MIT License`, `url` = `https://github.com/uahz/AndroidLiquidGlass/blob/main/LICENSE`, `distribution` = `"repo"`), `developers { ... }` (`id`/`name` = `"uahz"`), and `scm { ... }` (git URLs for `uahz/AndroidLiquidGlass`) — all present in `build.gradle.kts` as shown below and verified in `publishToMavenLocal` generated POM XML:

```kotlin
// Inside MavenPublication("mavenRelease") { pom { ... } }
val repoUrl = "https://github.com/uahz/AndroidLiquidGlass"
url.set(findProperty("POM_URL")?.toString() ?: repoUrl)
licenses {
    license {
        name.set("MIT License")
        url.set("$repoUrl/blob/main/LICENSE")
        distribution.set("repo")
    }
}
developers {
    developer {
        id.set("uahz")
        name.set("uahz")
    }
}
scm {
    connection.set("scm:git:git://github.com/uahz/AndroidLiquidGlass.git")
    developerConnection.set("scm:git:ssh://github.com/uahz/AndroidLiquidGlass.git")
    url.set(repoUrl)
}
```

`project.group` and `project.version` are already wired to `POM_GROUP_ID` / `POM_VERSION` in both `build.gradle.kts` files so `glass-compose` -> `glass-core` inherits matching coordinates; still always verify the generated POM XML (`<groupId>` / `<version>` inside `<dependency>` for `glass-core`, and `<url>`) after changing publishing config, never assume.

### 3.3 Signing (required by Maven Central)

All artifacts uploaded to Maven Central must be GPG/PGP signed (`.asc` signature files).

1. Generate or obtain a PGP key and publish its public key to a keyserver (`keyserver.ubuntu.com` / `keys.openpgp.org`) or Central Portal supported key server:
   ```bash
   gpg --gen-key
   gpg --keyserver keyserver.ubuntu.com --send-keys <KEY_ID>
   ```
2. Apply `signing` plugin in both library modules (or root `subprojects` block) and configure:
   ```kotlin
   plugins {
       `maven-publish`
       signing
   }
   signing {
       // Prefer in-memory keys / env vars or gradle.properties in ~/.gradle/gradle.properties (NOT repo dir):
       useInMemoryPgpKeys(
           findProperty("signingKey")?.toString(),
           findProperty("signingPassword")?.toString(),
       )
       sign(publishing.publications["mavenRelease"])
   }
   ```
   - Never commit private keys, `.asc` private exports, keystore files, or `gradle.properties` with passwords into the repository. `.gitignore` already excludes `*.jks`, `*.keystore`, `*.pem`, `*.key`, `keystore.properties`, `signing.properties`, `secrets.properties`, `.env*`.
   - Keep `signingKey`, `signingPassword`, and Sonatype tokens in `~/.gradle/gradle.properties` or environment variables (CI secrets `ORG_GRADLE_PROJECT_signingKey`, etc.).

### 3.4 Central Portal publishing

For new namespaces, Sonatype's **Central Portal** (`https://central.sonatype.com`) does not use legacy OSSRH staging endpoints (`s01.oss.sonatype.org` applies only to previously registered legacy OSSRH namespaces), and Portal's `/api/v1/publisher` endpoint accepts uploaded **bundles** rather than per-file `maven-publish` HTTP `PUT`s. Choose one of:

1. **Gradle plugin that packages a Portal bundle (recommended for Kotlin/Gradle projects)**:
   - Use a Central-Portal-capable Gradle publishing plugin (for example `com.vanniktech.maven.publish` with its Central Portal `SONATYPE_CENTRAL_PORTAL` repository target — follow that plugin's documentation for the exact version/property names) alongside this repo's `mavenRelease` publication, or
   - Create a tiny Maven bridge module using Sonatype's official Maven plugin `org.sonatype.central:central-publishing-maven-plugin` (`publish` goal with `publishingType=AUTOMATIC` or `USER_MANAGED`).
2. **Manual ZIP bundle upload via Portal UI (zero extra Gradle plugin)** — Option B below.
3. First register & verify your namespace at `https://central.sonatype.com` (GitHub OAuth login -> Namespaces -> Add Namespace -> verify via temporary GitHub repo). Generate a **User Token** (Portal UI -> Account -> Generate User Token) — credentials use the token's username/password pair, never your GitHub password.

After upload and Portal validation pass (`VALIDATED` -> click **Publish** in Portal UI, or automatic publishing), verify artifact availability on `https://repo1.maven.org/maven2/io/github/<owner>/glass-compose/0.1.0-alpha01/` before announcing.

### Manual bundle layout details

1. Arrange all publication artifacts into a staging directory using Maven repository layout (e.g. `build/maven-central-bundle/io/github/<owner>/glass-core/0.1.0-alpha01/...`): `.aar`, `-sources.jar`, `.pom` (and `.module` metadata if included), plus their `.asc` PGP signatures and `.md5` / `.sha1` checksums.
2. Zip the **contents** of that directory so `io/...` sits at the zip root (no wrapping top folder). In Central Portal choose **Publish Component** -> upload bundle.
3. Wait for Portal validation to succeed, click **Publish**, and only then verify `repo1.maven.org` URLs.

### 3.5 CI release workflow safety

- Do not publish from PR workflows. Restrict publishing jobs to manual `workflow_dispatch` with an explicit release tag input, `contents: write` only where needed, and GitHub Environment protection with required reviewer approval.
- Never print `signingPassword` or Sonatype tokens in build logs.

---

## 4. GitHub Releases vs. Maven Central

- Publishing to **GitHub Packages** Maven registry requires GitHub authentication even for public packages (`github` Maven repository with a PAT) — inconvenient for consumers. Prefer **Maven Central** for public Android libraries, or attach `.aar` files to a GitHub Release for manual download (and clearly state that GitHub Release AARs require manual dependency management or flatDir).
- If attaching `.aar` to GitHub Releases, attach both `glass-core-release.aar` and `glass-compose-release.aar` from `assembleRelease` outputs and name the release `v0.1.0-alpha01` (pre-release checkbox **enabled** on GitHub, never mark as Latest stable release).
