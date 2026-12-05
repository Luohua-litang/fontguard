"""Generates one Gradle project per Minecraft version for the multi-version build.

The mod source is shared (repo-root `mcshared` + `common`); each generated project only carries
loader metadata and the version specific build script. This keeps 14 Fabric (and later 14 NeoForge)
jars building from a single source of truth.
"""
from __future__ import annotations

import json
import shutil
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
MV = ROOT / "multiversion"
WRAPPER = ROOT / "gradle" / "wrapper"

# (minecraft version, loom version, fabric loader version)
FABRIC = [
    ("1.20.5", "1.9.2", "0.16.10"),
    ("1.20.6", "1.9.2", "0.16.10"),
    ("1.21", "1.9.2", "0.16.10"),
    ("1.21.1", "1.9.2", "0.16.10"),
    ("1.21.2", "1.10.5", "0.16.10"),
    ("1.21.3", "1.10.5", "0.16.10"),
    ("1.21.4", "1.10.5", "0.16.10"),
    ("1.21.5", "1.11.8", "0.16.10"),
    ("1.21.6", "1.11.8", "0.16.10"),
    ("1.21.7", "1.11.8", "0.16.10"),
    ("1.21.8", "1.11.8", "0.16.10"),
    ("1.21.9", "1.13.4", "0.20.1"),
    ("1.21.10", "1.13.4", "0.20.1"),
    ("1.21.11", "1.13.4", "0.20.1"),
]

SETTINGS = """pluginManagement {{
    repositories {{
        maven {{ name = 'Fabric'; url = uri('https://maven.fabricmc.net/') }}
        mavenCentral()
        gradlePluginPortal()
    }}
}}

rootProject.name = 'fontguard-fabric-{mc}'
"""

def compat_dirs(mc: str) -> tuple[str, str]:
    """GlyphInfo->UnbakedGlyph in 1.21.9, ResourceLocation->Identifier in 1.21.11."""
    parts = [int(part) for part in mc.split(".")] + [0, 0]
    version = tuple(parts[:3])
    glyph = "glyph-new" if version >= (1, 21, 9) else "glyph-old"
    ident = "id-identifier" if version >= (1, 21, 11) else "id-location"
    return glyph, ident


BUILD = """plugins {{
    id 'fabric-loom' version '{loom}'
}}

version = '1.0.0'
group = 'dev.fontguard'

base {{
    archivesName = 'fontguard-fabric-{mc}'
}}

repositories {{
    mavenCentral()
}}

dependencies {{
    minecraft "com.mojang:minecraft:{mc}"
    mappings loom.officialMojangMappings()
    modImplementation "net.fabricmc:fabric-loader:{loader}"
}}

sourceSets {{
    main {{
        java {{
            srcDirs = [
                    'src/main/java',
                    '../../../mcshared/src/main/java',
                    '../../../mcshared/compat/{glyph}/java',
                    '../../../mcshared/compat/{ident}/java',
                    '../../../common/src/main/java'
            ]
        }}
        resources {{
            srcDirs = ['src/main/resources']
        }}
    }}
}}

loom {{
    mixin {{
        defaultRefmapName = 'fontguard.refmap.json'
        // Loom 1.13 no longer generates the refmap by default; without it the mixin would target
        // named members at runtime and fail to apply in production.
        useLegacyMixinAp = true
    }}
}}

java {{
    sourceCompatibility = JavaVersion.VERSION_21
    targetCompatibility = JavaVersion.VERSION_21
}}

tasks.withType(JavaCompile).configureEach {{
    options.release = 21
    options.encoding = 'UTF-8'
}}

processResources {{
    inputs.property 'version', project.version
    filesMatching('fabric.mod.json') {{
        expand 'version': project.version
    }}
}}
"""

MOD_JSON = """{{
  "schemaVersion": 1,
  "id": "fontguard",
  "version": "${{version}}",
  "name": "FontGuard",
  "description": "Blocks untrusted resource-pack fonts before they reach FreeType (minecraft2shell mitigation).",
  "authors": [
    "FontGuard contributors"
  ],
  "license": "MIT",
  "icon": "assets/fontguard/icon.png",
  "environment": "*",
  "entrypoints": {{
    "main": [
      "dev.fontguard.fabric.FontGuardFabricCommon"
    ],
    "client": [
      "dev.fontguard.fabric.FontGuardFabric"
    ]
  }},
  "mixins": [
    "fontguard.mixins.json"
  ],
  "depends": {{
    "fabricloader": ">=0.16.0",
    "minecraft": "~{mc}",
    "java": ">=21"
  }}
}}
"""

MIXINS = """{
  "required": true,
  "minVersion": "0.8.7",
  "package": "dev.fontguard.mc.mixin",
  "compatibilityLevel": "JAVA_21",
  "refmap": "fontguard.refmap.json",
  "client": [
    "TrueTypeGlyphProviderDefinitionMixin",
    "MinecraftTickMixin"
  ],
  "injectors": {
    "defaultRequire": 1
  }
}
"""


def write(path: Path, text: str) -> None:
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(text, encoding="utf-8", newline="\n")


def project(mc: str, loader: str, loom: str) -> Path:
    directory = MV / "fabric" / mc
    write(directory / "settings.gradle", SETTINGS.format(mc=mc))
    write(directory / "build.gradle", BUILD.format(mc=mc, loom=loom, loader=loader, glyph=compat_dirs(mc)[0], ident=compat_dirs(mc)[1]))
    write(directory / "src/main/resources/fabric.mod.json", MOD_JSON.format(mc=mc))
    write(directory / "src/main/resources/fontguard.mixins.json", MIXINS)

    for name in ("gradlew", "gradlew.bat"):
        shutil.copyfile(ROOT / name, directory / name)
    (directory / "gradle" / "wrapper").mkdir(parents=True, exist_ok=True)
    for name in ("gradle-wrapper.jar", "gradle-wrapper.properties"):
        shutil.copyfile(WRAPPER / name, directory / "gradle" / "wrapper" / name)

    icon = ROOT / "neoforge/src/main/resources/assets/fontguard/icon.png"
    target = directory / "src/main/resources/assets/fontguard/icon.png"
    target.parent.mkdir(parents=True, exist_ok=True)
    shutil.copyfile(icon, target)
    return directory


def main() -> int:
    for mc, loom, loader in FABRIC:
        project(mc, loader, loom)
        print(f"fabric {mc} (loom {loom}, loader {loader})")
    print(json.dumps({"fabric": len(FABRIC)}, ensure_ascii=False))
    return 0


if __name__ == "__main__":
    sys.exit(main())
