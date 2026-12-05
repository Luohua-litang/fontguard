# FontGuard / 字体守卫

针对 **minecraft2shell**（Minecraft 资源包字体 → FreeType 内存越界写 → 原生代码执行）的**客户端缓解模组**。

> 一句话：在字体字节进入 FreeType 之前就把不需要的字体拦掉，只加载你亲口允许过的资源包字体；资源包的模型、贴图、音效、语言文件照常工作。

- 支持加载器：**NeoForge 21.1.x**、**Fabric 1.21.1**（两个 jar 均已构建）
- 目标版本：**Minecraft 1.21.1**（1.20.5 – 1.21.11 都处于未修复区间，思路相同）
- 许可证：MIT

---

## 1. 它防的是什么

[bikini/minecraft2shell](https://github.com/bikini/minecraft2shell) 公开的利用链：

1. 服务器给你一个资源包，里面带特制 `.ttf`；
2. 资源包的 `font/*.json` 用 `"type": "ttf"` 引用它；
3. Minecraft 把字体字节交给 LWJGL / FreeType 渲染；
4. **TrueType hinting 字节码**在 FreeType 里触发越界写，攻击者借此劫持控制流，在客户端进程内执行任意代码。

根因是 FreeType（[#1419](https://gitlab.freedesktop.org/freetype/freetype/-/work_items/1419)，同源漏洞在 Firefox 是 CVE-2026-10701），FreeType 2.15.0 修复。

| 版本 | 状态 |
| --- | --- |
| 1.20.4 及更早 | 不受影响（用 stb_truetype，不支持 hinting） |
| 1.20.5 – 1.21.11 | FreeType 2.13.2，**未修复**；原始 PoC 打不通，但同类变种不能排除 |
| 26.1+ / 26.3 / 26.4-pre-1 | Mojang 已换 FreeType 2.15.0，已修复 |

**所以 FontGuard 主要服务于 1.20.5 – 1.21.11 这段“官方还没管”的版本。**

## 2. 它怎么防（不碰 FreeType，只掐输入）

纯 Java 模组没法原地修 FreeType 的 C 代码，所以 FontGuard 的做法是**让恶意字体永远到不了 FreeType**：

```
资源包加载
   │
   ├─ FontManager 解析 font/*.json
   │      │
   │      └─ TrueTypeGlyphProviderDefinition.unpack()   ← Mixin 在这里接管
   │             │
   │             ├─ 包已信任 ──→ 原来的 loader（正常加载字体）
   │             └─ 包未信任 ──→ EmptyGlyphProvider（零字形，字体字节根本不会被 open）
   │
   └─ 其余资源（模型/贴图/声音/lang）完全不受影响
```

- 拦截点：`TrueTypeGlyphProviderDefinition#unpack`，这是 1.20.5+ 所有 TTF 字体的唯一入口；
- 被拦的字体返回一个**空 GlyphProvider**，游戏自动回退到原版位图字体 / Unifont，界面不会花；
- 支持拦截的格式：`ttf`、`otf`、`ttc`、`otc`（FreeType 会解析的全部容器格式）；
- 原版 `minecraft` 资源包和 FontGuard 自身资源视为可信，不会触发询问（原版其实不含 TTF，所以正常游戏零打扰）。

### 信任指纹

- 指纹 = **该资源包内所有字体文件的 SHA-256 合集**（按路径排序后哈希 `路径 + 文件哈希 + 大小`）；
- 不哈希整个 zip，因为不同加载器包装方式不同、游戏内也拿不到统一的包文件路径；
- 只要包里任何一个字体文件变了，指纹就变 → **包更新后会重新问你**，这是有意的；
- 信任库：`config/fontguard-trust.json`，纯文本，可手改、可删除。

## 3. 安装

### NeoForge 1.21.1

```
dist/fontguard-neoforge-1.21.1-1.0.0.jar
```

丢进 `.minecraft/mods/` 即可，需要 NeoForge 21.1.x。构建产物原始路径是 `neoforge/build/libs/fontguard-neoforge-1.0.0.jar`。

### Fabric 1.21.1

```
dist/fontguard-fabric-1.21.1-1.0.0.jar
```

丢进 `.minecraft/mods/`，需要 Fabric Loader ≥ 0.16.0（不依赖 Fabric API）。

源码在 `fabric/`，是独立 Gradle 工程；重新构建：

```bash
cd fabric
./gradlew build
# 产物：fabric/build/libs/fontguard-fabric-1.0.0.jar
```

### 服务端

可以装，但**没有任何防护作用**（服务端不渲染字体），只会在日志里打印一行提示。真正的防护永远在客户端。

## 4. 玩家会看到什么

1. 进服 / 启用带字体的资源包后，资源包重新加载；
2. 字体被暂时拦下，聊天栏出现一行 `[FontGuard] ...`；
3. 约 2 秒后弹出**暂停式确认框**（默认按钮是「拒绝」，按 Esc 也是拒绝）：

```
        发现未信任的字体
  资源包「XXX」包含 2 个字体文件。……
  ─────────────────────────────
  资源包：XXX
  来源：服务器下发
  文件：assets/xxx/font/a.ttf, ...
  字体指纹：daba5b9390422bd7
        [ 拒绝 ] [ 仅本次允许 ] [ 永久信任 ]
```

4. 点「允许」→ 立即重新加载资源包，字体生效；「永久信任」会写进信任库；
5. 点「拒绝」→ 字体保持禁用，**本次游戏不再追问**，下次启动会再问一次；
6. 同一时间有多个包时，会依次弹窗（标题下方会显示剩余数量）。

## 5. 配置

`config/fontguard.json`（首次启动自动生成）：

```json
{
  "version": 1,
  "enabled": true,
  "chatNotice": true,
  "promptOnJoin": true,
  "blockedFormats": ["ttf", "otf", "ttc", "otc"]
}
```

| 字段 | 说明 |
| --- | --- |
| `enabled` | 总开关。改成 `false` 等于放弃防护，仅建议临时排查问题 |
| `chatNotice` | 拦截时是否在聊天栏提示 |
| `promptOnJoin` | 是否弹确认框（关掉就只拦截、不询问） |
| `blockedFormats` | 要拦的字体容器格式，默认全拦；只填 `ttf` 会放过 otf/ttc/otc |

`config/fontguard-trust.json`（信任库）：

```json
{
  "version": 1,
  "entries": [
    {
      "fingerprint": "daba5b93...55e06",
      "packId": "file/demo.zip",
      "label": "Demo Pack",
      "source": "file",
      "addedAt": "2026-12-05T01:40:39Z"
    }
  ]
}
```

删掉某条 entry（或整个文件）→ 下次启动重新询问。`packId` / `label` 只用于显示和排查，判定只看 `fingerprint`。

日志：`logs/fontguard.log`。

## 6. 脱机验证 CLI

`cli/build/libs/fontguard-cli-1.0.0.jar`（也可直接用 `dist/fontguard-cli-1.0.0.jar`）：

```bash
# 扫描一个资源包（zip 或目录），看它有几个字体、指纹是什么、是否已被信任
java -jar fontguard-cli.jar scan path/to/pack.zip

# 机器可读输出
java -jar fontguard-cli.jar scan path/to/pack.zip --json

# 信任某个包（写入 ./fontguard-trust.json）
java -jar fontguard-cli.jar trust path/to/pack.zip --label "我的字体包" --source file

# 查看信任库
java -jar fontguard-cli.jar list

# 撤销（指纹或包路径都行）
java -jar fontguard-cli.jar revoke path/to/pack.zip
```

`scan` 的判定逻辑和游戏内完全一致（同一套 `FontScanner` / `PackFingerprint`），所以可以拿它先看一个可疑包，再决定要不要在游戏里点「允许」。

## 7. 它**不能**做什么（务必知道）

- **不是官方补丁**：它只减少“通过 Minecraft 字体加载路径”的攻击面，不修 FreeType 本身，也不防其他走 FreeType 的程序；
- **不防“你自己点了允许”**：社会工程让你信任一个恶意包，它照样会加载；默认拒绝 + 指纹机制只能降低误点概率；
- **会误伤自定义字体**：服务器用 TTF 做中文/花体字、UI 美化字体，第一次都会被拦（这正是设计目标），需要玩家手动允许；
- **拦截范围是字体文件**：如果将来漏洞改成走别的资源类型（比如着色器、图片解码器），它不管；
- **未覆盖 1.20.4 及更早**：那些版本不需要它；
- **26.1+ 官方已修**：还装它只是纵深防御。

## 8. 构建

需要 **JDK 21**。仓库自带 Gradle Wrapper（8.12）。

```bash
# NeoForge jar + CLI jar + 自测 + 集成测试
./gradlew build

# 只跑测试
./gradlew :common:selfTest          # 42 项核心逻辑自测（无第三方依赖，纯离线）
./gradlew :neoforge:runHarness      # 13 项集成测试：真实 Minecraft ResourceManager + 真实资源包

# Fabric jar（独立工程）
cd fabric && ./gradlew build
```

本机实测：

- NeoForge 侧完全离线可构建（缓存里有 NeoForge 21.1.209 + NeoForm 1.21.1）：
  `./gradlew --offline :neoforge:build :cli:jar :common:selfTest`
- Fabric 侧第一次构建需要联网（下载 Loom 1.9.2 / MC 1.21.1 / 映射 / Loader），之后可 `--offline` 复用缓存。

## 8.5 多版本（1.20.5 – 1.21.11）

`multiversion/` 下为每个受影响版本生成了独立工程，产物在 `dist/multiversion/<mc>/`：

- Fabric：14/14 构建成功；
- NeoForge：13/14（1.20.5 因 NeoForge 未发布 moddev 元数据而不支持）。

详见 [multiversion/README.md](multiversion/README.md) 与测试报告第 11 节。

## 9. 目录结构

```
common/        纯 Java 核心：扫描、指纹、JSON、信任库、策略、文案（零依赖，可单测）
cli/           脱机 CLI，直接内嵌 common 源码，产出可执行 fat jar
mcshared/      与加载器无关的 Minecraft 侧代码：Mixin、空 GlyphProvider、确认界面、门禁逻辑
neoforge/      NeoForge 入口 + neoforge.mods.toml + mixin 配置（已构建）
fabric/        独立 Gradle 工程：Fabric 入口 + fabric.mod.json + mixin 配置（带 refmap）
docs/          测试报告与补充说明
```

## 10. 安全与合规

- 本仓库**不包含**任何 exploit 字体、PoC 代码或可直接触发漏洞的样本；
- 集成测试用的是几个字节的假 `.ttf`，只验证“识别/拦截/指纹”逻辑，不构成武器；
- 代码用途是防御：保护玩家不被服务器下发的资源包攻击。

## 11. 已知限制 / 待办

- **NeoForge 1.21.1 已在真实客户端 + 真实专用服务端上端到端验证通过**（拦截、弹窗、永久信任、自动重载、信任落盘、游戏内指纹与 CLI 一致，详见 [docs/TEST_REPORT.md](docs/TEST_REPORT.md) 第 8 节）；
- Fabric 端只验证到字节码/refmap 正确，还没在真实 Fabric 客户端里跑过；
- 只在 1.21.1 上验证；换版本时可能出现映射差异；
- 无游戏内命令（改信任要编辑 JSON 后 F3+T）；如需 `/fontguard` 命令可以加。
