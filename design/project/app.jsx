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
      <DCSection id="find" title="查找页 · 主入口" subtitle="App 启动默认进入 · 姓名 / 号码 / 组织自动判别 · 点号码跳 ACTION_DIAL">
        <DCArtboard id="find-empty" label={<ABLabel sub="未同步号码簿">A</ABLabel>} width={412} height={820}>
          <Phone height={820}><FindScreen variant="empty" /></Phone>
        </DCArtboard>
        <DCArtboard id="find-idle" label={<ABLabel sub="已同步 · 无 query">B</ABLabel>} width={412} height={820}>
          <Phone height={820}><FindScreen variant="idle" /></Phone>
        </DCArtboard>
        <DCArtboard id="find-name" label={<ABLabel sub="姓名搜索 · '张'">C</ABLabel>} width={412} height={820}>
          <Phone height={820}><FindScreen variant="name" /></Phone>
        </DCArtboard>
        <DCArtboard id="find-number" label={<ABLabel sub="号码前缀 · '138'">D</ABLabel>} width={412} height={820}>
          <Phone height={820}><FindScreen variant="number" /></Phone>
        </DCArtboard>
        <DCArtboard id="find-org" label={<ABLabel sub="组织检索 · '示例科技'">E</ABLabel>} width={412} height={820}>
          <Phone height={820}><FindScreen variant="org" /></Phone>
        </DCArtboard>
        <DCArtboard id="find-noresult" label={<ABLabel sub="无结果">F</ABLabel>} width={412} height={820}>
          <Phone height={820}><FindScreen variant="no-result" /></Phone>
        </DCArtboard>
        <DCArtboard id="find-perm" label={<ABLabel sub="权限缺失 banner">G</ABLabel>} width={412} height={820}>
          <Phone height={820}><FindScreen variant="perm-missing" /></Phone>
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
