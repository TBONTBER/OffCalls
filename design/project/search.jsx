// search.jsx — Find page (primary entry)

function FindAppBar({ banner }) {
  return (
    <div className="app-bar" style={{ height: 56 }}>
      <div className="brand">
        <Glyph size={26} />
        <span>OffCalls</span>
        <span className="kbd" style={{ fontSize: 10, marginLeft: 4, opacity: 0.7 }}>v1.0 · 本机</span>
      </div>
      <button style={{
        background: 'transparent', border: 0, padding: 8, marginRight: -8,
        color: 'var(--ink-2)', cursor: 'pointer', display: 'grid', placeItems: 'center',
      }}>{Ico.gear('currentColor')}</button>
    </div>
  );
}

function SearchBar({ value = '', disabled = false, placeholder = '搜索姓名、组织或号码' }) {
  return (
    <div className={'search-bar' + (disabled ? ' disabled' : '')}>
      <span style={{ color: 'var(--muted)' }}>{Ico.search('currentColor')}</span>
      <input value={value} placeholder={placeholder} readOnly disabled={disabled} />
      {value && (
        <button className="search-clear">{Ico.cross('currentColor')}</button>
      )}
    </div>
  );
}

function HealthBanner({ kind = 'err', text = '无法识别来电 · 来电筛查角色未授权' }) {
  return (
    <div className={'health-banner' + (kind === 'warn' ? ' warn' : '')}>
      <span style={{ display: 'grid', placeItems: 'center' }}>{Ico.cross('currentColor')}</span>
      <span style={{ flex: 1 }}>{text}</span>
      <span style={{ display: 'flex', alignItems: 'center', gap: 4, fontWeight: 500, cursor: 'pointer' }}>
        前往设置 {Ico.chevRight('currentColor')}
      </span>
    </div>
  );
}

// ── Highlight helper ─────────────────────────────────────
function Hl({ text, q }) {
  if (!q) return <>{text}</>;
  const i = text.toLowerCase().indexOf(q.toLowerCase());
  if (i < 0) return <>{text}</>;
  return (
    <>
      {text.slice(0, i)}
      <span className="hit">{text.slice(i, i + q.length)}</span>
      {text.slice(i + q.length)}
    </>
  );
}

// ── Result row (normal mode) ─────────────────────────────
function ResultRow({ name, organization, tier, phones, query }) {
  return (
    <div className="result-row">
      <div className="name-line">
        <span className="name"><Hl text={name} q={query} /></span>
        <span className={'tag' + (tier === '不常用' ? '' : '')}
          style={{ height: 18, fontSize: 10, padding: '0 6px' }}>{tier}</span>
      </div>
      <div className="org"><Hl text={organization} q={query} /></div>
      <div className="phones">
        {phones.map((p, i) => (
          <span className="phone-pill" key={i}>
            <span className="ic">{Ico.dial('currentColor')}</span>
            <Hl text={p} q={query} />
          </span>
        ))}
      </div>
    </div>
  );
}

// ── Org-search row (just name + first phone, inline) ─────
function OrgPersonRow({ name, phones }) {
  return (
    <div style={{
      display: 'flex', alignItems: 'center', gap: 12,
      padding: '10px 4px',
      borderBottom: '1px solid var(--line-2)',
    }}>
      <span style={{ fontSize: 14, color: 'var(--ink)', flex: 1 }}>{name}</span>
      {phones.map((p, i) => (
        <span className="phone-pill" key={i} style={{ padding: '4px 8px', fontSize: 13 }}>
          <span className="ic">{Ico.dial('currentColor')}</span>{p}
        </span>
      ))}
    </div>
  );
}

// ── SubOrg group ─────────────────────────────────────────
function SubOrgGroup({ name, count, expanded = true, people = [] }) {
  return (
    <div className="sub-org">
      <div className="sub-org-head">
        <span style={{ color: 'var(--muted)' }}>
          {expanded ? Ico.chevDown('currentColor') : Ico.chevRight('currentColor')}
        </span>
        <span className="nm">{name}</span>
        <span className="ct">{count} 人</span>
      </div>
      {expanded && people.map((p, i) => <OrgPersonRow key={i} {...p} />)}
    </div>
  );
}

// ── Empty / hint blocks ─────────────────────────────────
function CenterHint({ title, sub, action }) {
  return (
    <div style={{
      display: 'flex', flexDirection: 'column', alignItems: 'center',
      justifyContent: 'center', padding: '64px 32px', textAlign: 'center',
      gap: 8,
    }}>
      <div style={{
        width: 48, height: 48, borderRadius: 12, background: 'var(--card-2)',
        color: 'var(--muted)', display: 'grid', placeItems: 'center', marginBottom: 6,
      }}>{Ico.search('currentColor')}</div>
      <div style={{ fontSize: 14, color: 'var(--ink-2)' }}>{title}</div>
      {sub && <div style={{ fontSize: 12, color: 'var(--muted)' }}>{sub}</div>}
      {action && (
        <button className="btn btn-text" style={{ marginTop: 10, fontSize: 13 }}>
          {action} {Ico.chevRight('currentColor')}
        </button>
      )}
    </div>
  );
}

// ── Find page composer ─────────────────────────────────
function FindScreen({ variant = 'idle' }) {
  return (
    <div style={{ height: '100%', overflow: 'auto', background: 'var(--bg)' }}>
      <FindAppBar />

      {variant === 'perm-missing' && <HealthBanner text="无法识别来电 · 来电筛查角色未授权" />}

      {variant === 'empty' && (
        <>
          <SearchBar disabled />
          <CenterHint title="尚未同步号码簿" action="前往设置" />
        </>
      )}

      {variant === 'idle' && (
        <>
          <SearchBar />
          <div style={{ padding: '24px 16px 0', fontSize: 12, color: 'var(--muted)' }}>
            <span style={{ fontFamily: 'var(--mono)' }}>15,302</span> 条号码 ·
            <span style={{ marginLeft: 4 }}>常用层 <span style={{ fontFamily: 'var(--mono)' }}>482</span></span> ·
            <span style={{ marginLeft: 4 }}>不常用层 <span style={{ fontFamily: 'var(--mono)' }}>14,820</span></span>
          </div>
          <CenterHint title="输入姓名、组织或号码开始查找" />
        </>
      )}

      {variant === 'perm-missing' && (
        <>
          <SearchBar />
          <CenterHint title="输入姓名、组织或号码开始查找" sub="（查找不依赖来电权限,可正常使用）" />
        </>
      )}

      {variant === 'name' && (
        <>
          <SearchBar value="张" />
          <div style={{ padding: '14px 16px 4px', fontSize: 12, color: 'var(--muted)', display: 'flex', alignItems: 'center', gap: 6 }}>
            <span>4 条结果</span>
          </div>
          <ResultRow query="张" name="张三" tier="常用" organization="示例科技 / 技术中台"
            phones={['138 0000 1111', '010 1234 5678']} />
          <ResultRow query="张" name="张景行" tier="常用" organization="示例科技 / 产品"
            phones={['138 0000 4422']} />
          <ResultRow query="张" name="张雨欣" tier="不常用" organization="友商集团 / 市场部"
            phones={['139 8888 0000']} />
          <ResultRow query="张" name="李紫张" tier="不常用" organization="示例物流 / 运营"
            phones={['188 7777 3322']} />
        </>
      )}

      {variant === 'number' && (
        <>
          <SearchBar value="138" />
          <div style={{ padding: '14px 16px 4px', fontSize: 12, color: 'var(--muted)' }}>3 条结果 · 按号码前缀匹配</div>
          <ResultRow query="138" name="张三" tier="常用" organization="示例科技 / 技术中台"
            phones={['138 0000 1111']} />
          <ResultRow query="138" name="李四" tier="常用" organization="示例科技 / 技术中台"
            phones={['138 0000 2222']} />
          <ResultRow query="138" name="赵青" tier="常用" organization="示例科技 / 财务"
            phones={['138 0000 4444']} />
        </>
      )}

      {variant === 'org' && (
        <>
          <SearchBar value="示例科技" />
          <div className="org-banner">
            <div style={{ flex: 1 }}>
              <div className="lbl">组织</div>
              <div className="nm">示例科技</div>
            </div>
            <span className="tag" style={{ height: 26, fontSize: 13, padding: '0 10px' }}>共 6 人</span>
          </div>

          <div style={{ marginTop: 6 }}>
            <SubOrgGroup name="技术中台" count={3} expanded people={[
              { name: '张三', phones: ['138 0000 1111'] },
              { name: '李四', phones: ['138 0000 2222'] },
              { name: '王五', phones: ['138 0000 3333'] },
            ]} />
            <SubOrgGroup name="财务" count={2} expanded people={[
              { name: '赵青', phones: ['010 1234 5678'] },
              { name: '林子涵', phones: ['138 0000 4444'] },
            ]} />
            <SubOrgGroup name="(未指定子组织)" count={1} expanded={false} />
          </div>

          <div className="section-divider">
            <span className="ln" />
            <span className="tx">其它包含「示例科技」的结果</span>
            <span className="ln" />
          </div>
          <ResultRow query="示例科技" name="陈六" tier="不常用" organization="友商集团 / 示例科技子公司"
            phones={['139 5555 0000']} />
        </>
      )}

      {variant === 'no-result' && (
        <>
          <SearchBar value="周八" />
          <CenterHint
            title="未在号码簿中找到「周八」"
            sub="常用层 482 条 · 不常用层 14,820 条已加载" />
        </>
      )}

      <div style={{ height: 24 }} />
    </div>
  );
}

Object.assign(window, { FindScreen, FindAppBar, SearchBar, HealthBanner });
