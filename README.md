<!-- PROJECT LOGO -->
<br />
<div align="center">
  <a href="https://kraken-plugins.com">
    <img src="src/main/resources/kraken.png" alt="Logo" width="128" height="128">
  </a>

<h3 align="center">Kraken API</h3>

  <p align="center">
   An API for building extended RuneLite plugins.
    <br />
</div>

[![Release Kraken API](https://github.com/Kraken-Plugins/kraken-api/actions/workflows/release.yml/badge.svg?branch=master)](https://github.com/Kraken-Plugins/kraken-api/actions/workflows/release.yml)
[![Contributors][contributors-shield]][contributors-url]
[![Forks][forks-shield]][forks-url]
[![Stargazers][stars-shield]][stars-url]
[![Issues][issues-shield]][issues-url]
[![ko-fi](https://ko-fi.com/img/githubbutton_sm.svg)](https://ko-fi.com/runewraith)

---

# Getting Started

Kraken API is designed to extend the RuneLite API with additional client interaction utilities for writing RuneLite plugins with extended functionality.
This API is not meant for "botting", reverse engineering, automation or rule-breaking purposes, and any material provided by this API or its documentation is purely for 
educational purposes only.

Use at your own risk. The developers are not responsible for any consequences resulting from the use of this software.

![sim-example-image](images/sim.png)

## Quick Start

**1. Install the Kraken client.** Install [RuneLite](https://runelite.net) first, then download the
[Kraken launcher for Windows](https://github.com/Kraken-Plugins/kraken-launcher/releases/latest/download/KrakenLauncher-Windows.zip),
unzip it and run `KrakenInstaller.exe` (macOS: see [Download & Install](https://kraken-plugins.com/docs/client/download)).
The client provides RuneLite and the Kraken API at runtime, so your plugin only compiles against them.

**2. Set up your Gradle build.** You'll need [Java 17+](https://adoptium.net/). Set `krakenApiVersion` to the latest release:
[![Latest release](https://img.shields.io/github/v/release/Kraken-Plugins/kraken-api?label=latest)](https://github.com/Kraken-Plugins/kraken-api/releases/latest)

```groovy
// settings.gradle
pluginManagement {
    repositories {
        maven { url = 'https://repo.kraken-plugins.com' }
        gradlePluginPortal()
    }
}

rootProject.name = 'my-plugin'
```

```groovy
// build.gradle
plugins {
    id 'com.krakenplugins.plugin' version '0.2.1'
}

kraken {
    apiVersion = 'X.Y.Z'        // the latest release (badge above); adds com.github.kraken:kraken-api
    runeliteVersion = '1.13.9'  // adds net.runelite:client
    lombokVersion = '1.18.30'   // optional
}

// The client runs Java 17. Keep this if you build with a newer JDK.
tasks.withType(JavaCompile).configureEach {
    options.release = 17
}
```

The plugin adds the Kraken, RuneLite and Maven Central repositories and declares the API and RuneLite as
`compileOnly` (the client provides them at runtime) and `testImplementation`.

**3. Inject the API into your plugin.**

```java
@PluginDescriptor(name = "Example")
public class ExamplePlugin extends Plugin {

    @Inject
    private Context ctx; // com.kraken.api.Context, the entry point to the whole API

    @Subscribe
    private void onGameTick(GameTick event) {
        if (ctx.inventory().isFull()) {
            ctx.gameObjects().withName("Bank booth").nearest().ifPresent(booth -> booth.interact("Bank"));
        }
    }
}
```

**4. Run it.**

```shell
./gradlew runKraken
```

This builds your plugin and launches the Kraken client with it sideloaded. Add `--debug-jvm` to attach a debugger on
port 5005, or `--profile <name>` to log in as a linked Jagex profile. `./gradlew krakenVersions` checks that the API you
compile against works with the one the client runs. See the [Kraken Gradle plugin](https://github.com/Kraken-Plugins/kraken-gradle-plugin) for more options, and the
[Kraken Example Plugins](https://github.com/Kraken-Plugins/kraken-example-plugin) for a multi-plugin build.

Read the [guides](docs/index.md) for what the API can do, and point an AI coding agent at
[`llms-full.txt`](#ai-agents-and-llmstxt) so it knows the whole API too.

> To share your plugin, build it with `./gradlew jar`; players drop the jar from `build/libs` into
> `~/.runelite/kraken/sideloaded-plugins`.

![example-plugin](./images/example-plugin-2.png)

### Prerequisites
- [Java 17+](https://adoptium.net/) (JDK required)
- [Gradle](https://gradle.org/) (wrapper included, no need to install globally)
- [Git](https://git-scm.com/)
- [RuneLite](https://runelite.net) (for testing and running plugins)

### Building from source

You only need this to work on the API itself or to test unreleased changes. To build the project with Gradle:

```bash
./gradlew clean build publishToMavenLocal shadowJar

# Optionally you can set a specific version to build
export VERSION=5.0.0-SNAPSHOT-LOCAL
./gradlew clean build publishToMavenLocal shadowJar

# Will be found here:
# ~/.m2/repository/com/github/kraken/kraken-api/5.0.0-SNAPSHOT-LOCAL/kraken-api-5.0.0-SNAPSHOT-LOCAL.jar
```

The output API `.jar` can be found in your `~/.m2/repository/com/github/kraken/kraken-api` directory and the default version is `1.0.0`.
Include the JAR file in your local plugins project with:

```groovy
repositories {
  mavenLocal() // Ensure this is included to pull from the locally built API JAR
  mavenCentral()
  maven {
    url = 'https://repo.runelite.net'
  }
}

dependencies {
    compileOnly group: 'com.github.kraken', name: 'kraken-api', version: '5.0.0-SNAPSHOT-LOCAL' // or whichever version you built with when export VERSION=...
}
```

## Other ways to get the API

### Downloading the jar directly

Every [release](https://github.com/Kraken-Plugins/kraken-api/releases) attaches the API jar, its sources and javadoc jars, and the [llms.txt files](#ai-agents-and-llmstxt) as public assets:

- Pinned: `https://github.com/Kraken-Plugins/kraken-api/releases/download/<version>/kraken-api-<version>.jar` (also `-sources.jar` / `-javadoc.jar`)
- Latest: `https://github.com/Kraken-Plugins/kraken-api/releases/latest/download/kraken-api.jar` (also `kraken-api-sources.jar` / `kraken-api-javadoc.jar`)

Put the jar in your project's `libs/` folder and add `compileOnly files('libs/kraken-api.jar')` if you'd rather not use the
Kraken Maven repository from the [Quick Start](#quick-start).

### AI agents and llms.txt

Each release also attaches [`llms.txt`](https://llmstxt.org) files, which are hosted at [kraken-plugins.com/llms.txt](https://kraken-plugins.com/llms.txt) as well:

- `llms.txt`: setup steps, a minimal plugin, the key rules, and links to every guide
- `llms-full.txt`: the same overview plus every plugin-author guide and the full API signatures in one file
- `llms-api.txt`: every public type and member (including Lombok-generated getters and builders) as Java stubs with one-line Javadoc summaries

Point a coding agent at `https://github.com/Kraken-Plugins/kraken-api/releases/latest/download/llms-full.txt` to give it
everything it needs to write a plugin. To regenerate them locally, run `VERSION=X.Y.Z ./gradlew generateLlmsTxt` (output in `build/llms`, or the directory given by `-PllmsOutput=<dir>`).

### GitHub Packages

Releases are also published to GitHub Packages, which requires a token even for public packages. Declare
`https://maven.pkg.github.com/Kraken-Plugins/kraken-api` as a Maven repository with credentials from a
[personal access token](https://github.com/settings/personal-access-tokens) that can read public repositories, set as
`gpr.user` and `gpr.key` in `gradle.properties` or as `GITHUB_ACTOR` and `GITHUB_TOKEN`. Never share the token.

```groovy
repositories {
    maven {
        url = uri("https://maven.pkg.github.com/Kraken-Plugins/kraken-api")
        credentials {
            username = project.findProperty("gpr.user") ?: System.getenv("GITHUB_ACTOR")
            password = project.findProperty("gpr.key") ?: System.getenv("GITHUB_TOKEN")
        }
    }
}
```

## Guides

The full list is in the [documentation index](docs/index.md).

- [API design and usage](docs/API.md): services, queries and the `Context`.
- [Scripting](docs/SCRIPTING.md): scripts, tasks and break handling.
- [Walker](docs/WALKER.md): walking anywhere, including transports.
- [Mouse movement](docs/MOUSE.md) and [Utilities](docs/UTILITIES.md).
- [Game updates](docs/UPDATING.md) and the [testing guide](docs/TESTS.md), for contributors.

## Simulation

The API ships a deterministic, allocation free tick model of OSRS encounters: NPC movement, line of sight, attack cadence,
hits in flight and the player's turn, with encounter mechanics supplied by content packs. The core is the `simulation/`
Gradle subproject (`com.kraken.api.simulation`), shaded into `kraken-api.jar`, and `com.kraken.api.simulation.live`
captures snapshots from a live client. See the [simulation guide](docs/SIMULATION.md).

A separate Java port of the [Colosseum Line of Sight Simulation](https://los.colosim.com/) lives in the test sources
(`src/test/java/colosim`, run `ColoSimApp`) for reference. It is not part of the published jar.

![colosseum-sim](./images/colosim.png)

## Development Workflow

Clone this repository with: `git clone  https://github.com/Kraken-Plugins/kraken-api.git`

1. Create a new branch from `master`
2. Implement or update your plugin/feature for the API
3. Add tests for new functionality
4. Run `./gradlew clean build publishToMavenLocal shadowJar` to verify that the API builds and tests pass
5. Commit your changes with a clear message `git commit -m "feat(api): Add feature X to Kraken API"`
6. Open a Pull Request

---

## Built With

* [Java](https://adoptium.net/): core language
* [Gradle](https://gradle.org/): build tool
* [RuneLite](https://runelite.net): the backbone of the API

---

## Support

- Questions, plugin purchases and license keys: the [Kraken Discord](https://discord.gg/9Tzgf9ePJy).
- Service status: [status.kraken-plugins.com](https://status.kraken-plugins.com).
- Issues with the API: [GitHub issues](https://github.com/Kraken-Plugins/kraken-api/issues).

## Buy me a coffee

If you enjoy the API and want to support the development of the project, please consider buying me a coffee!

[![ko-fi](https://ko-fi.com/img/githubbutton_sm.svg)](https://ko-fi.com/runewraith)

---

## Contributing

Fork the repository, branch from `master`, and open a pull request following the [development workflow](#development-workflow) above. Sign your commits with `git commit -s`.

If you'd like to see the work in our backlog, check out this [project board](https://github.com/orgs/Kraken-Plugins/projects/1/views/1).

---

## Versioning

We use [Semantic Versioning](http://semver.org/).
See the [tags on this repository](https://github.com/Kraken-Plugins/kraken-api/tags) for available releases.

CI will automatically bump the patch version on each merge to master i.e. `1.1.4` to `1.1.5`. If you want to bump 
a minor or major version then update the `version.txt` file in the root of the repository with the new version you
want to use as a base.

For example, moving from `1.3.5` to `1.4.0`, the `version.txt` should be `1.4.0`. The next automatic build will use `1.4.1` then `1.4.2` etc...
until `version.txt` is updated to `1.5.0` or `2.0.0`.

---

## License

This project is licensed under the [GNU General Public License 3.0](LICENSE).

---

## Acknowledgments

* **RuneLite**: the APIs to work with and view in game data for Old School RuneScape
* **Packet Utils**: [Plugin](https://github.com/Ethan-Vann/PacketUtils) from Ethan Vann providing access to complex packet sending functionality which was used to develop the `core.packet` package of the API
* **Vitalite**: for showing some incredible open source examples of dialogue, GE interactions, packets, mouse movement, and just working with the client in general
* **Microbot**: for clever ideas on client and plugin interaction using reflection.
* **[Lucid](https://github.com/lucid-plugins/SideloadPlugins) & [Kotori](https://github.com/OreoCupcakes/kotori-plugins/blob/master/kotoriutils/src/main/java/com/theplug/kotori/kotoriutils/rlapi/table/TableComponent.java) plugins**: for their open source implementation on the Table UI element.

[contributors-shield]: https://img.shields.io/github/contributors/Kraken-Plugins/kraken-api.svg?style=for-the-badge
[contributors-url]: https://github.com/Kraken-Plugins/kraken-api/graphs/contributors
[forks-shield]: https://img.shields.io/github/forks/Kraken-Plugins/kraken-api.svg?style=for-the-badge
[forks-url]: https://github.com/Kraken-Plugins/kraken-api/network/members
[stars-shield]: https://img.shields.io/github/stars/Kraken-Plugins/kraken-api.svg?style=for-the-badge
[stars-url]: https://github.com/Kraken-Plugins/kraken-api/stargazers
[issues-shield]: https://img.shields.io/github/issues/Kraken-Plugins/kraken-api.svg?style=for-the-badge
[issues-url]: https://github.com/Kraken-Plugins/kraken-api/issues
[coffee-url]: https://ko-fi.com/runewraith

