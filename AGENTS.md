# AGENTS.md

Instructions for AI coding agents working on this repository.

## About the mod

Unlit Campfire places campfires unlit. Lit campfires and soul campfires go out after some time and in the rain, burnable
items extend the time, magma cream (tag `unlitcampfire:makes_campfire_infinite`) makes a campfire burn forever. All
options exist twice, for campfire and soul campfire: lit time (default 2000 ticks, 0 burns forever), time of the lower
light before going out (600), time in the rain (160, soul campfire -1 burns in the rain), particle factor in the rain
(2), breaks when burned out (false), adding burnables (true), maximum additional time (2000), affected by sleeping
(false), generated campfires burn infinitely (true), infinite campfires ignore rain (true).
The complete feature catalog, the matching tests and the known issues are in [TESTING.md](TESTING.md).

## Project structure

- `common/` - all game logic, resources and data (recipes, tags, lang, textures).
  `common/src/gametest/` contains all game tests (vanilla API only).
- `fabric/`, `forge/`, `neoforge/` - loader specific code only: registration, config implementation, loader mixins.
  `<loader>/src/gametest/` is a thin adapter that registers the common tests. Never put test logic there.
- `buildSrc/` - shared Gradle logic (`multiloader-common.gradle`, `multiloader-loader.gradle`, incl. the gametest
  source set wiring).
- `scripts/` - harmless log lines of the server start test (`server-starttest.allowlist`). The script is shared and
  lives in cech12/MinecraftModActions; it reads the dependencies from the mod metadata and tests with the build and
  the minimum versions (weekly also with the newest versions, `server-starttest-newest.yml`; scheduled runs only
  happen on the default branch `26.x`, on older version branches start it manually).
- Integrations: Cloth Config (required) and ModMenu (optional) on Fabric only, Jade on Fabric and NeoForge, The One Probe on NeoForge.

## Build and test

```bash
./gradlew build                              # all loaders, release jars in <loader>/build/libs
./gradlew runGameTestServer                  # game tests of all loaders
./gradlew :fabric:runGameTestServer          # game tests of one loader (also :forge:, :neoforge:)
curl -fsSL https://raw.githubusercontent.com/cech12/MinecraftModActions/main/scripts/server-starttest.sh \
    | bash -s -- <fabric|forge|neoforge> [--versions <build|minimum|newest>] [--with-integrations]   # needs Docker, curl, Python 3.11+
```

The game test task fails if a test fails or no test was found. CI (`.github/workflows/cicd-workflow.yml`) runs build
and game tests in one job, then the server start test, for every loader on every pull request.

## Conventions

- All versions live in `gradle.properties`. Every new field must also be added to the `expandProps` map in
  `buildSrc/src/main/groovy/multiloader-common.gradle`.
- One branch per Minecraft version, the default branch is `26.x`.
- `CHANGELOG.md` follows Keep a Changelog, version scheme `<MC version>-<mod version>` (e.g. `26.3-4.2.2.0`).
  Bugfix entries look like "... (thanks to X for the report) #N".
- Every new feature or bugfix gets a game test (bugfixes as regression test that names the issue), and the feature
  table in `TESTING.md` is updated. Check that the new test fails when the feature is broken.
- Each test needs a test instance json in `common/src/gametest/resources/data/unlitcampfire/test_instance/`.

## Do not

- Push directly to version branches (`26.x`, `1.21.1`, ...) or `main`. Use a feature branch and a pull request.
- Create tags or releases, touch the publish jobs of the CI or any secrets. Do not change
  `mod_version`: changes get a CHANGELOG entry under `## [Unreleased]`, the maintainer sets the version with the release.
- Change mod behavior in a test-only PR. If a test reveals a bug that is not fixed in the same pull request, mark it
  with `KnownIssues` and open an issue.

## Mod specific notes

- Nearly all logic is in the mixins `CampfireBlockMixin`, `CampfireBlockEntityMixin` and `BlockStateBaseMixin`, which add
  the block states `infinite` and `runs_out` to the vanilla campfires. Check them after every Minecraft update.
- `StructureTemplateMixin` lets generated campfires burn infinitely. Do not change the default block states for that, it
  changes the campfires of existing worlds.
- The time after sleeping is handled in `CommonLoader#updateCampfiresAfterSleep`, called by a loader event or by
  `MixinServerLevel` on Fabric.
- Fabric calls the maximum additional time `CAMPFIRE_MAX_LIT_TIME`, the other loaders `CAMPFIRE_MAX_LIT_TIME_EXTENSION`.
- The language files contain unused texts for the options `*_DROPS_ITEMS_WHEN_UNLIT_BY_TIME_OR_RAIN`.
