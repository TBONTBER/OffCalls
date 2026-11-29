// onboarding.jsx — Welcome + permission steps

function ScreenScroll({ children, pad = 24 }) {
  return <div style={{ height: '100%', overflow: 'auto', padding: pad }}>{children}</div>;
}

// ── A. Welcome ──────────────────────────────────────────────
function OnbWelcome() {
  return (
    <ScreenScroll pad={0}>
      <div style={{ padding: '64px 28px 28px', display: 'flex', flexDirection: 'column', height: '100%' }}>
        <Glyph size={56} />
        <div style={{ marginTop: 'auto' }}>
          <h1 style={{
            fontSize: 34, lineHeight: 1.15, letterSpacing: '-0.6px',
            fontWeight: 600, margin: 0, color: 'var(--ink)',
          }}>来电时,<br/>知道是谁。</h1>
          <p style={{ marginTop: 18, marginBottom: 0, fontSize: 15, lineHeight: 1.55, color: 'var(--ink-2)', maxWidth: 320 }}>
            OffCalls 把公司号码簿同步到本机,在内部同事的来电与拨出时显示姓名与组织。
          </p>

          <div style={{ marginTop: 28, paddingTop: 18, borderTop: '1px solid var(--line)' }}>
            <div className="label" style={{ marginBottom: 10 }}>我们不做的事</div>
            <div style={{ display: 'flex', flexDirection: 'column', gap: 8, fontSize: 14, color: 'var(--ink-2)' }}>
              <NotRow text="不读取系统通讯录" />
              <NotRow text="不拦截或标记骚扰电话" />
              <NotRow text="不上传任何号码或行为" />
            </div>
          </div>

          <button className="btn btn-primary" style={{ marginTop: 28, width: '100%' }}>
            开始配置
          </button>
          <div style={{ textAlign: 'center', marginTop: 12, fontSize: 12, color: 'var(--muted)' }}>
            约 3 步 · 1 分钟
          </div>
        </div>
      </div>
    </ScreenScroll>
  );
}
function NotRow({ text }) {
  return (
    <div style={{ display: 'flex', alignItems: 'center', gap: 10 }}>
      <span style={{
        width: 16, height: 16, borderRadius: 4, display: 'grid', placeItems: 'center',
        background: 'var(--card-2)', color: 'var(--muted)',
      }}>{Ico.cross('currentColor')}</span>
      <span>{text}</span>
    </div>
  );
}

// ── Stepper ─────────────────────────────────────────────────
function StepDots({ step, total }) {
  return (
    <div style={{ display: 'flex', gap: 6 }}>
      {Array.from({ length: total }).map((_, i) => (
        <span key={i} style={{
          width: i === step ? 22 : 6, height: 6, borderRadius: 3,
          background: i <= step ? 'var(--ink)' : 'var(--line)',
          transition: '200ms',
        }} />
      ))}
    </div>
  );
}

// ── B. Permission · ROLE_CALL_SCREENING ────────────────────
function OnbPermCall() {
  return (
    <ScreenScroll pad={0}>
      <div style={{ display: 'flex', flexDirection: 'column', height: '100%' }}>
        <div style={{ padding: '24px 24px 0', display: 'flex', alignItems: 'center', justifyContent: 'space-between' }}>
          <StepDots step={0} total={2} />
          <span className="kbd" style={{ fontSize: 11 }}>1 / 2</span>
        </div>

        <div style={{ padding: '32px 24px 0' }}>
          <div style={{
            width: 56, height: 56, borderRadius: 14, background: 'var(--accent-2)', color: 'var(--accent)',
            display: 'grid', placeItems: 'center', marginBottom: 22,
          }}>{Ico.phone('currentColor')}</div>

          <h2 style={{ fontSize: 26, margin: 0, letterSpacing: '-0.4px', lineHeight: 1.2 }}>
            授予 OffCalls<br/>来电筛查角色
          </h2>
          <p style={{ marginTop: 14, marginBottom: 0, fontSize: 14, color: 'var(--ink-2)', lineHeight: 1.6 }}>
            这是 Android 用于在响铃前介入来电的系统角色。OffCalls 仅读取号码后显示姓名,<b style={{ color: 'var(--ink)', fontWeight: 600 }}>不拒接、不静音、不屏蔽</b>。
          </p>
        </div>

        <div style={{ margin: '24px 24px 0', background: '#fff', border: '1px solid var(--line)', borderRadius: 14, padding: 14 }}>
          <div style={{ fontSize: 12, color: 'var(--muted)', letterSpacing: 0.3, marginBottom: 8 }}>系统弹窗预览</div>
          <div style={{ padding: '12px 4px' }}>
            <div style={{ fontSize: 16, fontWeight: 600 }}>是否允许 OffCalls 充当来电筛查应用?</div>
            <div style={{ fontSize: 13, color: 'var(--ink-2)', marginTop: 6, lineHeight: 1.5 }}>
              此应用可在响铃前读取来电号码,并将其匹配到本机已下载的号码簿。
            </div>
            <div style={{ display: 'flex', gap: 8, marginTop: 14, justifyContent: 'flex-end' }}>
              <button className="btn btn-ghost" style={{ height: 36, fontSize: 13, padding: '0 14px' }}>拒绝</button>
              <button className="btn btn-primary" style={{ height: 36, fontSize: 13, padding: '0 14px' }}>允许</button>
            </div>
          </div>
        </div>

        <div style={{ marginTop: 'auto', padding: 24 }}>
          <button className="btn btn-primary" style={{ width: '100%' }}>前往授权</button>
          <button className="btn btn-text" style={{ marginTop: 14, width: '100%', justifyContent: 'center' }}>稍后</button>
        </div>
      </div>
    </ScreenScroll>
  );
}

// ── C. Permission · Notifications ──────────────────────────
function OnbPermNotif() {
  return (
    <ScreenScroll pad={0}>
      <div style={{ display: 'flex', flexDirection: 'column', height: '100%' }}>
        <div style={{ padding: '24px 24px 0', display: 'flex', alignItems: 'center', justifyContent: 'space-between' }}>
          <StepDots step={1} total={2} />
          <span className="kbd" style={{ fontSize: 11 }}>2 / 2</span>
        </div>

        <div style={{ padding: '32px 24px 0' }}>
          <div style={{
            width: 56, height: 56, borderRadius: 14, background: 'var(--card-2)', color: 'var(--ink)',
            display: 'grid', placeItems: 'center', marginBottom: 22,
          }}>{Ico.bell('currentColor')}</div>

          <h2 style={{ fontSize: 26, margin: 0, letterSpacing: '-0.4px', lineHeight: 1.2 }}>
            允许显示通知
          </h2>
          <p style={{ marginTop: 14, marginBottom: 0, fontSize: 14, color: 'var(--ink-2)', lineHeight: 1.6 }}>
            来电匹配成功后,OffCalls 以悬浮通知告诉你"是谁、在哪个部门"。通知会在 60 秒后自动消失。
          </p>
        </div>

        {/* Mini heads-up preview */}
        <div style={{ margin: '28px 24px 0' }}>
          <div className="label" style={{ marginBottom: 10 }}>预览</div>
          <div style={{
            background: '#1B1D1F', borderRadius: 16, padding: '12px 14px',
            color: '#F2EFE9',
          }}>
            <div style={{ display: 'flex', alignItems: 'center', gap: 8, fontSize: 12, opacity: 0.7 }}>
              <span style={{
                width: 16, height: 16, borderRadius: 4, background: '#F6F3EC', color: '#1A1816',
                display: 'grid', placeItems: 'center', fontFamily: 'var(--mono)', fontSize: 9, fontWeight: 700,
              }}>O</span>
              OffCalls · 现在
            </div>
            <div style={{ fontSize: 16, fontWeight: 600, marginTop: 4 }}>Offcalls · 来电 · 张三</div>
            <div style={{ fontSize: 13, marginTop: 2, opacity: 0.75 }}>示例科技 / 技术中台</div>
          </div>
        </div>

        <div style={{ marginTop: 'auto', padding: 24 }}>
          <button className="btn btn-primary" style={{ width: '100%' }}>开启通知</button>
        </div>
      </div>
    </ScreenScroll>
  );
}

Object.assign(window, { OnbWelcome, OnbPermCall, OnbPermNotif });
