// headsup.jsx — Heads-up notification samples

// ── Backdrops ───────────────────────────────────────────────
function LockBackdrop({ time = '21:08', date = '5 月 20 日 · 星期三' }) {
  return (
    <div className="lock-bg">
      <div className="lock-time">
        <div className="hh num">{time}</div>
        <div className="dd">{date}</div>
      </div>
      <div style={{ position: 'absolute', bottom: 24, left: 0, right: 0, display: 'flex', justifyContent: 'space-between', padding: '0 32px' }}>
        <span style={{
          width: 44, height: 44, borderRadius: '50%', background: 'rgba(255,255,255,0.10)',
          display: 'grid', placeItems: 'center', color: '#fff',
        }}>
          <svg width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2"><path d="M12 1l3 6h6l-4.5 4.5L18 18l-6-3-6 3 1.5-6.5L3 7h6z"/></svg>
        </span>
        <span style={{
          width: 44, height: 44, borderRadius: '50%', background: 'rgba(255,255,255,0.10)',
          display: 'grid', placeItems: 'center', color: '#fff',
        }}>
          <svg width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2"><circle cx="12" cy="13" r="3"/><path d="M9 3h6l2 4h3v12H4V7h3z"/></svg>
        </span>
      </div>
    </div>
  );
}

function CallBackdrop({ number = '+86 138 0000 1111', out = false, kind = 'incoming' }) {
  // kind: 'incoming' | 'outgoing'
  const isOut = kind === 'outgoing';
  return (
    <div className="call-incoming" style={{
      background: isOut
        ? 'radial-gradient(120% 90% at 50% 10%, #1f2d24 0%, #0e1714 70%, #050a07 100%)'
        : undefined,
    }}>
      <div className="from">{isOut ? '正在拨打 · 移动' : '来电 · 移动'}</div>
      <div className="num">{number}</div>
      <div style={{ marginTop: 18, fontSize: 13, opacity: 0.5 }}>{isOut ? '0:02' : '响铃中…'}</div>
      <div className="actions">
        {isOut ? (
          <div className="call-btn red" style={{ margin: '0 auto' }}>
            <svg width="28" height="28" viewBox="0 0 24 24" fill="none" stroke="white" strokeWidth="2.4" strokeLinecap="round"><path d="M22 16.92v3a2 2 0 0 1-2.18 2 19.79 19.79 0 0 1-8.63-3.07 19.5 19.5 0 0 1-6-6 19.79 19.79 0 0 1-3.07-8.67A2 2 0 0 1 4.11 2h3a2 2 0 0 1 2 1.72c.13.96.37 1.9.72 2.81a2 2 0 0 1-.45 2.11L8.09 9.91a16 16 0 0 0 6 6l1.27-1.27a2 2 0 0 1 2.11-.45c.91.35 1.85.59 2.81.72A2 2 0 0 1 22 16.92z"/></svg>
          </div>
        ) : (
          <>
            <div className="call-btn red">
              <svg width="28" height="28" viewBox="0 0 24 24" fill="none" stroke="white" strokeWidth="2.4" strokeLinecap="round"><path d="M22 16.92v3a2 2 0 0 1-2.18 2 19.79 19.79 0 0 1-8.63-3.07 19.5 19.5 0 0 1-6-6 19.79 19.79 0 0 1-3.07-8.67A2 2 0 0 1 4.11 2h3a2 2 0 0 1 2 1.72c.13.96.37 1.9.72 2.81a2 2 0 0 1-.45 2.11L8.09 9.91a16 16 0 0 0 6 6l1.27-1.27a2 2 0 0 1 2.11-.45c.91.35 1.85.59 2.81.72A2 2 0 0 1 22 16.92z"/></svg>
            </div>
            <div className="call-btn green">
              <svg width="28" height="28" viewBox="0 0 24 24" fill="none" stroke="white" strokeWidth="2.4" strokeLinecap="round"><path d="M22 16.92v3a2 2 0 0 1-2.18 2 19.79 19.79 0 0 1-8.63-3.07 19.5 19.5 0 0 1-6-6 19.79 19.79 0 0 1-3.07-8.67A2 2 0 0 1 4.11 2h3a2 2 0 0 1 2 1.72c.13.96.37 1.9.72 2.81a2 2 0 0 1-.45 2.11L8.09 9.91a16 16 0 0 0 6 6l1.27-1.27a2 2 0 0 1 2.11-.45c.91.35 1.85.59 2.81.72A2 2 0 0 1 22 16.92z"/></svg>
            </div>
          </>
        )}
      </div>
    </div>
  );
}

// ── Heads-up notification card ──────────────────────────────
function HeadsUp({ dark = false, kind = 'incoming', name, organization, candidates, expanded = false }) {
  // kind: 'incoming' | 'outgoing' | 'guess'
  const verb = kind === 'outgoing' ? '拨出' : '来电';
  const isGuess = kind === 'guess';
  const isCollapsedGuess = isGuess && !expanded;

  let title;
  if (isCollapsedGuess) {
    const first = candidates[0];
    title = `Offcalls · ${verb} · 推测 · ${first.name} · ${first.org}`;
  } else if (isGuess) {
    title = `Offcalls · ${verb} · 推测(${candidates.length} 人)`;
  } else {
    title = `Offcalls · ${verb} · ${name}`;
  }

  return (
    <div className={'headsup' + (dark ? ' dark' : '')}>
      <div className="hu-head">
        <span className="glyph">O</span>
        <span>OffCalls</span>
        <span style={{ opacity: 0.5 }}>· 现在</span>
        <span style={{ marginLeft: 'auto', display: 'flex', alignItems: 'center', gap: 4, opacity: 0.5 }}>
          {expanded ? null : Ico.caretDown('currentColor')}
        </span>
      </div>
      <div className="hu-title">{title}</div>

      {kind !== 'guess' && (
        <div className="hu-body">
          {organization ? <span className="org">{organization}</span> : <span className="org" style={{ opacity: 0.5 }}>—</span>}
        </div>
      )}

      {isCollapsedGuess && (
        <div className="hu-body">
          <span className="org">下拉展开 · 还有 {candidates.length - 1} 位候选</span>
        </div>
      )}

      {isGuess && expanded && (
        <div className="hu-list">
          {candidates.map((c, i) => (
            <div className="item" key={i}>
              <span className="nm">{c.name}</span>
              <span style={{ opacity: 0.55 }}>·</span>
              <span style={{ opacity: 0.75 }}>{c.org}</span>
            </div>
          ))}
        </div>
      )}
    </div>
  );
}

// ── Composed scenes ────────────────────────────────────────
function HU_SingleLocked() {
  return (
    <>
      <LockBackdrop />
      <HeadsUp dark kind="incoming" name="张三" organization="示例科技 / 技术中台" />
    </>
  );
}
function HU_SingleActive() {
  return (
    <>
      <CallBackdrop number="+86 138 0000 1111" />
      <HeadsUp dark kind="incoming" name="张三" organization="示例科技 / 技术中台" />
    </>
  );
}
function HU_GuessLocked() {
  return (
    <>
      <LockBackdrop />
      <HeadsUp dark kind="guess" candidates={[
        { name: '李四', org: '示例科技' },
        { name: '王五', org: '示例科技' },
        { name: '张三', org: '友商集团' },
      ]} />
    </>
  );
}
function HU_GuessExpanded() {
  return (
    <>
      <CallBackdrop number="+86 138 0000 1111" />
      <HeadsUp dark kind="guess" expanded candidates={[
        { name: '李四', org: '示例科技' },
        { name: '林子涵', org: '示例科技' },
        { name: '王五', org: '示例科技' },
        { name: '张三', org: '友商集团' },
      ]} />
    </>
  );
}
function HU_Outgoing() {
  return (
    <>
      <CallBackdrop number="010 1234 5678" kind="outgoing" />
      <HeadsUp dark kind="outgoing" name="赵青" organization="示例科技 / 财务" />
    </>
  );
}

Object.assign(window, {
  LockBackdrop, CallBackdrop, HeadsUp,
  HU_SingleLocked, HU_SingleActive, HU_GuessLocked, HU_GuessExpanded, HU_Outgoing,
});
