# Game Updates

This guide is for maintainers of the API. It covers updating the API after a RuneLite release or a new game client
revision. Plugin authors do not need it: they upgrade by raising `krakenApiVersion` (see the
[README](https://github.com/Kraken-Plugins/kraken-api#quick-start)).

There are two kinds of update:

- RuneLite updates (about weekly): usually a version bump.
- Client revision updates (every couple of months): the client is re-obfuscated, so `hooks.json` is regenerated.

## RuneLite updates

1. Set `def runeLiteVersion = 'x.y.z'` in `build.gradle` to the latest RuneLite version.
2. Run `./gradlew clean build` and fix any compile errors. They mean RuneLite's API changed and the affected code has to
   be restored.
3. Check the `securityHooks` entries in `hooks.json` that change with RuneLite releases:
   `securityHooks.clientLogFieldName` and `securityHooks.cleanCallStackValue`.

Review a new RuneLite version before adopting it: it can add checks for third party clients and plugins, even in a patch
release.

## Client revision updates

`src/main/resources/hooks.json` is the only file that changes after a revision. It holds `reflectionHooks`,
`loginHooks`, `securityHooks` and `packets`, plus the top level `runeliteVersion` and `revision` the mappings were made
for. `build.gradle` copies those two into the jar manifest as `Kraken-RuneLite-Version` and `Kraken-Game-Revision`, and
`Context` logs a warning at startup when `Client.getRevision()` differs from the file's `revision`.

The Kraken updater (an internal tool) analyzes the new injected client and writes the file in the exact format the API
expects:

```shell
./gradlew :app:run --args="--version 1.13.9 --output build/output"
```

Flags: `--version` / `-v` (required) is the RuneLite client version to analyze, `--output` / `-o` is the directory for
the generated `mappings-<version>.json`, `--input-dir` / `-i` is where the downloaded client jars are cached, and
`--diff` / `-d` fetches the currently deployed `hooks.json` and logs every field that changed.

![kraken-updater](../images/kraken-updater.png)

### Check the mappings

The injected client changes between revisions, so the automated mapper can miss or misread a mapping. Double check each
one by decompiling `injected-client.jar` with a tool such as [JStudio](https://github.com/Tonic-Box/JStudio/). Kraken's
internal client development guides explain how to find each field by hand, the packet write ordering, and how to
locate `doAction` and the packet sending hooks.

### Packet preflight invariants

`PacketClient` validates and serializes a payload before calling the mapped node factory. The factory consumes an ISAAC
value when it writes the opcode, so no malformed payload or missing enqueue handle may reach it. Alongside the other
hooks, maintain `reflectionHooks.clientPacketLengthField` and `reflectionHooks.clientPacketLengthMultiplier`. If updater
output omits them, derive them from the new client before using it: a send with missing metadata is rejected before any
cipher state is used.

Re-vet these contracts from the new injected client's bytecode on every revision:

- The mapped factory writes exactly one encrypted opcode before returning.
- Packet lengths `-1` and `-2` select capacities 260 and 10000. Fixed lengths up to 18 select 20, up to 98 select 100,
  and larger fixed packets select 260. Capacity includes the opcode.
- Variable length payloads include their one or two byte length prefix. The prefix excludes itself and includes string
  terminators.
- Offset and index multipliers remain modular inverses, and the buffer exposes writable instance offset and byte array
  fields.
- Enqueue supports the verified instance `(node, garbage)` or static `(writer, node[, garbage])` signature.
- `doAction` is the single static method of its shape on its class. Every hooked method is resolved by exact name and
  structure through `HookResolver`, and a class declaring zero or several candidates is rejected rather than guessed at.
- Garbage values are verified constants, not free values. Keep the recorded value, at the width the parameter declares.
  The configured `doActionGarbageValue` does not fit the byte the method declares and is truncated on every call, which
  is harmless only while the method never reads that parameter, so re-vet it each revision.

`./gradlew test` covers these offline: `PacketPayloadTest` pins the bundled packet byte layouts, `PacketPreflightTest`
checks that invalid inputs use no factory or cipher state, `PinnedPacketAbiTest` checks live packet constants and factory
capacities with a fresh private cipher and no network, `PinnedDoActionAbiTest` checks that the `doAction` hook resolves
uniquely, and `ClientThreadGatewayTest` covers deadlines, interruption and unknown outcomes. These checks do not replace
the in-client smoke test below.

### Idle timeout invariants

`reflectionHooks.idleTimeoutField` names the `public static int` on `client` that holds the idle logout timeout in client
ticks. `IdleTimeoutService` writes it directly because RuneLite's `setIdleTimeout(int)` clamps to 15000 to 90000 ticks.
Its constants depend on the following, so re-vet them on every revision:

- `setIdleTimeout(I)V` stores its argument into the field before clamping, and `getIdleTimeout()I` reads the same field.
- RuneLite's injected mouse idle method computes `15000 * mouseIdleTicks / idleTimeout` in int arithmetic.
  `IdleTimeoutService.NATIVE_MAXIMUM_TICKS` (143165) and the `Integer.MAX_VALUE` disabled value both follow from it.
- The vanilla idle check sends its logout only when the mouse counter and the unscaled keyboard counter both exceed 15000.
- Other classes read the field in dead, garbage guarded branches. Map it from the injected setter only.

## Finishing the update

1. Copy the generated `mappings-<version>.json` to `src/main/resources/hooks.json`.
2. Run `./gradlew test`.
3. Launch the test harness: run the `PluginRunnerTest` main class in `src/test/java` with program arguments
   `plugins.api.ApiTestPlugin --developer-mode` and the VM argument `-ea`.
4. In the **API Tests** panel, run **Self Check** first. It exercises the hooks the rest of the suite depends on. Then
   run the full suite as described in [TESTS.md](TESTS.md).

![example-plugin](../images/example-plugin-2.png)
