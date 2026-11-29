// settings.jsx — Main settings page with multiple states

function AppBar({ title = 'OffCalls', kind = 'home' }) {
  // kind: 'home' (brand + gear) | 'sub' (back arrow + title)
  if (kind === 'sub') {
    return (
      <div className="app-bar">
        <div style={{ display: 'flex', alignItems: 'center', gap: 12, minWidth: 0 }}>
          <button style={{
            background: 'transparent', border: 0, padding: 8, marginLeft: -8,
            color: 'var(--ink)', cursor: 'pointer', display: 'grid', placeItems: 'center',
          }}>{Ico.back('currentColor')}</button>
          <span style={{ fontSize: 17, fontWeight: 600 }}>{title}</span>
        </div>
        <span className="kbd" style={{ fontSize: 11, whiteSpace: 'nowrap' }}>v1.0 · 本机</span>
      </div>
    );
  }
  return (
    <div className="app-bar">
      <div className="brand">
        <Glyph size={26} />
        <span>{title}</span>
      </div>
      <span className="kbd" style={{ fontSize: 11 }}>v1.0 · 本机</span>
    </div>
  );
}

// ── Health card ─────────────────────────────────────────────
function HealthCard({ variant = 'ok' }) {
  if (variant === 'ok') {
    return (
      <div className="card" style={{ display: 'flex', alignItems: 'center', gap: 12, padding: '14px 16px' }}>
        <span style={{
          width: 22, height: 22, borderRadius: '50%',
          background: 'rgba(47,122,76,0.14)', color: 'var(--ok)',
          display: 'grid', placeItems: 'center',
        }}>{Ico.check('currentColor')}</span>
        <div style={{ flex: 1 }}>
          <div style={{ fontSize: 14, fontWeight: 500 }}>已就绪</div>
          <div style={{ fontSize: 12, color: 'var(--muted)' }}>来电筛查 · 通知 · 均已授权</div>
        </div>
      </div>
    );
  }
  // missing
  return (
    <div className="card" style={{
      borderColor: 'rgba(184,58,47,0.30)',
      background: 'linear-gradient(0deg, rgba(184,58,47,0.04), rgba(184,58,47,0.04)), var(--card)',
      padding: 16,
    }}>
      <div style={{ display: 'flex', alignItems: 'center', gap: 10 }}>
        <span style={{
          width: 22, height: 22, borderRadius: '50%',
          background: 'rgba(184,58,47,0.14)', color: 'var(--err)',
          display: 'grid', placeItems: 'center',
        }}>{Ico.cross('currentColor')}</span>
        <div style={{ flex: 1, fontSize: 14, fontWeight: 600, color: 'var(--err)' }}>无法识别来电</div>
      </div>
      <div style={{ marginTop: 10, marginLeft: 32, display: 'flex', flexDirection: 'column', gap: 6 }}>
        <CheckRow label="来电筛查角色" status="err" detail="未授权" />
        <CheckRow label="通知权限" status="ok" />
      </div>
      <div style={{ marginTop: 14, display: 'flex', gap: 8, justifyContent: 'flex-end' }}>
        <button className="btn btn-primary" style={{ height: 36, fontSize: 13, padding: '0 14px' }}>
          去授权 {Ico.external('currentColor')}
        </button>
      </div>
    </div>
  );
}
function CheckRow({ label, status, detail }) {
  const ok = status === 'ok';
  return (
    <div style={{ display: 'flex', alignItems: 'center', gap: 8, fontSize: 13 }}>
      <span style={{ color: ok ? 'var(--ok)' : 'var(--err)', display: 'grid', placeItems: 'center' }}>
        {ok ? Ico.check() : Ico.cross()}
      </span>
      <span style={{ color: 'var(--ink-2)' }}>{label}</span>
      {detail && <span style={{ marginLeft: 'auto', color: ok ? 'var(--ok)' : 'var(--err)', fontSize: 12 }}>{detail}</span>}
    </div>
  );
}

// ── Tier card ───────────────────────────────────────────────
function TierCard({
  tier = '常用层',
  url = '',
  urlError = null,
  state = 'idle',   // 'idle' | 'syncing' | 'success' | 'error' | 'empty'
  records = null,
  added = null, removed = null,
  lastSync = null,  // relative string
  lastSyncFull = null,
  error = null,     // { kind: 'network'|'http4'|'http5'|'schema'|'version', text: string }
  conflicts = null, // number of末7位冲突 groups
  progress = 0,     // 0..1 sync progress
  phase = '拉取',
}) {
  const hasUrl = url && url.length > 0;
  const canSync = hasUrl && !urlError && state !== 'syncing';

  return (
    <div className="card" style={{ padding: 18 }}>
      <div style={{ display: 'flex', alignItems: 'center', gap: 8 }}>
        <h3 style={{ fontSize: 15 }}>{tier}</h3>
        <span className="subtle" style={{ fontSize: 12 }}>
          {tier === '常用层' ? '· 高频, < 1 万条' : '· 低频, > 1 万条'}
        </span>
        <div style={{ marginLeft: 'auto' }}>
          {records != null && <span className="tag"><span className="num">{records.toLocaleString()}</span> 条</span>}
        </div>
      </div>

      <div style={{ marginTop: 14 }}>
        <div className="label" style={{ marginBottom: 6 }}>号码簿 URL</div>
        <input
          className={'field' + (urlError ? ' error' : '')}
          value={url}
          readOnly
          placeholder="https://"
          style={{ textOverflow: 'ellipsis' }}
        />
        {urlError && (
          <div style={{ marginTop: 6, fontSize: 12, color: 'var(--err)' }}>
            {urlError}
          </div>
        )}
      </div>

      {/* Sync row */}
      <div style={{ marginTop: 14, display: 'flex', alignItems: 'center', gap: 10 }}>
        <button
          className="btn btn-primary"
          aria-disabled={!canSync}
          style={{ height: 40, padding: '0 16px', fontSize: 14, opacity: canSync ? 1 : 0.5, pointerEvents: canSync ? 'auto' : 'none' }}
        >
          {state === 'syncing' ? <SpinDot /> : Ico.refresh('currentColor')}
          {state === 'syncing' ? `同步中… ${phase}` : '立即同步'}
        </button>
        <button className="btn btn-ghost" style={{ height: 40, padding: '0 12px', fontSize: 13, color: 'var(--muted)' }}>
          {Ico.trash()} 清空本层
        </button>
      </div>

      {state === 'syncing' && (
        <div style={{ marginTop: 12, height: 4, borderRadius: 2, background: 'var(--card-2)', overflow: 'hidden' }}>
          <div style={{ height: '100%', width: `${progress*100}%`, background: 'var(--accent)', transition: '300ms' }}/>
        </div>
      )}

      {/* Status line */}
      <div style={{ marginTop: 14, paddingTop: 12, borderTop: '1px dashed var(--line-2)', fontSize: 13, color: 'var(--ink-2)' }}>
        {state === 'idle' && lastSync && (
          <div style={{ display: 'flex', alignItems: 'center', gap: 10, flexWrap: 'wrap' }}>
            <span className="tag ok dot">已同步</span>
            <span style={{ whiteSpace: 'nowrap' }}>上次 <span title={lastSyncFull} style={{ borderBottom: '1px dotted var(--muted)', cursor: 'help' }}>{lastSync}</span></span>
            {added != null && (
              <span className="subtle" style={{ whiteSpace: 'nowrap' }}>· 新增 <span className="num">{added}</span> · 删除 <span className="num">{removed}</span></span>
            )}
            {conflicts > 0 && (
              <div style={{ width: '100%', marginTop: 6, fontSize: 12, color: 'var(--warn)', display: 'flex', alignItems: 'center', gap: 6 }}>
                {Ico.info()} 末 7 位冲突 <span className="num">{conflicts}</span> 组(命中时显示"推测")
              </div>
            )}
          </div>
        )}
        {state === 'idle' && !lastSync && (
          <span className="subtle">尚未同步</span>
        )}
        {state === 'empty' && (
          <span className="subtle">尚未配置号码簿</span>
        )}
        {state === 'success' && (
          <div style={{ display: 'flex', alignItems: 'center', gap: 10 }}>
            <span className="tag ok dot">同步成功</span>
            <span className="subtle">共 <span className="num">{records?.toLocaleString()}</span> · 新增 <span className="num">{added}</span> · 删除 <span className="num">{removed}</span></span>
          </div>
        )}
        {state === 'error' && error && (
          <div>
            <div style={{ display: 'flex', alignItems: 'center', gap: 8, color: 'var(--err)', fontWeight: 500 }}>
              <span className="tag err dot">同步失败</span>
              <span>{error.text}</span>
            </div>
            <div style={{ marginTop: 8, display: 'flex', gap: 8, alignItems: 'center' }}>
              <button className="btn btn-ghost" style={{ height: 32, padding: '0 12px', fontSize: 12 }}>
                {Ico.refresh()} 重试
              </button>
              <span className="subtle" style={{ fontSize: 12 }}>旧数据保留(<span className="num">{records?.toLocaleString()}</span> 条仍可匹配)</span>
            </div>
          </div>
        )}
      </div>
    </div>
  );
}

function SpinDot() {
  return (
    <span style={{
      width: 14, height: 14, borderRadius: '50%',
      border: '2px solid rgba(255,255,255,0.35)', borderTopColor: '#fff',
      display: 'inline-block', animation: 'oc-spin 0.9s linear infinite',
    }} />
  );
}

// ── About card ──────────────────────────────────────────────
function AboutCard() {
  return (
    <div className="card" style={{ padding: 18 }}>
      <div style={{ display: 'flex', alignItems: 'center', gap: 10 }}>
        <Glyph size={22} />
        <div style={{ fontSize: 14, fontWeight: 600 }}>OffCalls</div>
        <span className="kbd" style={{ fontSize: 11 }}>v1.0.0 (1)</span>
      </div>
      <div style={{ marginTop: 12, fontSize: 13, color: 'var(--ink-2)', lineHeight: 1.6 }}>
        所有号码簿数据仅保存在本机,卸载即清除。<br/>
        APP 不上传任何来电号码,不做埋点。
      </div>
      <div style={{
        marginTop: 12, fontSize: 12, color: 'var(--warn)', lineHeight: 1.55,
        padding: '8px 10px', background: 'rgba(176,121,31,0.07)', borderRadius: 8,
        border: '1px solid rgba(176,121,31,0.18)',
        display: 'flex', gap: 8,
      }}>
        <span style={{ flexShrink: 0, marginTop: 1 }}>{Ico.info('currentColor')}</span>
        <span>
          若 APP 被系统设置中"强制停止",需手动打开一次 APP 恢复来电识别(Android 系统机制)。
        </span>
      </div>
      <div style={{ marginTop: 14, display: 'flex', gap: 14, flexWrap: 'wrap', fontSize: 13 }}>
        <a href="#" style={{ color: 'var(--ink)', textDecoration: 'none', borderBottom: '1px solid var(--line)' }}>JSON Schema</a>
        <a href="#" style={{ color: 'var(--ink)', textDecoration: 'none', borderBottom: '1px solid var(--line)' }}>许可证</a>
        <a href="#" style={{ color: 'var(--ink)', textDecoration: 'none', borderBottom: '1px solid var(--line)' }}>反馈</a>
      </div>
    </div>
  );
}

// ── Settings page composer ─────────────────────────────────
const URL_OK = 'https://contacts.example.cn/directory/v1?tier=primary&t=eyJhbGciOiJI…';
const URL_OK2 = 'https://contacts.example.cn/directory/v1?tier=secondary&t=eyJhbGciOiJ…';

function SettingsScreen({ variant = 'ready' }) {
  return (
    <div style={{ height: '100%', overflow: 'auto', background: 'var(--bg)' }}>
      <AppBar kind="sub" title="设置" />
      <div style={{ padding: '4px 16px 24px', display: 'flex', flexDirection: 'column', gap: 12 }}>
        {variant === 'missing-perm' && <HealthCard variant="err" />}
        {variant !== 'missing-perm' && <HealthCard variant="ok" />}

        {variant === 'ready' && (
          <>
            <TierCard
              tier="常用层" url={URL_OK} records={482} added={3} removed={1}
              state="idle" lastSync="3 小时前" lastSyncFull="2026-05-20 06:12:44"
              conflicts={2}
            />
            <TierCard
              tier="不常用层" url={URL_OK2} records={14820} added={0} removed={0}
              state="idle" lastSync="昨天" lastSyncFull="2026-05-19 09:01:10"
            />
          </>
        )}

        {variant === 'syncing' && (
          <>
            <TierCard
              tier="常用层" url={URL_OK} records={479}
              state="syncing" progress={0.62} phase="解析"
            />
            <TierCard
              tier="不常用层" url={URL_OK2} records={14820}
              state="idle" lastSync="昨天" lastSyncFull="2026-05-19 09:01:10"
            />
          </>
        )}

        {variant === 'error' && (
          <>
            <TierCard
              tier="常用层" url={URL_OK} records={482}
              state="error"
              error={{ kind: 'schema', text: '数据格式错误,请联系号码簿维护者' }}
              lastSync="3 小时前"
            />
            <TierCard
              tier="不常用层" url={URL_OK2} records={14820} added={0} removed={0}
              state="idle" lastSync="昨天" lastSyncFull="2026-05-19 09:01:10"
            />
          </>
        )}

        {variant === 'url-error' && (
          <>
            <TierCard
              tier="常用层" url="http://contacts.example.cn/directory/v1"
              urlError="URL 必须以 https:// 开头"
              state="empty"
            />
            <TierCard
              tier="不常用层" url=""
              state="empty"
            />
          </>
        )}

        {variant === 'missing-perm' && (
          <>
            <TierCard
              tier="常用层" url={URL_OK} records={482}
              state="idle" lastSync="3 小时前" lastSyncFull="2026-05-20 06:12:44"
            />
            <TierCard
              tier="不常用层" url={URL_OK2} records={14820}
              state="idle" lastSync="昨天" lastSyncFull="2026-05-19 09:01:10"
            />
          </>
        )}

        <AboutCard />
      </div>
    </div>
  );
}

Object.assign(window, { SettingsScreen });
