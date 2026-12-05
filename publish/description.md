# FontGuard

**Blocks untrusted resource-pack fonts before they reach FreeType.**

FontGuard is a client-side mitigation for the **minecraft2shell** class of vulnerabilities: a malicious
resource pack can ship a TrueType font whose hinting bytecode triggers an out-of-bounds write inside
FreeType when Minecraft renders a glyph, turning a server resource pack into native code execution.

FontGuard never patches FreeType (a Java mod cannot). Instead it removes the input: any font file from a
resource pack you have not explicitly trusted is replaced with an empty glyph provider, so the bytes are
never opened by FreeType at all. The rest of the pack (models, textures, sounds, language files) keeps
working normally.

## How it works

```
resource pack loads
   │
   ├─ FontManager reads font/*.json
   │      └─ TrueTypeGlyphProviderDefinition#unpack()   ← mixin hook
   │             ├─ pack trusted   → original loader (font loads normally)
   │             └─ pack untrusted → EmptyGlyphProvider (font bytes never opened)
   │
   └─ everything else in the pack loads untouched
```

- Blocked formats: `.ttf`, `.otf`, `.ttc`, `.otc` (every container FreeType can parse).
- Vanilla's own fonts and FontGuard's resources are trusted by default and never prompt.
- You can preview a pack without launching the game with the bundled CLI (`scan`, `trust`, `list`, `revoke`).

## First run

The first time a pack with fonts is seen, a pause-style prompt appears:

- **Deny** (default, also Esc) — fonts stay blocked, you are asked again next launch.
- **Allow once** — fonts load for this session only.
- **Always trust** — the font fingerprint is stored in `config/fontguard-trust.json`.

Trust is keyed by a SHA-256 fingerprint over **all font files in the pack**, so if any font changes the
pack is re-prompted. Trusts are portable between the game and the CLI.

## Configuration

`config/fontguard.json`:

```json
{
  "version": 1,
  "enabled": true,
  "chatNotice": true,
  "promptOnJoin": true,
  "blockedFormats": ["ttf", "otf", "ttc", "otc"]
}
```

Logs: `logs/fontguard.log`. Trust store: `config/fontguard-trust.json`.

## Supported versions

Every Minecraft release in the affected range **1.20.5 – 1.21.11** is supported on Fabric.
NeoForge is available for **1.20.6 – 1.21.11** (NeoForge 20.5 never published the ModDevGradle
metadata needed to build against it).

| Loader | Versions |
| --- | --- |
| Fabric | 1.20.5, 1.20.6, 1.21, 1.21.1, 1.21.2, 1.21.3, 1.21.4, 1.21.5, 1.21.6, 1.21.7, 1.21.8, 1.21.9, 1.21.10, 1.21.11 |
| NeoForge | 1.20.6, 1.21, 1.21.1, 1.21.2, 1.21.3, 1.21.4, 1.21.5, 1.21.6, 1.21.7, 1.21.8, 1.21.9, 1.21.10, 1.21.11 |

Pick the file whose name contains your Minecraft version and loader.

## What it does not do

- It is not an official patch and does not fix FreeType itself.
- It cannot protect you if you click **Always trust** on a malicious pack.
- It only covers the font loading path; a future vulnerability in another asset type is out of scope.
- Minecraft 1.20.4 and older do not use FreeType and do not need this mod. 26.1+ ships a patched
  FreeType, so the mod there is defense in depth only.

## Safety

This project contains no exploit code, no malicious fonts and no proof-of-concept payloads. The test
fixtures are a few bytes long and only exercise detection, fingerprinting and blocking.

## License

MIT.
