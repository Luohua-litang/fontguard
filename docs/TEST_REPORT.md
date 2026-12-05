# FontGuard 测试报告

日期：2026-12-05
环境：Windows 11 · JDK 21.0.13 (Eclipse Adoptium) · Gradle 8.12 · **无外网**（Maven Central / Fabric / NeoForged / 阿里云镜像全部超时）

## 1. 结论摘要

| 项目 | 结果 | 说明 |
| --- | --- | --- |
| `:common:selfTest` | **42 / 42 通过** | 核心逻辑：扫描、指纹、信任库、策略、JSON、文案 |
| `:neoforge:runHarness` | **13 / 13 通过** | 真实 Minecraft `MultiPackResourceManager` + 真实目录资源包 |
| `:neoforge:build` | 成功 | 产出可安装 jar |
| `:cli:jar` | 成功 | 产出可执行 CLI jar |
| 原版 1.21.1 客户端 jar 扫描 | 0 个字体，CLEAN | 无误报；原版确实不含 TTF |
| 合成资源包扫描（ttf/otf/ttc） | 识别 3 个，指纹稳定 | 同一包两次扫描指纹一致 |
| `:fabric:build`（Loom 1.9.2） | **成功** | 经本机代理联网下载依赖；`remapJar` 完成，产出可安装 jar |
| Fabric 字节码 remap 检查 | 通过 | mixin 目标/调用均为 intermediary，refmap 正确生成 |
| 游戏内实际运行 | **未验证** | 本机无法启动 Minecraft 客户端 |

## 2. 复现命令

```powershell
# 全量构建 + 自测 + 集成测试（离线）
$env:JAVA_HOME="C:\Program Files\Eclipse Adoptium\jdk-21.0.13.9-hotspot"
.\gradlew --offline :neoforge:build :common:selfTest :cli:jar

# 集成测试单独跑
.\gradlew --offline :neoforge:runHarness
```

产物：

- `neoforge/build/libs/fontguard-neoforge-1.0.0.jar`
- `cli/build/libs/fontguard-cli.jar`
- `common/build/…`（自测无产物，控制台输出为准）

## 3. 核心自测覆盖（42 项）

- 扫描器：识别 `ttf/otf/ttc/otc`（大小写不敏感）、忽略 `__MACOSX` 与 `.DS_Store`、忽略非字体、目录包与 zip 包一致、排序稳定；
- 指纹：顺序无关、64 位十六进制、空集为 `null`、字节变化即变化；
- 信任库：写入/重载/撤销持久化、损坏文件 fail-closed（视为空）；
- 策略：未知包 BLOCK、入队；`markPrompted` 出队；会话允许 `ALLOW_SESSION`；永久允许写盘并 `ALLOW`；拒绝后不再询问且继续 BLOCK；开关关闭时全部放行；
- 配置：默认全拦、格式大小写不敏感、非字体不拦、文件自动生成；
- JSON：中文/引号/换行/数字/布尔/数组往返；
- 文案：中英双语、`zh_cn` 识别、`null` 语言不崩、占位符替换。

## 4. 集成测试覆盖（13 项）

用真实的 `PathPackResources` + `MultiPackResourceManager`（Minecraft 1.21.1，Mojang 映射）构造资源包，跑真实门禁代码：

```
PASS  resource manager finds custom.ttf
PASS  resource reports the pack id
PASS  scan finds exactly one pack
PASS  scan sees the pack
PASS  scan counts ttf + otf
PASS  scan produces a fingerprint
PASS  scan ignores textures
PASS  scan classifies local file pack
PASS  untrusted pack is blocked
PASS  gate returns an empty provider
PASS  empty provider advertises no glyphs
PASS  trusted pack passes through
PASS  non font passes through
```

重点验证：

1. `ResourceManager.listResourceStacks("font", …)` 的路径语义与我们的过滤条件一致；
2. `Resource.sourcePackId()` 能正确回到包身份；
3. 未信任包得到 `EmptyGlyphProvider`（`getSupportedGlyphs()` 为空）；
4. 信任后 `gate()` 返回 `null`，即交还原版 loader；
5. 非字体路径完全不经过门禁。

## 5. CLI 验证

```
> java -jar fontguard-cli.jar scan <vanilla 1.21.1 client jar>
  字体数 / fonts   : 0
  结论 / verdict   : CLEAN (no fonts)

> java -jar fontguard-cli.jar scan demo-pack.zip
  字体数 / fonts   : 3
  指纹 / fingerprint: efeccd3c2060efab638720e95a6ebfb28f5051a4082a0afea45fc6182624fa7a
  结论 / verdict   : UNTRUSTED

> java -jar fontguard-cli.jar trust demo-pack.zip --label "Demo Pack" --source server
> java -jar fontguard-cli.jar scan demo-pack.zip
  结论 / verdict   : TRUSTED

> java -jar fontguard-cli.jar revoke demo-pack.zip
```

信任库落盘格式（可读、可手改）：

```json
{
  "version": 1,
  "entries": [
    {
      "fingerprint": "efeccd3c…",
      "packId": "file/demo-pack.zip",
      "label": "Demo Pack",
      "source": "server",
      "addedAt": "2026-12-05T01:32:58.865881400Z"
    }
  ]
}
```

## 6. Fabric 构建验证

```
Fabric Loom: 1.9.2
> Task :compileJava
> Task :remapJar
BUILD SUCCESSFUL in 1m 29s
```

产物 `fabric/build/libs/fontguard-fabric-1.0.0.jar`（61 KB）检查：

1. `fabric.mod.json` 的 `${version}` 已展开为 `1.0.0`，入口点、icon、mixin 配置齐全；
2. `fontguard.mixins.json` 声明了 refmap，`client` 列表包含两个 mixin；
3. `fontguard.refmap.json` 正确映射：

```json
{
  "mappings": {
    "dev/fontguard/mc/mixin/MinecraftTickMixin": {
      "tick": "Lnet/minecraft/class_310;method_1574()V"
    },
    "dev/fontguard/mc/mixin/TrueTypeGlyphProviderDefinitionMixin": {
      "unpack": "Lnet/minecraft/class_8557;method_51734()Lcom/mojang/datafixers/util/Either;"
    }
  }
}
```

4. 打好的 mixin 字节码已 remap：

```
checkcast net/minecraft/class_8557
invokevirtual net/minecraft/class_8557.comp_1524:()Lnet/minecraft/class_2960;
invokestatic dev/fontguard/mc/FontGuardClient.gate:(Lnet/minecraft/class_3300;Lnet/minecraft/class_2960;)Lnet/minecraft/class_390;
invokeinterface net/minecraft/class_389$class_8539.load:(Lnet/minecraft/class_3300;)Lnet/minecraft/class_390;
```

说明 `unpack` 注入点、`location()` 取值、`Loader#load` 回退、`Minecraft#tick` 注入都被正确重映射，Fabric 端不存在“命名对不上导致 Mixin 静默失败”的常见问题。

## 8. 真实客户端验证（NeoForge 1.21.1，2026-12-05）

在真实的 HMCL 隔离实例（`C:\Program Files\HMCL\.minecraft\versions\dev`，NeoForge 21.1.268 客户端）上完成了端到端验证。

环境：

- 服务端：`runServer`，NeoForge 21.1.209 + MC 1.21.1，`127.0.0.1:25566`
- 客户端：NeoForge 客户端 + `fontguard-neoforge-1.21.1-1.0.0.jar`
- 资源包：服务端 `resource-pack=` 下发，本地 HTTP（8000 端口）托管，内含 1 个真实 TTF

验证结果：

| 检查 | 证据 | 结果 |
| --- | --- | --- |
| 服务端装载模组 | `Mod List: FontGuard 1.0.0`，日志 `dedicated server: … no-op` | 通过 |
| 客户端 Mixin 生效 | `fontguard.log`: `font mixin verified on TrueTypeGlyphProviderDefinition` | 通过 |
| 服务器资源包下发 | `ResourceManager: … server/00000000/5a1e0c3e-…`；HTTP `GET /fontguard-testpack.zip 200` | 通过 |
| 拦截字体 | `fontguard.log`: `blocked 1 font file(s) from pack server/… (cce032bf4b7561e4)` | 通过 |
| 弹窗 UI | 标题「发现未信任的字体」、来源「服务器下发」、文件 `assets/demo/font/test.ttf`、指纹 `cce032bf4b7561e4`、按钮「拒绝 / 仅本次允许 / 永久信任」 | 通过 |
| 永久信任 → 自动重载 | `Reloading ResourceManager` 紧接着 allow 日志；无 `Failed to load builder` / `not in TTF` 错误，字体实际生效 | 通过 |
| 信任落盘 | `config/fontguard-trust.json` 含 `fingerprint=cce032bf…`、`source=server` | 通过 |
| 拒绝分支 | 日志只记录 `blocked …`，不触发重载，`fontguard-trust.json` 不生成，文字回退 unifont 仍可读 | 通过 |
| 仅本次允许分支 | 日志 `scope session`，立即重载、字体生效，`fontguard-trust.json` 不生成（仅内存） | 通过 |
| 友好名称 | 信任决策时记录 `label=世界指定资源包`，不再写内部 pack id | 通过 |
| 游戏内指纹 = CLI 指纹 | 两边均为 `cce032bf4b7561e40554f15c80b98c22878a4b64e44ddcd4a7b75744a140f72b` | 通过 |

过程中发现并修复的真实问题：

1. **`Compress-Archive` 生成反斜杠 zip 条目**（`assets\minecraft\font\default.json`），Minecraft 只认 `/`，导致测试包在游戏内是空包 —— 用 Python `zipfile` 重建；
2. **字体路径重复 `font/`**：`ResourceManager#listResourceStacks("font")` 返回的 path 已含目录前缀，实现又拼了一次 → 显示 `assets/demo/font/font/test.ttf`，且**游戏内指纹与 CLI 不一致**；已修正并加两条回归断言（harness 13 → 15 项）；
3. **`resource-pack-id` 必须是 UUID**：填任意字符串会让服务端静默不下发包；
4. 聊天消息重复前缀 `[FontGuard] FontGuard:`、信任库 `label` 存的是内部 pack id、弹窗提示文字压按钮 —— 均已修。

## 9. 未验证 / 风险点

| 风险 | 说明 | 建议 |
| --- | --- | --- |
| Fabric 端游戏内未验证 | Fabric 字节码/refmap 已验证正确，但没有在真实 Fabric 客户端里跑过 | 用 Fabric 客户端连 Fabric 服务端复现行 8 的流程 |
| 其他版本 | 只在 1.21.1 上验证；1.20.5–1.21.11 之间的映射/类名可能有差异 | 换版本时先 `./gradlew build` 看编译，再进游戏看 `fontguard.log` |
| 服务端行为 | 仅打印日志，已验证 | 无需验证 |

## 10. 建议的进游戏验收步骤

1. 装 `fontguard-neoforge-1.21.1-1.0.0.jar`（或 Fabric 版），启动 1.21.1；
2. 检查 `logs/fontguard.log` 有 `FontGuard initialised`；
3. 在 `resourcepacks/` 放一个带 `.ttf` 的测试包（或用 CLI 先 `scan` 确认它 UNTRUSTED），F3+T；
4. 预期：聊天栏提示被拦 → 约 2 秒后弹窗 → 默认「拒绝」；
5. 点「拒绝」→ 字体无效、包的其他内容正常；退出重进会再问一次；
6. 点「永久信任」→ 立即重载，字体生效，`config/fontguard-trust.json` 多一条；
7. 删除该 entry，F3+T 重现弹窗。

## 11. 多版本移植（1.20.5 – 1.21.11）

为全部 14 个受影响正式版各构建了独立工程（见 `multiversion/`），共享同一份源码。

结果：

| 加载器 | 成功 | 失败 | 说明 |
| --- | --- | --- | --- |
| Fabric | 14 / 14 | - | 1.20.5 – 1.21.11 全部 `BUILD SUCCESSFUL` |
| NeoForge | 13 / 14 | 1.20.5 | NeoForge 20.5.x 未发布 `moddev-config.json`/`module`，MDG 0.1.131 / 1.0.23 / 2.0.107 均无法构建 |

产物：`dist/multiversion/<mc>/`，共 27 个 jar。

过程中处理的版本差异：

1. **1.21.9 渲染重写**：`GlyphProvider#getGlyph` 返回类型从 `GlyphInfo` 改为 `UnbakedGlyph` → `mcshared/compat/glyph-old|glyph-new`；
2. **1.21.11 类型改名**：`ResourceLocation` → `Identifier` → `mcshared/compat/id-location|id-identifier` + `McCompat` 帮助类；
3. **NeoForge 21.9+**：`FMLEnvironment.dist` 字段改为 `getDist()` → 入口改为反射判断端侧，一份源码兼容两代 API；
4. **Loom 1.13**：默认不再生成 mixin refmap → 显式 `useLegacyMixinAp = true`，已验证 1.21.9–1.21.11 的 refmap 正确映射 `unpack`；
5. **Gradle 8.12 → 8.14.3**：Loom 1.11+ / MDG 2.0.149 的最低要求。

验证口径：编译通过 + refmap 校验；仅 1.21.1 做过真机端到端验证，其余版本未逐版本进游戏。
