# This fork

RealSauceXL/ViaVersion is our own fork of [ViaVersion](https://github.com/ViaVersion/ViaVersion). We use it to let
players on a newer Minecraft version join our servers before upstream ships support for that version. Today that
means Minecraft 26.4 clients (protocol 778) on Paper 26.3 servers (protocol 777), on branch `feature/26.4`.

Rules for working in this fork:

- Never open PRs, issues or comments on the upstream ViaVersion repositories. Upstream releases its own support for
  each version; when it does, we drop our branch and go back to upstream builds.
- No AI attribution lines in commits: this is a fork of a third-party project.
- Base work on `master` (it follows upstream `master`). `dev` is stale.
- ViaBackwards has its own fork (RealSauceXL/ViaBackwards, same branch name, see its FORK.md) for older clients on
  newer servers. It builds against this fork through `./gradlew publishToMavenLocal`.
- The build sets `projectVersion` to `<upstream>-mc<version>-SNAPSHOT` so our jar is easy to tell apart. The Bukkit
  plugin is `build/libs/ViaVersion-<projectVersion>.jar`, built by `./gradlew build`.

## What the 26.4 branch does and doesn't do

- **Login:** a 26.3 server compresses everything after `LOGIN_COMPRESSION`. A 26.4 client reads `LOGIN_FINISHED`
  uncompressed (and a new options byte on it tells it to turn compression on), then sends `LOGIN_ACKNOWLEDGED`
  uncompressed.
  - `CompressionHandlerProvider` bridges this with two short-lived Netty handlers. One sits after the server's
    compressor and turns `LOGIN_FINISHED` back into an uncompressed frame. The other sits before the decompressor and
    marks the acknowledgement as uncompressed.
  - The server's own compression handlers can't be removed and re-added: they aren't `@Sharable`, and Paper's release
    their native compressor when removed.
  - Velocity overrides the handler names (`compression-encoder` / `compression-decoder`). This is untested.
- **Encryption:** 26.4 replaced the RSA exchange with an XDH key, so an online-mode server can't be bridged. 26.4
  clients get a clear disconnect message instead. This works only on offline-mode backends, e.g. behind a proxy that
  authenticates.
- **Known gaps:**
  - login plugin messages sent between `LOGIN_COMPRESSION` and `LOGIN_FINISHED` aren't bridged
  - the empty `wall_side_shape_override` block tag
  - the cancel-use-item player action is dropped (26.3 has no such action)
  - hostnames longer than 255 characters (26.4 allows 1024)

## Recipe: adding the next Minecraft version

Below, `A` is the version the server runs (e.g. 26.3) and `B` is the client version to add (e.g. 26.4).

1. **Branch.** Sync `master` with upstream, then create `feature/B` from it.
2. **Get primary sources.**
   - Download the `A` and `B` client and server jars, and run the data generator on both servers:
     `java -DbundlerMainClass=net.minecraft.data.Main -jar server.jar --reports --server`.
   - Decompile both client jars. Vineflower works: `java -jar vineflower.jar client.jar out/`. Diff the
     `net/minecraft/network/protocol/**`, `network/**` and codec classes.
   - Read the minecraft.wiki changelogs for every snapshot between `A` and `B` ("Java Edition `B`" and its
     "Technical" sections).
   - Upstream's previous version commit (e.g. `e5cf0fc6c` for 26.3) is the template to follow. Open PRs on upstream may
     be read for hints, but write the code from the sources.
3. **Diff the protocol.** Compare `reports/packets.json` between `A` and `B` for every state (handshake, status, login,
   configuration, play). Note added, removed and reordered packets. Then, for every packet whose `STREAM_CODEC`
   changed, write down the exact field change. Check these especially:
   - login and handshake packets, including the compression and encryption flow (`Connection.setupCompression`,
     `ClientHandshakePacketListenerImpl`)
   - player spawn info (login and respawn), entity movement and position sync
   - explosions, particles with new options, and transfer packets
   - data components: `DataComponents` and the codecs of changed records
   - entity data (`SynchedEntityData` ids per entity class), entity types and new entity classes
   - commands: argument types and suggestion providers
   - registries sent in configuration (`RegistryDataLoader.SYNCHRONIZED_REGISTRIES`) and tag renames
   - chunk and biome palettes
4. **Generate mappings with the official tooling. Never write them by hand.**
   - Clone `ViaVersion/Mappings`. Upstream's automation usually adds `mappings/mapping-B.json` and the
     `diff/mapping-AtoB.json` within days of a release.
   - Otherwise, run `java -jar MappingsGenerator.jar <B server jar> B`, then fill in the diff file (see its README).
   - Compile it: `java -cp MappingsGenerator.jar com.viaversion.mappingsgenerator.MappingsOptimizer A B`.
   - Copy `output/mappings-AtoB.nbt`, `output/identifiers-B.nbt` and `output/identifier-table.nbt` to
     `common/src/main/resources/assets/viaversion/data/`. Check that the identifier table only appended entries.
   - If B adds synchronized registries whose entries the client needs and a 26.3 server can't send, generate an extra
     NBT from B's data pack JSON, as `registry-additions-26.4.nbt` was. Add the entries with
     `RegistryDataRewriter.addEntries`.
5. **API (`api/`).**
   - `ProtocolVersion.vB = register(<protocol>, "B")`
   - `VersionedTypes.VB`
   - new or changed `StructuredDataKey`s and their types, e.g. `TYPEB` variants next to the old ones
   - `EntityTypesB`
   - particle fillers
   - new chunk or palette types
6. **Protocol (`common/.../protocols/vA_toB/`).** Copy the shape of the previous protocol:
   - `packet/` enums for the changed states, named so ids remap by enum name
   - `ProtocolAToB`: mapping data, types, packet-type provider and registrations
   - rewriters: entity, item, block, component, tag and command; registry data; storage; providers
   - Shared registrations (`protocol/shared_registration/def/DefaultRegistrations`) are keyed by version. Check
     which `since(...)` variants apply to the new protocol. Use `appendClientbound` to add to a shared handler, and
     `replaceClientbound` where the whole format changed.
   - Register the protocol in `ProtocolManagerImpl` and set `mcVersionRange` in `gradle.properties`.
   - Grep the platform modules (`bukkit`, `velocity`, …) for version checks.
7. **Tests.**
   - `./gradlew build` must pass, tests included.
   - Add a test for anything subtle (see `common/src/test/.../protocol/` for the handshake and compression-bridge
     tests).
   - Watch the shaded jar: `via.shadow-conventions` strips fastutil's Float, Double, Byte, Short, Char, Boolean and
     *2Long classes. Using them compiles fine but throws `ClassNotFoundException` at runtime.
8. **Live test.** Start a throwaway Paper `A` server with the built jar:
   ```bash
   docker run -d --name via-test --oom-score-adj 900 -e EULA=TRUE -e TYPE=PAPER -e VERSION=A -e ONLINE_MODE=FALSE \
     -e ENABLE_RCON=true -e RCON_PASSWORD=test -v <dir with the jar>:/plugins:ro -e COPY_PLUGINS_SRC=/plugins \
     -p 127.0.0.1:25598:25565 itzg/minecraft-server:<tag>-java25
   ```
   - Run a real `B` client with HeadlessMC: `java -jar headlessmc.jar download B`, then
     `launch B --offline --server 127.0.0.1:25598`.
   - Since 26.x, HeadlessMC's `-lwjgl` mode no longer starts the game, because the renderer needs a real backend. Run
     the game under Xvfb with the GPU instead. The studio client image (studio/runpod-studio) has Xvfb, xdotool and
     ffmpeg. Run it with `--gpus all -e NVIDIA_DRIVER_CAPABILITIES=all` and the host's `nvidia_icd.json` mounted.
   - Drive the game with `xdotool` (chat, movement, clicks, inventory) and RCON (`rcon-cli`: summon, give, fill,
     explosions, dimension changes). Take screenshots with `ffmpeg -f x11grab`.
   - Check: login with compression, spawn, chunks, movement, placing and breaking blocks, chat, commands and tab
     completion, inventory and item components, mobs, explosions and respawn.
   - Watch both logs. `/viaversion debug` shows every packet.
   - Remove the test containers afterwards.
9. **Commit in steps, then push** `feature/B` to `origin`. Don't push anywhere else.
