// search.jsx — Find page (primary entry) · aligned to spec §5.0

// ── Top row: search + gear, single line ─────────────────────────────────────
// 终版 §5.0.1 brand glyph 暂不上首行;沿用之前定的"首行只要搜索+齿轮"反馈。
function FindTopBar({ value = '', disabled = false, placeholder = '搜索姓名 · 组织 · 号码' }) {
  return (
    <div className="find-top">
      <div className={'search-bar' + (disabled ? ' disabled' : '')} style={{ margin: 0, flex: 1 }}>
        <span style={{ color: 'var(--muted)' }}>{Ico.search('currentColor')}</span>
        <input value={value} placeholder={placeholder} readOnly disabled={disabled} />
        {value && (
          <button className="search-clear">{Ico.cross('currentColor')}</button>
        )}
      </div>
      <button className="ic-btn" title="设置" style={{
        width: 44, height: 44, borderRadius: 12,
        background: 'transparent', border: 0, color: 'var(--ink-2)',
        display: 'grid', placeItems: 'center', cursor: 'pointer', flexShrink: 0,
      }}>{Ico.gear('currentColor')}</button>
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

// ── Highlight ──────────────────────────────────────────────────────────────
// Multi-token highlight: any token substring (case-insensitive) gets marked.
function Hl({ text, tokens }) {
  if (!text || !tokens || tokens.length === 0) return <>{text}</>;
  // Build a regex from non-empty tokens, escaping special chars
  const esc = (s) => s.replace(/[.*+?^${}()|[\]\\]/g, '\\$&');
  const re = new RegExp('(' + tokens.filter(Boolean).map(esc).join('|') + ')', 'gi');
  const parts = String(text).split(re);
  return (
    <>
      {parts.map((part, i) => {
        if (!part) return null;
        const isHit = tokens.some(t => part.toLowerCase() === t.toLowerCase());
        return isHit ? <span className="hit" key={i}>{part}</span> : <React.Fragment key={i}>{part}</React.Fragment>;
      })}
    </>
  );
}

// ── Result row (姓名 + 组织 同行, 号码下方紧贴) ─────────────
function ResultRow({ name, organization, phones, tokens }) {
  return (
    <div className="result-row">
      <div className="head-line">
        <span className="name"><Hl text={name} tokens={tokens} /></span>
        <span className="org"><Hl text={organization} tokens={tokens} /></span>
      </div>
      <div className="phones">
        {phones.map((p, i) => (
          <span className="phone-pill" key={i}>
            <span className="ic">{Ico.dial('currentColor')}</span>
            <Hl text={p} tokens={tokens} />
          </span>
        ))}
      </div>
    </div>
  );
}

// ── Section header (sticky 段标题) ─────────────────────────────────────────
function TierSectionHead({ tier, shownCount, totalCount, truncated }) {
  return (
    <div className="tier-section-head">
      <span className="lbl">{tier}</span>
      <span className="ct">
        · <span className="num">{totalCount.toLocaleString()}</span> 人
        {truncated && (
          <>
            {' '}· 显示前 <span className="num">{shownCount}</span> · 请细化搜索词
          </>
        )}
      </span>
    </div>
  );
}

// ── Org tree (idle 态) ─────────────────────────────────────────────────────
// 3 级:root(tier 根) → sub-org → contact 行。默认折叠。
function OrgTreeNode({
  label, count, depth = 0, expanded = false,
  isLeafContact = false, phones = [],
  defaultPhonesOpen = false,
  children,
}) {
  const [phonesOpen, setPhonesOpen] = React.useState(defaultPhonesOpen);

  if (isLeafContact) {
    // contact 行(三级末梢):
    //   折叠 → 一行: [姓名] ... [主号 pill] [+N ⌄ 切换按钮]
    //   展开 → 两行: 第 1 行 [姓名] ... [⌃ 切换按钮]
    //               第 2 行 [号码1] [号码2] [号码3]   (横向 wrap)
    // 只有右端的 toggle 按钮响应切换;姓名/号码 pill 都有独立点击意图,不会误触。
    const primary = phones[0];
    const extra = phones.length - 1;
    const expandable = extra > 0;
    const showAll = phonesOpen && expandable;
    const onToggle = (e) => { e.stopPropagation(); setPhonesOpen(v => !v); };
    return (
      <div
        className={'org-tree-contact' + (expandable ? ' expandable' : '') + (showAll ? ' open' : '')}
        style={{ paddingLeft: 16 + depth * 18 }}
      >
        <div className="head-row">
          <span className="nm">{label}</span>
          <div style={{ flex: 1 }} />
          {!showAll && primary && (
            <span className="phone-pill" style={{ padding: '3px 8px', fontSize: 13 }}
              onClick={(e) => e.stopPropagation()}>
              <span className="ic">{Ico.dial('currentColor')}</span>{primary}
            </span>
          )}
          {expandable && (
            <button
              className={'toggle-btn' + (showAll ? ' open' : '')}
              type="button"
              onClick={onToggle}
              aria-label={showAll ? '收起号码' : `展开剩余 ${extra} 个号码`}
              aria-expanded={showAll}
            >
              {!showAll && <span className="ct">+{extra}</span>}
              <span className="chev">
                {showAll
                  ? <svg width="14" height="14" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2" strokeLinecap="round" strokeLinejoin="round"><polyline points="6 15 12 9 18 15"/></svg>
                  : Ico.chevDown('currentColor')}
              </span>
            </button>
          )}
        </div>
        {showAll && (
          <div className="phones-stack">
            {phones.map((p, i) => (
              <span className="phone-pill" key={i} style={{ padding: '3px 8px', fontSize: 13 }}
                onClick={(e) => e.stopPropagation()}>
                <span className="ic">{Ico.dial('currentColor')}</span>{p}
              </span>
            ))}
          </div>
        )}
      </div>
    );
  }
  return (
    <>
      <div
        className={'org-tree-node' + (depth === 0 ? ' root' : '')}
        style={{ paddingLeft: 16 + depth * 18 }}
      >
        <span className="caret">
          {expanded ? Ico.chevDown('currentColor') : Ico.chevRight('currentColor')}
        </span>
        <span className="nm">{label}</span>
        <span className="ct">{count.toLocaleString()} 人</span>
      </div>
      {expanded && children}
    </>
  );
}

// ── Idle — 组织浏览 ─────────────────────────────────────────────────────
function OrgBrowse({ expandSelf = false, expandSubOrg = false, demoExpandedContact = false }) {
  return (
    <>
      <div className="org-browse-section">
        <div className="org-browse-section-head">按组织浏览</div>

        {/* root 1 — 直属层 */}
        <OrgTreeNode label="直属层 — 示例科技" count={482} expanded={expandSelf}>
          <OrgTreeNode label="技术中台" count={32} depth={1} expanded={expandSubOrg}>
            <OrgTreeNode isLeafContact depth={2} label="张三"
              defaultPhonesOpen={demoExpandedContact}
              phones={['138 0000 1111', '010 1234 5678', '+86 21 5566 7788']} />
            <OrgTreeNode isLeafContact depth={2} label="李四" phones={['138 0000 2222']} />
            <OrgTreeNode isLeafContact depth={2} label="王五"
              phones={['138 0000 3333', '010 9999 0000']} />
          </OrgTreeNode>
          <OrgTreeNode label="产品" count={18} depth={1} />
          <OrgTreeNode label="财务" count={12} depth={1} />
          <OrgTreeNode label="市场" count={37} depth={1} />
          <OrgTreeNode label="HR" count={9} depth={1} />
          <OrgTreeNode label="(未指定子组织)" count={8} depth={1} />
        </OrgTreeNode>

        {/* root 2 — 行业层 */}
        <OrgTreeNode label="行业层 — 金融业" count={14820} />
      </div>
    </>
  );
}

// ── Empty-state glyph ("未同步号码簿"专用) ─────────────
// 堆叠卡片(号码簿) + 虚线边(空) + 下载箭头角标。
function PhonebookEmptyGlyph({ size = 72 }) {
  return (
    <svg width={size} height={size} viewBox="0 0 72 72" fill="none" aria-hidden>
      <rect x="18" y="14" width="38" height="28" rx="5"
        fill="var(--card-2)" stroke="var(--line)" strokeWidth="1.4" />
      <rect x="12" y="22" width="38" height="28" rx="5"
        fill="var(--card)" stroke="var(--muted)" strokeWidth="1.4"
        strokeDasharray="3 3" />
      <circle cx="20" cy="32" r="2.5" fill="var(--muted)" opacity="0.55" />
      <rect x="26" y="30.5" width="16" height="3" rx="1.5" fill="var(--muted)" opacity="0.45" />
      <rect x="16" y="40" width="30" height="2" rx="1" fill="var(--muted)" opacity="0.30" />
      <rect x="16" y="45" width="22" height="2" rx="1" fill="var(--muted)" opacity="0.25" />
      <circle cx="54" cy="54" r="12" fill="var(--accent)" />
      <path d="M54 48v10 M49 53l5 5 5-5"
        stroke="#fff" strokeWidth="1.9" strokeLinecap="round" strokeLinejoin="round" />
    </svg>
  );
}

// ── Center hint(idle / 空 / 无结果) ────────────────────────────────────
function CenterHint({ title, sub, action, glyph = 'search', tight = false }) {
  const renderIcon = () => {
    if (glyph === 'empty-book') return <PhonebookEmptyGlyph size={72} />;
    const icon = glyph === 'dial' ? Ico.dial('currentColor') : Ico.search('currentColor');
    return (
      <div style={{
        width: 44, height: 44, borderRadius: 12, background: 'var(--card-2)',
        color: 'var(--muted)', display: 'grid', placeItems: 'center', marginBottom: 6,
      }}>{icon}</div>
    );
  };
  return (
    <div style={{
      display: 'flex', flexDirection: 'column', alignItems: 'center',
      justifyContent: 'center', padding: tight ? '36px 32px 12px' : '64px 32px',
      textAlign: 'center', gap: 6,
    }}>
      {renderIcon()}
      <div style={{ fontSize: 14, color: 'var(--ink-2)', fontWeight: 500 }}>{title}</div>
      {sub && <div style={{ fontSize: 12, color: 'var(--muted)' }}>{sub}</div>}
      {action && (
        <button className="btn btn-text" style={{ marginTop: 8, fontSize: 13 }}>
          {action} {Ico.chevRight('currentColor')}
        </button>
      )}
    </div>
  );
}

// ── Find page composer ────────────────────────────────────────────────────
function FindScreen({ variant = 'idle' }) {
  return (
    <div style={{ height: '100%', overflow: 'auto', background: 'var(--bg)' }}>
      {/* Top bar */}
      {variant === 'empty' && <FindTopBar disabled />}
      {(variant === 'idle' || variant === 'idle-drill' || variant === 'perm-missing') && <FindTopBar />}
      {variant === 'name' && <FindTopBar value="张" />}
      {variant === 'number' && <FindTopBar value="138" />}
      {variant === 'token-and' && <FindTopBar value="示例科技 张三" />}
      {variant === 'org-only' && <FindTopBar value="示例科技" />}
      {variant === 'no-result' && <FindTopBar value="周八" />}

      {variant === 'perm-missing' && <HealthBanner text="无法识别来电 · 来电筛查角色未授权" />}

      {/* ─────────────── EMPTY (未同步) ─────────────── */}
      {variant === 'empty' && (
        <CenterHint glyph="empty-book" title="尚未同步号码簿" sub="前往设置添加号码簿源" action="前往设置" />
      )}

      {/* ─────────────── IDLE(默认折叠) ─────────────── */}
      {variant === 'idle' && <OrgBrowse />}

      {/* ─────────────── IDLE · 3 级展开示例 ─────────────── */}
      {variant === 'idle-drill' && <OrgBrowse expandSelf expandSubOrg />}

      {/* ─────────────── IDLE · 多号展开示范 ─────────────── */}
      {variant === 'idle-drill-expanded' && <OrgBrowse expandSelf expandSubOrg demoExpandedContact />}

      {/* ─────────────── PERM MISSING(查找仍可用) ─────────────── */}
      {variant === 'perm-missing' && <OrgBrowse />}

      {/* ─────────────── 姓名 "张":直属 3 条 + 行业 218 条截断 100 ─── */}
      {variant === 'name' && (() => {
        const tk = ['张'];
        return (
          <>
            <TierSectionHead tier="直属层" shownCount={3} totalCount={3} truncated={false} />
            <ResultRow tokens={tk} name="张三"   organization="示例科技 / 技术中台" phones={['138 0000 1111', '010 1234 5678']} />
            <ResultRow tokens={tk} name="张景行" organization="示例科技 / 产品"     phones={['138 0000 4422']} />
            <ResultRow tokens={tk} name="张静"   organization="示例科技 / 财务"     phones={['139 1234 5678']} />

            <TierSectionHead tier="行业层" shownCount={100} totalCount={218} truncated />
            <ResultRow tokens={tk} name="张雨欣" organization="金融业 / 友商集团 / 市场部" phones={['139 8888 0000']} />
            <ResultRow tokens={tk} name="张文"   organization="金融业 / 工商银行 / 个金部" phones={['138 0000 7777']} />
            <ResultRow tokens={tk} name="张子涵" organization="金融业 / 招商银行 / 风控"   phones={['188 0000 9999']} />
            <ResultRow tokens={tk} name="张景明" organization="金融业 / 友商集团 / 技术中台" phones={['138 0000 3322']} />
            <ResultRow tokens={tk} name="张悦"   organization="金融业 / 平安银行 / 信用卡部" phones={['139 5555 8888']} />
            <div className="more-hint">…后续 95 条 · 请细化搜索词</div>
          </>
        );
      })()}

      {/* ─────────────── 号码前缀 "138"(号码命中片段高亮) ─────────── */}
      {variant === 'number' && (() => {
        const tk = ['138'];
        return (
          <>
            <TierSectionHead tier="直属层" shownCount={3} totalCount={3} truncated={false} />
            <ResultRow tokens={tk} name="张三" organization="示例科技 / 技术中台" phones={['138 0000 1111']} />
            <ResultRow tokens={tk} name="李四" organization="示例科技 / 技术中台" phones={['138 0000 2222']} />
            <ResultRow tokens={tk} name="赵青" organization="示例科技 / 财务"     phones={['138 0000 4444']} />

            <TierSectionHead tier="行业层" shownCount={42} totalCount={42} truncated={false} />
            <ResultRow tokens={tk} name="王伟" organization="金融业 / 工商银行 / 个金部" phones={['138 0000 7777']} />
            <ResultRow tokens={tk} name="林子涵" organization="金融业 / 招商银行 / 风控" phones={['138 1188 0000']} />
            <div className="more-hint">…后续 40 条</div>
          </>
        );
      })()}

      {/* ─────────────── 多 token AND:"示例科技 张三" ──────────── */}
      {variant === 'token-and' && (() => {
        const tk = ['示例科技', '张三'];
        return (
          <>
            <div className="token-hint">
              {Ico.info('currentColor')}
              切为 <span className="kbd">示例科技</span> + <span className="kbd">张三</span> ·
              两 token 须同时命中 <code style={{ fontFamily: 'var(--mono)' }}>name / organization / phone</code> 任一字段
            </div>
            <TierSectionHead tier="直属层" shownCount={1} totalCount={1} truncated={false} />
            <ResultRow tokens={tk} name="张三" organization="示例科技 / 技术中台" phones={['138 0000 1111', '010 1234 5678']} />
            {/* 行业层无命中 → 段标题与列表均不显示 */}
          </>
        );
      })()}

      {/* ─────────────── 组织子串 "示例科技":统一列表 ─────────── */}
      {variant === 'org-only' && (() => {
        const tk = ['示例科技'];
        return (
          <>
            <TierSectionHead tier="直属层" shownCount={6} totalCount={6} truncated={false} />
            <ResultRow tokens={tk} name="张三" organization="示例科技 / 技术中台" phones={['138 0000 1111']} />
            <ResultRow tokens={tk} name="李四" organization="示例科技 / 技术中台" phones={['138 0000 2222']} />
            <ResultRow tokens={tk} name="王五" organization="示例科技 / 技术中台" phones={['138 0000 3333']} />
            <ResultRow tokens={tk} name="赵青" organization="示例科技 / 财务"     phones={['010 1234 5678']} />
            <ResultRow tokens={tk} name="林子涵" organization="示例科技 / 财务"   phones={['138 0000 4444']} />
            <ResultRow tokens={tk} name="陈彦" organization="示例科技 / 市场"     phones={['139 0000 5555']} />

            <TierSectionHead tier="行业层" shownCount={1} totalCount={1} truncated={false} />
            <ResultRow tokens={tk} name="陈六" organization="金融业 / 友商集团 / 示例科技子公司" phones={['139 5555 0000']} />
          </>
        );
      })()}

      {/* ─────────────── 无结果 ─────────────── */}
      {variant === 'no-result' && (
        <CenterHint
          title="未在号码簿中找到「周八」"
          sub="可尝试组织名或号码片段"
        />
      )}

      <div style={{ height: 24 }} />
    </div>
  );
}

Object.assign(window, { FindScreen, FindTopBar, HealthBanner });
