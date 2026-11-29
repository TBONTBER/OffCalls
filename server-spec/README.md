# OffCalls 服务端开发指南

> 这个目录可以单独复制到一个新的服务端项目里用。服务端只要照本目录实现，OffCalls Android APP 就能直接消费，不需要看 APP 代码。
>
> - **契约来源**：APP 端实现（`ContactJsonParser` / `HttpUrlFetcher` / `SyncEngine` / `ShardPlanner` / `PhoneNormalizer`）。本目录的夹具和号码向量由 APP 仓库的 `ServerSpecConformanceTest` 逐条跑过，APP 行为一变，测试就会失败。
> - **配套文档**：APP 仓库根目录的 `接口文档.md` 从号码簿维护者的角度讲同一份契约，解释更多，还有 nginx 内网托管示例和 Python 生成脚本。复制本目录时建议一起带走。
> - **协议版本**：`schema_version` 1（单文件）和 2（清单 + 分片）。

## 目录

| 路径 | 内容 | 用途 |
|---|---|---|
| `README.md` | 本文：职责边界、规范性要求、实现要点、发布流程、验收 | 开发主文档 |
| `openapi.yaml` | OpenAPI 3.1：3 类 GET 资源、请求头、状态码 | 生成 mock、对接网关、写接口测试 |
| `schemas/*.schema.json` | JSON Schema 2020-12：contact、v1 文件、v2 清单、v2 分片 | 发布前结构校验 |
| `fixtures/` | v1 / v2 / 非法样例，加上 `expectations.json`（APP 对每个样例的解析结果） | 生成器的金标、回归测试 |
| `vectors/phones.json` | 号码标准化向量（输入 → E.164 / 末 7 位 / 能否入库） | 服务端预校验号码时对齐 APP |

---

## 1. 服务端要做什么

**一句话：给每一层号码簿提供一个 HTTPS 地址，APP 用 GET 把全量数据拉走。**

```
                     ┌──────────── 你的服务端 ────────────┐
数据源（DB/CSV/HR） →│ 生成器：校验 → 分片 → 序列化 → 发布 │→ HTTPS 静态资源 ←── GET ── OffCalls APP
                     └────────────────────────────────────┘     （304 / 200）      （用户点"立即同步"）
```

| APP 会做的 | APP 不会做的（服务端无需实现） |
|---|---|
| 对每层配置的 URL 发 `GET` | POST / PUT / DELETE、上报、登录、注册设备 |
| 带 `If-None-Match` / `If-Modified-Since` 做条件请求 | 发送 `Authorization` 头或 Cookie |
| 按 `schema_version` 识别 v1 / v2 | 增量 diff 协议（v2 由 APP 按分片 sha 自行比对） |
| 用户手动触发同步 | 后台定时拉取、推送、WebSocket、回调 |

两层号码簿：**直属层**（本单位）和**行业层**（可达百万条）。APP 里两层各填一个 URL。**JSON 里没有 tier 字段**：同一份文档填在哪个槽，就属于哪一层。tier 只影响 `browsable` 的缺省值。

**推荐架构：生成静态文件。** 数据变了就跑一次生成器，产出静态文件，交给 nginx / Caddy / 对象存储托管。这样 ETag、304、gzip 都由静态服务器自动处理，服务端代码只剩"生成器"。如果一定要动态生成，见 §4.3。

---

## 2. 资源模型

### 2.1 v1：单文件（小层，解压后 ≤ 8 MiB，约 6 万条以内）

```json
{
  "schema_version": 1,
  "generated_at": "2026-05-18T10:00:00Z",
  "contacts": [
    { "id": "c-1", "name": "张三", "organization": "技术中台 / 后端组",
      "phones": ["+8613800001111", "010-12345678 转 8866"], "browsable": true }
  ]
}
```

每次 200 都是该层的**完整名单**，APP 整层替换。删除某人 = 下次文档里不再出现。清空本层 = `"contacts": []`。

### 2.2 v2：清单 + 分片（大层，数万到 100 万条）

APP 里填的是**清单** URL：

```json
{
  "schema_version": 2,
  "generated_at": "2026-10-25T10:00:00Z",
  "shards": [
    { "id": 0, "path": "s/000.json.gz", "sha256": "f450793d…（64 位十六进制）", "count": 2 },
    { "id": 1, "path": "s/001.json",    "sha256": "aa8eeff6…",                   "count": 2 }
  ]
}
```

分片文件：`{ "contacts": [ …与 v1 相同的 contact… ] }`

APP 的同步过程：
1. 对清单发条件请求，没变就是 304，结束。
2. 拿本地存的每片 sha256 与清单对比：sha 变了或新出现的分片才下载；清单里没有的分片从本地删掉。
3. 逐片下载 → 对**解压后**的字节算 SHA-256 并校验 → 每片一个事务替换。
4. 全部完成后才记下清单的 ETag。中途失败的话，下次同步只续传没完成的分片。

**清单 + 全部分片合起来**必须是该层的完整名单。清空本层 = `"shards": []`。

### 2.3 contact 字段

| 字段 | 类型 | 必填 | 规则 |
|---|---|---|---|
| `id` | string | 是 | 非空白。**层内唯一**，跨发布**稳定**（APP 用它算"新增 / 删除"）。改 id 等于删掉一人再新增一人。 |
| `name` | string | 是 | 非空白，不带首尾空格。同一人在多个组织下要发**多条**记录（每个组织一条、各自的 `id`），这几条的 `name` 必须**逐字相同**：来电通知按姓名合并，显示一个人加他的各个组织。 |
| `phones` | string[] | 是 | 至少 1 个**可入库**号码（§5）。不可入库的号码会被丢弃；一个都不剩时整条跳过。 |
| `organization` | string | 否 | 原样显示。按 `/`、`·`、两侧带空格的 ` - ` 切成组织树（正则 `\s*/\s*\|\s*·\s*\|\s+-\s+`）。树根是层本身，每个不同的第 1 段是它的一级子节点：直属层不写本单位名、从一级部门开始，行业层以各单位名开头。不带空格的 `-` 不切。 |
| `browsable` | bool | 否 | 是否进入**浏览集**（支持任意子串模糊搜索和组织树浏览）。缺省时直属层为 `true`、行业层为 `false`。来电识别不受影响。每层最多 20,000 条进浏览集，超出的降级为只能来电识别。 |
| 其他字段 | 任意 | 否 | APP 忽略（`ignoreUnknownKeys`），可以自由附加，比如 `dept_code`。 |

---

## 3. 规范性要求

MUST = 不满足就同步失败或数据错误；SHOULD = 不满足仍能用，但会浪费流量或体验变差。

### 3.1 传输

| # | 级别 | 要求 | 违反后 APP 的表现 |
|---|---|---|---|
| T1 | MUST | 只用 `https://`，证书由**公共 CA** 签发，并下发完整证书链。APP 只信任系统 CA：自签证书和用户自装 CA 都不行。内网部署用 Let's Encrypt DNS-01 签发。 | 网络错误 |
| T2 | MUST | URL（含 query）≤ 2000 字符 | APP 设置页拒绝保存 |
| T3 | MUST | 鉴权只能放 URL 里（query token、难猜路径、预签名 URL），或者只在内网可达。不要依赖 `Authorization`、Cookie、UA、客户端证书。 | 401/403 |
| T4 | MUST | 用正确的状态码表达错误：不存在用 404，拒绝访问用 401/403，故障用 5xx。**不要用 200 返回错误页。** | 200 + HTML 会被当作"数据格式错误" |
| T5 | MUST | 成功只返回 **200**。不要返回 204 / 206。 | 任何 2xx 都会被当作 body 解析，空 body 判为格式错误 |
| T6 | MUST | 分片请求不带条件请求头，必须返回 200 + body。 | 分片返回 304 会被当作错误 |
| T7 | MUST | body 是 UTF-8 编码的**严格 JSON**：没有注释、结尾逗号、单引号、NaN；`schema_version` 必须输出 JSON 数字。 | 格式错误，保留旧数据 |
| T8 | MUST | 大小按**解压后**字节算：根文档（v1 文件 / v2 清单）≤ 8 MiB（8,388,608 B），单个分片 ≤ 4 MiB（4,194,304 B）。 | 超限即中断，提示"数据过大" |
| T9 | SHOULD | 根文档返回 `ETag` 和/或 `Last-Modified`，命中条件请求时回 304（不带 body）。两个头同时出现时按 RFC 9110，以 `If-None-Match` 为准。 | 每次都全量下载 |
| T10 | SHOULD | 开启 gzip：用 `Content-Encoding: gzip`，或直接下发 `.gz` 文件（APP 按 `1f 8b` 魔数自动解压）。 | 流量大，慢链路上可能超时 |
| T11 | SHOULD | 不依赖重定向。https→https 的 3xx 会被自动跟随；跳到 http 一定失败（APP 禁止明文流量）。 | 同步失败 |
| T12 | SHOULD | 单个请求要在超时内送完数据：连接 10 s；读超时 15 s，指两次数据到达之间的最长间隔。 | 网络错误（会重试 1 次） |

APP 的重试策略：5xx 和网络错误重试 1 次（间隔 1 s）；4xx 不重试，提示"URL 无效或访问被拒（错误码 XXX）"。当前片校验失败不会提交；之前已提交的片保留，下一次按摘要续传。

### 3.2 数据

| # | 级别 | 要求 | 违反后 APP 的表现 |
|---|---|---|---|
| D1 | MUST | 根对象有 `schema_version`（1 或 2）。v1 有 `contacts` 数组，v2 有 `shards` 数组。 | 缺字段算格式错误；版本不是 1/2 提示"版本不兼容"。都整批拒绝 |
| D2 | MUST | `shards[].id` 是非负 int32，在清单内唯一；`path` 非空；`sha256` 是 64 位十六进制；`count` 是非负 int32；分片数 ≤ 4096。 | 整个清单判为格式错误 |
| D3 | MUST | `sha256` 是分片**解压后** JSON 字节的 SHA-256（推荐小写）。 | 该分片校验失败，已完成的分片保留，可续传 |
| D4 | MUST | `path` 解析后必须是 https。相对路径按清单 URL 解析；相对路径**自身没有 query 时，会继承清单 URL 的 query**（token 只需配一次）。绝对 URL 原样使用。 | 按格式错误提示；内部原因为分片地址无效 |
| D5 | MUST | `id` 在一层内唯一（v2 跨分片也要唯一），并且跨发布稳定。 | 统计错误、重复显示（未定义行为） |
| D6 | SHOULD | 每条 contact 的 `id`、`name` 非空白，且至少一个号码可入库（§5）。 | 单条被跳过，计入"忽略数"，不影响其他条 |
| D7 | SHOULD | `count` 等于该分片 `contacts` 数组的长度。 | APP 用它估算磁盘空间和进度，填错会估算失真 |
| D8 | SHOULD | 每层 `browsable=true` 的条数 ≤ 20,000。 | 超出部分降级为只能来电识别，并提示 |
| D9 | SHOULD | 每条都填 `organization`：直属层从一级部门开始、不写本单位名；行业层以各单位名开头。同一人多个组织 = 多条记录，`name` 逐字相同。 | 组织树结构错乱；同一人在来电通知里显示成「张三 或 张三」 |

---

## 4. 实现要点

### 4.1 生成器（核心代码）

```
读取数据源
  → 逐条校验（§3.2 + §5 号码可入库），不合格的记日志或报警，不发布
  → 选格式：总量小（解压后 < 8 MiB）用 v1，否则用 v2
  → v2：按 id 稳定分桶 → 每桶按 id 排序 → 紧凑序列化 → 对原始字节算 sha256 → gzip(mtime=0)
  → 按 §4.2 的顺序发布
```

**确定性是 v2 增量的前提**：数据没变时，分片字节必须一模一样，否则 sha 变了，所有 APP 都会重新下载。
- 分桶：推荐 `crc32(utf8(id)) mod N`，用 IEEE CRC-32，结果取无符号数（Python `zlib.crc32`、Java `java.util.zip.CRC32`、Go `crc32.ChecksumIEEE` 结果一致）。APP 不计算这个值，只要映射稳定，任何算法都行。
- `N` 定下来就不要改，改了所有分片都会变。估算方法：每条约 130 B，单片目标 ≤ 4 MiB 并留 1.5 倍余量，取 2 的幂。100 万条 → `N = 256`（每片约 4k 条）。
- 桶内按 `id` 排序；序列化时字段顺序固定、不输出空格（`separators=(",", ":")`）；中文直接输出 UTF-8（`ensure_ascii=False`）。
- **分片里不要放时间戳**。`generated_at` 只放在根文档里。
- gzip 时把头里的 mtime 置 0（Python `gzip.compress(raw, mtime=0)`），否则同样的内容会压出不同的字节。sha 对解压后的内容计算，这一条不影响校验，只影响 CDN 缓存和 ETag。
- v1 同理：数据没变就**不要重新发布**。只改 `generated_at` 也会产生新 ETag，导致所有 APP 全量重下。

参考实现见[接口文档](../接口文档.md)附录 B（Python，只用标准库）。可以拿 `fixtures/expectations.json` 和 `fixtures/v2/` 做生成器的金标测试。

### 4.2 发布顺序与一致性

- **v2：先传分片，再换清单。** 先换清单的话，APP 可能读到新清单却拿到旧分片，导致校验失败。
- 用原子替换：先写临时文件，再 `rename`。不要让 APP 读到写了一半的文件。
- 分片路径有两种做法：

| 方案 | 路径 | 优点 | 代价 |
|---|---|---|---|
| 固定路径（默认） | `s/000.json.gz` | 简单，`接口文档.md` 附录 B 的脚本就是这么做的 | 如果发布正好赶上某台 APP 同步到一半，那次同步会在某片上校验失败；用户再同步一次即可续传 |
| **内容寻址（推荐用于 CDN 或多人同时同步）** | `s/<sha256>.json.gz` | 发布和同步并发也不会出错；分片可以 `immutable` 长缓存 | 需要定期清理旧分片：至少保留上一代 24 小时再删 |

### 4.3 如果要动态生成（不用静态文件）

- **按"发布版本"生成，不要每个请求都重新生成。** 把产物缓存下来（内存、Redis、对象存储），请求只读缓存。
- ETag 用内容哈希，比如 `"<sha256 前 16 位>"`。APP 原样回传，不解析，所以弱 ETag（`W/"…"`）也行。**内容变了 ETag 必须变，内容没变 ETag 不能变。**
- 收到 `If-None-Match`：与当前 ETag 相等（列表里有 `*` 也算）就回 304，不带 body；可以带上同一个 ETag。不相等就回 200 + 新 ETag。
- 收到 `If-Modified-Since`（没有 `If-None-Match` 时）：内容的最后修改时间 ≤ 该时间就回 304。
- 分片接口不会收到条件请求头，直接回 200。
- 对外 URL 的路径和 query 可以随意设计，APP 只认整条 URL。
- 访问日志里**不要记 query**（可能含 token），也不要记号码。

### 4.4 缓存头（用了 CDN 或反向代理时）

| 资源 | 建议 |
|---|---|
| v1 文件 / v2 清单 | `Cache-Control: no-cache`（可以缓存，但每次要回源验证），保证 APP 能及时看到更新 |
| 固定路径分片 | `Cache-Control: no-cache` |
| 内容寻址分片 | `Cache-Control: public, max-age=31536000, immutable` |

APP 本身不做 HTTP 缓存，只靠自己存的 ETag 做条件请求。

---

## 5. 号码：服务端预校验

APP 用 libphonenumber 处理号码，**region 固定为 `CN`**。每个号码生成两个匹配键：**E.164**（主键）和**末 7 位**（兜底）。至少有一个键的号码才能入库。服务端想在发布前预校验，就按下面的算法复现，用 `vectors/phones.json` 对齐：

```
1. 依次查找分机标记 "转"、"ext"、"EXT"、"Ext"、"#"（区分大小写），从第一次出现的位置截断，然后 trim
2. 如果整串匹配 ^(.*\d)\s*-\s*(\d{1,5})$，且整串不是合法 CN 号码，但去掉尾段后是合法号码 → 用去掉尾段后的部分
   （所以 "138-0000-1111" 不会被误切，"010-12345678-123" 会去掉分机 123）
3. digits = 剩余部分中的所有 ASCII 数字；last7 = digits 长度 ≥ 7 时取最后 7 位，否则为空
4. e164 = parse(main, "CN") 且 isValidNumber → 格式化为 E164
          否则，如果 digits 是 13 位且以 "86" 开头 → parse("+" + digits) 且合法 → E164
          否则为空
5. 可入库 = e164 非空 或 last7 非空
```

- 各语言的 libphonenumber：Java `com.googlecode.libphonenumber:libphonenumber`（APP 用的是 8.13.45）、Python `phonenumbers`、JS `google-libphonenumber`。JS 的 `libphonenumber-js` 元数据裁剪过，判定结果可能和 APP 不同，不建议用。
- 建议的校验级别：号码**不可入库** → 报错；**只有末 7 位、没有 E.164** → 警告（APP 只能按末 7 位兜底匹配，多人末 7 位相同时只能显示「甲 或 乙」）。
- 发布时尽量输出 E.164（`+8613800001111`），精确匹配命中率最高。

---

## 6. 容量与限制速查

| 项 | 值 |
|---|---|
| URL 长度 | ≤ 2000 字符 |
| 根文档（v1 文件 / v2 清单）解压后 | ≤ 8 MiB |
| 单个分片解压后 | ≤ 4 MiB |
| 分片数 | ≤ 4096 |
| shard `id` / `count` | 0 … 2,147,483,647 |
| 每层浏览集 | ≤ 20,000 条 |
| 连接 / 读超时 | 10 s / 15 s |
| 重试 | 5xx 和网络错误重试 1 次，间隔 1 s；4xx 不重试 |
| 单条 contact 体积（估算） | 约 130 B JSON；APP 端约 300 B（含索引） |
| 100 万条 | 原始 JSON 约 130 MB，gzip 后约为其 1/4～1/5；`N=256` |

---

## 7. 验收

### 7.1 离线：用夹具验证生成器
- 用生成器读入与 `fixtures/v1/full.json` 相同的数据，输出应能通过 `schemas/` 校验，`kept`、`skipped`、`browsable` 与 `expectations.json` 一致。
- 校验 v2 的分片：
  ```bash
  gunzip -c fixtures/v2/s/000.json.gz | shasum -a 256
  ```
  结果应等于 `manifest.json` 里 `id=0` 的 `sha256`。
- 用 Schema 校验产物（比如用 `check-jsonschema`，可以 `uvx check-jsonschema …` 免安装运行；`$ref` 按 schema 文件所在目录解析，从哪个目录运行都可以）：
  ```bash
  check-jsonschema --schemafile schemas/phonebook-v1.schema.json fixtures/v1/full.json
  ```
  校验 `.json.gz` 分片前要先 `gunzip`。Schema 只管结构，有两类问题它查不出来，要另外检查：
  - **清单内 `shards[].id` 重复**：`fixtures/invalid/manifest-dup-id.json` 能通过 Schema，但 APP 会拒收。
  - **号码是否可入库**：按 §5 检查。`fixtures/v1/partial-skip.json` 的 `short-only` 条目能通过 Schema，但会被 APP 跳过。这个文件里另外 3 条会被 Schema 报错，它是"单条坏数据被跳过"的样例，预期就是校验不通过。

### 7.2 在线：部署后逐项检查（把 `$URL` 换成实际地址）

```bash
curl -sS -D - -o /dev/null --compressed "$URL"
```
期望：`HTTP/2 200`，响应头里有 `etag` 或 `last-modified`。

```bash
curl -sS -o /dev/null -w '%{http_code}\n' -H "If-None-Match: <上一步的 etag>" "$URL"
```
期望：`304`。

```bash
curl -sS -o /dev/null -w '%{http_code}\n' "${URL%/*}/does-not-exist.json"
```
期望：`404`，不能是 `200`。

```bash
curl -sS --compressed "$URL" | python3 -m json.tool > /dev/null && echo json-ok
```
期望：`json-ok`。

```bash
curl -sS -H 'Accept-Encoding: gzip' -D - -o /dev/null "$URL" | grep -i content-encoding
```
期望：`content-encoding: gzip`（下发 `.gz` 文件时这一项可以没有）。

v2 还要对每个分片检查：下载后（`.gz` 先 `gunzip`）的 `shasum -a 256` 等于清单里的值。

### 7.3 真机
在 APP 设置页填入 URL → 立即同步。应看到"同步成功 · 共 N 条"；再同步一次应提示"已是最新"（说明 304 生效）。

---

## 8. 版本演进

- **加字段**不需要升版本：APP 会忽略不认识的字段。这是推荐的演进方式。
- **删除或改名必填字段、改变字段含义**属于不兼容变更：必须升 `schema_version`，并且**先发布支持新版本的 APP**。旧 APP 遇到不认识的版本会整批拒绝，并保留旧数据。
- 同一个 URL 可以在 v1 和 v2 之间切换，APP 会自动替换旧格式的数据。
- 契约有任何变化时，要同时更新：APP 实现、`接口文档.md`、本目录（README、schemas、fixtures、vectors）。APP 仓库的 `ServerSpecConformanceTest` 会检查 fixtures 和 vectors 是否与 APP 一致。
