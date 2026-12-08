# Using the API

The API runs inside the RuneLite client (the Kraken client provides it at runtime); running it on its own produces Guice
errors and missing RuneLite implementations. To add it to a plugin project, see the
[Quick Start](https://github.com/Kraken-Plugins/kraken-api#quick-start).

## API Design & Methodology

The API is broken up into two distinct ways of accessing game information:

- Services (`com.kraken.api.service`)
- Query System (`com.kraken.api.query`)

Each API paradigm has its strengths, and it's likely you will need both when building semi and fully autonomous RuneLite
plugins. Read more about each API paradigm below to see which one (or a combination of both) suits your plugin needs.

The Kraken API also ships with a variety of useful utilities for plugins from logging, mouse, and table overlays to
randomization, math and string utilities, and more! To learn more about Kraken's extra utilities, check out the [utilities doc](UTILITIES.md).

### Services

Services leverage the software design pattern of dependency injection. This is the exact same pattern adopted by RuneLite
to ensure that plugins get exactly what they need to run from RuneLite and nothing more. As the developer you will declare to
your script what you need from the Kraken API, and the dependencies will be directly injected into your script at runtime.
Dependency injection ensures that your script classes remain lightweight, testable, and easy to debug.

The Service API paradigm is useful for static widgets or global game entities, for example:

- Bank interface: There is only a single bank interface to open, close, and set withdrawal modes on
- Shops: One shop is open at a time, and buying under a price or coin limit is a global concern rather than a per item one (see [Shops](SHOPS.md))
- Prayers: A finite number of static prayer widgets
- Spells: A fixed number of in-game spells
- UI: Static utilities for calculating UI element bounds, interfacing with dialogue, and switching client tabs
- Camera: A single camera exists and is centered around your local player (`ctx.cameras().first()` doesn't really make much sense!)
- Walking: Getting from one place to another is a global concern spanning the whole map rather than a per entity one (see [Walker](WALKER.md))
- etc...

If you needed to toggle a prayer, cast a spell, or close the bank, then the service API paradigm would suit your plugin
well.

### Query System

The query system allows you to flexibly "query", refine, and filter for dynamic game entities like:

- Players
- NPC's
- Game objects
- Tile objects (game, wall, decorative and ground objects; doors and gates are usually wall objects)
- Ground Items
- Projectiles and graphics objects
- Widgets
- Worn equipment
- Inventory, bank, deposit box and shop items
- Worlds

The query paradigm wraps familiar RuneLite API objects with an `Interactable` interface allowing you to not
only __find__ game entities but also __interact__ with them in a straightforward fashion.
Most interactions call the client's own menu-action handler (`doAction`) through reflection, and a small number are sent as
network packets. See [Interaction](INTERACTION.md) for how that works.

The API uses method chaining to filter for specific game entities loaded within the scene and exposes all methods on the underlying RuneLite
API objects using the `raw()` method on every wrapped game entity class.

## Game Context

The entire query API is exposed through a single class called the game `Context` (`com.kraken.api.Context`).
This singleton class allows you to have one lightweight dependency which functions as a facade to query just about any game entity you would want for plugin development.

For example, to attack a nearby Goblin:

```java
@PluginDescriptor(
        name = "Example",
        description = "Example plugin"
)
public class ExamplePlugin extends Plugin {
    
    @Inject
    private Context ctx;
    
    @Subscribe
    private void onGameTick(GameTick e) {
        Player local = ctx.players().local().raw();
        
        if(local.isInteracting()) {
            return;
        }

        ctx.npcs().withName("Goblin")
                .except(n -> n.raw().isInteracting())
                .sortByDistance()
                .interact("Attack");
    }
}
```

The queries available on `Context` are `npcs()`, `players()`, `gameObjects()`, `tileObjects()`, `groundItems()`, `projectiles()`,
`graphicsObjects()`, `widgets()`, `worlds()`, `equipment()`, `inventory()`, `bank()`, `bankInventory()`, `depositBox()`, `shop()` and `shopInventory()`.

### Lifecycle

- `Context` is a Guice singleton; inject it with `@Inject`. Packets and interaction hooks are set up when Guice constructs it, so there is nothing to initialize.
- There is one `Context` per client and every plugin shares it. RuneLite's root injector owns it and every Kraken `@Singleton` service, so `ctx.getService(...)` and an injected field return the same instance. Do not bind Kraken types in your plugin module; that creates a private copy the rest of the API cannot see.
- The `Context` lives for the life of the client and is never shut down by a plugin. A plugin's `shutDown()` stops the scripts and break handling it started, nothing more.
- Code that cannot be injected (static helpers, for example) can use `com.kraken.api.core.Services.context()`, which resolves against RuneLite's root injector.

### Query Thread Safety

Query builders are mutable and thread-confined. A builder may be reused sequentially from a worker,
but must not be mutated or evaluated concurrently, or mutated by an evaluation callback.
Source traversal, declared filters, distinct keys, sorting, `firstMatching(predicate)`, and `map()` ID
extraction execute on the client thread in one evaluation. Keep these callbacks short and nonblocking.

Entity wrappers implement `EntityView` through `Interactable`: they retain live actors/widgets. `list()`,
`stream()`, `first()`, and other entity terminals copy membership only. Stream and Optional callbacks
run on the consuming thread; view getters and `raw()` state require the client thread unless the
specific getter documents its own handoff. `toRuneLite()` also returns live objects.

Use `snapshot(mapper)` to project values during client-thread evaluation before processing them on a worker:

```java
List<WorldPoint> positions = ctx.npcs().withName("Goblin").snapshot(NpcEntity::getWorldLocation);
```

The snapshot list is unmodifiable. The mapper must return immutable values or copy all mutable data;
returning a wrapper, raw object, mutable array, or lazy stream does not detach its state.

`ctx.runOnClientThread(Callable)` blocks for up to three seconds and throws `ClientThreadException` if the client thread does not
answer in time. Timeout or interruption cancels work that has not started, so it cannot execute later.
If execution has already started, `ClientThreadException.isOutcomeUnknown()` is true: the action may still finish.
Both `runOnClientThreadOptional(Callable)` and the fallback overload propagate unknown outcomes; ordinary failures
still yield an empty `Optional` or the supplied fallback. Do not blindly retry an unknown outcome.
The `Runnable` overload remains asynchronous for worker callers, with the same queue deadline; asynchronous failures are logged.

To see specific examples of various queries, check out the [API tests](https://github.com/Kraken-Plugins/kraken-api/tree/master/src/test/java/plugins/api) which utilize a real RuneLite plugin to query and find
various game entities around Varrock East Bank.

> :warning: When running on non-client threads, the action must be scheduled on the client thread and is thus asynchronous in nature.

### Query Abstractions

The query system is built on two main abstractions: `AbstractQuery` and `AbstractEntity`.
These base classes are extended by specific implementations in the `com.kraken.api.query` package, such as `NpcQuery` and `NpcEntity`, `PlayerQuery` and `PlayerEntity`, etc. This design allows for a consistent API across different types of game entities while enabling type-specific functionality.

#### AbstractQuery

`AbstractQuery` is the base class for all game client queries. It provides a fluent API for filtering and manipulating streams of game entities.

Key methods include:

- `filter(Predicate<T> predicate)`: Applies a custom filter to the stream.
- `withName(String name)`: Filters entities by name (case-insensitive).
- `withId(int id)`: Filters entities by ID.
- `nameContains(String name)`: Filters entities whose name contains the specified substring.
- `except(Predicate<T> predicate)`: Filters out elements that match the given predicate.
- `distinct(Function<T, Object> keyExtractor)` / `distinctById()` / `unique()`: Remove duplicates.
- `sorted(Comparator<T> comparator)`, `shuffle()`, `reverse()`: Reorder the stream.
- `stream()`: Returns a membership copy of live views; downstream callbacks run on the consuming thread.
- `snapshot(mapper)`: Captures projected values on the client thread into an unmodifiable list.
- `toRuneLite()`: Returns the underlying RuneLite entities wrapped by the API.
- `count()`, `isEmpty()`, `isPresent()`: How many matched, and whether anything did.
- `list()` / `result()`: Collects the stream into a list.
- `map()`: Collects the stream into a map keyed by entity ID.
- `take(int n)`: Returns the first N elements from the stream.
- `first()`: Returns the first matched element as an `Optional`, empty when nothing matched.
- `firstMatching(Predicate<T> predicate)`: Returns the first element that also satisfies the predicate, as an `Optional`.
- `random()`: Returns a random matched element as an `Optional`, empty when nothing matched.
- `interact(String action)`: Interacts with the first matched element; returns false when nothing matched.
- `interactRandom(String action)`: Interacts with a random matched element; returns false when nothing matched.

##### Return conventions

The query layer never returns a bare `null`. Collection-valued terminals (`list()`, `result()`, `map()`, `take(n)`) return empty collections, and single-valued terminals (`first()`, `firstMatching(...)`, `random()`, `nearest()`, `nearestTo(...)`) return `Optional`. A query that matches nothing is normal; handle it with `Optional` methods (`ifPresent`, `map`, `orElse`) or use the query-level `interact(...)`/`isPresent()`/`isEmpty()` terminals, which fold the empty case into their return value.

#### AbstractSpatialQuery

Queries over entities that occupy a tile (NPCs, players, game/tile objects, ground items, projectiles, and graphics objects) share one spatial vocabulary, defined once on `AbstractSpatialQuery`:

- `within(int distance)`: Entities within the given tile distance of the local player, same plane only.
- `within(WorldPoint anchor, int distance)`: The same, measured from an anchor point.
- `withinArea(WorldPoint min, WorldPoint max)`: Entities inside the rectangle spanned by two corners.
- `at(WorldPoint point)`: Entities standing on an exact tile, plane included.
- `reachable()`: Geometric reachability from the player. For game objects this uses the live scene footprint or a cardinal approach with no separating movement wall; it does not guarantee object-specific access rules or server acceptance.
- `sortByDistance()` / `sortByDistanceTo(WorldPoint anchor)`: Order by proximity, closest first.
- `nearest()` / `nearestTo(WorldPoint anchor)`: The closest match, as an `Optional`.

Distances are Chebyshev tile distances between world locations in the coordinate space the client reports for the top-level world view, the same space the local player's location uses, so these filters remain valid inside instanced regions such as raids. Entities on another plane never match a distance filter and sort last. Player-anchored filters yield empty results when there is no local player (login screen, mid world-hop).

Player-relative `within(distance)`, `sortByDistance()`, `nearest()`, and projectile `landingWithin(distance)`
share one current player anchor per evaluation. Reusing a query after moving or logging in refreshes
that anchor. Explicit `within(anchor, distance)`, `sortByDistanceTo(anchor)`, and `nearestTo(anchor)` stay
fixed. Without a local player, player-relative filters and `nearest()` yield nothing; `sortByDistance()`
preserves source order.

#### AbstractContainerQuery

Queries over the player's item containers (inventory, bank, bank-side inventory, deposit box, shop-side inventory) share one item vocabulary, defined once on `AbstractContainerQuery`:

- `inSlot(int slot)`: The item occupying a slot.
- `noted()` / `unnoted()`: Bank notes versus physical items.
- `stackable()`: Items that stack.
- `quantityGreaterThan(int amount)`: Stacks strictly larger than the amount.
- `withAction(String action)`: Items offering a menu action in this container.
- `hasItem(int id)` / `hasItem(String name)` / `hasItems(...)`: Presence checks.

#### Worn equipment

`ctx.equipment().inInterface()` and `inSlot(...)` read worn items from the worn item container, so every worn item is
found even when the equipment interface is not loaded. Such an item cannot be interacted with (for example removed)
until the interface loads; `interact` returns `false` until then.

For reads that do not need an interactable entity, the container methods skip the client scripts the query runs and
are cheap enough to call every game tick:

```java
Set<Integer> worn = ctx.equipment().wornIds();                   // every worn item id
int weapon = ctx.equipment().wornWeaponId();                     // -1 when nothing is wielded
int ring = ctx.equipment().wornId(EquipmentInventorySlot.RING);  // -1 when the slot is empty
boolean wearing = ctx.equipment().isWearing(ItemID.ABYSSAL_WHIP);
```

#### AbstractEntity

`AbstractEntity` is a live `EntityView`, not a state snapshot. It wraps a raw RuneLite API object (e.g., `NPC`, `TileObject`, `Widget`) and implements the `Interactable` interface. It provides a consistent way to interact with different types of game entities.

Key methods include:

- `raw()`: Returns the underlying RuneLite API object.
- `interact(String action)`: Performs an interaction with the entity (e.g., "Attack", "Talk-to"). Returns `false` on an ordinary dispatch failure. An expired/interrupted wait after execution starts throws an unknown-outcome `ClientThreadException`; observe state before retrying.
- `getId()`: Returns the ID of the entity.
- `getName()`: Returns the name of the entity.

### Structure

The Kraken API exposes both high and low-level functions for working with
game objects, NPC's, movement, pathing, network packets, and more.
The list below describes the packages developers are most likely to use when writing scripts or plugins.

- `core`: Abstract base classes (`AbstractQuery`, `AbstractEntity`, `Interactable`) used by the rest of the API.
    - `core.interaction`: The `InteractionManager` and the reflective `doAction` dispatch behind every `interact(...)` call.
    - `core.packet`: Low level packet construction and the `MousePackets`, `MovementPackets` and `WidgetPackets` helpers.
    - `core.script`: The `Script`, `Task` and break-handling classes described in [Scripting](SCRIPTING.md).
    - `core.hooks`: `HooksLoader` and the `hooks.json` mappings of obfuscated client members.
- `service`: High level API's for directly interacting with static/global game elements such as banking, prayer, spells, dialogue, shops and walking.
- `query`: The query API classes for finding and interacting with dynamic game elements like: inventory, npcs, players, game objects, and more.
- `input`: Keyboard and [mouse](MOUSE.md) input.
- `overlay`: Simple and common overlays which can be directly used in RuneLite plugins, e.g. mouse position, tables and log panels.
- `util`: Math, random and string helpers.
- `simulation`: A deterministic tick model of NPC encounters and the helpers that capture a live client into it, described in [Simulation](SIMULATION.md).

### Packets

When the `Context` is built, the API reads `hooks.json` to find the client members it needs and prepares the reflective calls it uses to
interact with the game. Most interactions call the client's own `doAction` method, which builds and queues the packet exactly as a real
click would. Six packets are built and sent by the API itself: `EVENT_MOUSE_CLICK`, `MOVE_GAMECLICK`, `RESUME_COUNTDIALOG`,
`RESUME_OBJDIALOG`, `RESUME_STRINGDIALOG` and `EVENT_APPLET_FOCUS`. In both cases client methods are invoked with reflection; the API does not modify the client's bytecode.

Packet source code can be [viewed here](https://github.com/Kraken-Plugins/kraken-api/tree/master/src/main/java/com/kraken/api/core/packet). The core foundation of packets, 
mappings, and client deobfuscation techniques would not be possible without the [EthanVann API](https://github.com/Ethan-Vann/PacketUtils/tree/master). Please see the README.md 
of the Kraken API for credits to their foundational work.

### Events

The following custom event can be subscribed to within plugins. It is posted by the Kraken client's **Patch Packet Listener**
option (on by default, see [configuration](https://kraken-plugins.com/docs/client/configuration.html#client-patches)), so it is available when your plugin runs inside the Kraken client.

> :warning: Note: New events *may* be added in the future however, adding new events frequently
requires runtime bytecode manipulation of the client which can be both brittle and goes against a core principle of 
an API which works **without** client modifications. Events are added with caution and testing.

| Event Name  | Trigger                                                      | Example Usage                                 |
|-------------|--------------------------------------------------------------|-----------------------------------------------|
| Packet Sent | Invoked when a packet is sent from the client to the server. | `@Subscribe onPacketSent(PacketSent e) {...}` |

## Tile geometry and world views

`TileService.isTileReachable` tests walkable tiles using collision flags on both sides of each edge.
`isObjectReachable` uses `GameObject` scene min/max bounds, which already reflect rotation and even
sizes. Diagonal corner contact alone does not count as an approach. Object checks require the player
and object to share a world view; tile checks use the top-level view. Collision snapshots and floods
are owned by the client thread. Cache reuse requires matching tick, view, scene, base, plane, player
origin and exact collision contents, including changes within a tick.

Instance conversion delegates to RuneLite's coordinate helpers. `toInstance` returns every matching
occurrence, or an empty list for an absent template. `fromWorldInstance` returns the first occurrence
on the active scene plane, or null. Template planes are preserved; tile reachability checks every
matching occurrence on the active plane.

`MovementService.moveTo(WorldPoint)` accepts either coordinate space inside an instance. A template point is
walked to at its first occurrence on the active plane; a point already in the loaded scene, such as
`npc.getWorldLocation()`, is sent unchanged. Template points are tried first. `moveTo(LocalPoint)` always walks to
that scene tile. `toSceneDestination` returns the coordinates either overload would send, or null when there is
nothing to walk to.

NPC, player and tile-object menu actions carry the entity's owning world-view ID through dispatch,
including selected-widget targets. Missing owners are rejected rather than assigned the top-level ID.
