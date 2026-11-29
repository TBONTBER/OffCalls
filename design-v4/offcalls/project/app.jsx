// app.jsx — Top-level design canvas composition

function ABLabel({ children, sub }) {
  return (
    <div style={{ display: 'flex', alignItems: 'baseline', gap: 8 }}>
      <span>{children}</span>
      {sub && <span style={{ color: 'var(--muted)', fontWeight: 400, fontSize: 12 }}>{sub}</span>}
    </div>
  );
}

function NotePanel({ children }) {
  return (
    <div style={{
      height: '100%', boxSizing: 'border-box',
      background: '#FAF8F4', border: '1px solid var(--line)',
      borderRadius: 14, padding: 22,
      fontFamily: 'var(--sans)', color: 'var(--ink-2)', fontSize: 13, lineHeight: 1.6,
    }}>{children}</div>
  );
}

function Pill({ children }) {
  return (
    <span style={{
      display: 'inline-block',
      background: '#1A1816', color: '#F6F3EC',
      padding: '2px 8px', borderRadius: 6,
      fontSize: 11, fontWeight: 600, marginRight: 8,
      verticalAlign: 1, letterSpacing: 0.2,
    }}>{children}</span>
  );
}

function NavNode({ children, primary = false }) {
  return (
    <div style={{
      display: 'flex', alignItems: 'center', gap: 8,
      padding: '8px 12px', borderRadius: 8,
      background: primary ? 'var(--ink)' : 'var(--card-2)',
      color: primary ? '#F6F3EC' : 'var(--ink)',
      fontSize: 13, fontWeight: primary ? 600 : 500,
      border: primary ? 'none' : '1px solid var(--line)',
    }}>
      {children}
      {primary && <span style={{ marginLeft: 'auto', fontSize: 10, opacity: 0.7 }}>启动默认</span>}
    </div>
  );
}

function App() {
  return (
    <DesignCanvas>
      {/* ── Header / system ──────────────────────────────────── */}
      <DCSection id="cover" title="OffCalls · V1" subtitle="Android · 来电显示 + 主动查找 · 自用试水">
        <DCArtboard id="principles" label={<ABLabel sub="贯穿全文">设计原则</ABLabel>} width={460} height={340}>
          <NotePanel>
            <div style={{ marginBottom: 14 }}>
              <Pill>小而美</Pill> 只做"识别 + 主动查找"两件事 —— 不读通讯录、不拦截、不做账号体系。
            </div>
            <div style={{ marginBottom: 14 }}>
              <Pill>轻量</Pill> 2 步授权完成 onboarding,设置页 3 张卡片,
              UI 不超过号码簿能表达的内容。
            </div>
            <div>
              <Pill>功耗极低</Pill> 无后台 / 无周期任务 / 不开机自启 ——
              APP 在无来电时进程不存在;来电由系统按需绑定 <code style={{ fontFamily: 'var(--mono)', fontSize: 12 }}>CallScreeningService</code> 唤醒。
            </div>
          </NotePanel>
        </DCArtboard>
        <DCArtboard id="ia" label={<ABLabel sub="主入口 + 二级页">导航结构</ABLabel>} width={360} height={340}>
          <NotePanel>
            <div style={{ display: 'flex', flexDirection: 'column', gap: 10 }}>
              <NavNode primary>查找页 · 主入口</NavNode>
              <div style={{ display: 'flex', alignItems: 'center', gap: 8, paddingLeft: 12, color: 'var(--muted)', fontSize: 12 }}>
                ↳ 右上齿轮
              </div>
              <NavNode>设置页</NavNode>
              <div style={{ height: 1, background: 'var(--line)', margin: '4px 0' }}/>
              <div style={{ fontSize: 12, color: 'var(--muted)' }}>触发型(系统派发):</div>
              <NavNode>heads-up 通知</NavNode>
              <NavNode>首启 onboarding</NavNode>
            </div>
          </NotePanel>
        </DCArtboard>
        <DCArtboard id="system" label={<ABLabel sub="token & 字体">视觉系统</ABLabel>} width={340} height={340}>
          <NotePanel>
            <div style={{ display: 'flex', gap: 8, marginBottom: 10 }}>
              {[
                ['#1A1816', '墨'],
                ['#F1EFEA', '暖白'],
                ['#C45A2E', '暖橙'],
                ['#2F7A4C', '成功'],
                ['#B83A2F', '失败'],
              ].map(([c, n], i) => (
                <div key={i} style={{ display: 'flex', flexDirection: 'column', alignItems: 'center', gap: 4 }}>
                  <span style={{
                    width: 36, height: 36, borderRadius: 8, background: c,
                    border: '1px solid rgba(0,0,0,0.08)',
                  }} />
                  <span style={{ fontSize: 10, color: 'var(--muted)' }}>{n}</span>
                </div>
              ))}
            </div>
            <hr className="hr" style={{ margin: '10px 0' }}/>
            <div style={{ fontSize: 13, lineHeight: 1.7 }}>
              <div>正文 <b>PingFang SC</b></div>
              <div>数字 <span style={{ fontFamily: 'var(--mono)' }}>JetBrains Mono</span></div>
              <div>圆角 14 / 12 / 10 / 6 · 线 1px</div>
            </div>
          </NotePanel>
        </DCArtboard>
      </DCSection>

      {/* ── Section: Onboarding ───────────────────────────── */}
      <DCSection id="onboarding" title="首启 · 授权引导" subtitle="2 步授权 → 进入查找页;来电权限缺失不影响查找">
        <DCArtboard id="welcome" label={<ABLabel sub="欢迎页">A</ABLabel>} width={412} height={820}>
          <Phone height={820}><OnbWelcome /></Phone>
        </DCArtboard>
        <DCArtboard id="perm-call" label={<ABLabel sub="ROLE_CALL_SCREENING">B</ABLabel>} width={412} height={820}>
          <Phone height={820}><OnbPermCall /></Phone>
        </DCArtboard>
        <DCArtboard id="perm-notif" label={<ABLabel sub="POST_NOTIFICATIONS">C</ABLabel>} width={412} height={820}>
          <Phone height={820}><OnbPermNotif /></Phone>
        </DCArtboard>
      </DCSection>

      {/* ── Section: Find page (PRIMARY) ───────────────────── */}
      <DCSection id="find" title="查找页 · 主入口" subtitle="统一模糊 + 多 token AND · 直属在前 / 行业在后 · 每层硬截断 100 · idle 默认折叠组织树">
        <DCArtboard id="find-empty" label={<ABLabel sub="号码簿为空">A</ABLabel>} width={412} height={820}>
          <Phone height={820}><FindScreen variant="empty" /></Phone>
        </DCArtboard>
        <DCArtboard id="find-idle" label={<ABLabel sub="idle · 根节点默认折叠">B</ABLabel>} width={412} height={820}>
          <Phone height={820}><FindScreen variant="idle" /></Phone>
        </DCArtboard>
        <DCArtboard id="find-idle-drill" label={<ABLabel sub="idle · 3 级下钻">C</ABLabel>} width={412} height={820}>
          <Phone height={820}><FindScreen variant="idle-drill" /></Phone>
        </DCArtboard>
        <DCArtboard id="find-idle-drill-expanded" label={<ABLabel sub="多号展开交互">C2</ABLabel>} width={412} height={820}>
          <Phone height={820}><FindScreen variant="idle-drill-expanded" /></Phone>
        </DCArtboard>
        <DCArtboard id="find-name" label={<ABLabel sub="姓名 '张' · 1/2/3+ 号混合 · 行业截断 100">D</ABLabel>} width={412} height={820}>
          <Phone height={820}><FindScreen variant="name" /></Phone>
        </DCArtboard>
        <DCArtboard id="find-number" label={<ABLabel sub="号码 '138' · 1/2/3+ 号混合">E</ABLabel>} width={412} height={820}>
          <Phone height={820}><FindScreen variant="number" /></Phone>
        </DCArtboard>
        <DCArtboard id="find-number-mixed" label={<ABLabel sub="号码 · 3+ 号 · 部分命中">E2</ABLabel>} width={412} height={820}>
          <Phone height={820}><FindScreen variant="number-mixed" /></Phone>
        </DCArtboard>
        <DCArtboard id="find-number-overflow" label={<ABLabel sub="号码 · 2 号 · 同行挤不下">E3</ABLabel>} width={412} height={820}>
          <Phone height={820}><FindScreen variant="number-overflow" /></Phone>
        </DCArtboard>
        <DCArtboard id="find-token-and" label={<ABLabel sub="多 token AND · '示例科技 张三'">F</ABLabel>} width={412} height={820}>
          <Phone height={820}><FindScreen variant="token-and" /></Phone>
        </DCArtboard>
        <DCArtboard id="find-org-only" label={<ABLabel sub="组织名 '示例科技' · 统一列表">G</ABLabel>} width={412} height={820}>
          <Phone height={820}><FindScreen variant="org-only" /></Phone>
        </DCArtboard>
        <DCArtboard id="find-org-multi" label={<ABLabel sub="组织名 · 3+ 号 · 号码字段未命中">G2</ABLabel>} width={412} height={820}>
          <Phone height={820}><FindScreen variant="org-multi" /></Phone>
        </DCArtboard>
        <DCArtboard id="find-noresult" label={<ABLabel sub="无结果">H</ABLabel>} width={412} height={820}>
          <Phone height={820}><FindScreen variant="no-result" /></Phone>
        </DCArtboard>
        <DCArtboard id="find-perm" label={<ABLabel sub="权限缺失 · 查找仍可用">I</ABLabel>} width={412} height={820}>
          <Phone height={820}><FindScreen variant="perm-missing" /></Phone>
        </DCArtboard>
      </DCSection>

      {/* ── Section: Search logic (design memo) ──────────── */}
      <DCSection id="search-logic" title="搜索逻辑 · 设计备忘" subtitle="统一模糊 · 多 token AND · 号码透明归一 · 不引入 FTS5 / jieba / 拼音(V2)">
        <DCArtboard id="sl-flow" label={<ABLabel sub="一次查询全流程">A</ABLabel>} width={460} height={520}>
          <NotePanel>
            <div style={{ marginBottom: 14, fontSize: 13, color: 'var(--muted)' }}>
              输入到结果之间只 4 步。不按输入形状切模式、不走 ML。
            </div>
            {[
              ['1', 'debounce 150ms', '§5.0.2'],
              ['2', 'query.split(/\\s+/) → tokens', 'tokens 为空 → 显示 idle · 组织浏览'],
              ['3', 'O(n) 单遍扫两层', '每条 contact 按 §5.0.3 公式判'],
              ['4', '分段输出', '直属在前 / 行业在后 · 每段硬截断 100'],
            ].map(([s, k, sub], i) => (
              <div key={i} style={{
                display: 'flex', alignItems: 'center', gap: 12,
                padding: '10px 0',
                borderBottom: i < 3 ? '1px solid var(--line-2)' : 0,
              }}>
                <span style={{
                  width: 26, height: 26, borderRadius: 6,
                  background: 'var(--ink)', color: '#F6F3EC',
                  display: 'grid', placeItems: 'center',
                  fontFamily: 'var(--mono)', fontSize: 13, fontWeight: 700,
                  flexShrink: 0,
                }}>{s}</span>
                <div style={{ flex: 1, minWidth: 0 }}>
                  <div style={{ fontSize: 13, fontWeight: 500, color: 'var(--ink)' }}>{k}</div>
                  <div style={{ fontSize: 11, color: 'var(--muted)', marginTop: 2 }}>{sub}</div>
                </div>
              </div>
            ))}
          </NotePanel>
        </DCArtboard>

        <DCArtboard id="sl-match" label={<ABLabel sub="单条 contact 命中规则">B</ABLabel>} width={460} height={520}>
          <NotePanel>
            <div style={{ marginBottom: 12, fontSize: 13, color: 'var(--muted)' }}>
              子串包含 + 多 token AND · 字段间 OR。无加权、无排名补丁。
            </div>
            <div style={{
              fontFamily: 'var(--mono)', fontSize: 12, color: 'var(--ink-2)',
              background: 'var(--card-2)', border: '1px solid var(--line)', borderRadius: 8,
              padding: '10px 12px', lineHeight: 1.55,
            }}>
              <span style={{ color: 'var(--muted)' }}>{'// 伪代码 · 对应 §5.0.3'}</span><br/>
              <span style={{ color: 'var(--accent)' }}>fun</span> match(c, query) =<br/>
              &nbsp;&nbsp;query.split(/\s+/).filter {'{'} it.isNotEmpty() {'}'}<br/>
              &nbsp;&nbsp;&nbsp;&nbsp;.<span style={{ color: 'var(--ok)' }}>all</span> {'{'} token <span style={{ color: 'var(--accent)' }}>{'->'}</span><br/>
              &nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;c.name.contains(token, IC)<br/>
              &nbsp;&nbsp;||&nbsp;c.organization.contains(token, IC)<br/>
              &nbsp;&nbsp;||&nbsp;c.phonesNormalized.<span style={{ color: 'var(--ok)' }}>any</span> {'{'}<br/>
              &nbsp;&nbsp;&nbsp;&nbsp;it.contains(token.digitsOnly())<br/>
              &nbsp;&nbsp;{'}'}<br/>
              &nbsp;&nbsp;&nbsp;&nbsp;{'}'}
            </div>
            <div style={{ marginTop: 14, fontSize: 12, color: 'var(--muted)', lineHeight: 1.6 }}>
              号码字段双轨:原始串 · E.164 归一 · 末 7 位。输入
              <code style={{ fontFamily: 'var(--mono)' }}> 13800001111 </code>
              也能命中 <code style={{ fontFamily: 'var(--mono)' }}>+86 138-0000-1111</code>。
            </div>
          </NotePanel>
        </DCArtboard>

        <DCArtboard id="sl-tier" label={<ABLabel sub="两层 · 两种语义">C</ABLabel>} width={420} height={520}>
          <NotePanel>
            <div style={{ marginBottom: 8 }}>
              <Pill>查找页</Pill> 两层都查、按 id 去重、分段并列。不"命中即停"。
            </div>
            <div style={{ marginBottom: 14 }}>
              <Pill>来电场景</Pill> 直属 → 行业,命中即停(§5.2.2)。语义不同。
            </div>
            <hr className="hr" />
            <div style={{ marginTop: 12, marginBottom: 8, fontSize: 12, color: 'var(--muted)' }}>查找页结果分段:</div>
            <div style={{
              fontSize: 13, lineHeight: 1.7,
              background: 'var(--card-2)', border: '1px solid var(--line)',
              borderRadius: 10, padding: '10px 12px',
            }}>
              单一列表 · 两个 sticky 段标题<br/>
              · 直属层 · N 人<br/>
              · 行业层 · N 人 · 显示前 100 · 请细化
            </div>
            <div style={{ marginTop: 14, fontSize: 12, color: 'var(--muted)', lineHeight: 1.65 }}>
              organization 字段已反映归属(直属第 1 段 = 本单位)<br/>
              → <b>每行不加 [直属]/[行业] tag</b>(5.0-DoD-9)
            </div>
          </NotePanel>
        </DCArtboard>

        <DCArtboard id="sl-cap" label={<ABLabel sub="硬截断 · 不分页">D</ABLabel>} width={420} height={520}>
          <NotePanel>
            <div style={{ marginBottom: 12, fontSize: 13, color: 'var(--muted)' }}>
              任一层 &gt; 100 条 → 只取前 100,段标题提示总数 + "请细化搜索词"。
            </div>
            <div style={{ fontSize: 13, lineHeight: 1.7 }}>
              <Pill>为什么 100</Pill>
              中端机 LazyColumn 渲染 100 行首屏 ≤ 16ms,滚动不掉帧;<br/>
              超过 100 条人脑也扫不完,不如引导加 token 缩范围。
            </div>
            <div style={{ marginTop: 16, fontSize: 13 }}>
              <Pill>不做分页</Pill>
              V1 不引入"下一页 / load more" — 增状态 + 网络请求不合"轻量"。
            </div>
            <div style={{ marginTop: 16, fontSize: 12, color: 'var(--muted)' }}>
              段末"…后续 N 条 · 请细化"是提示文案,不可点击。
            </div>
          </NotePanel>
        </DCArtboard>

        <DCArtboard id="sl-not" label={<ABLabel sub="不做的事">E</ABLabel>} width={420} height={360}>
          <NotePanel>
            <div style={{ fontSize: 13, lineHeight: 1.85, color: 'var(--ink-2)' }}>
              <span style={{ color: 'var(--err)' }}>✕</span> 拼写纠错 / edit distance<br/>
              <span style={{ color: 'var(--err)' }}>✕</span> 拼音 / 首字母搜索(§12 V2)<br/>
              <span style={{ color: 'var(--err)' }}>✕</span> 同义词 / 别名映射<br/>
              <span style={{ color: 'var(--err)' }}>✕</span> 搜索历史与最近联系人(§11)<br/>
              <span style={{ color: 'var(--err)' }}>✕</span> 收藏、置顶、联系人编辑<br/>
              <span style={{ color: 'var(--err)' }}>✕</span> FTS5 / jieba 分词 / 服务端 API
            </div>
          </NotePanel>
        </DCArtboard>

        <DCArtboard id="sl-budget" label={<ABLabel sub="性能预算 §6.1">F</ABLabel>} width={420} height={360}>
          <NotePanel>
            <div style={{ display: 'flex', flexDirection: 'column', gap: 10, fontSize: 13 }}>
              {[
                ['1 万条搜索响应', '≤ 50ms', 'Room/SQLite LIKE + index'],
                ['输入 → 结果端到端', '≤ 200ms', '含 150ms debounce'],
                ['组织树聚合(1 次)', '≤ 30ms', '同步后预聚合 · 缓存'],
                ['滚动 100 条结果', '60 fps', 'LazyColumn'],
              ].map(([k, v, sub], i) => (
                <div key={i} style={{
                  display: 'flex', alignItems: 'baseline', gap: 10,
                  paddingBottom: 8,
                  borderBottom: i < 3 ? '1px solid var(--line-2)' : 0,
                }}>
                  <span style={{ flex: 1, color: 'var(--ink)' }}>{k}</span>
                  <span style={{ fontFamily: 'var(--mono)', fontWeight: 600, color: 'var(--ok)' }}>{v}</span>
                  <span style={{ fontSize: 11, color: 'var(--muted)', minWidth: 140, textAlign: 'right' }}>{sub}</span>
                </div>
              ))}
            </div>
          </NotePanel>
        </DCArtboard>

        <DCArtboard id="sl-phone-display" label={<ABLabel sub="多号呈现规则 · 竖排">G</ABLabel>} width={520} height={560}>
          <NotePanel>
            <div style={{ marginBottom: 10, fontSize: 13, color: 'var(--muted)' }}>
              号码恒「竖排右对齐」。行本就因 姓名+组织 占两行高 → 1~2 号竖排不增高,
              且 号码1↔姓名行 / 号码2↔组织行 形成 2×2 网格。3+ 号才折叠。
            </div>
            <div style={{ display: 'flex', flexDirection: 'column' }}>
              {[
                {
                  cond: '1 号',
                  rule: '单行 · 贴姓名行右侧',
                  why: '主号紧邻人名 · 无歧义',
                  tone: 'plain',
                },
                {
                  cond: '2 号',
                  rule: '两行竖排 · 全展开',
                  why: '填满已有第二行高度 · 零增高 · 零交互',
                  tone: 'plain',
                },
                {
                  cond: '3+ 号 · 部分命中',
                  rule: '命中号(竖排)+ chevron',
                  why: '命中号始终在默认集 · 保搜索完整性',
                  tone: 'accent',
                },
                {
                  cond: '3+ 号 · 非号码命中',
                  rule: '默认前 2 行 + chevron',
                  why: '号码字段未匹配 · 前两号默认',
                  tone: 'accent',
                },
                {
                  cond: '组织树叶节点',
                  rule: '续行式展开(非竖列)',
                  why: '纯浏览场景 · 已显示号不动 · 新号右下续接',
                  tone: 'plain',
                },
              ].map((r, i, arr) => (
                <div key={i} style={{
                  display: 'grid', gridTemplateColumns: '146px 1fr', columnGap: 12,
                  alignItems: 'baseline',
                  padding: '9px 0',
                  borderBottom: i < arr.length - 1 ? '1px solid var(--line-2)' : 0,
                }}>
                  <span style={{
                    fontFamily: 'var(--mono)', fontSize: 11.5, fontWeight: 500,
                    color: 'var(--ink-2)',
                    background: 'var(--card-2)',
                    border: '1px solid var(--line)',
                    borderRadius: 4,
                    padding: '2px 6px',
                    justifySelf: 'start',
                    whiteSpace: 'nowrap',
                  }}>{r.cond}</span>
                  <div>
                    <div style={{
                      fontSize: 13, color: 'var(--ink)', fontWeight: 500,
                      ...(r.tone === 'accent' ? { color: 'var(--accent)' } : {}),
                      ...(r.tone === 'tag' ? { color: 'var(--accent)' } : {}),
                    }}>{r.rule}</div>
                    <div style={{ fontSize: 11, color: 'var(--muted)', marginTop: 1 }}>{r.why}</div>
                  </div>
                </div>
              ))}
            </div>
            <div style={{ marginTop: 12, fontSize: 11, color: 'var(--muted)', lineHeight: 1.55 }}>
              toggle 为纯展开/折叠 chevron(无 +N 计数)· 锚定首行右上,折叠↔展开位置不动。
              每个号码独立可点拨号,触达不受折叠态影响。
              <br/>对应:D / E (查找页 · 竖排) · C2 / G2 (组织树 · 续行式)
            </div>
          </NotePanel>
        </DCArtboard>
      </DCSection>

      {/* ── Section: Settings (secondary) ────────────────── */}
      <DCSection id="settings" title="设置页 · 二级页" subtitle="通过查找页右上齿轮进入 · 5 个状态覆盖 §5.7.2 全部文案">
        <DCArtboard id="ready" label={<ABLabel sub="已就绪 · 两层均同步">A</ABLabel>} width={412} height={820}>
          <Phone height={820}><SettingsScreen variant="ready" /></Phone>
        </DCArtboard>
        <DCArtboard id="syncing" label={<ABLabel sub="同步中 · 解析阶段">B</ABLabel>} width={412} height={820}>
          <Phone height={820}><SettingsScreen variant="syncing" /></Phone>
        </DCArtboard>
        <DCArtboard id="sync-error" label={<ABLabel sub="同步失败 · Schema">C</ABLabel>} width={412} height={820}>
          <Phone height={820}><SettingsScreen variant="error" /></Phone>
        </DCArtboard>
        <DCArtboard id="url-error" label={<ABLabel sub="URL 不合法 · http://">D</ABLabel>} width={412} height={820}>
          <Phone height={820}><SettingsScreen variant="url-error" /></Phone>
        </DCArtboard>
        <DCArtboard id="missing-perm" label={<ABLabel sub="健康度: 权限缺失">E</ABLabel>} width={412} height={820}>
          <Phone height={820}><SettingsScreen variant="missing-perm" /></Phone>
        </DCArtboard>
      </DCSection>

      {/* ── Section: heads-up notifications ────────────── */}
      <DCSection id="headsup" title="heads-up 通知 · 来电 / 拨出" subtitle="不抢占系统接听 / 拒接 UI · 锁屏 VISIBILITY_PUBLIC · 60s 自动消失">
        <DCArtboard id="hu-locked" label={<ABLabel sub="单人 · 锁屏">A</ABLabel>} width={412} height={820}>
          <Phone dark height={820} time="21:08"><HU_SingleLocked /></Phone>
        </DCArtboard>
        <DCArtboard id="hu-active" label={<ABLabel sub="单人 · 接听中">B</ABLabel>} width={412} height={820}>
          <Phone dark height={820} time="21:08"><HU_SingleActive /></Phone>
        </DCArtboard>
        <DCArtboard id="hu-guess" label={<ABLabel sub="推测 · 折叠态">C</ABLabel>} width={412} height={820}>
          <Phone dark height={820} time="21:08"><HU_GuessLocked /></Phone>
        </DCArtboard>
        <DCArtboard id="hu-guess-x" label={<ABLabel sub="推测 · 展开 BigTextStyle">D</ABLabel>} width={412} height={820}>
          <Phone dark height={820} time="21:08"><HU_GuessExpanded /></Phone>
        </DCArtboard>
        <DCArtboard id="hu-outgoing" label={<ABLabel sub="拨出">E</ABLabel>} width={412} height={820}>
          <Phone dark height={820} time="14:22"><HU_Outgoing /></Phone>
        </DCArtboard>
      </DCSection>

      {/* ── Footnote ─────────────────────────────────────── */}
      <DCSection id="notes" title="备注" subtitle="对应需求文档 §1.5 关键决策 / §6.3 ROM 矩阵">
        <DCArtboard id="not-covered" label="未覆盖的屏幕" width={420} height={260}>
          <NotePanel>
            <div style={{ lineHeight: 1.7, fontSize: 13 }}>
              · 同步成功瞬时态(5s 后回 idle,见 B → A 过渡)<br/>
              · "清空本层" 二次确认弹窗(沿用系统 dialog)<br/>
              · Android &lt; 10 不兼容提示(单页, 启动检测)<br/>
              · 304 "已是最新" 文案在 idle 状态行内变体
            </div>
          </NotePanel>
        </DCArtboard>
        <DCArtboard id="rom" label="ROM 兼容性" width={420} height={260}>
          <NotePanel>
            <div style={{ lineHeight: 1.7, fontSize: 13 }}>
              <span style={{ color: 'var(--ok)' }}>● 保底</span> 原生 Android · ColorOS<br/>
              <span style={{ color: 'var(--warn)' }}>● 尽力</span> MIUI · EMUI · HarmonyOS · OriginOS<br/>
              <br/>
              非保底 ROM 走"健康度"卡片提示用户去系统设置二次开启悬浮通知,不在 UI 内做特殊处理。
            </div>
          </NotePanel>
        </DCArtboard>
      </DCSection>
    </DesignCanvas>
  );
}

ReactDOM.createRoot(document.getElementById('root')).render(<App />);
