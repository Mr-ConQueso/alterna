# Rift generation and the 64-section Overworld

**The median time for a fresh 5×5 rift core fell from 10.561 s to 5.287 s.** Keeping the original height while changing just the generation code brought it to 5.935 s. Most of the core improvement therefore also applies to newly generated chunks in older Alterna saves. The shorter world produced its largest additional benefit away from the core.

These results follow the [port and worldgen audit](port-and-worldgen-audit.md) and [vertical generation comparison](rift-undergarden-and-vertical-generation.md). They use fresh measurements of both revisions with the same harness. The earlier prototypes and their timings are excluded.

## Save compatibility

The [six built-in presets](../src/main/resources/data/minecraft/worldgen/world_preset) select [`alterna:compact_overworld`](../src/main/resources/data/alterna/dimension_type/compact_overworld.json) for new Overworlds. The level key stays `minecraft:overworld`. The generator, Nether and End entries remain as supplied by the resolved Minecraft version. A higher-priority datapack or a custom preset can choose its own type. Packs that test the dimension **type** by name may need an update.

| Overworld type stored in the save | Minimum Y | Maximum Y, inclusive | Sections |
|---|---:|---:|---:|
| `minecraft:overworld` in an existing Alterna world | −2032 | 2031 | 254 |
| `alterna:compact_overworld` in a new world | −704 | 319 | 64 |

The [legacy definition](../src/main/resources/data/minecraft/dimension_type/overworld.json) is unchanged. No chunk migration or trimming runs. A main rift starts at 128 and uses 820 layers plus three floor layers, so its lowest write is −694. That leaves ten blocks below the floor, including the four-block safety margin. The top building limit for new worlds is 319. Back up existing worlds before updating. Keep Alterna installed to supply the new type. The disabled void fall handler remains disabled. Its old 1,000-block fall trigger would be unreachable inside this build range.

I decoded the actual `world_gen_settings.dat` files from a baseline world and a new compact world through the optimized runtime's `WorldGenSettings.CODEC` and registries. Both resolved to the keys and heights above. A separate legacy-height run exercised fresh terrain at 254 sections. This checks persisted generator settings and generation. It does not cover reopening an established player world with builds, custom packs or other height mods.

## What changed

- [GiantCrackParams](../src/main/java/com/huwng/alterna/worldgen/GiantCrackParams.java) rolls just the spawn decision and two offsets for map and detector lookups. A bounded cache coordinates geometry construction and stores empty cells by full world seed and cell coordinates.
- Segments precompute their layers and bounds grouped on 16-block section boundaries. The hot loop clips the descending Y range, skips unreachable chunks, layers and blocks, and avoids fully faded noise. A [height index](../src/main/java/com/huwng/alterna/worldgen/RiftDecorationIndex.java) preserves ledge and bridge order and filters hanging vine starts. Carving still uses ordinary worldgen writes and completes before late features.
- [RiftSeabed](../src/main/java/com/huwng/alterna/worldgen/RiftSeabed.java) reuses X/Z samples in up to 256 slots per intersecting chunk and segment. Island drift, radial blending and 3D roughness still vary by height. The generator skips impossible solid, pillar, arch and wall-cave tests, checks rim fluids in one pass with water priority, and paints only [intersecting biome sections](../src/main/java/com/huwng/alterna/worldgen/LichenSavanna.java).
- Temporary Kapok anchors belong to their generating chunk. The unused Canopra anchor collection is gone. [GeneratedVines](../src/main/java/com/huwng/alterna/worldgen/GeneratedVines.java) stores pending endpoints on the source chunk. The server validates both supports when available, deduplicates unordered pairs and sends at most one generated-vine update per changed level per tick. Unsupported or duplicate generated connections can therefore differ from the old behavior. This change keeps live saved data and network work off generation workers.

## Full mod on Minecraft 26.1.2

The project declares Minecraft 26.1.1 in its properties. The actual runtime reported **Minecraft 26.1.2, NeoForge 26.1.2.87**, Java 25.0.1. Each trial used a fresh JVM and save on Linux, i7-11800H, 32 GB RAM, six JVM-visible processors, a 3,700 MiB maximum game heap, and the project's runtime dependencies. The GameTest server used the normal noise preset in place of its flat preset, seed 0, with vanilla structure generation disabled.

The [harness](../tools/rift-bench/RiftBenchmark.java) requested 25 chunks through `FULL` in increasing chunk X then Z. It warmed up at (16, 10), measured distant areas at (40, 10) and (64, 10), the outer area at (158, −31), and the core at (182, −7). The timer includes dependent chunk work. It excludes process startup, snapshots, GameTests and shutdown. Distant time is the mean of the two distant batches in each trial. The search covers 1,089 cells from block (0, 0, 0), excluding map rendering. Every trial returned **(2920, 128, −104)**.

| Median of three fresh trials | Distant 5×5 | Outer 5×5 | Core 5×5 | Search |
|---|---:|---:|---:|---:|
| Baseline `ac3f14f`, 254 sections | 1.902 s | 4.555 s | 10.561 s | 1,788.470 ms |
| Optimized `ec829f0`, 254 sections | 1.861 s | 1.903 s | 5.935 s | 0.313 ms |
| Optimized `ec829f0`, 64 sections | 1.446 s | 1.344 s | 5.287 s | 0.287 ms |
| Time saved at 64 sections vs baseline | 23.9% | 70.5% | 49.9% | >99.9% |

At the original height, the code changes alone saved 58.2% on the outer batch and 43.8% in the core. Switching the optimized generator from 254 to 64 sections saved another 22.3% on distant terrain, 29.4% on the outer batch and 10.9% in the core. A 74.8% reduction in section count does not imply the same reduction in elapsed time or memory.

| Trial | Distant A (s) | Distant B (s) | Outer (s) | Core (s) | Search (ms) |
|---|---:|---:|---:|---:|---:|
| Baseline 1 | 1.986 | 1.935 | 4.630 | 10.623 | 1788.470 |
| Baseline 2 | 1.875 | 1.928 | 4.555 | 10.561 | 1809.704 |
| Baseline 3 | 1.913 | 1.828 | 4.519 | 10.534 | 1755.235 |
| Legacy 1 | 1.899 | 1.874 | 1.897 | 6.037 | 0.294 |
| Legacy 2 | 1.891 | 1.815 | 1.903 | 5.852 | 0.313 |
| Legacy 3 | 1.896 | 1.826 | 1.911 | 5.935 | 0.342 |
| Compact 1 | 1.456 | 1.378 | 1.344 | 5.181 | 0.273 |
| Compact 2 | 1.461 | 1.432 | 1.306 | 5.287 | 0.287 |
| Compact 3 | 1.448 | 1.494 | 1.453 | 5.288 | 0.300 |

One earlier compact run overlapped a stalled test server and was excluded and replaced. The table uses separate, non-overlapping measured runs. Instrumentation recorded 49 calls per feature in the core batch including dependencies. The median of each trial's median `GiantCrackFeature` call was 131.69 ms before, 61.60 ms at legacy height and 56.47 ms at compact height. The late `GobletTreeFeature` pass went from 33.75 ms to 8.15 ms at compact height. Calls on different workers overlap, so their times cannot be summed into wall time.

## Terrain checks

I compared live block states **including properties** and biome keys at every quart cell after generation, reconciling palettes between processes. Each 5×5 area contributes 6,553,600 block states and 102,400 biome cells in the shared Y range −704 through 319. These snapshots exclude entities, block entity contents, scheduled ticks, lighting and vine connection records.

**Single background worker.** Baseline and compact worlds matched at all **26,214,400 block positions and 409,600 biome cells** in the core, outer area, Lichen Savanna (176, −1) and Rootshroom Forest (193, −13). Lichen Savanna occupied 5,451 quart cells in each corresponding sample. The optimized legacy-height run also matched the baseline core and outer area exactly. These were separate parity trials, excluded from timing statistics.

**Normal background pool.** The nine timed worlds agreed on every sampled biome and every block below Y −350, including 2,265,600 deep positions per core. They differed higher up. Each cell below gives the range of counts of differing block states per pair, comparing all pairs of distinct runs in that group.

| Runs compared | Pairs | Core | Core below −64 | Outer |
|---|---:|---:|---:|---:|
| Baseline repeats | 3 | 281–918 | 0–527 | 0–60 |
| Optimized legacy repeats | 3 | 120–198 | 31–57 | 0–4 |
| Optimized compact repeats | 3 | 158–207 | 35–48 | 63–212 |
| Baseline vs optimized legacy | 9 | 47–991 | 9–536 | 1–63 |
| Baseline vs optimized compact | 9 | 47–924 | 0–536 | 0–212 |
| Optimized legacy vs compact | 9 | 50–271 | 9–75 | 2–155 |

Differences include mangrove leaves, hanging moss, glow lichen and vanilla stone variants. The baseline varies on repeat and the single-worker samples agree. This is consistent with order-sensitive decoration. It does not establish a cause for each difference or guarantee identical terrain across every seed. The outer compact repeat spread exceeded the baseline spread. Some structures and foliage still reach into neighboring chunks, so concurrent placement order remains a risk.

## Better Cubic Chunks on Minecraft 1.21.1

The comparison uses [Better Cubic Chunks 0.1.10 for NeoForge](https://www.curseforge.com/minecraft/mc-mods/better-cubic-chunks/files/10609056), the implementation from the vertical generation audit. Its Minecraft target differs from the full mod. The [isolated harness](../tools/rift-bench/cubic) therefore runs a matched pair on **Minecraft 1.21.1, NeoForge 21.1.268 and Java 21.0.9**. The JAR is present only at compile time for the conventional control. For cubic runs it is also on the runtime classpath and the Overworld type is tagged as cubic.

[The adapter](../tools/rift-bench/cubic/kernel.py) compiles the optimized carving source from this checkout into both trials. Each engine calculates the cell, branches, drifting layers, wall rock and caves, containment, water, seabed, ledges and bridges during generation. Both retain geometry construction for RNG order. The adapter substitutes vanilla materials for unavailable blocks, simplifies ledges and bridges to solid stone, and omits the late Alterna decoration passes, entities and custom biome painting. It only carves the 25 selected core columns. Those differences and vanilla version changes rule out a direct speed ratio with the full mod table.

Both engines used the same seed, noise settings, 64-section Overworld, heap and processor limit. Both had five generation workers. Cubic settings used vanilla position packing and `depthBelowSurface = -1`. Each fresh process warmed up at (16, 10), timed the ordinary control at (40, 10), then the rift at (182, −7). No timing includes the later snapshot or GameTest structure.

- Conventional requests fetch 25 complete columns in the same X/Z order as the main benchmark. One feature call per column can reuse seabed data across its full height.
- [Cubic requests](../tools/rift-bench/cubic/CubicTrial.java) create a temporary viewer and pump the actual server, cube and lighting queues until all 1,600 requested cubes report `FULL`. A placement modifier supplies a start for each active section and clips its carve to that section. The 25 columns span 53 rift sections each, covering Y −694…128. The harness requires all 1,325 section visits and rejects duplicates.
- The staged variant first requests the 425 cubes around Y 64, sections −4…12 (Y −64…207), and keeps them loaded while requesting the full volume. The total includes this first window. A conventional column has already reached its full depth when the mouth becomes available.

| Engine and request | Ordinary 5×5 median | Mouth median | Full core median | Three full core times (s) |
|---|---:|---:|---:|---|
| Conventional 64-section columns | 1.693 s | 3.815 s | 3.815 s | 3.815, 3.743, 3.911 |
| Better Cubic Chunks, full depth | 1.457 s | Unmeasured | 4.516 s | 4.396, 4.625, 4.516 |
| Better Cubic Chunks, mouth first | 1.522 s | 2.057 s | 4.670 s | 4.614, 4.860, 4.670 |

The staged mouth took 2.057, 2.118 and 2.044 s, **46.1% less time at the median** than completing the same 25 conventional columns. The median additional wait for the remaining depth was 2.625 s. For the entire core, the direct cubic request took 18.4% longer and the staged one took 22.4% longer than the conventional control. Cubic streaming has a measurable advantage if only the upper area is needed. The conventional generator was faster for an uninterrupted full-depth request in this experiment.

**Cubic parity.** All 36 pairs among the nine 1.21.1 runs agreed on the 102,400 biome cells and the 2,265,600 blocks below −350. Conventional vs direct cubic differed at 14,526–16,132 states across the full height, including 897–901 below −64. Conventional vs staged differed at 15,266–15,883 total and 875–898 below −64. Conventional repeats differed at 102–275 states, direct cubic repeats at 1,071–1,864. Tuff, deepslate, gravel and ore substitutions were common. These counts compare the two 1.21.1 engines. They do not imply that simplified 1.21.1 terrain matches fully decorated Alterna.

**Decision.** Keep conventional columns for this version. The cubic result supports a future experiment if time to first view matters more than completing the shaft. A production integration would need section-aware placement for every remaining decoration and cross-section support checks. These are server generation measurements. They include different scheduling and dependency costs between the two engines, and exclude client rendering, streaming to players, actual falling, multiplayer tick latency, peak memory and disk usage. Three runs on one seed provide a local comparison, with no claim about other machines or modpacks.

## Reproduce

Use the repository root, Bash, Python 3.12+ with NumPy, JDK 25 for Alterna and JDK 21 for the 1.21.1 comparison. Give each run a fresh destination outside the checkout. The harness writes only to disposable checkouts and Gradle caches. The scripts use the wrapper. Run the initial build to populate the local dependencies and the Minecraft resources used to reconstruct the older normal preset.

```bash
export JAVA_HOME=/path/to/jdk-25
bash ./gradlew --max-workers=1 test runData runGameTestServer build
work=$(mktemp -d)
bench=tools/rift-bench
for run in 1 2 3; do
  python3 "$bench/run.py" ac3f14f "$work/base$run"
  python3 "$bench/run.py" ec829f0 "$work/legacy$run" --legacy
  python3 "$bench/run.py" ec829f0 "$work/compact$run"
done
python3 "$bench/compare.py" "$work"/{base,legacy,compact}{1,2,3}
python3 "$bench/run.py" ec829f0 "$work/settings" --verify-saves "$work/base1" "$work/compact1"

python3 "$bench/run.py" ac3f14f "$work/baseline-one" --serial
python3 "$bench/run.py" ec829f0 "$work/legacy-one" --serial --legacy
python3 "$bench/run.py" ec829f0 "$work/compact-one" --serial
python3 "$bench/compare.py" --strict "$work"/{baseline,legacy,compact}-one
python3 "$bench/run.py" ac3f14f "$work/base-ledges" --serial --ledges
python3 "$bench/run.py" ec829f0 "$work/new-ledges" --serial --ledges
python3 "$bench/compare.py" --strict --ledges "$work"/{base,new}-ledges
```

[run.py](../tools/rift-bench/run.py) exports the requested revision with Git, instruments the three features and forces the noise preset in the disposable GameTest world. The [comparison script](../tools/rift-bench/compare.py) prints raw timing values in nanoseconds, feature medians in milliseconds and pairwise difference counts. `--serial` sets Minecraft's `max.bg.threads=1`. It does not force the entire JVM to a single thread.

The [1.21.1 harness](../tools/rift-bench/cubic/trial.py) reads optimized sources from the current checkout. Supply the unmodified [NeoForge Better Cubic Chunks 0.1.10 file](https://www.curseforge.com/minecraft/mc-mods/better-cubic-chunks/files/10609056). The tested JAR had SHA-256 `998eb5483c95927fe633572ce7611b569abb423ccc407caec20ac448e7dddcc2`. It is external to this repository. Add `--resolve` on a first run if Gradle has no cached 21.1.268 toolchain and dependencies. Keep the trials sequential.

```bash
export JAVA_HOME=/path/to/jdk-21
bcc=/path/to/better-cubic-chunks-neoforge.jar
for run in 1 2 3; do
  python3 "$bench/cubic/trial.py" "$bcc" "$work/columns$run"
  python3 "$bench/cubic/trial.py" "$bcc" "$work/cubes$run" --cubic
  python3 "$bench/cubic/trial.py" "$bcc" "$work/staged$run" --cubic --mouth-first
done
python3 "$bench/compare.py" --core-only "$work"/{columns,cubes,staged}{1,2,3}
```

The main build also runs five JUnit tests, including 10,000 independent origin checks, conservative bounds and decoration order checks, and 2,048 seabed columns covering the possible cap depths against the original calculation. The headless suite includes tests for the two dimension types and supported, deduplicated generated vines. Jade logged the same nonfatal shearable-block lookup error seen in the baseline during GameTest startup.
