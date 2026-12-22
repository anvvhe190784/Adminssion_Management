import { useEffect, useState, type FormEvent } from 'react';
import { useNavigate } from 'react-router-dom';
import { ArrowRight, Plus, Search } from 'lucide-react';
import { programApi } from '../api/endpoints';
import { ApiError } from '../api/client';
import type { ProgramResponse, ProgramStatus } from '../api/types';
import { StatusStamp } from '../components/StatusStamp';
import { useAuth } from '../context/AuthContext';

export function ProgramsPage() {
  const { isAuthenticated, isAdmin } = useAuth();
  const navigate = useNavigate();

  const [programs, setPrograms] = useState<ProgramResponse[]>([]);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');
  const [query, setQuery] = useState('');
  const [statusFilter, setStatusFilter] = useState<'ALL' | ProgramStatus>('ALL');

  const [showCreate, setShowCreate] = useState(false);
  const [newCode, setNewCode] = useState('');
  const [newName, setNewName] = useState('');
  const [newDesc, setNewDesc] = useState('');
  const [newQuota, setNewQuota] = useState(60);
  const [saving, setSaving] = useState(false);
  const [saveMsg, setSaveMsg] = useState('');

  const loadPrograms = async () => {
    setLoading(true);
    setError('');
    try {
      const page = await programApi.list(0, 50);
      setPrograms(page.content);
    } catch (err) {
      setError(err instanceof ApiError ? err.message : 'Không thể tải danh mục ngành đào tạo.');
    } finally {
      setLoading(false);
    }
  };

  useEffect(() => {
    void loadPrograms();
  }, []);

  const filtered = programs.filter((p) => {
    if (statusFilter !== 'ALL' && p.status !== statusFilter) return false;
    const q = query.trim().toLowerCase();
    if (!q) return true;
    return p.code.toLowerCase().includes(q) || p.name.toLowerCase().includes(q);
  });

  const handleApply = (programId: string) => {
    if (!isAuthenticated) {
      navigate('/auth', { state: { redirectTo: `/applications?programId=${programId}` } });
      return;
    }
    navigate(`/applications?programId=${programId}`);
  };

  const handleCreateProgram = async (e: FormEvent) => {
    e.preventDefault();
    setSaving(true);
    setSaveMsg('');
    try {
      await programApi.create({
        code: newCode.trim().toUpperCase(),
        name: newName.trim(),
        description: newDesc.trim() || undefined,
        quota: Number(newQuota),
      });
      setNewCode('');
      setNewName('');
      setNewDesc('');
      setNewQuota(60);
      setShowCreate(false);
      setSaveMsg('Đã thêm chương trình đào tạo mới.');
      await loadPrograms();
    } catch (err) {
      setError(err instanceof ApiError ? err.message : 'Không thể tạo ngành mới.');
    } finally {
      setSaving(false);
    }
  };

  return (
    <div>
      <section className="page-header">
        <div>
          <div className="page-kicker">Kỳ tuyển sinh chính quy</div>
          <h1 className="page-title">Tuyển sinh Đại học 2026</h1>
          <p style={{ marginTop: 8, maxWidth: 640 }}>
            Tra cứu chỉ tiêu, theo dõi tình trạng mở nhận hồ sơ theo thời gian thực và đăng ký nguyện vọng trực tuyến.
          </p>
        </div>
        {isAdmin && (
          <button type="button" className="btn btn-primary" onClick={() => setShowCreate((v) => !v)}>
            <Plus size={16} aria-hidden="true" />
            Thêm ngành đào tạo
          </button>
        )}
      </section>

      {saveMsg && (
        <div className="alert alert-success" style={{ marginBottom: 20 }}>
          {saveMsg}
        </div>
      )}
      {error && (
        <div className="alert alert-error" style={{ marginBottom: 20 }}>
          {error}
        </div>
      )}

      {isAdmin && showCreate && (
        <form className="card" style={{ marginBottom: 24 }} onSubmit={handleCreateProgram}>
          <h3 style={{ marginBottom: 16 }}>Tạo chương trình đào tạo mới</h3>
          <div className="split-2">
            <div className="field">
              <label htmlFor="prog-code">Mã ngành</label>
              <span id="prog-code-hint" className="field-hint">Ví dụ: AI-2026</span>
              <input
                id="prog-code"
                required
                value={newCode}
                onChange={(e) => setNewCode(e.target.value)}
                aria-describedby="prog-code-hint"
              />
              <span className="field-error">Vui lòng nhập mã ngành hợp lệ.</span>
            </div>
            <div className="field">
              <label htmlFor="prog-quota">Chỉ tiêu tuyển sinh</label>
              <span id="prog-quota-hint" className="field-hint">Số nguyên không âm</span>
              <input
                id="prog-quota"
                type="number"
                min={0}
                required
                value={newQuota}
                onChange={(e) => setNewQuota(Number(e.target.value))}
                aria-describedby="prog-quota-hint"
              />
              <span className="field-error">Chỉ tiêu phải từ 0 trở lên.</span>
            </div>
          </div>
          <div className="field">
            <label htmlFor="prog-name">Tên ngành đào tạo</label>
            <input id="prog-name" required value={newName} onChange={(e) => setNewName(e.target.value)} />
            <span className="field-error">Vui lòng nhập tên ngành.</span>
          </div>
          <div className="field">
            <label htmlFor="prog-desc">Mô tả ngắn</label>
            <textarea id="prog-desc" value={newDesc} onChange={(e) => setNewDesc(e.target.value)} />
          </div>
          <div style={{ display: 'flex', gap: 10, justifyContent: 'flex-end' }}>
            <button type="button" className="btn btn-secondary" onClick={() => setShowCreate(false)}>
              Đóng
            </button>
            <button type="submit" className="btn btn-primary" disabled={saving}>
              {saving ? 'Đang lưu...' : 'Lưu ngành đào tạo'}
            </button>
          </div>
        </form>
      )}

      <div
        style={{
          display: 'flex',
          flexWrap: 'wrap',
          alignItems: 'center',
          justifyContent: 'space-between',
          gap: 12,
          marginBottom: 20,
        }}
      >
        <div style={{ position: 'relative', flex: '1 1 280px', maxWidth: 420 }}>
          <label htmlFor="program-search" style={{ position: 'absolute', width: 1, height: 1, overflow: 'hidden' }}>
            Tìm kiếm ngành theo mã hoặc tên
          </label>
          <Search
            size={16}
            aria-hidden="true"
            style={{ position: 'absolute', left: 12, top: '50%', transform: 'translateY(-50%)', color: 'var(--ink-muted)' }}
          />
          <input
            id="program-search"
            type="search"
            placeholder="Tìm theo mã ngành (CS-2026) hoặc tên ngành..."
            value={query}
            onChange={(e) => setQuery(e.target.value)}
            style={{
              width: '100%',
              minHeight: 42,
              padding: '8px 12px 8px 36px',
              border: '1px solid var(--outline-variant)',
              borderRadius: 'var(--radius-sm)',
              background: 'var(--surface)',
              color: 'var(--ink)',
            }}
          />
        </div>

        <div className="filter-chips" role="group" aria-label="Lọc trạng thái mở tuyển">
          {([
            ['ALL', 'Tất cả'],
            ['OPEN', 'Đang mở'],
            ['CLOSED', 'Đã đóng'],
          ] as const).map(([val, label]) => (
            <button
              key={val}
              type="button"
              className={`chip ${statusFilter === val ? 'active' : ''}`}
              onClick={() => setStatusFilter(val)}
            >
              {label}
            </button>
          ))}
        </div>
      </div>

      {loading ? (
        <div className="card empty-state">Đang tải danh mục ngành đào tạo...</div>
      ) : filtered.length === 0 ? (
        <div className="card empty-state">Không tìm thấy ngành đào tạo nào khớp bộ lọc.</div>
      ) : (
        <div className="grid-3">
          {filtered.map((program) => {
            const pct = program.quota > 0 ? Math.min(100, Math.round((program.remainingQuota / program.quota) * 100)) : 0;
            return (
              <article
                key={program.id}
                className="card"
                style={{ display: 'flex', flexDirection: 'column', gap: 14, justifyContent: 'space-between' }}
              >
                <div style={{ display: 'flex', flexDirection: 'column', gap: 10 }}>
                  <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', gap: 8 }}>
                    <span
                      className="mono"
                      style={{
                        fontSize: 12,
                        fontWeight: 600,
                        padding: '3px 8px',
                        background: 'var(--surface-low)',
                        border: '1px solid var(--outline-variant)',
                        borderRadius: 'var(--radius-sm)',
                        color: 'var(--ink)',
                      }}
                    >
                      {program.code}
                    </span>
                    <StatusStamp status={program.status} />
                  </div>

                  <h2 style={{ fontSize: 19, lineHeight: '26px' }}>{program.name}</h2>
                  <p style={{ fontSize: 13.5 }}>{program.description || 'Chương trình đào tạo đại học chính quy.'}</p>
                </div>

                <div style={{ display: 'flex', flexDirection: 'column', gap: 10 }}>
                  <div>
                    <div
                      className="tabular"
                      style={{
                        display: 'flex',
                        justifyContent: 'space-between',
                        fontSize: 12.5,
                        marginBottom: 6,
                        color: 'var(--ink-secondary)',
                      }}
                    >
                      <span>Chỉ tiêu còn lại</span>
                      <strong style={{ color: 'var(--ink)' }}>
                        {program.remainingQuota} / {program.quota}
                      </strong>
                    </div>
                    <div className="quota-bar" aria-label={`Còn lại ${pct}% chỉ tiêu`}>
                      <div className="quota-bar-fill" style={{ width: `${pct}%` }} />
                    </div>
                  </div>

                  <button
                    type="button"
                    className="btn btn-primary"
                    disabled={program.status !== 'OPEN' || program.remainingQuota <= 0}
                    onClick={() => handleApply(program.id)}
                  >
                    Đăng ký nguyện vọng
                    <ArrowRight size={15} aria-hidden="true" />
                  </button>
                </div>
              </article>
            );
          })}
        </div>
      )}
    </div>
  );
}
