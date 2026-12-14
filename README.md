# Angelica 1.12.2 (Supersymmetry Port)

Minecraft 1.12.2 port of [GTNewHorizons/Angelica](https://github.com/GTNewHorizons/Angelica) (`v2.2.52`), built to run on **Java 17–25** and **LWJGL 3.4.3** via `lwjgl3ify` for the **Supersymmetry** modpack.

## Modules

- **`vintagium`** — Sodium/Vintagium 1.12.2 chunk rendering engine updated for LWJGL 3 / modern Java, with compatibility integrations for GregTech CEu (`Bloom` render layer), Supersymmetry (`RenderMaskManager`), Fluidlogged API, CodeChickenLib, ArchitectureCraft, and VintageFix/Chibi.
- **`oculus`** — Iris/Oculus shader pipeline combined with Angelica 2.2.52 features (Dynamic Lights, Zoom, HUD Caching, FPS Reducer, Menu Blur, CTM thread-safety fixes, and GregTech CEu / SussyPatches / Complementary + Euphoria Patches shader integration).
- **`glsl-relocated`** — Shaded and relocated `glsl-transformer` + ANTLR4 runtime consumed by `:oculus`.

## Building

Requires a JDK 17+ runtime for Gradle and a JDK 8 toolchain (auto-discovered or provisioned by Gradle):

```bash
./gradlew assembleAll
```

The reobfuscated mod JARs are written to `build/dist/`:

- `vintagium-mc1.12.2-2.2.52.jar`
- `oculus-mc1.12.2-2.2.52.jar`

## License

Licensed under the [GNU Lesser General Public License v3.0](LICENSE) (see module `LICENSE` files for upstream Sodium/Vintagium and Iris/Oculus licensing notices).
