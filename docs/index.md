# Kraken API documentation

The Kraken API extends RuneLite with fluent entity queries, game system services, menu action and packet interactions,
scripts, mouse movement and world walking. The full Javadoc is published at
[kraken-plugins.com/javadoc](https://kraken-plugins.com/javadoc/), and `llms-full.txt` bundles these guides and every
public signature for AI coding agents (see the [README](../README.md#ai-agents-and-llmstxt)).

## For plugin developers

| Guide | What it covers |
|---|---|
| [README](../README.md) | Install the client, add the API to a Gradle build, write and run a first plugin. |
| [Using the API](API.md) | Services versus queries, the `Context` entry point, query vocabulary and thread safety. |
| [Scripting](SCRIPTING.md) | `Script`, tasks, sleeping and break handling. |
| [Interaction](INTERACTION.md) | How `interact(...)` reaches the client, timed clicks, click points and packets. |
| [Walker](WALKER.md) | Walking anywhere, results, and registering your own transports. |
| [Shops](SHOPS.md) | Opening NPC shops, reading stock and buying or selling under limits. |
| [Mouse](MOUSE.md) | `VirtualMouse` and its movement strategies. |
| [Utilities](UTILITIES.md) | Math, random and string helpers, and mouse, table and log overlays. |
| [Simulation](SIMULATION.md) | The tick model of NPC encounters, content packs and live capture. |

## For contributors

| Guide | What it covers |
|---|---|
| [Tests](TESTS.md) | Unit tests and the in-client test harness. |
| [Updating](UPDATING.md) | Updating `hooks.json` and the RuneLite version after game updates. |
