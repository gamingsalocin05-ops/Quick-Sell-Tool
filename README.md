# Quick Sell

A client-side [Fabric](https://fabricmc.net/) mod for **Minecraft 1.21.1**. Left-click one item stack in your inventory and Quick Sell clicks every other stack of that same item for you, following a fixed snake order — handy for screens where clicking an item performs an action (selling, depositing, etc.).

> **Heads-up:** automating inventory clicks may be against the rules of some multiplayer servers. Use it in singleplayer or on servers where it's allowed, and at your own risk.

---

## Features

- **One-click "all of a kind."** Left-click any stack and the mod clicks every *other* stack of the same item.
- **In-GUI toggle button.** A vanilla-style **`Quick Sell: ON / OFF`** button appears to the left of the inventory panel (vertically centered) in both the player inventory and chest-style screens.
- **Inventory-only targeting.** Only your player-inventory slots are clicked — chest/container slots are never touched, even with a chest open.
- **Snake traversal order.** Clicks follow a predictable snake path.
- **Hotbar slot 9 protected.** The 9th hotbar slot is always skipped.
- **Randomized timing.** A random `0.01–0.09s` gap between clicks.
- **Real clicks, not packets.** Uses the game's own slot-click path (`interactionManager.clickSlot`).
- **Cleanup retry pass.** After a run it re-scans for any matching items that didn't go through and retries them (up to 5 passes), so a full inventory doesn't leave stragglers.
- **Safe abort.** Closing or switching the screen mid-run stops it immediately.

---

## Requirements

| Component | Version |
|-----------|---------|
| Minecraft | 1.21.1 |
| Fabric Loader | ≥ 0.16.0 |
| Fabric API | `0.102.0+1.21.1` (or compatible) |
| Java | 21+ |

---

## Installation

1. Install [Fabric Loader](https://fabricmc.net/use/installer/) for 1.21.1.
2. Download [Fabric API](https://modrinth.com/mod/fabric-api) for 1.21.1 and place it in your `mods` folder.
3. Drop `quicksell-1.0.0.jar` into your `.minecraft/mods` folder.
4. Launch the game with the Fabric profile.

---

## Usage

1. Open your inventory or a chest screen.
2. Click the **`Quick Sell: OFF`** button on the left to switch it **ON**.
3. Left-click any item in your inventory — every other matching item gets clicked automatically.
4. Toggle it **OFF** when you're done.

---

## How it works

**Triggering** — A mixin hooks `HandledScreen.onMouseClick`. When Quick Sell is ON and you do a plain left-click (`PICKUP`, button 0) on a non-empty slot belonging to your player inventory, it starts a run. Your own click goes through normally; the mod handles the rest.

**Choosing targets** — It reads the open screen handler's slots, keeps only those whose inventory is your `PlayerInventory`, and matches by item type. The target list is built in **snake order**:

- Top main row → right-to-left
- Middle row → left-to-right
- Bottom row → right-to-left
- Hotbar → left-to-right, **skipping slot 9**

(starting top-right, alternating each row). The slot you clicked yourself is excluded.

**Clicking** — A background daemon thread walks the list with a random `10–90 ms` gap between entries, and dispatches each actual `clickSlot(...)` back onto the client thread (the only thread allowed to touch game state). Sub-tick timing comes from the thread; safety comes from running the click on the main thread.

**Cleanup** — After the first pass, it waits ~200 ms for the server to apply everything, then re-scans for any matching items still present and clicks those too — up to 5 total passes or until none remain. The settle delay keeps it from re-clicking items whose removal simply hadn't synced yet.

**Stopping** — Before every sleep and click it re-checks that the mod is enabled, the player exists, and you're still in the same screen (matching `syncId`). Any failure ends the run cleanly.

---

## Building from source

Requires a JDK 21+ on your `PATH`. From the project root:

```bash
./gradlew build
```

The built jar lands in `build/libs/quicksell-1.0.0.jar`.

---

## License

MIT
