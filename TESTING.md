# Testing

Unlit Campfire has two automated test levels. Both run in CI for every loader (Fabric, Forge, NeoForge) on every pull
request and on pushes to version branches and release tags, and turn the build red on failure. Pushes to branches
with a `/` in their name (e.g. `feature/...`) do not start the CI themselves (the branch filter `*` does not match
`/`), only their pull request does. Pushes and pull requests that only change Markdown files (`**/*.md`) do not start
the CI.

| Level | What it checks | Where it runs |
|---|---|---|
| **GameTests** | Every feature of the mod (see table below) in a real game test server | Gradle (`runGameTestServer`), development environment |
| **Server start test** | The built release jar starts cleanly on a real dedicated server, with and without the optional integrations, with the build and the minimum versions of loader and dependencies (and weekly with the newest versions) | Docker image [itzg/minecraft-server](https://github.com/itzg/docker-minecraft-server) |

In CI (`.github/workflows/cicd-workflow.yml`) the game tests run in the build job right after `./gradlew build`, so
they reuse the Minecraft setup and the compiled classes of the build. The server start test runs after the build (it
needs the release jars), and publishing on a tag only starts when build, game tests and server start test succeeded.
Once a week (`.github/workflows/server-starttest-newest.yml`, also startable manually) the server start test runs with
the newest loader and dependency versions. It does not block releases, but shows when a new loader or dependency
release breaks the mod. GitHub runs scheduled workflows only on the default branch (`26.x`), so the older version
branches (`26.1`, `1.21`, `1.20`, ...) never get the weekly run; start it manually (`workflow_dispatch`) on such a
branch if needed. GitHub deactivates scheduled workflows of public repositories after 60 days without activity in the
repository, and mails about failed scheduled runs only go to the user who last changed the cron line. If the weekly
run is deactivated, enable it again in the Actions tab of the repository.

The CI depends on external services: the shared workflows and the server start script are used from `@main` of
[cech12/MinecraftModActions](https://github.com/cech12/MinecraftModActions), the server start test needs Docker Hub
(image `itzg/minecraft-server`) and the Modrinth API (to resolve the dependency versions). If one of them is not
available, the server start test fails and a release on a tag is not published until the run is repeated.

## Running the tests locally

GameTests (Java 25 toolchain is provisioned by Gradle):

```bash
./gradlew runGameTestServer              # all loaders
./gradlew :fabric:runGameTestServer      # one loader
./gradlew :forge:runGameTestServer
./gradlew :neoforge:runGameTestServer
```

The task fails if a test fails or if no test was found. A JUnit report is written to
`<loader>/build/gametest-report.xml`, logs are in `<loader>/runs/gametest/logs/`.

Server start test (needs bash, Docker, curl and Python 3.11+; on Windows use WSL or Git Bash with Docker Desktop). The script is
shared by all mods and lives in [cech12/MinecraftModActions](https://github.com/cech12/MinecraftModActions)
(`scripts/server-starttest.sh`):

```bash
./gradlew build
S=https://raw.githubusercontent.com/cech12/MinecraftModActions/main/scripts/server-starttest.sh
curl -fsSL $S | bash -s -- fabric                        # mod + required mods, build versions
curl -fsSL $S | bash -s -- fabric --with-integrations    # + optional integrations
curl -fsSL $S | bash -s -- fabric --versions minimum     # oldest allowed versions (also: newest)
curl -fsSL $S | bash -s -- forge
curl -fsSL $S | bash -s -- neoforge
```

The server runs with the Minecraft version of `gradle.properties`. `--versions` chooses the loader and dependency
versions, always within the version ranges of the mod metadata (lower and upper bounds): `build` (default) uses the
versions of `gradle.properties`, `minimum` the oldest versions the mod allows (skipped if they equal the build
versions), `newest` the newest versions. The dependencies are read from the metadata of the jar (`fabric.mod.json`,
`mods.toml`, `neoforge.mods.toml`): required dependencies are always installed, optional ones (on Fabric
`recommends`/`suggests`, e.g. ModMenu) only with `--with-integrations`. Mod ids with another name on Modrinth are mapped
centrally in `scripts/server-starttest-mods.txt` of MinecraftModActions. The test fails if the server does not log
"Done" within 10 minutes, stops again right after the start, writes a crash report, logs exceptions, mixin errors or
errors mentioning the mod id, or if the mod or one of its dependencies is not in the mod list of the loader. Known
harmless log lines can be excluded in `scripts/server-starttest.allowlist` (one regex per line, in addition to the
built-in ones of the script). Logs and a summary are written to `.server-starttest/<loader>-<versions>-<mode>/`.
`--with-integrations` is skipped (exit 0) for loaders without optional dependencies (currently Forge).
To reproduce a failure with another loader version, set `STARTTEST_LOADER_VERSION`.

## How the GameTests are organized

```
common/src/gametest/java/.../gametest/          test logic, only vanilla API (shared by all loaders)
  UnlitCampfireGameTests                        central list of all test classes
  tests/*Tests                                  the tests, grouped by feature
  Campfires                                     both campfires with their options, places and ticks them
  TestUtils, Resources                          helpers (players, creative tabs, tags; reading of client resources)
  Config, ConfigEnvironment                     change the config for a part of a test or for a whole batch
  KnownIssues                                   marks tests that are known to fail on some loaders ("deactivated")
common/src/gametest/resources/data/unlitcampfire/
  test_instance/**.json                         one json per test (structure, environment, max ticks)
  test_environment/*.json                       config values used by the tests
  structure/platform.nbt                        5x4x5 test area with a stone floor
<loader>/src/gametest/                          thin adapter: registers the test functions, changes the config
```

Since Minecraft 1.21.5 test functions are a registry and test instances are data pack entries. The adapters only
register the functions; everything else is plain data. On Fabric and Forge the gametest source set is a separate test
mod (`unlitcampfire_gametest`), on NeoForge it is part of the main mod. It is never part of the release jars.

Every test runs with the default config (environment `default`), independently of a local config file. Tests that only
need other values within one tick use `Config.with("OPTION", value, () -> ...)`, tests that wait for later ticks need
their own environment.

`Campfires.tick` runs a campfire immediately without waiting for the server. Rain is only enabled within one tick, these
tests have `sky_access` in their json, because the barrier ceiling would keep the rain away. `sleep/sleeping_players` runs in
the test environment `sleep` (night), `burning/goes_out_in_the_world` in the environment `world`, because sleeping
changes all campfires of the world. `rain/goes_out_in_the_world` waits for real rain in the environment `rain`.

### Writing a new test

1. Add a method `public static void myTest(GameTestHelper helper)` to the matching class in `tests/` and register it
   in its `register` method: `tests.add("group/my_test", Class::myTest);`. Call `helper.succeed()` (or use
   `helper.succeedWhen(...)` for tests that need ticks).
2. Add `common/src/gametest/resources/data/unlitcampfire/test_instance/group/my_test.json` (copy an existing one).
   The meta test `meta/every_test_function_has_an_instance` fails if you forget it or if its `function` names another test.
3. Tests that need other config values use `Config.with` or, if they wait for later ticks, another `environment`
   (`test_environment/*.json`). Tests of one environment run together, different environments never run at the same time.
4. Run `./gradlew runGameTestServer` and make sure the test fails if the feature is broken.
5. Add the test to the feature table below.

Pitfalls: the test area is only 4 blocks high and closed by a barrier ceiling, `GameTestHelper#relativePos` returns
wrong positions for tests without rotation (vanilla bug), and `placeAt` uses the item in the hand of the player.

If a test reveals a bug that cannot be fixed in the same change, wrap the assertion in
`KnownIssues.run(helper, "KI-<n>: <description>", Set.of(Platforms.FORGE), () -> ...)`, add it to "Known issues" and
open an issue. On the listed loaders the test passes (with a warning in the log) while the bug exists and fails as soon
as it is fixed, so the marker is not forgotten. Every failed assertion inside the lambda counts as "the bug is still
there", so only put the assertion of the bug itself into the lambda. Setup and plausibility checks belong before it.

## Features and tests

All test names are relative to `unlitcampfire:`. Every test runs on Fabric, Forge and NeoForge. Tests marked with KI-n
are affected by a known issue (see below).

### Burning

| Feature | Test(s) |
|---|---|
| Campfires are placed unlit and can be lit | `burning/placed_unlit`, `burning/lit_with_flint_and_steel`, `burning/lit_by_burning_arrow` |
| Water puts them out | `burning/put_out_by_water` |
| They go out after the lit time, also really ticked by the game | `burning/lit_time`, `burning/goes_out_in_the_world` |
| Going out plays a sound and keeps the food | `burning/plays_extinguish_sound`, `burning/keeps_food_and_properties` |
| Lit time 0, infinite campfires | `burning/lit_time_zero_burns_forever`, `burning/infinite` |
| The time starts again after lighting and is saved | `burning/time_starts_again_after_lighting`, `burning/lit_time_is_saved`, `burning/lit_time_of_other_worlds`, `burning/lit_time_marks_chunk_as_changed` |
| Campfires can break when they are burned out | `burning/breaks_when_burned_out` |
| Lower light before going out | `burning/runs_out_indicator`, `burning/runs_out_light`, `burning/runs_out_from_the_beginning` |
| Generated campfires burn infinitely (can be disabled), existing campfires do not change | `burning/generated_campfires`, `burning/generated_campfires_can_be_finite`, `burning/generated_campfires_in_singleplayer` (KI-6), `burning/default_state_is_stable` |
| Vanilla cooking still works | `burning/still_cooks_food` |

### Block states

| Feature | Test(s) |
|---|---|
| The network ids of the vanilla block states are not shifted by the additional campfire states (#93) | `blockstate/vanilla_ids_are_not_shifted` |

### Burnables

| Feature | Test(s) |
|---|---|
| Burnables extend the time up to a maximum | `burnable/extends_the_lit_time`, `burnable/maximum`, `burnable/changing_the_lit_time` |
| Containers are kept, nothing is consumed in creative mode | `burnable/keeps_the_bucket`, `burnable/stack_with_remainder` (KI-4), `burnable/off_hand`, `burnable/creative_mode` |
| Other items, unlit and infinite campfires, disabled option | `burnable/other_items`, `burnable/without_burn_time`, `burnable/unlit_or_infinite_campfire`, `burnable/can_be_disabled` |
| The light is normal again after adding burnables | `burnable/removes_the_runs_out_indicator` |
| Magma cream and items of data packs make a campfire infinite | `burnable/magma_cream_makes_infinite`, `burnable/magma_cream_without_burnables`, `burnable/infinite_campfire_does_not_run_out` (KI-5), `burnable/infinite_items_of_data_packs` |

### Rain and sleeping

| Feature | Test(s) |
|---|---|
| Campfires go out in the rain, short showers do not add up, a roof protects them | `rain/goes_out`, `rain/goes_out_in_the_world`, `rain/time_starts_again`, `rain/time_starts_again_after_lighting`, `rain/roof` |
| The rain time ends in the same tick as the lit time or the normal light | `rain/burned_out_in_the_same_tick` |
| Infinite campfires ignore the rain, vanilla behavior with lit time 0 and rain time -1 | `rain/infinite_campfires`, `rain/lit_time_zero_goes_out` (#40), `rain/without_mod_behavior` |
| Particle factor in the rain | `rain/particle_factor`, `rain/smoke_factor` |
| Sleeping lets the campfires burn down | `sleep/sleeping_players`, `sleep/option`, `sleep/not_affected_campfires`, `sleep/campfire_that_was_not_saved` |
| Other mods can change the wake-up time (Forge, NeoForge) | `sleep/wake_up_time_of_other_mods` |

### HUD mods

| Feature | Test(s) |
|---|---|
| Data for Jade (Fabric, NeoForge) | `hud/jade` |
| Text of The One Probe (NeoForge) | `hud/the_one_probe` |

The tests call the integration code directly with minimal implementations of the API interfaces. On loaders without the
integration they pass without a check, like `sleep/wake_up_time_of_other_mods` on Fabric.

### Config

| Feature | Test(s) |
|---|---|
| Config defaults, also while the config is not loaded (Forge, NeoForge), and ranges | `config/default_values`, `config/default_values_while_not_loaded`, `config/values_are_limited` |
| Every option changes exactly one value | `config/every_option_is_used` |
| The config screen tooltips (Fabric) show the real defaults and ranges | `config/tooltips_show_defaults_and_ranges` |

On Forge and NeoForge the config system corrects values outside the range when it loads the file. The adapters apply the
same correction, so there the tests check the range of the config definition, not the loading of a file.

### Test setup

| Feature | Test(s) |
|---|---|
| Every test function has a test instance that runs exactly this function | `meta/every_test_function_has_an_instance` |
| Platform name, loaded mods, environment, missing services | `meta/platform_name_matches_the_loader`, `meta/platform_helper`, `meta/missing_service_fails` |
| The release jar starts on a dedicated server, with and without optional integrations | server start test |

## Known issues

Bugs that are found by a test and not fixed yet are listed here, and their tests are marked with `KnownIssues`.

| Id | Loader | Bug | Cause |
|---|---|---|---|
| KI-4 | all | A stack of burnables that leave a container (stackable only with other mods or data packs) is deleted completely, only one container is left | `CampfireBlockMixin#useProxy` replaces the whole stack in the hand with the container |
| KI-5 | all | A campfire that is made infinite with magma cream while it runs out (last 600 ticks) keeps the lower light forever | `CampfireBlockMixin#useProxy` does not reset the block state `runs_out`, and infinite campfires do not update it anymore |
| KI-6 | Forge | Generated campfires go out in singleplayer worlds, the options `GENERATED_*_IS_LIT_INFINITELY` have no effect there | `ForgeConfigHelper` listens to the config events only on dedicated servers (`Dist.DEDICATED_SERVER`) |

## Code coverage

Every `runGameTestServer` run measures the coverage of the mod classes with JaCoCo and prints it. The html report is in
`<loader>/build/reports/jacoco/gametest/html/index.html`. State of 26.3-4.2.2.0:

| Loader | Lines | Instructions | Branches |
|---|---|---|---|
| Fabric | 98.2% | 97.5% | 80.4% |
| Forge | 98.2% | 98.6% | 82.1% |
| NeoForge | 94.5% | 91.8% | 71.8% |

Not measured: the client and integration classes (`client`, `compat`) and the mixins, which contain most of the logic of this
mod. The features above are tested completely nevertheless, but the numbers only show the classes around it. The rest are
implicit constructors and the production environment.

## Not tested automatically

| Feature | Why | Manual check |
|---|---|---|
| Smoke and sounds in the rain | Client rendering (the number of effects is tested) | Look at a campfire in the rain |
| Display of Jade (Fabric, NeoForge) and The One Probe (NeoForge) | Client rendering (the data is tested) | Look at a burning campfire, the remaining time is shown |
| Compatibility with Lithium (Fabric) | Needs the other mod | Start with Lithium, light a campfire, wait until it goes out |
| Config screen via ModMenu (Fabric) | Client GUI | Mods > Unlit Campfire > config, change values, reopen |
| Creating and loading the config file | The tests change the config at runtime | Start a server, change the lit time in the file, restart, check it |
