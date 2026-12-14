# CLAUDE.md

This file provides guidance to Claude Code (claude.ai/code) when working with code in this repository.

## What this is

KcMcLib is a plugin-agnostic Java library of facilities extracted for reuse across Keith's Paper/Spigot
Minecraft plugins (config management, migrations, permissions/throttling, Adventure text helpers,
localization, and update checking). It is consumed as a compile dependency by other plugin projects, not
run standalone — there is no plugin main class here.

## Build & test

```
./gradlew build          # compile + test
./gradlew test           # run all tests
./gradlew test --tests "net.kccricket.kcmclib.config.ResourceUpdaterTest"            # single test class
./gradlew test --tests "net.kccricket.kcmclib.config.ResourceUpdaterTest.methodName" # single test method
```

- Java 21 bytecode is emitted regardless of the JDK used to compile (`options.release.set(21)` in
  `build.gradle.kts`).
- `paper-api` and Gson are `compileOnly` — the consuming plugin provides them at runtime, so main
  code must not assume they're bundled. Test code gets `paper-api` via `testImplementation` since
  Gradle doesn't inherit `compileOnly` into test scopes.
- Tests run under JUnit 5 with MockBukkit (`org.mockbukkit.mockbukkit`) bootstrapping a mock server, and
  Mockito where a mock server isn't needed. Any test touching Bukkit types (`Plugin`, `ConfigurationSection`,
  `Player`, etc.) follows the `MockBukkit.mock()` / `MockBukkit.createMockPlugin(...)` in `@BeforeEach` and
  `MockBukkit.unmock()` in `@AfterEach` pattern — see `ResourceUpdaterTest` for the canonical example,
  including `src/test/resources/sample.yml` as a fixture for bundled-default-merge tests.
- The test JVM runs with `--add-opens=java.base/java.lang{,.reflect}=ALL-UNNAMED` and
  `-XX:+EnableDynamicAgentLoading`, required by MockBukkit/ByteBuddy on modern JDKs — already wired into
  `tasks.test` in `build.gradle.kts`, no action needed unless that block is touched.

## Architecture

Each package under `net.kccricket.kcmclib` is an independent facility with no cross-package coupling except
through `logging.Log`. When adding new code, keep it plugin-agnostic where the existing code in that
package already is (see per-package notes below) — the point of this library is that a consuming plugin's
`Plugin`/`ConfigurationSection`/`PersistentDataContainer` types get adapted *into* these APIs, not that
these APIs reach back out into a specific plugin.

- **`config`** — `ResourceUpdater.update(plugin, resourceName)` does an add-only merge of a bundled jar
  resource into the plugin's data-folder copy: existing user keys are never touched, missing keys are
  copied over from the bundled default *with their comments*, materialized via explicit `set()` calls
  (see the class javadoc for why — `MemorySection`'s bare-key comment-lookup gap). **Gotcha to preserve**:
  a bundled default's bare `key:` (null-valued) placeholder can never be materialized for a user missing
  that key, because `set(path, null)` is `ConfigurationSection`'s removal API — use `key: []` / `key: ""`
  instead in any bundled YAML resource that wants a "present but empty" default. This is intentional,
  tested behavior (`nullValuedMissingKeyIsSilentlyDroppedNotMaterialized`), not a bug. `copyMissingKeyComments`
  is public and takes the generic `ConfigurationSection` type (not `YamlConfiguration`) specifically so a
  plugin's own `config.yml`, loaded the classic `getConfig()`/`copyDefaults(true)`/`saveConfig()` way, can
  reuse it too. `ManagedConfig` is the lifecycle contract (`fileName()`/`load()`/`reload()`/`save()`) that
  individual config-file wrapper classes in a consuming plugin are expected to implement, typically routing
  `load()` through `ResourceUpdater.update`.

- **`migration`** — Two parallel, composable rule systems, both returning `boolean` (changed something?) from
  `apply`, both iterated in an ordered list so earlier rules (renames) can run before later ones
  (remaps) that depend on them:
  - `Migration` operates on a single preference value via the `Store` abstraction (`Store.ConfigStore` wraps
    a `ConfigurationSection` at `defaults.<key>`; `Store.PdcStore` wraps a `PersistentDataContainer`,
    strings as `STRING`, booleans as `BYTE`) — so the same migration rule (`renameKey`, `remap`, `remove`,
    `when(leaf).is(value).then(...)`) can be declared once and applied to both config and player PDC.
  - `FileMigration` operates on whole files in the data folder via `FileMigrationContext` (`renameFile`,
    `deleteFile`, `extractChangedKeys` — diffs a flat YAML against a bundled default and writes only the
    overridden keys forward, archiving the source).
  - `ValueMigration` models an old→new rename *lineage* for a single string setting
    (`builder().rename(old).to(next).to(newer)…`) — every earlier token maps directly to the last
    (canonical) token, so there's no ordering dependence when migrating a value that's been renamed more
    than once across versions.

- **`security`** — `Permissions` is a static helper; note `isExplicitlyGranted` deliberately uses
  `isPermissionSet` before `hasPermission` to sidestep Bukkit's OP-default trap (`hasPermission` alone
  returns `true` for undeclared nodes on an OP). `ActionThrottle` is a per-player rate limiter with a live
  `IntSupplier` cooldown (so a config reload takes effect immediately) and a permission-node bypass; state
  is in-memory/transient only, keyed by `UUID`. Uses `Map.compute` for an atomic check-then-act so
  concurrent calls for the same player can't both pass the gate.

- **`text`** — `Components` is pure Adventure (`Component`) helpers with no plugin coupling, notably
  `toLore`/`splitLines` which flatten a `Component` on embedded `\n` boundaries into separate lore lines
  while preserving inherited styling — used for MiniMessage `<newline>`-authored lore. `CooldownMessenger`
  rate-limits a named message per player. `text.lang` (`LocaleMessages`, `Localized`, `MessageSource`) is the
  localization layer: `LocaleMessages` is an immutable, file-I/O-free snapshot resolving a lang key across
  two layers (on-disk overrides win over internal bundled defaults) and a locale fallback chain
  (`token → language → configured-default → en_us`); `Localized` binds a `Locale` to a `MessageSource` so
  call sites don't thread it through every call.

- **`update`** — `ModrinthUpdateChecker` polls the Modrinth API for a newer release, entirely off the main
  thread via Paper's async scheduler (Folia-safe) and never throws into its caller — any failure degrades
  to a debug log, since a missed check must never disrupt startup/reload. `restart()` is the single entry
  point used on both plugin enable and config reload. `Versions.compare` is pure dotted-version comparison
  (no Bukkit dependency, unit-testable standalone) with pre-release (`-suffix`) sorting before its base
  release.

- **`logging`** — `Log` is a static facade over the plugin's `java.util.logging.Logger`, safe to call before
  `Log.init(plugin)` has run (falls back to a standalone `Logger`, e.g. for enum parsing in a plain unit
  test). `DebugLevel` (`OFF`/`DEBUG`/`TRACE`) gates `Log.debug`/`Log.trace` output.

- **`util`** — `EnumParse.parse` centralizes the "null → default, unknown → warn + default" pattern used
  repeatedly for parsing stored strings into player-preference enums.
