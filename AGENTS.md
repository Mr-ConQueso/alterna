# AGENTS.md — Minecraft NeoForge 1.21.1 Mod Development

This file provides instructions, conventions, and workflows for AI coding agents (such as OpenAI Codex) working on this Minecraft **NeoForge 1.21.1** (Java 21) mod repository.

---

## 1. Environment & Tech Stack

- **Minecraft Version:** `1.21.1`
- **Mod Loader:** `NeoForge` (targeting `21.1.x`)
- **Java Version:** `Java 21` (required by Minecraft 1.21+; use modern Java 21 features like records, pattern matching, and `var` where appropriate)
- **Build System:** `Gradle` (Kotlin DSL `build.gradle.kts` or Groovy `build.gradle` with `ModDevGradle` / `NeoGradle`)
- **Mappings:** Official Mojang Mappings (Parchment parameter names if configured)

---

## 2. Core Build, Test & Run Commands

Always use the Gradle wrapper (`./gradlew` on Linux/macOS, `gradlew.bat` on Windows). Never assume a global `gradle` installation.

| Task | Command | Purpose |
| :--- | :--- | :--- |
| **Compile & Build** | `./gradlew build` | Compiles Java code, processes resources, and builds the mod JAR. |
| **Run DataGen** | `./gradlew runData` | Generates JSON assets, recipes, tags, loot tables, and blockstates. |
| **Run GameTests** | `./gradlew runGameTestServer` | Runs automated in-engine NeoForge GameTests headlessly and exits. |
| **Run Unit Tests** | `./gradlew test` | Runs standard JUnit 5 tests for pure Java logic. |
| **Run Client** | `./gradlew runClient` | Launches the Minecraft client with the mod loaded (for visual/manual checks). |
| **Run Server** | `./gradlew runServer` | Launches a dedicated server instance to verify client/server separation. |

---

## 3. NeoForge 1.21.1 Architecture & Coding Standards

Minecraft `1.21.1` introduced major breaking changes from 1.20.x. **Strictly adhere to 1.21.1 APIs:**

1. **Data Components (CRITICAL):**
   - `ItemStack` NBT (`getTag()`, `getOrCreateTag()`) **no longer exists** in 1.21.1.
   - Use `DataComponentType<T>` registered via `DeferredRegister.createDataComponents(...)` with `Codec` and `StreamCodec`.
2. **Networking:**
   - Use `CustomPacketPayload` and register payloads via `RegisterPayloadHandlersEvent` using `StreamCodec`. Do not use legacy `SimpleChannel`.
3. **Registries & DeferredRegister:**
   - Use `DeferredRegister.create(...)`, `DeferredRegister.createItems(...)`, and `DeferredRegister.createBlocks(...)`.
   - Use `DeferredHolder` / `DeferredItem` / `DeferredBlock` instead of `RegistryObject`.
4. **Codecs & Serialization:**
   - Prefer `MapCodec` / `RecordCodecBuilder` for worldgen, data components, recipes, and config serialization.
   - Block entities use `saveAdditional(CompoundTag, HolderLookup.Provider)` and `loadAdditional(CompoundTag, HolderLookup.Provider)`.
5. **Client / Server Separation:**
   - Never reference `net.minecraft.client.*` classes in common code, block entities, items, or server packet handlers.
   - Isolate rendering, screens, keybindings, and particles into a `client` package and subscribe to client-only events using `@EventBusSubscriber(..., value = Dist.CLIENT)`.
6. **Data Generation (`runData`):**
   - **Never hand-write** repetitive JSON files (models, blockstates, loot tables, tags, recipes, lang entries) if a `DataProvider` exists.
   - Implement providers (`BlockStateProvider`, `ItemModelProvider`, `RecipeProvider`, `LootTableProvider`, `TagsProvider`, `LanguageProvider`) and execute `./gradlew runData` whenever adding or modifying blocks, items, or recipes.

---

## 4. Git Workflow & Commit Policy (MANDATORY)

You **must** maintain a clean, atomic, local Git history throughout development.

- **Commit Frequency:** Create a **local `git commit`** at **every major milestone and completed feature** (e.g., project setup, new block/item registration, networking implementation, GUI/Screen completion, passing GameTests).
- **Pre-Commit Verification:** Before committing, ensure the project compiles cleanly (`./gradlew compileJava` or `./gradlew build`) and relevant tests pass.
- **Never Push Automatically:** Only perform local commits (`git add` + `git commit`). Do not `git push` unless explicitly instructed by the user.
- **Ignore Runtime Artifacts:** Never commit `run/`, `build/`, `.gradle/`, logs, or temporary test worlds. Ensure `.gitignore` covers them.

---

## 5. Testing Strategy

Use the right testing tier for every feature:

1. **JUnit 5 Unit Tests (`src/test/java`):**
   - Use for pure math, custom algorithms, state machines, codec round-trip tests, and config parsing that do not require a booted Minecraft registry.
   - Run via `./gradlew test`.
2. **NeoForge GameTests (`src/main/java/.../gametest` or `src/gametest/java`):**
   - **Required** for gameplay mechanics: block interactions, redstone behavior, block entity ticking, inventory/capability transfers, entity AI, and custom recipes.
   - Annotate test classes with `@GameTestHolder(MODID)` and methods with `@GameTest(template = "...")`.
   - Always verify test execution headlessly via `./gradlew runGameTestServer`.

---

## 6. Visual Verification & Screenshots

When implementing or modifying **visual features**—such as custom block/item models, block entity renderers (BER), entity models/animations, custom GUIs/Screens, HUD overlays, shaders, or particle effects—you must verify the result visually when running in a graphical environment:

1. **Automated / Headless Capture:**
   - If a display server (e.g., `Xvfb` on Linux) is available, launch `./gradlew runClient` (or a client-side test harness) and capture screenshots of the rendered GUI, block, or entity.
   - Place temporary verification screenshots in `run/screenshots/` (and ensure they are gitignored) or attach/reference them in your final summary if requested.
2. **In-Game Screenshot Trigger:**
   - When writing client visual test helpers, you can trigger Minecraft's native screenshot utility (`net.minecraft.client.Screenshot.grab(...)`) after positioning the player/camera or opening a `Screen` to inspect the output PNG directly.
3. **Graceful Fallback:**
   - If running in a strictly headless CI/sandbox environment without OpenGL/Xvfb support where `./gradlew runClient` cannot initialize GLFW, clearly document this limitation in your summary, verify all JSON models/textures/registrations via `./gradlew runData` and `./gradlew build`, and provide exact in-game verification steps for the user.

---

## 7. Standard Agent Execution Loop

For every task or feature request, follow this sequence:

1. **Explore:** Read `gradle.properties`, `build.gradle(.kts)`, and existing mod packages to match the mod ID, package structure, and dependency versions.
2. **Implement:** Write clean, well-structured NeoForge 1.21.1 code following strict client/server boundaries.
3. **Generate Data:** If assets/data were added or changed, run `./gradlew runData`.
4. **Verify:**
   - Run `./gradlew test` and `./gradlew runGameTestServer`.
   - For visual changes, capture and inspect screenshots via `./gradlew runClient` (when display/OpenGL is available).
   - Run `./gradlew build` to confirm a clean artifact build.
5. **Commit:** Stage changes and create a descriptive local `git commit` for the milestone/feature before moving on to the next task.
