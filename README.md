<picture>
  <source media="(prefers-color-scheme: dark)" srcset="src/main/resources/META-INF/pluginIcon_dark.svg">
  <img src="src/main/resources/META-INF/pluginIcon.svg" width="96" height="96" alt="Run Preference logo">
</picture>

# Run Preference

An IntelliJ IDEA plugin that replaces the run widget in the main toolbar with one icon for each run configuration you
choose, in the order you choose.

Requires IntelliJ IDEA 2026.2.3 (build 262.10968) or newer.

## Install

1. Download `run-preference-<version>.zip` from the
   [latest release](https://github.com/cnkamsterdam/run-preference/releases/latest).
2. In the IDE, open **Settings | Plugins**, click the gear icon and choose **Install Plugin from Disk…**.
3. Select the zip and restart the IDE if it asks you to.

The IDE finds new versions by itself, in this repository's latest release, and offers them like any other plugin update.

## Use

Choose the icons in **Settings | Tools | Run Preference**, or with **Run | Configure Run Icons…**.

| Action on an icon | Result                                                            |
|-------------------|-------------------------------------------------------------------|
| Click             | Runs the configuration                                            |
| Shift+click       | Debugs it                                                         |
| Right-click       | Run, debug, stop, edit, remove from the toolbar, choose the icons |

- A green dot marks a running configuration. The Stop button next to the icons is enabled while something is running.
- The **⋮** button after Stop opens the IDE's **Edit Configurations…** dialog, where you add and delete configurations.
  Put a new one on the toolbar with **Configure Run Icons…**, in the same menu.
- Clicking an icon also selects that configuration in the IDE, so the Run and Debug shortcuts repeat it.
- Configurations of the same type have the same icon, so they get a short label. You can change it in the settings.
- The choice is stored in `.idea/workspace.xml`: it is personal and separate for each project.
- Configurations that don't exist right now, for example on another branch, are hidden until they are back.
- Temporary configurations become permanent when you add them, because the IDE discards old temporary ones.
- The IDE's own widget returns when no icons are chosen.

## Develop

The plugin is compiled against the oldest supported IDE, `platformVersion` in `gradle.properties`, which Gradle
downloads. `localIdePath` points to a newer, installed IDE to check as well.

| Command                     | What it does                                    |
|-----------------------------|-------------------------------------------------|
| `./gradlew test`            | Runs the tests on the oldest supported IDE      |
| `./gradlew test -PlocalIde` | Runs the tests on the installed IDE             |
| `./gradlew runIde`          | Starts the oldest supported IDE with the plugin |
| `./gradlew runLocalIde`     | Starts the installed IDE with the plugin        |
| `./gradlew verifyPlugin`    | Checks binary compatibility with both IDEs      |
| `./gradlew buildPlugin`     | Builds the zip in `build/distributions`         |

The plugin uses a few internal platform APIs that have no public alternative, mainly to replace the run widget. Run
`verifyPlugin` and the tests against new IDE versions before relying on them.

## Release

Set `pluginVersion` in `gradle.properties`, commit, and push a tag with the same version:

```sh
git tag v0.2.0
git push origin main v0.2.0
```

The [release workflow](.github/workflows/release.yml) then tests and builds the plugin and publishes it as a GitHub
release. The release's `updatePlugins.xml` tells installed copies that there is a new version.

---

Made by [C&K Amsterdam](https://www.cnkamsterdam.com).
