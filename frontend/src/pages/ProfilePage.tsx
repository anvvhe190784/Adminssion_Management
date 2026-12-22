import { useState, type FormEvent } from 'react';
import { ApiError } from '../api/client';
import { applicantApi } from '../api/endpoints';
import { StatusStamp } from '../components/StatusStamp';
import { useAuth } from '../context/AuthContext';

export function ProfilePage() {
  const { user, refreshProfile } = useAuth();
  const [fullName, setFullName] = useState(user?.fullName ?? '');
  const [phone, setPhone] = useState(user?.phone ?? '');
  const [saving, setSaving] = useState(false);
  const [msg, setMsg] = useState('');
  const [error, setError] = useState('');

  if (!user) return null;

  const handleSave = async (e: FormEvent) => {
    e.preventDefault();
    setSaving(true);
    setMsg('');
    setError('');
    try {
      await applicantApi.updateMe({ fullName: fullName.trim(), phone: phone.trim() || undefined });
      await refreshProfile();
      setMsg('Đã cập nhật thông tin cá nhân.');
    } catch (err) {
      setError(err instanceof ApiError ? err.message : 'Không thể cập nhật hồ sơ.');
    } finally {
      setSaving(false);
    }
  };

  return (
    <div style={{ maxWidth: 640, margin: '0 auto' }}>
      <section className="page-header">
        <div>
          <div className="page-kicker">Applicant Service</div>
          <h1 className="page-title">Hồ sơ cá nhân</h1>
        </div>
        <StatusStamp status="OPEN">{user.role}</StatusStamp>
      </section>

      {msg && (
        <div className="alert alert-success" style={{ marginBottom: 16 }}>
          {msg}
        </div>
      )}
      {error && (
        <div className="alert alert-error" style={{ marginBottom: 16 }}>
          {error}
        </div>
      )}

      <form className="card" onSubmit={handleSave}>
        <div className="field">
          <label htmlFor="prof-email">Email đăng nhập</label>
          <input id="prof-email" type="email" value={user.email} disabled />
        </div>

        <div className="field">
          <label htmlFor="prof-name">Họ và tên</label>
          <input
            id="prof-name"
            type="text"
            required
            maxLength={120}
            value={fullName}
            onChange={(e) => setFullName(e.target.value)}
          />
          <span className="field-error">Vui lòng nhập họ và tên.</span>
        </div>

        <div className="field">
          <label htmlFor="prof-phone">Số điện thoại</label>
          <span id="prof-phone-hint" className="field-hint">Ví dụ: 0901234567</span>
          <input
            id="prof-phone"
            type="tel"
            pattern="^[0-9+\-()\s]{8,20}$"
            value={phone}
            onChange={(e) => setPhone(e.target.value)}
            aria-describedby="prof-phone-hint"
          />
          <span className="field-error">Số điện thoại cần từ 8–20 ký tự số.</span>
        </div>

        <button type="submit" className="btn btn-primary" disabled={saving}>
          {saving ? 'Đang lưu...' : 'Lưu thay đổi'}
        </button>
      </form>
    </div>
  );
}
