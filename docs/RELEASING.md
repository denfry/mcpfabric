# Releasing mcpfabric

This project ships one mod, built for every supported Minecraft version from a single source tree
([Stonecutter](https://stonecutter.kikugie.dev/)). A release builds all of those versions, publishes
each to Modrinth, and creates a GitHub Release with every jar attached — all driven by pushing a
single git tag.

**Fabric and NeoForge are released independently**, into the same Modrinth project: a `vX.Y.Z` tag
releases only Fabric, a `neoforge-vX.Y.Z` tag releases only NeoForge. Each gets its own GitHub
Release with only its own jars.

## How a release flows

```
git tag vX.Y.Z           ──push──▶  .github/workflows/release.yml
git tag neoforge-vX.Y.Z               ├─ verify tag == mod_version
                                      ├─ ./gradlew buildFabric   | buildNeoForge    (that loader's MC versions)
                                      ├─ ./gradlew publishFabric | publishNeoForge  (upload each to Modrinth)
                                      └─ GitHub Release with that loader's jars attached
```

Each Minecraft version becomes its own Modrinth version, targeting exactly the Minecraft version(s)
and loader it was built for: `X.Y.Z+<mcVersion>` for Fabric (for example `0.2.0+1.21.8`) and
`X.Y.Z+<mcVersion>-neoforge` for NeoForge. Users filtering Modrinth by Minecraft version and loader
get the correct jar.

Both loaders share `mod_version` and the CHANGELOG section. Releasing one loader does not require
releasing the other; to ship a loader-only fix, bump `mod_version` and tag just that loader.

## One-time setup

You only do this once, before the first published release.

### 1. Verify the Modrinth project

The project already exists at <https://modrinth.com/mod/mcpfabric> with ID `eA63YgUh`.

Confirm that [`gradle.properties`](../gradle.properties) contains:

```properties
modrinth_id=eA63YgUh
```

Keep the public project metadata aligned with [`MODRINTH.md`](MODRINTH.md), upload
[`mcpfabric-icon-512.png`](assets/mcpfabric-icon-512.png) as the icon, and add Fabric API as a
required dependency.

### 2. Create a Modrinth token

1. Modrinth → **Account settings → PATs** (Personal Access Tokens).
2. Create a token with at least the **Create versions** scope. Copy it once — it is shown only once.

### 3. Add the token as a GitHub secret

Repo → **Settings → Secrets and variables → Actions → New repository secret**:

| Name             | Value                     |
| ---------------- | ------------------------- |
| `MODRINTH_TOKEN` | the PAT created in step 2 |

> The release workflow fails closed when `MODRINTH_TOKEN` or `modrinth_id` is missing. It will not
> create a GitHub-only partial release by accident.

## Version numbers

`mod_version` is `MAJOR.MINOR.PATCH`. The mod and the MCP server always carry the same number and
are released together. What decides the number is the **contract** other people build on:

- MCP tools: names, parameters, result fields and their meaning;
- bridge RPC methods, the HTTP protocol and authentication (`mcp-server/` and scripts talk to it);
- `mcpfabric.config.json` keys and their defaults, the `enable*` locks;
- the agent runtime's stored data (`agent.db`, skills);
- the supported Minecraft versions, loaders and Java version.

Pick the number from the largest change in `[Unreleased]`:

| Part | Bump when | Examples |
| --- | --- | --- |
| **MAJOR** `2.0.0` | An existing user or client has to change something, or loses something it had. | A tool, RPC method, parameter or result field is removed or renamed, or changes meaning; a config key is removed or renamed; a Minecraft version, loader or Java version is dropped; `agent.db` written by the new version cannot be read by the old one; the bridge protocol changes so an old MCP server cannot talk to the new mod. |
| **MINOR** `1.1.0` | Something new that existing clients can ignore. | A new tool, RPC method or capability lock (off by default for risky ones); a new optional parameter or a new result field; a new Minecraft version or loader; a new agent runtime feature. |
| **PATCH** `1.0.1` | Behaviour moves toward what the docs already promise, and nothing new is added. | Bug fixes, performance, clearer error messages, dependency updates, docs, a build or CI fix. |

Rules for the edge cases:

- Any `### Added` entry makes it at least MINOR. A result field added to an existing tool counts
  as added.
- A fix that changes a result but keeps the documented contract is a PATCH (1.0.3 answering
  `NOT_STARTED` when the use did not start). If the old behaviour was documented and people
  could rely on it, it is MAJOR.
- Security fixes ship as fast as possible, normally as a PATCH even when they tighten a default;
  the CHANGELOG says what to change under `### Security`. Only a change that removes something
  outright goes to MAJOR.
- Breaking entries in the CHANGELOG start with **Breaking:** and say what to do instead.
- A MINOR resets PATCH, a MAJOR resets both: `1.0.3` → `1.1.0` → `2.0.0`.
- A loader-only fix still bumps the shared number (see above); the other loader simply skips it.

## Cutting a release

1. **Bump the version** in [`gradle.properties`](../gradle.properties), choosing the number by
   [Version numbers](#version-numbers):

   ```properties
   mod_version=0.3.0
   ```

   Version format: the jar/Modrinth version is `mod_version+minecraft_version` (plus `-neoforge` on
   Modrinth for NeoForge). The git tag carries only the loader prefix and mod version (`v0.3.0`,
   `neoforge-v0.3.0`). For pre-releases use a suffix — `0.3.0-beta.1`, `0.3.0-rc.1` —
   which the workflow flags as a GitHub pre-release automatically.

2. **Update [`CHANGELOG.md`](../CHANGELOG.md)**: move the `[Unreleased]` notes into a new
   `## [0.3.0] - YYYY-MM-DD` section. The Modrinth version notes are pulled from the section whose
   header matches `mod_version`, so this header must exist.

3. **Commit, tag, push:**

   ```bash
   git add gradle.properties CHANGELOG.md
   git commit -m "chore: release v0.3.0"
   git push
   git tag v0.3.0                      # Fabric
   git push origin v0.3.0
   git tag neoforge-v0.3.0             # NeoForge (now, or whenever it is ready)
   git push origin neoforge-v0.3.0
   ```

   The tag must match `mod_version` exactly, or the workflow fails fast with a clear message.

4. Watch the **Release** workflow in the Actions tab. On success you get the Modrinth versions and a
   GitHub Release.

5. **MCP server** (when `mcp-server/` changed; its version follows `mod_version`): bump `version` in
   `mcp-server/package.json`, `package-lock.json` (`npm version <x.y.z> --no-git-tag-version`) and
   both `version` fields of `mcp-server/server.json` in the release commit. Pushing the Fabric tag
   `v<x.y.z>` then runs [`publish-mcp-server.yml`](../.github/workflows/publish-mcp-server.yml),
   which checks that these versions match the tag and:

   - publishes `mcpfabric-mcp-server` to npm with provenance (npm trusted publishing, no token);
   - lists it in the MCP Registry as `io.github.denfry/mcpfabric` (`mcp-publisher login github-oidc`);
   - attaches `mcpfabric-<x.y.z>.mcpb` (Claude Desktop) to the `v<x.y.z>` GitHub Release once the
     release workflow has created it.

   Each step skips what is already published, so a failed run can be re-run (Actions →
   **Publish MCP server** → **Run workflow** with the version). One-time setup on npmjs.com:
   package `mcpfabric-mcp-server` → **Settings** → **Trusted Publisher** → GitHub Actions, owner
   `denfry`, repository `mcpfabric`, workflow `publish-mcp-server.yml`.

   By hand, from `mcp-server/` (needs `npm login` with 2FA in an interactive terminal, and a fresh
   `mcp-publisher login github`, whose token expires quickly):

   ```bash
   npm publish --access public          # prepublishOnly runs the tests
   npm run bundle                       # dist-mcpb/mcpfabric-<x.y.z>.mcpb
   gh release upload v<x.y.z> dist-mcpb/mcpfabric-<x.y.z>.mcpb
   mcp-publisher login github && mcp-publisher publish
   ```

   The registry checks that `mcpName` in `package.json` matches `name` in `server.json`
   (`io.github.denfry/mcpfabric`) on the npm package, so npm comes first.

### Manual / re-run

The workflow also has a `workflow_dispatch` trigger (Actions tab → **Release** → **Run workflow**),
which takes the loader and the version (without the leading `v`) and creates the tag if it does not
yet exist.
Useful for re-running a failed publish.

## Build locally without publishing

```bash
./gradlew chiseledBuild        # build every node → versions/<node>/build/libs/*.jar
./gradlew buildFabric          # build every Fabric node (buildNeoForge: every NeoForge node)
./gradlew publishFabric        # debug mode unless MODRINTH_TOKEN is set; uploads nothing locally
./gradlew publishNeoForge      # same, for NeoForge
./gradlew :1.21.8:build        # build a single version
```

## Adding a new Minecraft version

1. Add the version to the `versions(...)` list in [`settings.gradle`](../settings.gradle).
2. Create `versions/<newVersion>/gradle.properties` (copy an existing one; set `minecraft_version`,
   `fabric_api_version`, `minecraft_dep`, `java_version`). NeoForge nodes: see CONTRIBUTING.md.
3. Resolve any source differences with Stonecutter `//?` comments.

It is then built and published automatically by the next release — no workflow changes needed.

## Enabling CurseForge later

CurseForge is intentionally left out for now. To add it:

1. Create the CurseForge project and note its **numeric project ID**.
2. Add the [`net.darkhax.curseforgegradle`](https://github.com/Darkhax-Minecraft/CurseForgeGradle)
   plugin to `stonecutter.gradle` (apply false) and apply it in `build.gradle`, registering a
   `curseforge` task per node that uploads `remapJar` with the node's `minecraft_version`.
3. Make the `publishFabric` / `publishNeoForge` tasks in `stonecutter.gradle` also depend on each
   node's `curseforge` task.
4. Add a `CURSEFORGE_TOKEN` GitHub secret and pass it through `env:` in the publish step of
   `release.yml`.
