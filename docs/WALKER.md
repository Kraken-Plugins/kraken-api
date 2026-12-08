# Walker

`Walker` (`com.kraken.api.service.walker.Walker`) walks the player anywhere in the game world. It plans a route, sends the
walking clicks, and operates whatever doors, boats, shortcuts, canoes and teleports the route needs on the way.

Everything it plans with ships inside the API jar: a collision map of the game world, a dataset of about fourteen
thousand transports, and the search itself. Nothing is fetched at runtime and no other library is needed (see
[Where the data comes from](#where-the-data-comes-from)).

## Usage

```java
@Inject
private Walker walker;

WalkResult result = walker.walkTo(new WorldPoint(3164, 3486, 0));
if (!result.isSuccess()) {
    log.warn("did not arrive: {}", result.getReason());
}
```

Overloads take a tolerance in tiles, or a full `WalkerConfig`:

```java
walker.walkTo(destination, 5);

walker.walkTo(destination, WalkerConfig.builder()
        .tolerance(2)
        .timeoutMillis(60_000)
        .pathfinderConfig(GlobalPathfinderConfig.builder()
                .useFairyRings(false)
                .avoidWilderness(true)
                .build())
        .build());
```

`WalkerConfig` fields:

| Field | Default | Meaning |
| --- | --- | --- |
| `tolerance` | 3 | How close to the destination counts as arrived. |
| `maxRounds` | 25 | Plan and walk rounds before giving up. |
| `timeoutMillis` | 180,000 | Overall budget for one walk. |
| `minProgressTiles` | 3 | Net tiles a round must gain to count as progress. |
| `maxStalledRounds` | 3 | Rounds without progress before the player is declared stuck. |
| `transportFireRadius` | 2 | How close to a transport's entrance the player stands before operating it. |
| `pathfinderConfig` | all on | Planning options, below. |

### Planning options

`GlobalPathfinderConfig` turns transport types on and off, and the walker plans only with what is on. Every type is on
by default: `useAgilityShortcuts`, `useGrappleShortcuts`, `useBoats`, `useCanoes`, `useCharterShips`, `useShips`,
`useFairyRings`, `useGnomeGliders`, `useHotAirBalloons`, `useMagicCarpets`, `useMagicMushtrees`, `useMinecarts`,
`useQuetzals`, `useSeasonalTransports`, `useSpiritTrees`, `useTeleportationItems`, `useTeleportationBoxes`,
`useTeleportationLevers`, `useTeleportationMinigames`, `useTeleportationPortals`, `useTeleportationPortalsPoh`,
`useTeleportationSpells` and `useWildernessObelisks`. Turn `useCanoes` off for a walk that should not stop to build a
canoe, and `useTeleportationMinigames` off for one that should not spend a minigame teleport's twenty minute cooldown.

Other options:

- `avoidWilderness`: keep the route out of the wilderness.
- `currencyThreshold` (default 100,000): the most coins (or other fare currency) a transport may ask for. It caps what
  the player is willing to spend and never replaces the check that they hold the fare.
- `maxSearchMillis` (10,000) and `maxSearchNodes` (1,000,000): hard limits on one search. A search that hits one returns
  an incomplete result.
- `includeBankPath`: reserved. Routes never detour through a bank to fetch an item.

On a free-to-play world the walker also turns off members-only types (agility shortcuts, fairy rings, jewellery, canoes,
minigame teleports and the rest) even when they are left on. Boats, ships and standard book spells stay available.

Teleport items count only when the player carries or wears them; nothing is fetched from the bank. Charged jewellery
works from the inventory or worn.

### Planning without walking

`GlobalPathfinder` (`com.kraken.api.service.pathfinding`) exposes the planner on its own: `findPath`, `findSparsePath`
and `findPathResult`, each with overloads for a source tile and a config. `findPathResult` returns a `PathResult` whose
transport usages (`TransportUsage`) name the definition behind each step. Every blocking entry point throws
`IllegalStateException` on the client thread.

## Threading

Every `Walker` and `GlobalPathfinder` call blocks and must be made off the client thread, for example from a `Script`
loop. On the client thread `walkTo` returns `CALLED_ON_CLIENT_THREAD` immediately. The walker also refuses to plan from
inside an instance, because instanced coordinates do not match the static collision map.

The collision map and dataset are read from the jar by the first search, which pays a few hundred milliseconds. Later
searches share them.

## Results

`WalkResult` (`isSuccess()`, `getOutcome()`, `getReason()`, `getFinalLocation()`, `getRounds()`) says why a walk ended:

| Outcome | Meaning |
| --- | --- |
| `SUCCESS` | The player reached the destination. |
| `NO_ROUTE` | The planner found no complete route. An incomplete route (the closest land across water, for example) is not walked. |
| `TRANSPORT_REQUIREMENTS_UNMET` | A transport needs an item, level, quest or world state the player lacks. The reason names it. |
| `TRANSPORT_UNSUPPORTED` | A route step carries no transport definition to operate. |
| `TRANSPORT_FAILED` | A transport was attempted but the player did not get through. |
| `STALLED` | The player stopped making progress, or a door or gate on the route could not be opened. The reason names the tile and the object. |
| `TIMED_OUT` | The time or round budget ran out. |
| `IN_INSTANCE`, `CALLED_ON_CLIENT_THREAD`, `UNKNOWN_POSITION` | Refused before starting. |

## How a walk works

The walker loops: plan a route, walk the part of it the client has loaded, operate the transport at the end of that
part, and re-plan from wherever the player ended up.

- **Scene clipping.** The loaded scene is 104 tiles square. When the next route tile lies outside it, the walker clicks
  the scene edge tile toward it, so one click covers a long route.
- **Doors the dataset does not list.** The dataset lists about two hundred doors that gate a route. Any other closed
  door looks like a wall to the planner. Before walking a leg, `ObstacleRecovery` checks the leg's waypoints against the
  live scene, and when a door or gate stands on the first blocked tile (or the tile before it) within ten tiles, it
  opens it (preferring `Open` over `Climb-over`) and carries on. A locked door offering only `Pick-lock` ends the walk
  with `STALLED`. Nothing is clicked while the player is moving.
- **Home teleport.** The Lumbridge home teleport is never planned, but the walker casts it first when the player is on
  the standard spellbook, the cooldown is clear, they are more than fifty tiles from the Lumbridge courtyard
  `(3222, 3218, 0)`, and the walk from the courtyard is shorter than the walk from here.
- **Requirements are checked twice.** The planner leaves out transports whose requirements are unmet, and the walker
  checks again just before operating one, because a fare may have been spent since planning.
- **A crossing counts** when the player ends within three tiles of the destination on the same plane with the
  destination reachable, changes plane, moves more than sixteen tiles (a teleport or hub ride), or the destination was
  already reachable (a door someone else opened). Standing on the origin is never a crossing.

## How transports are operated

Every transport is a `TransportDefinition`, whether it comes from the bundled dataset or was registered by a plugin. A
definition has a category (what kind of transport it is, and which planning option switches it) and a shape (how it is
operated). A definition that states no shape takes the usual shape of its category.

| Shape | Used for |
| --- | --- |
| `SINGLE_CLICK` | doors, gates, stairs, agility and grapple shortcuts, levers, portals, POH portals, jewellery boxes |
| `CLEAR_THEN_WALK` | an obstacle that is cleared then walked through (the webs) |
| `WALK` | two tiles the game joins by walking where the collision map says they are not joined |
| `CLICK_THEN_DIALOGUE` | boats, ships, charter ships, magic carpets |
| `HUB_DIALOGUE` | wilderness obelisks |
| `HUB_RESUME_PAUSE` | spirit trees, minecarts |
| `CLICK_THEN_WIDGET` | gnome gliders, hot air balloons, magic mushtrees, quetzals |
| `FAIRY_RING` | fairy rings |
| `ITEM_SUBOP` | teleport items, quetzal whistle, seasonal transports |
| `SPELL` | teleport spells and home teleports |
| `CANOE` | canoes |
| `GROUPING_TELEPORT` | minigame teleports |

Behaviors worth knowing:

- **Ships** are a conversation. The walker finds the sailor by name, clicks the destination option the live menu offers
  (or `Travel`), then answers `Yes please` if chat opens. Warning overlays (Entrana boats, the wilderness ditch) are
  dismissed automatically.
- **Hubs** (fairy rings, spirit trees, gliders, balloons, mushtrees, minecarts, quetzals, obelisks) are stored as their
  stops, and every stop is paired with every other far enough away when the dataset loads. Fairy rings select through
  the travel log. A fairy ring needs a dramen or lunar staff unless the Lumbridge elite diary is complete.
- **Canoes** are built before they are paddled. The handler reads the station's current action, works through chop,
  shape, float and paddle, and takes the largest hull the player's woodcutting level offers (12, 27, 42 or 57). Canoe
  rows require an axe and the level for the hull the trip needs. A canoe that does not reach the destination (a smaller
  hull left afloat earlier) fails the crossing with that reason.
- **Minigame teleports** are selected on the grouping tab and clicked with `Teleport to`. The rows state the twenty
  minute cooldown as a requirement, so a teleport that is cooling down is not planned. They work at wilderness level 0
  only.
- **Item teleports** open the right tab and use the live widget actions: jewellery stops are chosen from the Rub or
  equipment menu, and tablets are simply broken.

## Adding transports at runtime

`TransportRegistry` (`com.kraken.api.service.walker.transport.registry`) holds every transport the walker plans with:
the bundled dataset underneath, and the transports and handlers added while the client runs on top. There is one
registry per client, shared by every plugin, so a transport one plugin registers is planned through by every walk from
the next search on.

```java
@Inject
private TransportRegistry transports;

private TransportRegistry.Registration templeEntrance;

@Override
protected void startUp() {
    templeEntrance = transports.register(TransportDefinition
            .object("my-plugin:temple-entrance", origin, destination, objectId, "Enter")
            .requirements(DefinitionRequirements.builder()
                    .membersOnly(true)
                    .quest(Quest.CHILDREN_OF_THE_SUN)
                    .item(DefinitionRequirements.RequiredItem.of(ItemID.COINS, 10))
                    .build())
            .build());
}

@Override
protected void shutDown() {
    templeEntrance.close();
}
```

Close the handle in `shutDown()`: a definition can hold a lambda, and the registry would otherwise keep the plugin's
classes alive. `unregisterAll("my-plugin")` removes every definition whose id starts with `my-plugin:`.

### What a definition says

| Field | Meaning |
| --- | --- |
| `id` | Stable key written `owner:name`. Registering the same id again replaces the definition. |
| `origin`, `destination` | The tile the transport is entered from and the tile it leads to. A definition with no origin is a teleport usable from anywhere. |
| `category` | Which planning option switches it. `GENERAL` is always planned and is the default except for an item teleport, a spell and a minigame teleport, which take the category of their shape. |
| `shape` | How it is operated when no handler is given. Left out, it is the usual shape of the category. |
| `menuOption`, `menuTarget`, `entityId` | What to click. The id is tried first, then the name. For an item teleport `menuOption` is the action on the item. |
| `objectInfo` | What to click as one string, `Open Door 9398`, in place of the three fields above. |
| `displayInfo` | The destination to choose: a chat option, a numbered hub entry, a fairy ring code, the stop an item lists, the stop a canoe is paddled to, a spell's name, or a minigame as the grouping tab lists it. |
| `itemIds` | The items that carry an item teleport. Any one, worn or carried, works. |
| `maxWildernessLevel` | The deepest wilderness level a teleport usable from anywhere works at. Defaults to 20. |
| `duration` | Game ticks. The planning cost and the arrival timeout. Defaults to 1. |
| `consumable` | Using it uses up an item or charge. Informational. |
| `bidirectional` | Also usable from the destination back to the origin. |
| `replaces` | Removes the dataset's transports between the same two tiles from every search. |
| `requirements` | See [What a requirement can say](#what-a-requirement-can-say). |
| `availableWhen` | An extra condition that runs on the client thread at every search, so keep it quick. |
| `handler` | A `TransportHandler` that operates this transport instead of the handler for its shape. |

`TransportDefinition.object`, `npc`, `npcDialogue`, `itemTeleport` and `spellTeleport` start a builder for the common
cases. A definition without a handler reuses the handler for its shape. `CLICK_THEN_WIDGET` also reads the category to
know which interface opens, so such a definition names a glider, balloon, mushtree or quetzal category or brings a
handler. Requirements a game rule imposes (a dramen staff for a fairy ring, an axe for a canoe) have to be stated on the
definition you write.

A handler blocks off the client thread, like the built in ones, and only operates the transport; `TransportExecutor`
judges arrival. A handler that cannot operate its transport returns false, optionally after `context.fail("reason")`,
and the walk ends with `TRANSPORT_FAILED` and that reason. A handler that throws fails that one crossing the same way.

```java
transports.register(TransportDefinition.builder()
        .id("my-plugin:rope-swing")
        .origin(origin)
        .destination(destination)
        .handler(context -> context.getCtx().tileObjects().withId(objectId).interact("Swing-on"))
        .build());
```

### Teleports usable from anywhere

A definition with no origin is planned from every tile of a search, up to its `maxWildernessLevel`.

```java
// A tablet: carrying it is the requirement.
transports.register(TransportDefinition
        .itemTeleport("my-plugin:varrock-tablet", new WorldPoint(3213, 3424, 0), ItemID.POH_TABLET_VARROCKTELEPORT)
        .build());

// Jewellery: every charge level is listed, the stop is chosen behind Rub, and it works up to level 30.
transports.register(TransportDefinition
        .itemTeleport("my-plugin:glory-edgeville", new WorldPoint(3087, 3496, 0), 1712, 1710, 1708, 1706)
        .menuOption("Rub")
        .displayInfo("Edgeville")
        .maxWildernessLevel(30)
        .build());

// A spell, named as the spellbook shows it.
transports.register(TransportDefinition
        .spellTeleport("my-plugin:varrock-spell", new WorldPoint(3213, 3424, 0), "Varrock Teleport")
        .build());
```

An item teleport requires one of its `itemIds` to be worn or carried without that being repeated in its requirements.
A spell teleport states no runes, level or spellbook: it is planned only while the client reports the spell castable
(`MagicService.castRefusal`), which accounts for staves, tomes, the rune pouch and combination runes. The name has to
match a spell in the `Standard`, `Ancient`, `Lunar` or `Arceuus` enums.

A minigame teleport is a definition with the shape `GROUPING_TELEPORT` whose `displayInfo` names the minigame, such as
`Castle Wars`. State the twenty minute cooldown and anything the minigame asks of the player as requirements
(`COOLDOWN_MINUTES` of 20 on varplayer 888, as the dataset's rows do).

A teleport usable from anywhere cannot be `bidirectional` or `replace` a dataset transport, since both need an origin.
No teleport is planned while the player is aboard a boat at sea. A shape that clicks something in the scene needs an
origin; without one, use `ITEM_SUBOP`, `SPELL`, `GROUPING_TELEPORT` or a handler of your own.

### What a requirement can say

`DefinitionRequirements` is plain data checked against one snapshot of the player:

| Requirement | Meaning |
| --- | --- |
| `skill(skill, level)` | A boosted level in one skill. |
| `combatLevel`, `totalLevel` | A combat level and a total level. `MAX_TOTAL_LEVEL` asks for every skill at its highest level. |
| `quest(quest)` | A finished quest. |
| `item(RequiredItem)` | An amount of one of several interchangeable items, carried or worn. Runes in a carried rune pouch count. |
| `varbit`, `varPlayer` | A test of one value: `EQUAL`, `NOT_EQUAL`, `AT_LEAST`, `AT_MOST`, `BIT_SET` (a bit index), `ANY_BIT_OF` (a mask), or `COOLDOWN_MINUTES` (the value is the minute something was last used, and more than that many minutes have passed). |
| `membersOnly` | A members world. |

A `RequiredItem` can carry more than ids and a quantity:

- A quantity of zero means none of the items may be held.
- `alternatives` are other ways to meet it, each with its own quantity: one Shantay pass, or five coins to buy one.
- `staves` each stand in for the items however many are needed, the way a staff of air supplies air runes. One staff has
  to cover every requirement of a transport that a staff meets, since only one can be wielded.
- `offhands` stand in the same way (a tome of fire), for one requirement of a transport.
- `waivedByVarbit` is a varbit test that meets the requirement without any item. The Lumbridge elite diary waives the
  fairy ring staff this way.

When a search captures state, the registry drops every definition whose category is off, whose requirements are unmet or
whose `availableWhen` is false. A condition that throws counts as false, so one plugin's fault cannot stop every walk.
The walker re-checks just before operating the transport and ends with `TRANSPORT_REQUIREMENTS_UNMET` naming what is
missing.

### Handlers for a whole shape and hidden edges

`registerHandler(shape, handler)` replaces the built in handler for a shape, for every transport of that shape and every
plugin. The latest registration wins, and closing its handle brings back the one before it.

`disableEdge(origin, destination)` removes the dataset's transports from one tile to another from every search until its
handle is closed. Registered definitions between those tiles are unaffected. Use `replaces` on a definition when the
point is to take an edge over. `unregister` and `unregisterAll` never touch the dataset.

When several transports join the same two tiles, a registered one is operated in preference to the dataset's, and the
latest registration in preference to an earlier one. A search owns an immutable snapshot of the registry, so a
registration made mid search cannot change it. A transport unregistered after a route was planned through it ends the
walk with `TRANSPORT_FAILED`, and the next walk plans without it.

### The row format

A transport can be written as data. `src/main/resources/walker/transports.json` holds the rows written by hand for the
API, and a plugin can keep its own file of the same format: a JSON array of definitions.

```json
[
  {
    "id": "kraken:example-entrance",
    "origin": {"x": 1312, "y": 3685, "plane": 0},
    "destination": {"x": 1312, "y": 10086, "plane": 0},
    "category": "GENERAL",
    "shape": "SINGLE_CLICK",
    "menuOption": "Enter",
    "menuTarget": "Lizard dwelling",
    "entityId": 34405,
    "duration": 1,
    "bidirectional": false,
    "replaces": false,
    "requirements": {
      "membersOnly": true,
      "skills": {"AGILITY": 50},
      "quests": ["CHILDREN_OF_THE_SUN"],
      "items": [{"anyOf": [995], "quantity": 10}],
      "varbits": [{"id": 100, "comparison": "AT_LEAST", "value": 7}],
      "varPlayers": []
    }
  }
]
```

Only `id`, `origin`, `destination` and something to click are required. A row with no `origin` is a teleport usable from
anywhere and names its `itemIds` or, for a spell, its `displayInfo`:

```json
{
  "id": "kraken:example-glory-edgeville",
  "destination": {"x": 3087, "y": 3496, "plane": 0},
  "shape": "ITEM_SUBOP",
  "itemIds": [1712, 1710, 1708, 1706],
  "menuOption": "Rub",
  "displayInfo": "Edgeville",
  "maxWildernessLevel": 30,
  "duration": 4
}
```

Item requirements can carry the other ways to meet them:

```json
"items": [
  {"anyOf": [556, 4695], "quantity": 3, "staves": [1381], "offhands": [20714]},
  {"anyOf": [1854], "or": [{"anyOf": [995], "quantity": 5}]},
  {"anyOf": [772, 9084], "waivedByVarbit": {"id": 4498, "comparison": "EQUAL", "value": 1}}
]
```

The file is read strictly, because reading around a typo would load a gated transport without its gate. A row is logged
and skipped when it has an unknown key, an unknown category, shape, skill, quest or comparison, a missing required
field, or the shape `CLICK_THEN_WIDGET`. Each row is judged on its own, so the rest still load.

`BundledTransports.parse(json)` reads such a file into definitions to register, and `BundledTransports.toJson(definition)`
writes one back as a row:

```java
String json = new String(getClass().getResourceAsStream("/my-transports.json").readAllBytes(), StandardCharsets.UTF_8);
for (TransportDefinition definition : BundledTransports.parse(json)) {
    registrations.add(transports.register(definition));
}
```

### Hand written rows

`transports.json` holds a few rows that correct single dataset transports. Each sets `replaces`. They belong to the owner
`kraken`, so `transports.unregisterAll("kraken")` removes them until the client restarts.

- **The Al Kharid toll gate.** The dataset lists the gate as a free `Open`, while it charges `Pay-toll(10gp)` until varp
  273 reaches 100 or Prince Ali Rescue is finished. Three bidirectional rows per gate state the rule (ids
  `kraken:al-kharid-gate-<south|north>-<toll|paid|quest>`): `toll` needs 10 coins and varp 273 at most 99, `paid` needs
  varp 273 at least 100, `quest` needs the quest. A player who can neither pay nor pass free has no usable row, and the
  walk ends at the closed gate.
- **The webs.** Seven bidirectional `CLEAR_THEN_WALK` rows (`kraken:web-<origin>-to-<destination>`) repeat `Slash` until
  the far tile is reachable, then walk across. They ask for a slashing weapon or a knife.

## Where the data comes from

The collision map and the transports come from [shortest-path](https://github.com/Skretzo/shortest-path), a RuneLite
plugin whose data is maintained in public. Kraken ships its own copy and its own search, so the API has no dependency on
the plugin. Files under `src/main/resources/walker/`:

| File | What it is |
| --- | --- |
| `collision-map.zip` | Which edges of every tile can be walked across. Copied unchanged. |
| `dataset.json` | Every transport upstream lists, in the row format. Generated; never edit it. |
| `transports.json` | The hand written rows that correct single dataset transports. |
| `NOTICE.txt` | Where the data came from and its licence (BSD 2-Clause). |

`dataset.json` has `transports` (one row per transport) and `hubs` (networks whose every stop leads to every other,
stored as stops and paired when loaded). Its `source` line names the upstream commit.

To regenerate the data from a checkout of upstream:

```bash
# 1. optional: dump the game cache with RuneLite's cache library (see the header of the Java file)
java -Xmx3g -cp "libs/*" scripts/WalkerCacheDump.java cache-copy cache-dump
# 2. rewrite the dataset and the collision map
python3 scripts/update_walker_transports.py ../shortest-path --cache-dump cache-dump
# 3. every written row has to load, and the hand written rows have to still match
./gradlew test --tests '*TransportDatasetTest' --tests '*HandWrittenTransportsTest'
```

The script writes every upstream row, with these changes: a click the game cache confirms is written with its option,
target and the id the object is placed under (without a cache dump every row keeps upstream's string); requirements
upstream applies in code become data (the fairy ring staff, Fairytale II, The Grand Tree and so on); rows the walker
never plans are dropped (player owned house hubs, the mounted glory, spirit trees the player must grow, the Prifddinas
respawn, rows gated on account unlocks the client does not report); and tiles inside a player owned house become the one
landing tile. It also writes `build/walker-transports-report.tsv` listing every dropped row and every row that may not
work as one click. `HandWrittenTransportsTest` fails when a dataset edge a hand written row replaces moves, disappears or
gains requirements, which is the signal to update the row.

None of the dataset has been verified in a live game by this project, so a walk through a dataset transport can still
end in `TRANSPORT_FAILED`. Seasonal transports plan only on a seasonal world and league region locks are not applied.
The player's own grown spirit trees and house fairy ring are not planned.
