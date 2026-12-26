# 发布指南与本地 Maven 接入

> 语言：**简体中文** · [English](../publishing.md)

## 1. 发布状态——请先阅读

- **源码仓库**：`https://github.com/uahz/AndroidLiquidGlass`（公开 GitHub 仓库，MIT 许可证；已推送并经 CI 验证）。
- **版本号**：`0.1.0-alpha01`——**alpha 预发布版**，绝不能标注为稳定版（`1.0` / `release`）。
- **许可证**：MIT——[`LICENSE`](../../LICENSE)（`Copyright (c) 2026 uahz`），两个库的 POM 中均已通过 `<licenses>` 声明。
- **线上可用性**：**`0.1.0-alpha01` 尚未发布到 Maven Central、Google Maven 或任何远程 Maven 仓库。** 目前不存在可下载的公开 `io.github.androidliquidglass:glass-compose:0.1.0-alpha01` 远程地址。不要指望只在工程里写 `implementation("io.github.androidliquidglass:glass-compose:0.1.0-alpha01")` 就能从 `mavenCentral()` 拉到它——在真正完成远程发布并验证前，那样做会解析失败。
- **现在就能用**的两种方式：
  1. 源码模块直接依赖（在组合构建/同一工程中 `implementation(project(":glass-compose"))`）。
  2. **本地 Maven**：执行 `./gradlew publishToMavenLocal` 安装到 `~/.m2/repository`，并在消费方声明 `mavenLocal()`。

Maven 坐标（默认值，可通过 Gradle 属性覆盖）：

- `io.github.androidliquidglass:glass-core:0.1.0-alpha01`
- `io.github.androidliquidglass:glass-compose:0.1.0-alpha01`（其 POM 依赖中包含 `glass-core` 及 Compose `ui`/`foundation`/`ui-graphics`）

---

## 2. 发布到本地 Maven（`mavenLocal()`）

### 2.1 构建并安装到 `~/.m2/repository`

两个库都应用了 `maven-publish` 并配置：

- `publishing { singleVariant("release") { withSourcesJar() } }`——发布 release AAR + `-sources.jar` + POM。
- 两个库工程顶层的 `project.group` 与 `project.version` 分别设为 `POM_GROUP_ID`（默认 `"io.github.androidliquidglass"`）与 `POM_VERSION`（默认 `"0.1.0-alpha01"`），因此 `api(project(":glass-core"))` 在生成 POM 依赖元数据时也会拿到具体的坐标。
- `MavenPublication("mavenRelease") { from(components["release"]) ... }`
  - `groupId` = `project.group`（取自 `POM_GROUP_ID` 或默认值）。
  - `artifactId` = `"glass-core"` / `"glass-compose"`。
  - `version` = `project.version`（取自 `POM_VERSION` 或默认值）。
  - 设置了 `pom.name`、`pom.description`，`pom.url` 取自 `POM_URL` 或默认 `"https://github.com/uahz/AndroidLiquidGlass"`。

在仓库根目录执行：

```bash
./gradlew :glass-core:publishToMavenLocal :glass-compose:publishToMavenLocal

# 若不想用默认的 io.github.androidliquidglass 命名空间，可自定义 group 与版本：
./gradlew :glass-core:publishToMavenLocal :glass-compose:publishToMavenLocal \
  -PPOM_GROUP_ID=io.github.你的GitHub用户名 -PPOM_VERSION=0.1.0-alpha01
```

`~/.m2/repository/io/github/androidliquidglass/` 下预期生成：
- `glass-core/0.1.0-alpha01/glass-core-0.1.0-alpha01.aar`
- `glass-core/0.1.0-alpha01/glass-core-0.1.0-alpha01-sources.jar`
- `glass-core/0.1.0-alpha01/glass-core-0.1.0-alpha01.pom`
- `glass-compose/0.1.0-alpha01/glass-compose-0.1.0-alpha01.aar`（以及 `-sources.jar`、`.pom`）
- `maven-metadata-local.xml` 元数据文件。

在依赖传递解析前，请检查生成的 `glass-compose-0.1.0-alpha01.pom` 中 `glass-core` 依赖具有**具体**的 `groupId` 与 `version`（不是 `unspecified`）：

```bash
grep -A3 "<artifactId>glass-core</artifactId>" \
  ~/.m2/repository/io/github/androidliquidglass/glass-compose/0.1.0-alpha01/glass-compose-0.1.0-alpha01.pom
```

**本地已实测验证结果（本仓库已实际执行 `publishToMavenLocal`）：**
- `publishToMavenLocal` 执行成功（`BUILD SUCCESSFUL`），生成的 `glass-compose-0.1.0-alpha01.pom` 与 `glass-compose-0.1.0-alpha01.module` 中均为具体坐标：
  ```xml
  <dependency>
    <groupId>io.github.androidliquidglass</groupId>
    <artifactId>glass-core</artifactId>
    <version>0.1.0-alpha01</version>
    <scope>compile</scope>
  </dependency>
  ```
- 另建了一个**完全独立的外部 Android App 工程**（独立目录，在 `dependencyResolutionManagement.repositories` 中声明 `mavenLocal()`），仅按下方 2.2 节声明依赖后，成功编译了调用 `LiquidGlassTheme`、`GlassBackdrop`、`Modifier.liquidGlass`、`GlassFloatingTabBar` 的 `MainActivity`（`BUILD SUCCESSFUL`），打出的 `app-debug.apk` 内包含 `assets/shaders/liquid_glass.agsl`。
- 依赖作用域说明：`glass-compose` 将 `glass-core`、Compose `ui`、`foundation`、`ui-graphics` 以 `api` 暴露，但将 `material3`、`activity-compose`、`ui-tooling-preview` 设为 `implementation`。因此应用自身仍需按 2.2 节显式声明 `androidx.activity:activity-compose`（用于 `ComponentActivity` / `setContent`）和 `androidx.compose.material3:material3`（用于业务代码里的 Material3 `Text` 等控件）。

### 2.2 在另一个应用工程中消费

在消费方应用的 `settings.gradle.kts` 中：

```kotlin
dependencyResolutionManagement {
    repositories {
        google()
        mavenCentral()
        mavenLocal() // 必须显式声明；Gradle 默认不会搜索 ~/.m2
    }
}
```

在消费方应用的 `app/build.gradle.kts` 中：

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

本地 Maven 排错：
- **报错 "Could not find io.github.androidliquidglass:glass-core:..."**：`glass-compose` 传递依赖 `glass-core`。务必把**两个**模块用**相同的** `-PPOM_GROUP_ID` 和 `-PPOM_VERSION` 一起发布。
- **修改源码后消费方仍拿到旧包**：固定版本号不会自动刷新；重新运行 `publishToMavenLocal` 并在消费方加 `--refresh-dependencies`，或者迭代时用 `-PPOM_VERSION` 递增版本号。
- **AGSL 着色器资源找不到**：`shaders/liquid_glass.agsl` 位于 `glass-core/src/main/assets/`。Android AAR 打包会自动把库的 `assets/` 合并进消费方 APK/AAB——不要移到 `res/raw` 或改名（该路径属于 `GlassShaderContract` 契约）。

### 2.3 源码模块直接依赖（替代本地 Maven）

在 `settings.gradle.kts` 中直接包含本仓库模块：

```kotlin
include(":glass-core", ":glass-compose")
project(":glass-core").projectDir = file("../AndroidLiquidGlass/glass-core")
project(":glass-compose").projectDir = file("../AndroidLiquidGlass/glass-compose")
```

```kotlin
dependencies {
    implementation(project(":glass-compose")) // 通过 api() 传递引入 :glass-core
}
```

---

## 3. 远程发布（待执行步骤——目前尚未执行）

本节说明如何通过 **Sonatype Central Portal**（`central.sonatype.com`）真正发布到 **Maven Central**。**本仓库目前尚未执行其中任何一步。** 在完成远程 `publish`、Portal 发布审核并确认 Maven Central 公共 URL 可访问之前，切勿对用户宣称构件已上线。

### 3.1 远程发布前必须确认的前提条件

1. **许可证（License）已由仓库所有者确认（已完成）**：采用 MIT（`LICENSE` 文件已存在，Copyright `(c) 2026 uahz`），POM `<licenses>` 已配置。Maven Central **强制要求** POM 中包含 `<licenses>` 元数据。
2. **GitHub 所有者与命名空间归属**：
   - Maven Central 上 `io.github.<name>` 组 ID 需要通过证明对 GitHub 账号/组织 `<name>` 的所有权（在 Central Portal 做命名空间验证）才能使用。
   - 本仓库已验证的 GitHub 所有者为 **`uahz`**。若以该 GitHub 用户名发布 Maven Central，请对 `glass-core` 和 `glass-compose` 一致传入 `-PPOM_GROUP_ID=io.github.uahz`。默认 `io.github.androidliquidglass` 按项目规范保留；要在 Maven Central 使用它，必须控制 GitHub 账号/组织 `androidliquidglass` 并在 Central Portal 验证该命名空间。
3. **GitHub 仓库目标**：公开 `https://github.com/uahz/AndroidLiquidGlass`（绝不强推覆盖已有仓库）。

### 3.2 Maven Central 要求的 POM 元数据（已配置）

当前两个库的 `pom { ... }`（`glass-core/build.gradle.kts` 与 `glass-compose/build.gradle.kts`）均已配置：
- `name`、`description`，以及 `url`（`POM_URL` 属性或默认 `"https://github.com/uahz/AndroidLiquidGlass"`）。
- `licenses { ... }`（`MIT License`，`url` = `https://github.com/uahz/AndroidLiquidGlass/blob/main/LICENSE`，`distribution` = `"repo"`）、`developers { ... }`（`id`/`name` = `"uahz"`）与 `scm { ... }`（`uahz/AndroidLiquidGlass` 的 git URL）——下方代码与 `build.gradle.kts` 一致，且已在 `publishToMavenLocal` 生成的 POM XML 中核对：

```kotlin
// 位于 MavenPublication("mavenRelease") { pom { ... } } 内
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

两个模块的 `build.gradle.kts` 已将 `project.group` / `project.version` 绑定到 `POM_GROUP_ID` / `POM_VERSION`，保证 `glass-compose` -> `glass-core` 继承相同的 groupId/version；但每次修改发布配置后仍务必检查生成的 POM XML（`glass-core` 的 `<dependency>` 内的 `<groupId>`/`<version>` 以及 `<url>`），不要想当然。

### 3.3 签名（Maven Central 强制要求）

上传到 Maven Central 的所有构件都必须有 PGP 签名（`.asc` 文件）。

1. 生成或准备 PGP 密钥，并把公钥上传到 keyserver（`keyserver.ubuntu.com` / `keys.openpgp.org`）或 Portal 支持的公钥服务器：
   ```bash
   gpg --gen-key
   gpg --keyserver keyserver.ubuntu.com --send-keys <KEY_ID>
   ```
2. 在两个库模块（或根工程 `subprojects` 块）应用 `signing` 插件并配置：
   ```kotlin
   plugins {
       `maven-publish`
       signing
   }
   signing {
       // 推荐内存密钥，或放在 ~/.gradle/gradle.properties（不要放在项目目录里）：
       useInMemoryPgpKeys(
           findProperty("signingKey")?.toString(),
           findProperty("signingPassword")?.toString(),
       )
       sign(publishing.publications["mavenRelease"])
   }
   ```
   - 绝不要把私钥、私钥 `.asc` 导出文件、keystore、含密码的 `gradle.properties` 提交进仓库。`.gitignore` 已排除 `*.jks`、`*.keystore`、`*.pem`、`*.key`、`keystore.properties`、`signing.properties`、`secrets.properties`、`.env*`。
   - `signingKey`、`signingPassword` 与 Sonatype 令牌放在 `~/.gradle/gradle.properties` 或环境变量中（CI 使用 Secrets 环境变量 `ORG_GRADLE_PROJECT_signingKey` 等）。

### 3.4 Central Portal 发布

对于新注册的命名空间，Sonatype **Central Portal**（`https://central.sonatype.com`）不使用旧版 OSSRH staging 端点（`s01.oss.sonatype.org` 只适用于此前已注册的旧版 OSSRH 命名空间），且 Portal 的 `/api/v1/publisher` 接口接收的是打包后的 **bundle 压缩包**，而不是 Gradle 默认 `maven-publish` 那种逐文件 HTTP `PUT`。可选方式：

1. **使用支持 Portal bundle 打包的 Gradle 发布插件（Kotlin/Gradle 项目推荐）**：
   - 使用支持 Central Portal 的 Gradle 发布插件（例如 `com.vanniktech.maven.publish` 配置其 Central Portal `SONATYPE_CENTRAL_PORTAL` 目标——具体版本与属性名以该插件官方文档为准），配合本仓库的 `mavenRelease` 发布配置；或
   - 建一个很小的 Maven 桥接模块，使用 Sonatype 官方 Maven 插件 `org.sonatype.central:central-publishing-maven-plugin`（`publish` 目标，配 `publishingType=AUTOMATIC` 或 `USER_MANAGED`）。
2. **在 Portal 网页手动上传 ZIP bundle（无需额外 Gradle 插件）**——见下方"手动 bundle 布局"。
3. 前置步骤：先在 `https://central.sonatype.com` 注册并验证命名空间（GitHub OAuth 登录 -> Namespaces -> Add Namespace -> 按提示用临时 GitHub 仓库验证）。在 Portal 生成 **User Token**（Account -> Generate User Token）——凭据使用 token 生成的用户名/密码对，绝不用 GitHub 密码。

上传并在 Portal 校验通过（`VALIDATED` -> 在 Portal 界面点 **Publish**，或自动发布）后，先验证 `https://repo1.maven.org/maven2/io/github/<owner>/glass-compose/0.1.0-alpha01/` 确实存在，再对外公布。

### 手动 bundle 布局细节

1. 把所有发布产物按 Maven 仓库目录结构放进暂存目录（如 `build/maven-central-bundle/io/github/<owner>/glass-core/0.1.0-alpha01/...`）：`.aar`、`-sources.jar`、`.pom`（以及 `.module` 元数据，若有），并附上对应的 `.asc` PGP 签名和 `.md5` / `.sha1` 校验文件。
2. 把该目录的**内容**压缩成 zip，使 `io/...` 位于 zip 根目录（不要多套一层顶层文件夹）。在 Central Portal 选择 **Publish Component** 上传 bundle。
3. 等待 Portal 校验成功，点击 **Publish**，然后实际访问 `repo1.maven.org` 链接确认可下载后再对外公布。

### 3.5 CI 发布工作流安全

- 绝不在 PR 工作流中执行发布。发布任务仅限手动 `workflow_dispatch`（带明确 release tag 输入）、最小化 `permissions`，并配合带必需审批人的 GitHub Environment 保护规则。
- 绝不在构建日志中打印 `signingPassword` 或 Sonatype 令牌。

---

## 4. GitHub Releases 与 Maven Central 的区别

- 发布到 **GitHub Packages** Maven 仓库时，即使是公开包也要求消费方用 PAT 认证（`github` Maven 仓库需要凭据），接入体验较差。公开 Android 库优先用 **Maven Central**；或者把 `.aar` 附件挂到 GitHub Release 供手动下载（并明确说明手动 AAR 不会自动解析传递依赖，或需自行配 `flatDir`）。
- 若把 `.aar` 挂到 GitHub Release：附上 `assembleRelease` 生成的 `glass-core-release.aar` 与 `glass-compose-release.aar`，版本标签命名为 `v0.1.0-alpha01`，在 GitHub 发布页**勾选 Pre-release（预发布）**，绝不要勾成 Latest 稳定版。
