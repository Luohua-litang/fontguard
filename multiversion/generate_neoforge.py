"""Generates one NeoForge Gradle project per Minecraft version (1.20.5 - 1.21.11).

Same idea as generate_fabric.py: one shared source tree, per-version loader metadata.
"""
from __future__ import annotations

import shutil
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
MV = ROOT / "multiversion"
WRAPPER = ROOT / "gradle" / "wrapper"

# (minecraft version, neoforge version)
# 1.20.5 is intentionally absent: NeoForge 20.5.x publishes no moddev-config metadata, so no
# ModDevGradle version can build against it (verified with MDG 0.1.131, 1.0.23 and 2.0.107).
NEOFORGE = [
    ("1.20.5", "20.5.21-beta"),
    ("1.20.6", "20.6.144"),
    ("1.21", "21.0.167"),
    ("1.21.1", "21.1.268"),
    ("1.21.2", "21.2.1-beta"),
    ("1.21.3", "21.3.100"),
    ("1.21.4", "21.4.161"),
    ("1.21.5", "21.5.101"),
    ("1.21.6", "21.6.20-beta"),
    ("1.21.7", "21.7.25-beta"),
    ("1.21.8", "21.8.57"),
    ("1.21.9", "21.9.16-beta"),
    ("1.21.10", "21.10.64"),
    ("1.21.11", "21.11.48"),
]

SETTINGS = """pluginManagement {{
    repositories {{
        maven {{ name = 'NeoForged'; url = uri('https://maven.neoforged.net/releases') }}
        mavenCentral()
        gradlePluginPortal()
    }}
}}

rootProject.name = 'fontguard-neoforge-{mc}'
"""

def compat_dirs(mc: str) -> tuple[str, str]:
    """GlyphInfo->UnbakedGlyph in 1.21.9, ResourceLocation->Identifier in 1.21.11."""
    parts = [int(part) for part in mc.split(".")] + [0, 0]
    version = tuple(parts[:3])
    glyph = "glyph-new" if version >= (1, 21, 9) else "glyph-old"
    ident = "id-identifier" if version >= (1, 21, 11) else "id-location"
    return glyph, ident


BUILD = """plugins {{
    id 'java'
    id 'net.neoforged.moddev' version '{mdg}'
}}

neoForge {{
    version = '{neoforge}'
    mods {{
        fontguard {{
            sourceSet sourceSets.main
        }}
    }}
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

dependencies {{
    compileOnly('net.fabricmc:sponge-mixin:0.15.2+mixin.0.8.7') {{
        transitive = false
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
    filesMatching('META-INF/neoforge.mods.toml') {{
        expand 'version': project.version
    }}
}}

jar {{
    archiveBaseName = 'fontguard-neoforge-{mc}'
    manifest {{
        attributes(
                'Implementation-Title': 'FontGuard (NeoForge {mc})',
                'Implementation-Version': project.version
        )
    }}
}}
"""

MODS_TOML = '''modLoader = "javafml"
loaderVersion = "[1,)"
license = "MIT"

[[mods]]
modId = "fontguard"
version = "${version}"
displayName = "FontGuard"
authors = "FontGuard contributors"
description = \'\'\'
Blocks untrusted resource-pack fonts before they reach FreeType.
Targets the minecraft2shell vulnerability (FreeType TrueType hinting out-of-bounds write).
\'\'\'

[[mixins]]
config = "fontguard.mixins.json"
'''

MIXINS = """{
  "required": true,
  "minVersion": "0.8.7",
  "package": "dev.fontguard.mc.mixin",
  "compatibilityLevel": "JAVA_21",
  "client": [
    "TrueTypeGlyphProviderDefinitionMixin",
    "MinecraftTickMixin"
  ],
  "injectors": {
    "defaultRequire": 1
  }
}
"""

ENTRYPOINT = """package dev.fontguard.neoforge;

import com.mojang.logging.LogUtils;

import dev.fontguard.mc.FontGuardClient;

import net.neoforged.fml.common.Mod;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.fml.loading.FMLPaths;

import org.slf4j.Logger;

@Mod("fontguard")
public final class FontGuardNeoForge {

    private static final Logger LOGGER = LogUtils.getLogger();

    public FontGuardNeoForge() {
        if (isClient()) {
            FontGuardClient.bootstrap(FMLPaths.GAMEDIR.get());
            LOGGER.info("[FontGuard] client guard ready");
        } else {
            LOGGER.info("[FontGuard] dedicated server: no client fonts are rendered here, guard is a no-op");
        }
    }

    /**
     * NeoForge 21.9 replaced the public {@code dist} field with {@code getDist()}. Reflection keeps
     * one source file compiling against both APIs.
     */
    private static boolean isClient() {
        try {
            Object dist = FMLEnvironment.class.getMethod("getDist").invoke(null);
            return "CLIENT".equals(String.valueOf(dist));
        } catch (ReflectiveOperationException ignored) {
            try {
                Object dist = FMLEnvironment.class.getField("dist").get(null);
                return "CLIENT".equals(String.valueOf(dist));
            } catch (ReflectiveOperationException e) {
                return false;
            }
        }
    }
}
"""


def write(path: Path, text: str) -> None:
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(text, encoding="utf-8", newline="\n")


def mdg_for(mc: str) -> str:
    parts = [int(part) for part in mc.split(".")] + [0, 0]
    version = tuple(parts[:3])
    return "1.0.23" if version == (1, 20, 5) else ("2.0.149" if version >= (1, 21, 5) else "2.0.107")


def project(mc: str, neoforge: str) -> Path:
    directory = MV / "neoforge" / mc
    write(directory / "settings.gradle", SETTINGS.format(mc=mc))
    # ModDevGradle 2.0.107 is the version validated against NeoForge 21.1; newer NeoForge releases
    # may need a newer plugin, which shows up as a configuration error and gets pinned per version.
    write(directory / "build.gradle", BUILD.format(mc=mc, neoforge=neoforge, mdg=mdg_for(mc), glyph=compat_dirs(mc)[0], ident=compat_dirs(mc)[1]))
    write(directory / "src/main/resources/META-INF/neoforge.mods.toml", MODS_TOML)
    write(directory / "src/main/resources/fontguard.mixins.json", MIXINS)
    write(directory / "src/main/java/dev/fontguard/neoforge/FontGuardNeoForge.java", ENTRYPOINT)

    icon = ROOT / "neoforge/src/main/resources/assets/fontguard/icon.png"
    target = directory / "src/main/resources/assets/fontguard/icon.png"
    target.parent.mkdir(parents=True, exist_ok=True)
    shutil.copyfile(icon, target)

    for name in ("gradlew", "gradlew.bat"):
        shutil.copyfile(ROOT / name, directory / name)
    (directory / "gradle" / "wrapper").mkdir(parents=True, exist_ok=True)
    for name in ("gradle-wrapper.jar", "gradle-wrapper.properties"):
        shutil.copyfile(WRAPPER / name, directory / "gradle" / "wrapper" / name)
    return directory


def main() -> int:
    for mc, neoforge in NEOFORGE:
        project(mc, neoforge)
        print(f"neoforge {mc} <- {neoforge}")
    return 0


if __name__ == "__main__":
    sys.exit(main())
