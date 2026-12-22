import { useState, type FormEvent } from 'react';
import { useLocation, useNavigate } from 'react-router-dom';
import { ShieldCheck } from 'lucide-react';
import { ApiError } from '../api/client';
import { useAuth } from '../context/AuthContext';

export function AuthPage() {
  const { login, register } = useAuth();
  const navigate = useNavigate();
  const location = useLocation();
  const redirectTo = (location.state as { redirectTo?: string } | null)?.redirectTo || '/applications';

  const [mode, setMode] = useState<'login' | 'register'>('login');
  const [email, setEmail] = useState('');
  const [password, setPassword] = useState('');
  const [fullName, setFullName] = useState('');
  const [phone, setPhone] = useState('');
  const [submitting, setSubmitting] = useState(false);
  const [error, setError] = useState('');

  const handleSubmit = async (e: FormEvent) => {
    e.preventDefault();
    setSubmitting(true);
    setError('');
    try {
      if (mode === 'login') {
        const user = await login(email.trim(), password);
        navigate(user.role === 'ADMIN' || user.role === 'REVIEWER' ? '/staff' : redirectTo, { replace: true });
      } else {
        await register({
          email: email.trim(),
          password,
          fullName: fullName.trim(),
          phone: phone.trim() || undefined,
        });
        navigate(redirectTo, { replace: true });
      }
    } catch (err) {
      setError(err instanceof ApiError ? err.message : 'Không thể xác thực. Vui lòng thử lại.');
    } finally {
      setSubmitting(false);
    }
  };

  return (
    <div className="split-2" style={{ maxWidth: 980, margin: '12px auto 0', alignItems: 'stretch' }}>
      <section
        className="card-subtle"
        style={{
          display: 'flex',
          flexDirection: 'column',
          justifyContent: 'space-between',
          padding: 32,
          gap: 24,
        }}
      >
        <div>
          <div className="page-kicker">Phòng Đào tạo &amp; Tuyển sinh</div>
          <h1 style={{ fontSize: 28, lineHeight: '36px', marginTop: 6 }}>
            Hồ sơ Tuyển sinh Chính quy 2026
          </h1>
          <p style={{ marginTop: 12 }}>
            Cổng tiếp nhận, kiểm tra giấy tờ và xét duyệt hồ sơ trực tuyến. Mọi yêu cầu đều được gắn mã{' '}
            <span className="mono">X-Correlation-Id</span> và bảo vệ bằng cơ chế xác thực JWT Access / Refresh Token.
          </p>
        </div>

        <ul style={{ margin: 0, paddingLeft: 18, color: 'var(--ink-secondary)', display: 'flex', flexDirection: 'column', gap: 10 }}>
          <li>Tạo hồ sơ nháp an toàn với khóa chống nộp lặp (<span className="mono">Idempotency-Key</span>).</li>
          <li>Theo dõi tiến trình 5 chặng tự động qua hệ thống sự kiện Kafka.</li>
          <li>Thu hồi phiên đăng nhập tức thì bằng Redis Blacklist khi đăng xuất.</li>
        </ul>
      </section>

      <section className="card" style={{ padding: 32 }}>
        <div className="tabs" role="tablist" aria-label="Chọn đăng nhập hoặc đăng ký" style={{ width: '100%' }}>
          <button
            type="button"
            role="tab"
            aria-selected={mode === 'login'}
            className={`tab-btn ${mode === 'login' ? 'active' : ''}`}
            style={{ flex: 1 }}
            onClick={() => { setMode('login'); setError(''); }}
          >
            Đăng nhập
          </button>
          <button
            type="button"
            role="tab"
            aria-selected={mode === 'register'}
            className={`tab-btn ${mode === 'register' ? 'active' : ''}`}
            style={{ flex: 1 }}
            onClick={() => { setMode('register'); setError(''); }}
          >
            Đăng ký thí sinh
          </button>
        </div>

        {error && (
          <div className="alert alert-error" style={{ marginBottom: 16 }}>
            {error}
          </div>
        )}

        <form onSubmit={handleSubmit}>
          {mode === 'register' && (
            <div className="field">
              <label htmlFor="auth-fullname">Họ và tên</label>
              <span id="auth-fullname-hint" className="field-hint">Theo giấy tờ tùy thân (CCCD / CMND)</span>
              <input
                id="auth-fullname"
                type="text"
                required
                maxLength={120}
                autoComplete="name"
                value={fullName}
                onChange={(e) => setFullName(e.target.value)}
                aria-describedby="auth-fullname-hint"
              />
              <span className="field-error">Vui lòng nhập họ và tên hợp lệ.</span>
            </div>
          )}

          <div className="field">
            <label htmlFor="auth-email">Email</label>
            <span id="auth-email-hint" className="field-hint">Định dạng: thi.sinh@example.com</span>
            <input
              id="auth-email"
              type="email"
              required
              autoComplete="email"
              value={email}
              onChange={(e) => setEmail(e.target.value)}
              aria-describedby="auth-email-hint"
            />
            <span className="field-error">Vui lòng nhập địa chỉ email hợp lệ.</span>
          </div>

          <div className="field">
            <label htmlFor="auth-password">Mật khẩu</label>
            <span id="auth-password-hint" className="field-hint">Tối thiểu 8 ký tự</span>
            <input
              id="auth-password"
              type="password"
              required
              minLength={8}
              maxLength={72}
              autoComplete={mode === 'login' ? 'current-password' : 'new-password'}
              value={password}
              onChange={(e) => setPassword(e.target.value)}
              aria-describedby="auth-password-hint"
            />
            <span className="field-error">Mật khẩu phải có ít nhất 8 ký tự.</span>
          </div>

          {mode === 'register' && (
            <div className="field">
              <label htmlFor="auth-phone">Số điện thoại (không bắt buộc)</label>
              <span id="auth-phone-hint" className="field-hint">Ví dụ: 0901234567</span>
              <input
                id="auth-phone"
                type="tel"
                pattern="^[0-9+\-()\s]{8,20}$"
                autoComplete="tel"
                value={phone}
                onChange={(e) => setPhone(e.target.value)}
                aria-describedby="auth-phone-hint"
              />
              <span className="field-error">Số điện thoại cần từ 8–20 ký tự số.</span>
            </div>
          )}

          <button type="submit" className="btn btn-primary" style={{ width: '100%', marginTop: 4 }} disabled={submitting}>
            {submitting
              ? 'Đang xử lý...'
              : mode === 'login'
                ? 'Đăng nhập'
                : 'Tạo tài khoản'}
          </button>
        </form>

        {mode === 'register' && (
          <div className="alert alert-info" style={{ marginTop: 16, fontSize: 12.5 }}>
            <ShieldCheck size={16} aria-hidden="true" style={{ flexShrink: 0, marginTop: 2 }} />
            <span>
              Tài khoản tự đăng ký luôn được gán quyền <strong className="mono">APPLICANT</strong> (chặn tự cấp quyền quản trị).
            </span>
          </div>
        )}
      </section>
    </div>
  );
}
