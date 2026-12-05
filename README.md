# SkinsRestorer for BungeeCord

This fork of [SkinsRestorer](https://github.com/SkinsRestorer/SkinsRestorer) builds a **BungeeCord proxy plugin for Java 17**. It does not produce a Bukkit/Paper, Velocity, Fabric or NeoForge plugin.

## Build and install

1. Set `JAVA_HOME` to a JDK 17 installation. From the repository root run `./gradlew :skinsrestorer-bungee:shadowJar` (Windows: `gradlew.bat :skinsrestorer-bungee:shadowJar`). No newer compiler or bytecode downgrader is required.
2. Copy `build/libs/SkinsRestorer.jar` to the BungeeCord proxy's `plugins/` directory. Replace the old proxy copy rather than installing both. Restart the proxy; use a JVM supported by **both** the proxy itself and this plugin (Java 17 or newer).
3. Keep player information forwarding configured on your network. The proxy supplies the skin in the login profile. Refreshing an already-connected player, opening the skins GUI and giving skulls still use the SkinsRestorer messaging protocol and need a compatible SkinsRestorer backend plugin. **Do not install this proxy JAR on a backend.** Without a backend listener, reconnect to pick up a changed skin.

Use `./gradlew build` for the full build and tests. The optional database integration tests use Docker. The proxy retains the SkinsRestorer API, existing data/configuration and locale resources.

This fork does not check for plugin updates. Replace the JAR manually to upgrade; `/skin update` still refreshes player skins.

## Further reading

- [Upstream documentation](https://skinsrestorer.net/docs) and [API](https://skinsrestorer.net/docs/development/api)
- [Upstream contributors](https://skinsrestorer.net/contributors)
- [Contribution guide](CONTRIBUTING.md) and [license](LICENSE)
