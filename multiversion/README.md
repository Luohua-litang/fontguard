# FontGuard 多版本工程（1.20.5 – 1.21.11）

同一份源码（仓库根目录 `mcshared/` + `common/`）为每个受影响的 Minecraft 正式版各生成一个独立 Gradle 工程，
分别产出 Fabric 与 NeoForge 的 jar。

## 为什么不是 Stonecutter 单工程

原计划用 Stonecutter 的条件编译。实际验证发现真正的版本差异只有两处**类型改名**，用「共享源码 + 小型兼容层 + 每版本独立构建脚本」更稳：

- 28 个子项目塞进一个 Gradle build 需要 Loom 与 ModDevGradle 共存，且 NeoForge 各版本的元数据规则不同；
- 独立工程可以给每个版本锁定各自的 Loom / ModDevGradle / Loader 版本，互不干扰；
- 源码仍然只有一份，版本差异集中在两个 20 行的兼容类里。

## 版本矩阵

| MC | Fabric jar | NeoForge | 备注 |
| --- | --- | --- | --- |
| 1.20.5 | ✅ | ❌ 不支持 | NeoForge 20.5.x 没有发布 `moddev-config.json`/`module` 元数据，MDG 0.1.131 / 1.0.23 / 2.0.107 全部无法构建（已验证）；Fabric 正常 |
| 1.20.6 | ✅ | 20.6.144 | |
| 1.21 | ✅ | 21.0.167 | |
| 1.21.1 | ✅ | 21.1.268 | 最早完成真机验证 |
| 1.21.2 | ✅ | 21.2.1-beta | NeoForge 该版本只有 beta |
| 1.21.3 | ✅ | 21.3.100 | |
| 1.21.4 | ✅ | 21.4.161 | |
| 1.21.5 | ✅ | 21.5.101 | |
| 1.21.6 | ✅ | 21.6.20-beta | NeoForge 该版本只有 beta |
| 1.21.7 | ✅ | 21.7.25-beta | NeoForge 该版本只有 beta |
| 1.21.8 | ✅ | 21.8.57 | |
| 1.21.9 | ✅ | 21.9.16-beta | 渲染重写：`GlyphInfo` → `UnbakedGlyph` |
| 1.21.10 | ✅ | 21.10.64 | |
| 1.21.11 | ✅ | 21.11.48 | `ResourceLocation` → `Identifier` |

**构建结果：Fabric 14/14，NeoForge 13/14（共 27 个 jar，见 `dist/multiversion/`）。**

## 目录结构

```
multiversion/
├── generate_fabric.py        生成 14 个 Fabric 工程
├── generate_neoforge.py      生成 14 个 NeoForge 工程
├── fabric/<mc>/              settings/build + fabric.mod.json + mixin 配置
└── neoforge/<mc>/            settings/build + neoforge.mods.toml + mixin 配置
```

源码仍然来自：

```
common/                      纯 Java 核心
mcshared/                    与加载器无关的 MC 代码
mcshared/compat/glyph-old/   GlyphProvider#getGlyph 返回 GlyphInfo（≤1.21.8）
mcshared/compat/glyph-new/   GlyphProvider#getGlyph 返回 UnbakedGlyph（≥1.21.9）
mcshared/compat/id-location/ ResourceLocation 版资源 id 帮助类（≤1.21.10）
mcshared/compat/id-identifier/ Identifier 版资源 id 帮助类（1.21.11+）
```

业务代码通过 `McCompat.namespace/path/isBlockedFormat/fontResource` 访问资源 id，因此不再直接依赖被改名的类型；
`EmptyGlyphProvider` 按 glyph 兼容层二选一。

## 重新生成与构建

```bash
python multiversion/generate_fabric.py
python multiversion/generate_neoforge.py

# 单个版本
cd multiversion/fabric/1.21.8 && ./gradlew build
cd multiversion/neoforge/1.21.8 && ./gradlew build
```

Gradle 版本要求：

- Loom 1.9.2 / 1.10.5：Gradle 8.12 即可；
- Loom 1.11+ / 1.13+、ModDevGradle 2.0.149：**Gradle ≥ 8.14**（本仓库 wrapper 已升级到 8.14.3）。

Loom 1.13 默认不再生成 mixin refmap，生成器里显式设置了 `useLegacyMixinAp = true`；
已验证 1.21.9–1.21.11 的 jar 内含 `fontguard.refmap.json` 且 `unpack` 映射为
`Lnet/minecraft/class_8557;method_51734()Lcom/mojang/datafixers/util/Either;`。

## 验证口径

- **编译通过**：14 × 2 个工程全部 `BUILD SUCCESSFUL`；
- **Mixin 目标校验**：编译期即引用 `TrueTypeGlyphProviderDefinition`，若该类型/方法在某版本被改名会直接编译失败；
  Fabric 侧另外检查 jar 内 refmap 是否把 `unpack` 映射到 intermediary；
- **运行期**：只有 1.21.1（NeoForge）做过真实客户端 + 专用服务端的端到端验证（见 `docs/TEST_REPORT.md`），
  其余版本是编译级保证，未逐版本进游戏。

## 已知注意事项

- NeoForge 1.20.5 / 1.21.2 / 1.21.6 / 1.21.7 / 1.21.9 官方只发布了 beta，jar 依赖对应的 beta 版本；
- 1.21.9+ 的 jar 使用 `UnbakedGlyph`，不能与旧版本混用；
- 1.21.11+ 的 jar 使用 `Identifier`，不能与旧版本混用；
- 各版本 jar 的 `fabric.mod.json` / `neoforge.mods.toml` 里的版本范围由生成器按目标版本写入。
