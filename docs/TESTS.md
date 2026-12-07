# Kraken API Tests

This guide is for contributors. The repository has two kinds of tests:

- **Unit tests** run with Gradle and need no game client.
- **The in-client harness** is a RuneLite plugin that exercises the API against a live game. Most of the API only means
  something inside a client (does `npcs().within(10)` really find the NPCs around you?), so this is the suite that
  validates behavior.

## Unit tests

```shell
./gradlew test                           # JUnit 5 tests under src/test/java/unit/**
./gradlew test --tests '*PlannerTest'    # one class
./gradlew :simulation:test               # the simulation module's tests
./gradlew :simulation:simulationBenchmark   # JMH rollout benchmarks (see SIMULATION.md)
```

They cover the walker planner and dataset, packet preflight and ABI pinning, query semantics, the click scheduler, the
harness planner itself and the simulation live layer, among others. CI runs `./gradlew clean build shadowJar` on every
pull request.

`src/test/java/colosim` is a separate Java port of the community
[Colosseum line of sight simulator](https://los.colosim.com/) with its own GUI (`ColoSimApp`), kept in the test sources
for reference. It is not part of the published jar.

## The in-client harness

Run the `PluginRunnerTest` main class (`src/test/java/PluginRunnerTest.java`) with the program arguments
`plugins.api.ApiTestPlugin --developer-mode` and the VM argument `-ea`. It launches a RuneLite client with the **API
Tests** plugin loaded. Log in, open the **API Tests** panel from the sidebar (the Kraken icon) and stand at **Varrock
East Bank**.

| Panel control | What it does |
|---|---|
| **Run All** | Runs everything, or only the category chosen in the dropdown (Self check, Query, Service, Interaction, Input). |
| **Stop** | Cancels the run, interrupting mid walk rather than waiting for the current test. |
| **Re-run Failed** | Re-runs only failed tests. Skipped tests are excluded because a skip means the environment needs fixing. |
| **Clear** | Clears recorded results. |
| the play button on a row | Runs that one test with its preconditions. |

Each row shows green for passed, red for failed, orange for skipped and grey for cancelled, with the duration and, for a
failure or skip, the reason. Ticking a test's checkbox in the plugin config also runs just that test.

The runner orders tests to minimize walking, establishes each test's declared preconditions (travel, open the bank,
deposit, withdraw, equip), and records anything it cannot set up as **Skipped with the reason** ("Rune platebody is not
in the bank"). **A red result therefore means a genuine regression, and orange means your environment was not ready.**

**The suite banks everything you carry and wear.** Bank anything you care about first. A full pass takes roughly 25 to 45
minutes.

Config options (General section):

| Option | What it does |
|---|---|
| **Bank PIN** | Used for automated setup if you have a PIN. Without it every bank test is skipped rather than hanging on the keypad. |
| **Establish Requirements** | On by default. Turn it off to run a test exactly as it stands, to tell a real regression from setup putting the world in the wrong state. |
| **Include Destructive Tests** | On by default. Destructive tests spend coins or items (`GrandExchangeServiceTest`, `ShopServiceTest`). Off excludes them from bulk runs. |
| **Test Timeout** | Seconds before a test is cancelled and failed (default 50). |
| **Walker Destination** | Where `WalkerTest` walks. Leave it on **Manual** for Run All. |
| **Travel Uses Consumables** | Off by default, so travel between tests only uses free transports (doors, stairs, shortcuts, the home teleport). On lets it spend tablets, runes, charges and fares. |

### Travel between tests

The runner moves between test locations with `Walker`. It logs each planned route with the transports it names, and when a
trip does not arrive the test that needed it is skipped with the walker's outcome, for example
`could not travel to Grand Exchange: STALLED (...)`. Read that as a walker or transport problem first and run
`WalkerTest` or `TransportTest` to confirm.

### Start here after a client update: `SelfCheckTest`

The harness drives the client with the API it is testing, so when a primitive like `interact` regresses, every test fails
in its own setup. Run **Self check** first. It verifies, cheapest first, and reports the earliest failure:

1. The local player and its location are readable from a non client thread.
2. `gameObjects().withAction("Bank")` (or `npcs().withAction("Bank")`) resolves a bank.
3. `interact("Bank")` opens the bank interface.
4. The bank and inventory agree: one item is withdrawn, the inventory count rises, and the item is deposited back.
5. The bank interface closes again.
6. The player walks to a nearby tile that `reachableTiles()` reported reachable.

If Self check fails, treat every other failure in that run as unexplained. It needs any bank booth or banker, at least
one item in the bank, no PIN (or a configured one) and a free inventory slot, and it is non destructive.

### Where to stand

The suite is concentrated around Varrock so runs spend little time walking:

| Stop | Covers |
|---|---|
| **Varrock East Bank** (the hub) | Everything except the stops below: bank booths, bankers, Guards for combat and NPC tests, and the Varrock Square fountain for `WidgetTargetGameObjectTest`. |
| **Grand Exchange** | `GrandExchangeServiceTest`, `DepositBoxTest` and `DepositBoxServiceTest` (bankers, clerks and a deposit box on one trip). |
| **Varrock general store** | `ShopServiceTest`. |
| **Lumbridge Castle courtyard** | `TransportTest`, which climbs to the castle bank and back. |
| **Lumbridge graveyard** | `TileServiceTest`, which enters Death's Office from here. |

### General requirements

- **NPCs:** Guards nearby (Varrock Square has them). Some tests need other players nearby (`PlayerTest`).
- **Bank:** a bank booth nearby and either no PIN or a configured one.
- **Bank contents:** Rune full helm, platebody, platelegs and scimitar; Bronze scimitar, Amulet of power, Shortbow and at
  least 10 Iron arrows (`DpsServiceTest`); Lobster and Swordfish (5 each); Law runes (1), Fire runes (4 or more), Air
  runes (3) and Mind runes (10); a Chisel, 2 or more uncut sapphires, an empty bucket and a Ring of dueling.
- **Skills:** Protect from Melee (43 Prayer), the Standard spellbook, 25 Magic for Varrock Teleport, 20 Crafting to cut a
  sapphire, 40 Attack and Defence for `DpsServiceTest`.

## Per test notes

### `WalkerTest`
- **Location:** anywhere outside an instance.
- **Destination:** pick one in **Walker Destination** (Grand Exchange, Varrock East Bank, Lumbridge Castle bank, Al
  Kharid, Karamja, Falador East Bank, Draynor Village, Edgeville, Tree Gnome Stronghold, East Ardougne, Castle Wars) or
  leave **Manual** and shift right click "Walk here" then "Set" on a tile. With Manual and no tile, the test waits 30
  seconds and falls back to a nearby tile.
- **Items:** whatever the route needs (a dramen or lunar staff for fairy rings, a fare for boats, items or runes for
  teleports). A shortfall reads as `TRANSPORT_REQUIREMENTS_UNMET`.
- **What to watch:** the log lists every transport the planner intends to use, using the same `WalkerConfig` as the walk.
  A default config plans canoes and minigame teleports, and neither has been run in a live client yet, so watch those
  closely. See [WALKER.md](WALKER.md).

### `TransportTest`
- **Location:** the Lumbridge Castle courtyard. The route is free to play and needs no item, level or quest.
- **What it does:** plans the route to the bank two flights up and checks it before clicking, walks up, plans the way back
  to the foot of the stairs and walks down.
- **Checks:** the route goes from plane 0 to plane 2 by transports entered in the scene; a transport registered with
  `TransportRegistry.register` is planned through by the next search and gone once its handle is closed; an edge hidden
  with `disableEdge` is left out and returns when its handle is closed; each walk ends `SUCCESS` on the destination plane.
- **State:** keep other Kraken plugins that walk idle, since the test's made up transport sits in the shared registry for
  one search.
- `HarnessRoutesTest` plans the same routes over the bundled data in `./gradlew test`.

### `TimedPrayerFlickTest`
- **Location:** anywhere safe. Every prayer is turned off at the start. Needs Prayer 1 and at least one prayer point
  (it only uses Thick Skin).
- **State:** keep other Kraken plugins idle for the run (about a minute) because the test counts every click packet
  `MousePackets` sends. Do not touch the prayer book. Immediate click mode (`-Dkraken.clicks.immediate=true`) must be off
  or the test is skipped.
- **What it does:** lazy flicks Thick Skin through `PrayerService.schedule` against a phantom boss, a scripted pattern of
  hit ticks mixing one to four tick cadences, back to back hits, pauses, an immediate click, a click past the cutoff and a
  cancelled feint.
- **Checks:** the prayer is up on every hit tick and down on every other, each change is exactly one click in its own tick,
  no click leaves before its offset or after its deadline (plus one client cycle), and the cancelled click never leaves.
- **Output:** each run writes `timed-prayer-flicks-<time>.html` and `.csv` to `.runelite/kraken/prayer-timing/` (the log
  names the file), with a row per game tick, every click at the millisecond it went out, and a histogram of send offsets.
  `./gradlew test` writes a sample to `build/reports/prayer-timing/timed-prayer-flicks-sample.html`.

### `DpsServiceTest`
Runs on free to play gear and NPCs, so it works on an F2P account.

- **Location:** any bank booth with a Guard, Man or Goblin nearby (the hub works).
- **Bank:** Bronze scimitar, Rune scimitar, Amulet of power, Rune full helm, platebody and platelegs, Shortbow, and Iron
  arrows (10 are withdrawn). The test deposits your whole inventory and worn gear first.
- **Levels:** 40 Attack, 40 Defence, 1 Ranged.
- **State:** no skill boosts wearing off mid run. It leaves you wearing the shortbow, iron arrows and amulet of power.
- **Covers:** data lookups (`item`, `monster`, `monstersByName`, `categorize`), hand built loadout DPS comparisons, equipping
  gear while re-reading `calculateCurrent` at every step, and `findBestGear`, including the change set it returns. The
  best melee loadout comes back without the rune armour because armour is purely defensive, which is expected.

### `ShopServiceTest`
- **Location:** the Varrock general store, with at least 1000 coins and the bank closed.
- **What it does:** opens the shop, quotes a price, proves an unmeetable price limit stops an order before it spends
  anything, buys two pots inside a budget and sells them back. The only lasting cost is the shop's spread.

### `GrandExchangeServiceTest`
- **Location:** at the Grand Exchange near bankers and clerks.
- **Bank:** at least three fire runes. It sells them at a loss and buys fire runes for 15 gp each to test instabuy.

### `ProcessingServiceTest`
- **Location:** the hub bank. A chisel, an uncut sapphire and a free slot; 20 Crafting. It consumes one sapphire and
  asserts the make-X interface opens, the quantity varc round trips and a cut sapphire appears.

### Other tests

| Test | Needs |
|---|---|
| `InventoryTest` | An open bank. No gold bar or sapphire in the inventory. |
| `DialogueServiceTest` | Near a banker with no dialogue open. |
| `MouseTest` | With the `REPLAY` strategy, a recording named "test" must exist. `LINEAR` needs nothing. |
| `MovementServiceTest` | Shift right click "Walk here" then "Set" on a tile to begin movement. |
| `GroundObjectTest` | At least one droppable item. |
| `EquipmentTest` | The rune armour set in the bank. Do not wear it at the start. |
| `SpellServiceTest` | Fire, Air and Law runes in the bank, 25 Magic and an openable bank. |
| `CameraServiceTest` | Select a target tile through the plugin overlay. |
| `AreaServiceTest` | Open, walkable ground. Every area is built relative to the player. Enable the area overlay in Overlay Settings to see them. |
| `DepositBoxTest` | At a deposit box (use the Grand Exchange one) with a helm worn and coins, 5 noted swordfish, 10 noted lobster, 3 fire runes and 1 law rune in the inventory. These are consumed into the box and can be reclaimed from the bank. |

### Widget interaction tests

All except `WidgetSubActionTest` run at the hub.

| Test | Needs | Behavior |
|---|---|---|
| `WidgetActionTest` | A weapon with a special attack | Clicks the spec orb. Fails if the spec is already enabled, so start with it off. |
| `WidgetTargetWidgetTest` | Chisel and uncut sapphire | Item on item. |
| `WidgetTargetGameObjectTest` | Empty bucket, Varrock Square fountain | Item on object. Asserts a Bucket of water appears. |
| `WidgetTargetNpcTest` | Air, Mind and Fire runes, a nearby Guard | Casts Fire Strike on an NPC. |
| `WidgetSubActionTest` | Ring of dueling | Nested sub action. Teleports you to Emir's Arena in Al Kharid, so run it last. |
