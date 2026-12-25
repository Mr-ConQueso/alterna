# Connecting the rifts to the Undergarden

**Recommendation for NeoForge 1.21.1** — Keep the full descent in the Overworld, put a sealed passage at a deep ravine on the rift floor, and transfer through its last few blocks into the actual `undergarden:undergarden` level. Use a smaller Overworld for new worlds and optimize Alterna's existing generation first. This leaves the Undergarden out of the cost of generating unrelated Overworld chunks.

There are three materially different experiences to choose from.

| Player requirement | Best fit | Main cost |
|---|---|---|
| Swim or walk into a passage without building a portal, then arrive in the same world as catalyst users | An Alterna-specific level transfer, drawing on Stackable Planar Dimensions | A level change can still show a loading screen. Both ends need safe arrival handling. |
| See, build, fight and flow across a continuous opening without changing levels | A custom stacked world preset. Start with One Dimension for a conventional generator or Dimension Stacking with Better Cubic Chunks for streaming | The lower terrain belongs to the host level. Reproduce dimension-specific behavior explicitly. |
| See through the opening **and** enter the original separate level | A cross-level portal renderer and traversal system | None of the four supplied stackers provides this combination. It needs remote chunk visibility, interaction and entity synchronization. |

This review covers Alterna `a8493a4` and the [earlier audit](port-and-worldgen-audit.md). The [properties](../gradle.properties) declare Minecraft 26.1.1 and NeoForge 26.1.2.87. The [build](../build.gradle) uses Java 25 and the test runtime reports Minecraft 26.1.2. The integration recommendations assume a 1.21.1 / Java 21 terrain port. The timings are for Alterna alone on the current runtime. None measures a third-party engine.

I inspected all three supplied source trees and decompiled all five JARs in `sources/` with Vineflower 1.11.2. I checked the loader metadata, presets, mixins, generation and travel paths, using local mappings to interpret Fabric names. The supplied Dimension Stacking 1.2.0 and Better Cubic Chunks 0.1.10 are Fabric builds. I also decompiled the published [NeoForge Dimension Stacking 1.2.1](https://www.curseforge.com/minecraft/mc-mods/dimension-stacking/files/10609061) and [NeoForge Better Cubic Chunks 0.1.10](https://www.curseforge.com/minecraft/mc-mods/better-cubic-chunks/files/10609056). The former requires the latter at version 0.1.10 or later on both sides. Their windowing and portal constraints below also apply on NeoForge. The Chunks3 source discrepancy is detailed [below](#specific-integration-risks-and-reusable-ideas).

## Where an entrance actually fits

[GiantCrackParams](../src/main/java/com/huwng/alterna/worldgen/GiantCrackParams.java) (G below) starts the main segment at Y 128. Lines 573–579, 1579–1585 and 3542–3565 give a nominal bottom of −691 and three extra iterations through −694. The interior has seven bedrock layers through −688. Above those are 5–10 obsidian, 15–20 lava, 2–5 magma and two more obsidian layers. The cap therefore ends at **−664 to −651**. Trench stone, sand and water occupy the basin up to −350. The outer wall is also sealed below the cap. A global Y trigger can fire in the wrong place, and removing the bottom bedrock alone leaves lava and rock in the way.

I decoded the saved 5×5 core from the first short-world control described below. At seed 0, block X/Z (2920, −104), the bottom was air from −704 to −695, bedrock from −694 to −688, obsidian from −687 to −682, lava from −681 to −666, magma from −665 to −664, and obsidian from −663 to −662. **The map marker sits over 181 blocks of trench stone** from −661 to −481. The first water in that column is at −480.

Only **220 of 6,400** sampled columns had water directly above the cap at −661. One 5×5 patch centered at **(2904, −661, −137)** had water all the way up through −434. A grid search from water at −350 with air above found a route to all 220 bottom cells, allowing horizontal steps and descent through two-high water cells. This checks block connectivity only. It says nothing about oxygen, collision with entities or survival balance. These coordinates are a regression fixture, never a universal destination.

### Proposed passage and transfer

1. **Plan one site per main segment.** Use a stable key containing the world, cell and generation version. Sample a bounded set of candidates around the deep layer center using G's actual path drift, expansion, ravine and floor calculation. Prefer a reachable patch just above `bottomFillObsidian2EndY`. Reserve the footprint before decoration, away from the shell and structures. If no ravine reaches the cap, plan a lined approach from the seabed. Use independent randomness so the rest of the rift keeps its layout.
2. **Choose the depth deliberately.** A threshold on the cap is the least invasive. For a literal bottom exit, replace only a narrow, preplanned cylinder through the stack, with a continuous impermeable sleeve and a bottom stop inside the floor at about −690. Keep an airlock or water barrier between the shaft and the transfer chamber. Make the room safe even when the destination is missing or slow. Leave the rest of the basin, lava and bedrock intact. Reserve a way back up and decide whether to require a catalyst for first use.
3. **Target the real level.** The supplied Undergarden 0.9.7 sources under `sources/undergarden-1.21` define a custom `undergarden:noise` generator, Y −64…127, sea level 32, no skylight, fixed time, and a bedrock roof over depthrock. See `UGDimensions.bootstrapType/bootstrapNoise` and `UGNoiseBasedChunkGenerator.createFluidPicker`. A fixed Y 127 exit is unsafe. Select a dry, supported chamber beneath the roof with a route into open terrain. Check the full entity bounds, fluids, hazards, world border and protection. Never carve into arbitrary existing builds.
4. **Pair anchors explicitly.** `UndergardenPortalBlock.getPortalDestination` uses the dimension scale ratio, normally X/Z ÷4 going down and ×4 returning. Use that ratio for the initial search, floor negative block coordinates, then persist both exact endpoints, including dimension IDs. The sample entrance projects near (726, −35). A 1:1 mapping would create a travel shortcut when mixed with normal portals. `UndergardenPortalForcer` searches existing portal POIs or builds frames, scans down only to Y 0 when creating one, and has a forced placement fallback. It cannot guarantee a return to a particular submerged rift.
5. **Transfer on the server.** Trigger from a marked passage and a directional crossing, including fast movement. Prefetch a bounded destination area as a player approaches, share concurrent requests and release tickets after arrival or timeout. Never synchronously generate the other dimension from a feature worker. Revalidate both ends before committing a 1.21.1 `DimensionTransition`. Preserve facing, control speed and fall distance, and require leaving the trigger before reversing. Start with unmounted players. Define passenger, item and mob behavior separately. Cancel safely on logout, a blocked exit or a missing level.
6. **Keep the world-specific state separate.** Clear pending vine endpoints, resync cables on dimension change and test gravity, cameras, respawn and reconnect. [VoidFallHandler](../src/main/java/com/huwng/alterna/event/VoidFallHandler.java) is disabled, accumulates 1,000 downward blocks below −64 and would heal and cancel all damage there. [AlternaTeleporter](../src/main/java/com/huwng/alterna/event/AlternaTeleporter.java) targets the Abyss at a fixed point. Its fade idea is useful, but the Undergarden also registers its own incoming and outgoing screens. Preloading cannot guarantee an invisible transition.

## Comparing the four stackers

| Design to adapt | Leads into the existing Undergarden save? | Feasibility for Alterna |
|---|---|---|
| Stackable Planar Dimensions | Yes, with a configured destination | High for local travel. Needs a rift-specific trigger, safe exits and an explicit return path. |
| One Dimension | No. It folds the stem into the host. | Moderate for a continuous terrain prototype. The largest gaps are child generation passes and gameplay rules. |
| Stratum | No. Walking crosses a layer boundary inside the host. | Moderate as a generator design. Needs a deep span, a host-level carve and multiplayer fixes. |
| Dimension Stacking + Better Cubic Chunks | No. The band and the separate level can both exist. | Plausible for a new streamed preset. Highest integration cost because every rift phase must work in vertical windows. |

### Stackable Planar Dimensions 1.9 • closest travel model

The NeoForge JAR's `CreateArraysProcedure` parses the dimension order and bounds. `LayersProcedure` runs after player ticks, gathers and sorts nearby entities, compares their dimension and Y with thresholds, and issues cross-level teleport commands using the triggering player's X/Z. It has delay, cooldown, protection, optional clearing and platform logic. It retains separate levels. It neither generates a passage nor renders the destination through it.

`UltiConfigProcedure` defaults to an Overworld lower bound of −65 with a threshold of 6. That makes Y ≤ −59 eligible on the way down, hundreds of blocks too soon. The separate `/spd.height` helper scans at most 1,000 steps each way. It cannot reliably discover Alterna's existing limits. Even a corrected global plane would catch unrelated locations or the whole Undergarden ceiling.

This is the smallest conceptual change. Implement the gate in Alterna with typed level keys, local triggers and safe paired exits. Avoid the per-player entity scan, command strings and destructive arrival behavior. The JAR metadata says All Rights Reserved.

### One Dimension 3.1.0 • most practical conventional fork

This NeoForge build declares MIT and requires CodXLib ≥1.3.6. `ConfiguredStacking` resolves generators from level stems. `BandLayout` anchors the ordinary Overworld noise range and places other bands with gaps. `StackedChunkGenerator.fillShiftedBand` runs a noise child in a native-height temporary protochunk, then copies non-air blocks into the host. `StackedBiomeSource` routes biome queries and `ChunkGeneratorDecorationMixin` runs additional decoration passes. The Undergarden generator subclasses `NoiseBasedChunkGenerator`, so it fits the noise path.

The limits are significant. `WorldDimensionsMixin` removes stacked stems from the independent level registry. `buildSurface`, `applyCarvers` and original mob spawning call the Overworld generator. Barrier replacement targets the Nether. Copying density output does not reproduce the Undergarden's surface rules, carvers or dimension checks. Add local-coordinate child passes and verify that Alterna runs once across the gap. A child copy also adds work in ordinary columns far from rifts.

### Stratum 1.0.0 • useful model for translated generation

The supplied NeoForge source in `sources/stratum-main` uses a list of level stems. `LayerStack.fromLevelStems` stacks **generator depths** contiguously, so an ordinary 384-block Overworld immediately puts the Undergarden at −256…−65. Enlarging the dimension type alone does not reserve the rift. `LayeredWorldGenLevel.getMinBuildHeight` reports the child's native minimum. With −64, G's four-block margin stops the main carve after −60. Give the rift a separate 640-block span and run its carve in host coordinates across the Overworld boundary.

`LayeredChunkAccess` exposes slices of the host sections. `StratumChunkGenerator` delegates biomes, noise, surface, carving and decoration. This is a better starting model for child passes than copying blocks. Review the shared `HashMap` of views, nested future joins, caught decoration exceptions, unshifted tick access and host sea level. `LevelMixin` resolves client state through a local server, which a remote client lacks. The supplied properties declare All Rights Reserved.

### Dimension Stacking • best candidate for a streamed continuous world

`StackProvider` requires a cubic host, looks up real level stems, sets up child random and structure state, and records the bands for the save through `WorldRecord`. Better Cubic Chunks (BCC) applies those generators through `BandChunkView` in the relevant windows. `StackRules` and `BandTracker` add selected rules and client state. The original level and the host's generated copy can diverge. `StackPortals.portalBand` specifically selects a Nether dimension type. It does not redirect the Undergarden's portal. `StackBedrock` replaces bedrock with rock across a band when disabled, without creating a local opening.

For a new test preset, remove or move the default Nether band at offset −640, which would intersect the basin. In `dimensionstacking.json`, under `stacks["minecraft:overworld"]`, request `dimension = undergarden:undergarden`, `y = -832`, `height = full`, `enabled = true`, `bedrock = true` and `portals = false`. Check the resolved bounds after fitting and rock spacing in the world's own saved file. Cut just the paired passage. Prefer a separate adapter and compatible published dependencies. The supplied BCC and Dimension Stacking license notices explicitly require permission for modification and redistribution.

### Geometry and behavior shared by the continuous options

| Inclusive host Y | Blocks | Sections | Purpose |
|---|---:|---:|---|
| −64…319 | 384 | 24 | Ordinary Overworld terrain and rift mouth |
| −704…−65 | 640 | 40 | Deep rift and room under the existing floor |
| −896…−705 | 192 | 12 | Undergarden local −64…127 shifted by −832 |

A compact conventional host could use **76 sections** (1,216 blocks). One Dimension's default starts at −320, so use a custom extent or its much larger Tall preset (−1024…2031, 191 sections). For this two-band layout its Overworld gap below is 640. Build a protected neck across the ten positions −695…−704 and open only the matching roof area. Seal the rest of the interface. In a cubic world, reserve the same coordinates and account for any background rock, caves or fluids its generator puts there.

The real test is behavior. The Undergarden's `Dreadrock`, `Stoneborn` and `UndergardenClientEvents` check the level key directly. The entry advancement uses `minecraft:changed_dimension`. `SmogVentFeature`, `DepthsHoleFeature` and `GlitterkelpFeature` use native Y constants. Alterna's [VoidVisionHandler](../src/main/java/com/huwng/alterna/client/VoidVisionHandler.java) applies below −55 throughout the Overworld. A stacked version needs local generation coordinates, band-aware gameplay, fog, lighting, spawn and advancement tests, plus a decision on where normal catalyst portals lead. Changing a biome or dimension type alone cannot satisfy those checks.

## What the vertical engines change

A vanilla section stores 16³ blocks. A change to **which sections Alterna visits** can save computation today. A change to **which sections Minecraft must generate, save, light and send** needs a different engine.

| Approach | Work unit and scheduling | Implication for Alterna |
|---|---|---|
| Current Alterna | Vanilla X/Z chunk with 254 section slots from −2032 through 2031. Normal density generation still follows its noise settings. A full biome fill visits 16,256 quart cells. | The three features run during column decoration. The main carve spans 53 section indices (−44…8), with 823 Y iterations, up to 210,688 positions per candidate before branches. Empty vertical space still has a global cost. |
| Short conventional preset | 64 sections from −704 through 319, 4,096 quart cells per full fill. Vanilla height alone would use 24 and 1,536. | Cuts about 75% of the current section count. All 823 main layers still fit, so this alone does little to shrink the expensive inner loop. Keep the existing preset for existing saves. |
| Better Cubic Chunks 0.1.10 | Cubic dimensions use sparse section placeholders, per-column bitsets and per-cube statuses. A 3D viewer tracker requests nearby cubes. Contiguous windows share setup, with neighbor dependencies for terrain, decoration and lighting. | Closest to delegated vanilla generation. The shaft can expose deep cubes early. Falling through an open rift needs lookahead and a way to avoid false buried-terrain assumptions. |
| Chunks3 0.1.0-beta.16 | A small vanilla carrier and separate cube storage. A generator supplies a deterministic 16³ section, surface and distant terrain queries. Workers deduplicate pending requests and can park a cube waiting on data. | Clearest API for a custom rift generator. The stock generator has its own terrain and decoration pipeline. Port the rift explicitly and keep its distant view consistent with the real hole. |
| Basal 1.0.1 beta | Keeps a 24-section central window. Outside it, sparse storage groups four sections into 16×64×16 tiles with separate region files, scratch generation and staged delivery. | Strong model for batching, especially near the −64 seam. Its virtual deep rock, seams and selected deep feature passes conflict with an open, water-filled rift made by a single column callback. |

### Specific integration risks and reusable ideas

**BCC.** `ChunkAccessMixin`, `CubicColumnState`, `CubicServerLevel.batchRun`, `CubeGenerator`, `CubeGenRegion` and `CubeStorage` show the split between column bookkeeping and cube ownership. Status progresses through empty, noise, terrain, decorated, lit and full. By default `CubeGenerator.prepareDecorated` expands a requested range by one section below and three above. `CubeGenRegion.ensureCanWrite` rejects writes outside that window. `ConfiguredFeatureMixin` can re-anchor an unplaced origin to a surface and filter by the owning window.

The [three rift placements](../src/main/resources/data/alterna/worldgen/placed_feature) have empty placement lists and their features use only X/Z from the origin. A surface callback cannot reliably populate the entire shaft. Give every intersecting window an explicit placement and clip the work, including overhanging decorations. `GenerationStacks.resolve` selects the first nonempty provider, so registering a second provider after Dimension Stacking will not combine their bands. Integrate the rift into the chosen generator's window passes.

Try `positionPacking = VANILLA` on both sides at world creation. G:911 and 2875 seed layer jitter from `BlockPos.asLong()`, so changing packing may change rift geometry even with the same seed. BCC fixes packing per save. Use `depthBelowSurface = -1` as a diagnostic control for missing deep cubes. Then tune `verticalGenerationLookahead` for fast descents and `generationBatchHeight` for setup cost, watching for stalls at the waterline.

**Chunks3.** The supplied `mc-mods-claude-chunks3-src-1.21.1` folder has 6,318 Java files, all in Mojang, Minecraft or NeoForge packages. Its `ChunkAccess` constructor and `fillBiomesFromNoise` illustrate the conventional path. I used the [upstream 1.21.1 module at 0290373](https://github.com/pirut/mc-mods/tree/02903734a26d9b8093df006d17d51ec951896c77/mods/chunks3) for the actual engine, separately from that snapshot. [CubeGenerator](https://github.com/pirut/mc-mods/blob/02903734a26d9b8093df006d17d51ec951896c77/mods/chunks3/common/src/main/java/io/github/pirut/chunks3/gen/CubeGenerator.java) defines generation, extra ticks and post-processing. [SurfaceGenerator](https://github.com/pirut/mc-mods/blob/02903734a26d9b8093df006d17d51ec951896c77/mods/chunks3/common/src/main/java/io/github/pirut/chunks3/gen/SurfaceGenerator.java) shares an 18×18 bordered grid and lazy cave data across cubes. Its sky shortcut checks vegetation and structures. [ServerCubeWorld](https://github.com/pirut/mc-mods/blob/02903734a26d9b8093df006d17d51ec951896c77/mods/chunks3/common/src/main/java/io/github/pirut/chunks3/ServerCubeWorld.java) handles requests, leases and storage. This is worth testing for a separate, purpose-built rift world. Converting the whole Overworld just to save time on a bounded feature adds a custom save format, generator and client dependency.

For a [Chunks3 adapter](https://github.com/pirut/mc-mods/blob/02903734a26d9b8093df006d17d51ec951896c77/mods/chunks3/README.md), register the generator on both sides with a 16-block empty carrier. Use `prepareAround` to queue rift plans ahead of a falling player, `CubePending` for missing plans and `CubeExtras` for ticks and post-processing. Make `surfaceY`, `lowestGround` and `farColumn` account for the opening. The generator must reproduce unedited cubes on demand, so mutable cross-chunk anchors would be a correctness problem even without a race. The module declares LGPL-3.0-only.

**Basal.** `BasalHeightOverride` changes the Overworld type and noise extent. `BasalBandGen` clamps ordinary generation and can present shared deepslate or air for missing sections. `TileKey`, `BasalTiles` and `CubeTracker` implement tile storage and demand. `BasalBandGenerator` and `BasalDeepFeatures` split work into terrain and selected decoration, while `BasalF1` coordinates neighbor writes. The 640-block extension would span ten deep tiles. In `BasalBandFrame`, the tile at −704…−641 has offset −656. The sample entrance at −661 becomes local Y −5. Convert back to global Y and use the original world seed for rift planning or the underwater checks and segment geometry will disagree across tiles. Require proof that a deep tile can be generated first, survive a save and reload, and match the top-down result. Treat this build as a design reference unless a supported integration is available. Its metadata says All Rights Reserved.

## Faster rifts without changing the chunk engine

The [earlier measurements](port-and-worldgen-audit.md#results-on-fresh-worlds) distinguish ordinary exploration, the empty outer area and the dense core. Its 25-chunk core went from 16.311 s to 10.613 s with bounds and skipped work at the same height, to 11.401 s with height alone, and to 7.884 s with both. Outer time went from 6.450 s to 2.229 s with the same-height changes. Those prototypes are absent from this checkout. Carry the bounds work forward before replacing storage.

1. **Split lookup from construction.** Reproduce the chance roll and two offsets at G:422–431 for maps and detectors. Cache empty cells explicitly. Coordinate concurrent construction per key, bound memory and keep cached geometry immutable. Preserve RNG order, especially through G:590–599. The 1,089-cell map search should never construct trees.
2. **Plan by section, execute in the original order.** Cache layer centers, axes, expansion, blend and conservative projected bounds. Intersect the chunk with each 16-layer group and then its individual layers. Keep the floor, rim, 70-block flare and 24-block wall allowance. Give foliage, houses and structures their own larger bounds. Clip a descending segment to the requested range before entering the loop. The current G:1583 `break` would skip a lower window entirely when the first layer is above it. Apply the four-block safety margin only at real world limits.
3. **Reuse column data.** Cache X/Z samples and ravine membership in 256 slots per intersecting chunk and segment. Keep drifting centers, the island blend, wall roughness and all genuine 3D terms Y-dependent. Test pillars and arches only within their possible heights. Keep ordinary worldgen writes so heightmaps, lighting, post-processing and fluids stay consistent.
4. **Schedule decorations by footprint.** Index regular and giant ledges, bridges, trees and vine starts by section and horizontal extent. G:1094 and 1424–1486 put the costly hanging-vine sweep in `GobletTreeFeature`. Keep the carve ahead of both late features, preserve tie order and check support after carving. Limit [LichenSavanna.paintBiome](../src/main/java/com/huwng/alterna/worldgen/LichenSavanna.java#L406) to intersecting sections and retain unaffected quart cells.
5. **Fix generation order before parallelism.** Replace mutable Kapok and Canopra anchor lists on cached segments with deterministic plans. Slice structures by owning chunk and section. Have [RootshroomTreeFeature](../src/main/java/com/huwng/alterna/worldgen/RootshroomTreeFeature.java#L241) emit endpoint proposals, then validate, deduplicate, persist and batch-sync on the server thread. Never defer live carving until after players can build. Grouping four sections can amortize setup, but only a streaming engine can postpone making the remaining terrain safely.

## Follow-up experiment on six fresh worlds

I reused the [earlier headless harness](port-and-worldgen-audit.md#repository-health-and-verification) in disposable copies. **A** was the earlier combined prototype with Y −704…319, bounds checks, skipped work and cheap lookup. **B** added the following changes to A in one experiment.

* Lazily cache X/Z noise samples and ravine membership, width and depth in a 256-entry array local to a segment and chunk. Reuse membership for arches and pillars.
* Reject a whole layer when the chunk center projects outside the existing transverse bound plus 11 blocks. This covers the farthest block center, 7.5√2 blocks away. Skip vine layers with no possible overlap in height and length with either kind of ledge.
* Skip tunnel noise where the floor fill already forbids wall caves. Still choose the wall rock. After testing the interior, write water directly from −412 through −350, saving 63 layers of seabed tests.

The last shortcut follows from G:1714–1784 and 3037–3125. The plateau reaches at most −480 + 10 + 3.5 + 8.5 = −458. The seabed reaches at most −651 + 18 + 14 + 8 + 3 = −608. Blending cannot raise the higher surface. Pillars add at most 45 blocks and arches 18.6, so the highest solid here is at most −413. This bound applies only to the current constants and this stage. The enclosing wall and subsequent decorations still matter.

Each run used a fresh seed-0 GameTest world with normal noise terrain, normal structure starts disabled, Java 25, six visible processors and a 3,700 MiB heap limit. After warming at chunk (16, 10), the server requested 5×5 FULL chunks per center, including generation dependencies. Times are **seconds per batch** in run order. The last column is the median of 49 core carve calls, in milliseconds.

| Run | Far (40, 10) | Far (64, 10) | Outer (158, −31) | Core (182, −7) | Carve (ms) |
|---|---:|---:|---:|---:|---:|
| A1 | 1.943 | 2.038 | 1.875 | 14.481 | 159.079 |
| B1 | 2.793 | 2.682 | 3.008 | 14.432 | 149.321 |
| B2 | 3.191 | 2.550 | 2.647 | 10.322 | 102.628 |
| A2 | 2.060 | 2.139 | 2.123 | 11.909 | 146.160 |
| A3 | 2.382 | 2.821 | 3.305 | 18.149 | 204.978 |
| B3 | 3.011 | 3.295 | 2.320 | 13.696 | 142.940 |

**Core batch medians were 14.481 s and 13.696 s**, a 5.4% reduction. The ranges overlap and the far controls varied considerably. Compare A and B within this series. The earlier 7.884 s observation came from a different session. Across 147 core calls per variant, median carve time fell from 163.845 to 129.484 ms and p95 from 306.511 to 243.569 ms. Calls can overlap across workers. The combined changes merit separate trials. The data cannot establish an end-to-end speedup for any single change.

In the combined outer and core Java Flight Recorder profiles, `GiantCrackFeature.place` appeared in 2,436/5,825 execution samples for A (41.8%) and 1,947/5,455 for B (35.7%). `placeVines` fell from 4.1% to 2.8%. `WorldGenRegion.setBlock` still appeared in 13.4% of B. These are inclusive stack counts and overlap.

**All six core saves agreed at every one of the 2,265,600 block positions below −350.** Across the full 6,553,600 positions, the nine A/B comparisons differed at 344–987 positions. Repeat runs of A differed at 112–726 and repeats of B at 51–675. Differences included foliage and glow lichen. The comparison used saved block names and properties. It cannot establish full parity, identify the cause of each difference or assess biomes, entities, block entity data or scheduled ticks.

## Decision and validation

The floor transfer defers Undergarden generation until someone approaches the exit. It leaves the cost of the descent itself intact. If the 64-section preset is still too expensive and a second transition is acceptable, keep a 24-section Overworld and move the shaft to its own level with an entrance at the mouth. This trades the uninterrupted descent for cheaper normal exploration.

For continuous terrain, test **one** vertical engine at a time in a new save. Start with the short conventional preset as a control. Compare time to see the mouth, a fast descent, first arrival and return, p95 server tick time, peak memory, bytes sent and disk growth over the same route. A fast first view can simply postpone the stall until the player falls. Require the same reachable floor and intact shell when generated bottom-first, top-first, across chunk edges and after reload. Test several seeds with structures enabled, two simultaneous travelers, negative coordinates, a blocked exit and a server restart. Verify ordinary catalyst travel reaches the intended world and that a failed transfer always leaves a safe route back.
