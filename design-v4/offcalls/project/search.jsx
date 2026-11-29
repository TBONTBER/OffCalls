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

// ── Shared: 2-号溢出探测 ─────────────────────────────────────────────────
// 两条号码优先并排;若同行塞不下(长号 / 窄屏)则回退为「主号 + +1 ⌄」。
// 用一个不可见、强制单行的"幽灵"层量 scrollWidth vs clientWidth。
// ResultRow 与组织树叶节点共用,保证两处行为完全一致。
function useTwoPhoneOverflow(isTwo, a, b) {
  const ref = React.useRef(null);
  const [overflow, setOverflow] = React.useState(false);
  React.useLayoutEffect(() => {
    if (!isTwo) { setOverflow(false); return; }
    const el = ref.current;
    if (!el) return;
    const check = () => {
      const o = el.scrollWidth > el.clientWidth + 0.5;
      setOverflow(prev => prev === o ? prev : o);
    };
    check();
    const ro = new ResizeObserver(check);
    ro.observe(el);
    return () => ro.disconnect();
  }, [isTwo, a, b]);
  return [ref, overflow];
}

// ── Result row (姓名 + 组织 同行, 号码下方紧贴) ─────────────
// 多号折叠规则(与 idle 组织树叶节点一致):
//  • 1 号              → 单胶囊
//  • 2 号              → 两胶囊并排 · 带设备实测透出时回退主号 + +1 ⌄
//  • 号码字段被搜索命中 → 默认展开所有命中号码,未命中收到 `+N ⌄`
//  • 仅姓名/组织命中    → 默认显示主号(phones[0]),其余收到 `+N ⌄`
//  • 全部号码命中       → 全部展开,无 toggle(高亮本身即证据,不额外贴标)
//  • 展开态(有 toggle 且用户已展开)→ 号码竖向右对齐列,toggle 锚定首行右上
function ResultRow({ name, organization, phones, tokens }) {
  const lowerTokens = (tokens || []).filter(Boolean).map(t => t.toLowerCase());
  const matched = phones.map(p => {
    const lp = String(p).toLowerCase();
    return lowerTokens.some(t => lp.includes(t));
  });
  const anyMatch = matched.some(Boolean);

  // 号码恒竖排右对齐:行本就因 name+org 占两行高,故 1~2 号竖排「免费」
  // 利用已有第二行高度,且号码 1↔姓名、号码 2↔组织 形成 2×2 视觉网格。
  // 默认可见集:
  //   • ≤2 号  → 全显示(竖排 1~2 行,与 name/org 等高)
  //   • 3+ 号  → 默认 2 行,chevron 竖向展开其余;命中号码始终在默认集内(搜索完整性)
  let defaultVisible;
  if (phones.length <= 2) {
    defaultVisible = phones.map((_, i) => i);
  } else if (anyMatch) {
    defaultVisible = phones.map((_, i) => i).filter(i => matched[i]);
    if (defaultVisible.length < 2) {
      // 仅 1 个命中 → 补一个未命中号凑满 2 行,视觉与 name/org 对齐
      for (let i = 0; i < phones.length; i++) {
        if (!defaultVisible.includes(i)) { defaultVisible.push(i); break; }
      }
      defaultVisible.sort((a, b) => a - b);
    }
  } else {
    defaultVisible = [0, 1];
  }
  const hiddenCount = phones.length - defaultVisible.length;
  const expandable = hiddenCount > 0;

  const [open, setOpen] = React.useState(false);
  const showAll = open || !expandable;
  const userExpanded = open && expandable;
  const visibleIdx = showAll ? phones.map((_, i) => i) : defaultVisible;

  return (
    <div className={'result-row' + (userExpanded ? ' open' : '')}>
      <div className="meta">
        <div className="name"><Hl text={name} tokens={tokens} /></div>
        <div className="org"><Hl text={organization} tokens={tokens} /></div>
      </div>
      <div className="phones">
        {visibleIdx.map(i => (
          <span className="phone-pill" key={i}>
            <Hl text={phones[i]} tokens={tokens} />
          </span>
        ))}
      </div>
      {expandable && (
        // toggle 提为 .result-row 直接子元素 · 右上锚定
        // 展开时号码胶囊在 .phones 内自由 wrap,不影响 toggle 位置
        <button
          className={'toggle-btn' + (showAll ? ' open' : '')}
          type="button"
          onClick={(e) => { e.stopPropagation(); setOpen(v => !v); }}
          aria-expanded={showAll}
          aria-label={showAll ? '收起号码' : '展开更多号码'}
        >
          <span className="chev">
            {showAll
              ? <svg width="12" height="12" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2.2" strokeLinecap="round" strokeLinejoin="round"><polyline points="6 15 12 9 18 15"/></svg>
              : <svg width="12" height="12" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2.2" strokeLinecap="round" strokeLinejoin="round"><polyline points="6 9 12 15 18 9"/></svg>}
          </span>
        </button>
      )}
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
    // contact 行 — 与查找页 ResultRow 统一:
    //   meta(姓名) | phones 列(visibleIdx 渲染 · wrap) | toggle(锚定右上,折叠/展开位置不动)
    //   统一规则:折叠态「最多显示前 2 个号码(放得下时)」,chevron 揭示其余。
    //   • 1 号       → 单胶囊,无 toggle
    //   • 2 号       → 并排全展开(放得下);塞不下才回退「主号 + chevron」
    //   • 3+ 号      → 默认前 2 个 + chevron(始终存在 → .phones 宽度稳定)
    //   • toggle 不带 +N 计数,纯展开/折叠 chevron —— 收窄按钮、号码右移,
    //     名字↔号码间距更大、呼吸感更足(信息密度换留白的有意取舍)。
    //   • 展开态:号码竖向右对齐列,toggle 锚定首行右上(折叠/展开位置不变)
    const multi = phones.length >= 2;
    const [ghostRef, firstTwoOverflow] = useTwoPhoneOverflow(multi, phones[0], phones[1]);
    // 折叠时显示几个:放得下就 2,否则 1
    const collapsedCount = !multi ? 1 : (firstTwoOverflow ? 1 : 2);
    const expandable = phones.length > collapsedCount;
    const userExpanded = phonesOpen && expandable;     // 实际"用户已展开"语义(CSS 用)
    const showAll = userExpanded || !expandable;        // 渲染逻辑用:全部可见?
    const visibleIdx = showAll
      ? phones.map((_, i) => i)
      : phones.map((_, i) => i).slice(0, collapsedCount);
    const onToggle = (e) => { e.stopPropagation(); setPhonesOpen(v => !v); };
    return (
      <div
        className={'org-tree-contact' + (expandable ? ' expandable' : '') + (userExpanded ? ' open' : '')}
        style={{ paddingLeft: 16 + depth * 18 }}
      >
        <span className="nm">{label}</span>
        <div className="phones">
          {multi && (
            // 测量幽灵:强制单行量 scrollWidth,判断前两条是否塞得下
            <div className="phones-ghost" ref={ghostRef} aria-hidden>
              <span className="phone-pill">{phones[0]}</span>
              <span className="phone-pill">{phones[1]}</span>
            </div>
          )}
          {visibleIdx.map(i => (
            <span className="phone-pill" key={i}
              onClick={(e) => e.stopPropagation()}>
              {phones[i]}
            </span>
          ))}
        </div>
        {expandable && (
          <button
            className={'toggle-btn' + (showAll ? ' open' : '')}
            type="button"
            onClick={onToggle}
            aria-label={showAll ? '收起号码' : '展开更多号码'}
            aria-expanded={showAll}
          >
            <span className="chev">
              {showAll
                ? <svg width="12" height="12" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2.2" strokeLinecap="round" strokeLinejoin="round"><polyline points="6 15 12 9 18 15"/></svg>
                : <svg width="12" height="12" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2.2" strokeLinecap="round" strokeLinejoin="round"><polyline points="6 9 12 15 18 9"/></svg>}
            </span>
          </button>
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
      {variant === 'number-overflow' && <FindTopBar value="8888" />}
      {variant === 'number-mixed' && <FindTopBar value="138" />}
      {variant === 'org-multi' && <FindTopBar value="示例科技" />}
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
      {/* 直属层混 1 / 2 / 3+ 号:姓名命中 → 号码字段未参与 → 3+ 折叠为主号 + +N ⌄ */}
      {variant === 'name' && (() => {
        const tk = ['张'];
        return (
          <>
            <TierSectionHead tier="直属层" shownCount={4} totalCount={4} truncated={false} />
            {/* 3 号 → 主号 + +2 ⌄ (号码字段未命中) */}
            <ResultRow tokens={tk} name="张三"   organization="示例科技 / 技术中台"
              phones={['138 0000 1111', '010 1234 5678', '+86 21 5566 7788']} />
            {/* 2 号 → 双显 */}
            <ResultRow tokens={tk} name="张景行" organization="示例科技 / 产品"
              phones={['138 0000 4422', '010 8866 5544']} />
            {/* 4 号 → 主号 + +3 ⌄ */}
            <ResultRow tokens={tk} name="张静"   organization="示例科技 / 财务"
              phones={['139 1234 5678', '010 9988 7766', '+86 21 7788 9900', '021 6655 4433']} />
            {/* 1 号 */}
            <ResultRow tokens={tk} name="张景明" organization="示例科技 / 市场"
              phones={['138 0000 6611']} />

            <TierSectionHead tier="行业层" shownCount={100} totalCount={218} truncated />
            <ResultRow tokens={tk} name="张雨欣" organization="金融业 / 友商集团 / 市场部"  phones={['139 8888 0000']} />
            <ResultRow tokens={tk} name="张文"   organization="金融业 / 工商银行 / 个金部"  phones={['138 0000 7777', '010 6688 9900', '+86 21 3344 5566']} />
            <ResultRow tokens={tk} name="张子涵" organization="金融业 / 招商银行 / 风控"    phones={['188 0000 9999']} />
            <ResultRow tokens={tk} name="张景明" organization="金融业 / 友商集团 / 技术中台" phones={['138 0000 3322']} />
            <ResultRow tokens={tk} name="张悦"   organization="金融业 / 平安银行 / 信用卡部" phones={['139 5555 8888']} />
            <div className="more-hint">…后续 95 条 · 请细化搜索词</div>
          </>
        );
      })()}

      {/* ─────────────── 号码前缀 "138"(号码命中片段高亮) ─────────── */}
      {/* 规范展示:1 / 2 / 3+ 号在同一搜索下并排呈现,验证多号规则 */}
      {variant === 'number' && (() => {
        const tk = ['138'];
        return (
          <>
            <TierSectionHead tier="直属层" shownCount={4} totalCount={4} truncated={false} />
            {/* 1 号 */}
            <ResultRow tokens={tk} name="李四" organization="示例科技 / 技术中台"
              phones={['138 0000 2222']} />
            {/* 2 号 命中 1 → 两条直显(覆盖现实大多数情况) */}
            <ResultRow tokens={tk} name="张三" organization="示例科技 / 技术中台"
              phones={['138 0000 1111', '010 1234 5678']} />
            {/* 3 号 命中 2 → 显示 2 命中号 + +1 其他号码 折叠 */}
            <ResultRow tokens={tk} name="王五" organization="示例科技 / 技术中台"
              phones={['138 0000 3333', '138 7788 9900', '010 4455 6677']} />
            {/* 3 号 全命中 → 全展开,无 toggle(高亮已证明全命中) */}
            <ResultRow tokens={tk} name="赵青" organization="示例科技 / 财务"
              phones={['138 0000 4444', '138 2255 6677', '138 3344 5566']} />

            <TierSectionHead tier="行业层" shownCount={42} totalCount={42} truncated={false} />
            <ResultRow tokens={tk} name="王伟"   organization="金融业 / 工商银行 / 个金部" phones={['138 0000 7777']} />
            <ResultRow tokens={tk} name="林子涵" organization="金融业 / 招商银行 / 风控" phones={['138 1188 0000']} />
            <div className="more-hint">…后续 40 条</div>
          </>
        );
      })()}

      {/* ─────────────── 号码 · 2 号但同行挤不下 → 回退折叠 ─────── */}
      {variant === 'number-overflow' && (() => {
        const tk = ['8888'];
        return (
          <>
            <TierSectionHead tier="直属层" shownCount={3} totalCount={3} truncated={false} />
            {/* 短号正常并排 */}
            <ResultRow tokens={tk} name="李四" organization="示例科技 / 技术中台"
              phones={['138 0000 8888', '010 1234 5678']} />
            {/* 长号(带分机)塞不下 → 折叠 */}
            <ResultRow tokens={tk} name="张三" organization="示例科技 / 技术中台"
              phones={['+86 138 0000 8888 转 8888', '+86 010 1234 5678 转 2222']} />
            <ResultRow tokens={tk} name="王五" organization="示例科技 / 技术中台"
              phones={['+86 010 9876 5432 转 8888-101', '139 7777 0000']} />
          </>
        );
      })()}

      {/* ─────────────── 号码 "138" · 一人多号 · 部分命中 ─────── */}
      {variant === 'number-mixed' && (() => {
        const tk = ['138'];
        return (
          <>
            <TierSectionHead tier="直属层" shownCount={3} totalCount={3} truncated={false} />
            {/* 张三:3 号命中 1 → 显示 138 那条,其余 +2 其他号码 折叠 */}
            <ResultRow tokens={tk} name="张三" organization="示例科技 / 技术中台"
              phones={['138 0000 1111', '010 1234 5678', '+86 21 5566 7788']} />
            {/* 王五:2 号 → 全展开,即便 010 不命中也直显,无折叠按钮 */}
            <ResultRow tokens={tk} name="王五" organization="示例科技 / 技术中台"
              phones={['138 0000 3333', '010 9999 0000']} />
            {/* 李四:单号 → 无折叠按钮 */}
            <ResultRow tokens={tk} name="李四" organization="示例科技 / 技术中台"
              phones={['138 0000 2222']} />
          </>
        );
      })()}

      {/* ─────────────── 组织 "示例科技" · 一人多号 · 号码字段未命中 ─── */}
      {variant === 'org-multi' && (() => {
        const tk = ['示例科技'];
        return (
          <>
            <TierSectionHead tier="直属层" shownCount={3} totalCount={3} truncated={false} />
            {/* 张三:3 号 → 显示主号 + 2 折叠 */}
            <ResultRow tokens={tk} name="张三" organization="示例科技 / 技术中台"
              phones={['138 0000 1111', '010 1234 5678', '+86 21 5566 7788']} />
            {/* 王五:2 号 → 全展开,无折叠按钮(覆盖现实大多数情况) */}
            <ResultRow tokens={tk} name="王五" organization="示例科技 / 技术中台"
              phones={['138 0000 3333', '010 9999 0000']} />
            {/* 李四:单号 → 直显 */}
            <ResultRow tokens={tk} name="李四" organization="示例科技 / 技术中台"
              phones={['138 0000 2222']} />
          </>
        );
      })()}

      {/* ─────────────── 多 token AND:"示例科技 张三" ──────────── */}
      {variant === 'token-and' && (() => {
        const tk = ['示例科技', '张三'];
        return (
          <>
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
