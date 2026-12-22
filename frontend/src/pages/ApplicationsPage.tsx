import { useEffect, useState, type FormEvent } from 'react';
import { useSearchParams } from 'react-router-dom';
import { CheckCircle2, FilePlus2, RefreshCw, Send, Shield, XCircle } from 'lucide-react';
import { ApiError, generateId } from '../api/client';
import { applicationApi, documentApi, programApi } from '../api/endpoints';
import type { ApplicationResponse, DocumentChecklistResponse, ProgramResponse } from '../api/types';
import { ConfirmDialog } from '../components/ConfirmDialog';
import { DossierTracker } from '../components/DossierTracker';
import { StatusStamp } from '../components/StatusStamp';

const DOC_LABELS: Record<string, string> = {
  ID_CARD: 'CCCD / Chứng minh nhân dân',
  HIGH_SCHOOL_TRANSCRIPT: 'Học bạ THPT',
  APPLICATION_FORM: 'Đơn đăng ký xét tuyển',
};

export function ApplicationsPage() {
  const [searchParams] = useSearchParams();
  const initialProgramId = searchParams.get('programId') || '';

  const [applications, setApplications] = useState<ApplicationResponse[]>([]);
  const [programs, setPrograms] = useState<ProgramResponse[]>([]);
  const [selectedId, setSelectedId] = useState<string | null>(null);
  const [checklist, setChecklist] = useState<DocumentChecklistResponse[]>([]);
  const [loading, setLoading] = useState(true);
  const [checklistLoading, setChecklistLoading] = useState(false);
  const [error, setError] = useState('');
  const [notice, setNotice] = useState('');

  const [showCreate, setShowCreate] = useState(Boolean(initialProgramId));
  const [programId, setProgramId] = useState(initialProgramId);
  const [note, setNote] = useState('');
  const [idempotencyKey, setIdempotencyKey] = useState(() => generateId('idem'));
  const [busy, setBusy] = useState(false);
  const [cancelTarget, setCancelTarget] = useState<ApplicationResponse | null>(null);

  const programMap = new Map(programs.map((p) => [p.id, p]));
  const selected = applications.find((a) => a.id === selectedId) ?? applications[0] ?? null;

  const loadAll = async (keepId?: string) => {
    setLoading(true);
    setError('');
    try {
      const [appPage, progPage] = await Promise.all([
        applicationApi.list(0, 50),
        programApi.list(0, 50),
      ]);
      setApplications(appPage.content);
      setPrograms(progPage.content);
      if (!programId && progPage.content[0]) {
        setProgramId(progPage.content[0].id);
      }
      const nextId = keepId || selectedId || appPage.content[0]?.id || null;
      setSelectedId(nextId);
    } catch (err) {
      setError(err instanceof ApiError ? err.message : 'Không thể tải danh sách hồ sơ.');
    } finally {
      setLoading(false);
    }
  };

  const loadChecklist = async (appId: string) => {
    setChecklistLoading(true);
    try {
      const items = await documentApi.getByApplication(appId);
      setChecklist(items);
    } catch {
      setChecklist([]);
    } finally {
      setChecklistLoading(false);
    }
  };

  useEffect(() => {
    void loadAll();
  }, []);

  useEffect(() => {
    if (selected && selected.status !== 'DRAFT') {
      void loadChecklist(selected.id);
    } else {
      setChecklist([]);
    }
  }, [selected?.id, selected?.status]);

  const handleCreateDraft = async (e: FormEvent) => {
    e.preventDefault();
    if (!programId) return;
    setBusy(true);
    setError('');
    setNotice('');
    try {
      const created = await applicationApi.create({ programId, note: note.trim() || undefined }, idempotencyKey);
      setNotice(`Đã tạo hồ sơ nháp (${created.id.slice(0, 8)}…) với Idempotency-Key: ${idempotencyKey}`);
      setNote('');
      setShowCreate(false);
      await loadAll(created.id);
    } catch (err) {
      setError(err instanceof ApiError ? err.message : 'Không thể tạo hồ sơ mới.');
    } finally {
      setBusy(false);
    }
  };

  const handleSubmitApp = async (app: ApplicationResponse) => {
    setBusy(true);
    setError('');
    setNotice('');
    try {
      await applicationApi.submit(app.id);
      setNotice('Đã nộp hồ sơ! Sự kiện đang được chuyển qua Outbox → Kafka để khởi tạo checklist giấy tờ.');
      await loadAll(app.id);
      setTimeout(() => void loadChecklist(app.id), 4500);
    } catch (err) {
      setError(err instanceof ApiError ? err.message : 'Không thể nộp hồ sơ.');
    } finally {
      setBusy(false);
    }
  };

  const handleCancelApp = async (app: ApplicationResponse) => {
    setBusy(true);
    setError('');
    setNotice('');
    try {
      await applicationApi.cancel(app.id);
      setNotice('Đã hủy hồ sơ thành công.');
      await loadAll(app.id);
    } catch (err) {
      setError(err instanceof ApiError ? err.message : 'Không thể hủy hồ sơ.');
    } finally {
      setBusy(false);
    }
  };

  return (
    <div>
      <section className="page-header">
        <div>
          <div className="page-kicker">Không gian thí sinh</div>
          <h1 className="page-title">Hồ sơ của tôi</h1>
          <p style={{ marginTop: 6 }}>
            Quản lý hồ sơ dự tuyển, theo dõi tiến trình 5 chặng và kiểm tra danh mục giấy tờ bắt buộc.
          </p>
        </div>
        <div style={{ display: 'flex', gap: 10 }}>
          <button type="button" className="btn btn-secondary" onClick={() => void loadAll(selected?.id)}>
            <RefreshCw size={15} aria-hidden="true" />
            Làm mới
          </button>
          <button
            type="button"
            className="btn btn-primary"
            onClick={() => {
              setIdempotencyKey(generateId('idem'));
              setShowCreate((v) => !v);
            }}
          >
            <FilePlus2 size={16} aria-hidden="true" />
            Tạo hồ sơ mới
          </button>
        </div>
      </section>

      {notice && (
        <div className="alert alert-success" style={{ marginBottom: 16 }}>
          <CheckCircle2 size={16} aria-hidden="true" style={{ flexShrink: 0, marginTop: 2 }} />
          <span>{notice}</span>
        </div>
      )}
      {error && (
        <div className="alert alert-error" style={{ marginBottom: 16 }}>
          <XCircle size={16} aria-hidden="true" style={{ flexShrink: 0, marginTop: 2 }} />
          <span>{error}</span>
        </div>
      )}

      {showCreate && (
        <form className="card" style={{ marginBottom: 24 }} onSubmit={handleCreateDraft}>
          <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', marginBottom: 14, flexWrap: 'wrap', gap: 8 }}>
            <h3>Khởi tạo hồ sơ nháp (DRAFT)</h3>
            <span className="stamp stamp-info mono">
              <Shield size={13} aria-hidden="true" />
              Idempotency-Key: {idempotencyKey}
            </span>
          </div>

          <div className="split-2">
            <div className="field">
              <label htmlFor="create-program">Chọn ngành đào tạo</label>
              <select
                id="create-program"
                required
                value={programId}
                onChange={(e) => setProgramId(e.target.value)}
              >
                {programs.map((p) => (
                  <option key={p.id} value={p.id}>
                    {p.code} — {p.name} (còn {p.remainingQuota}/{p.quota})
                  </option>
                ))}
              </select>
              <span className="field-error">Vui lòng chọn ngành đào tạo.</span>
            </div>

            <div className="field">
              <label htmlFor="create-note">Ghi chú nguyện vọng</label>
              <input
                id="create-note"
                maxLength={500}
                placeholder="Ví dụ: Nguyện vọng 1 — xét học bạ THPT"
                value={note}
                onChange={(e) => setNote(e.target.value)}
              />
            </div>
          </div>

          <div style={{ display: 'flex', justifyContent: 'flex-end', gap: 10 }}>
            <button type="button" className="btn btn-secondary" onClick={() => setShowCreate(false)}>
              Đóng
            </button>
            <button type="submit" className="btn btn-primary" disabled={busy || !programId}>
              {busy ? 'Đang tạo...' : 'Lưu hồ sơ nháp'}
            </button>
          </div>
        </form>
      )}

      {loading ? (
        <div className="card empty-state">Đang tải hồ sơ của bạn...</div>
      ) : applications.length === 0 ? (
        <div className="card empty-state">
          <p style={{ marginBottom: 14 }}>Bạn chưa có hồ sơ tuyển sinh nào.</p>
          <button type="button" className="btn btn-primary" onClick={() => setShowCreate(true)}>
            <FilePlus2 size={16} aria-hidden="true" />
            Tạo hồ sơ đầu tiên
          </button>
        </div>
      ) : (
        <div style={{ display: 'flex', flexDirection: 'column', gap: 24 }}>
          {selected && (
            <section className="card" aria-label="Chi tiết hồ sơ đang chọn">
              <div style={{ display: 'flex', flexWrap: 'wrap', justifyContent: 'space-between', alignItems: 'flex-start', gap: 14 }}>
                <div>
                  <div className="mono" style={{ fontSize: 12, color: 'var(--ink-muted)', marginBottom: 4 }}>
                    MÃ HỒ SƠ: {selected.id}
                  </div>
                  <h2 style={{ fontSize: 22 }}>
                    {(() => {
                      const prog = programMap.get(selected.programId);
                      return prog ? `${prog.code} — ${prog.name}` : selected.programId;
                    })()}
                  </h2>
                  <p style={{ fontSize: 13, marginTop: 4 }} className="tabular">
                    Ngày tạo: {new Date(selected.createdAt).toLocaleString('vi-VN')}
                    {selected.submittedAt ? ` · Ngày nộp: ${new Date(selected.submittedAt).toLocaleString('vi-VN')}` : ''}
                  </p>
                </div>

                <div style={{ display: 'flex', alignItems: 'center', gap: 10, flexWrap: 'wrap' }}>
                  <StatusStamp status={selected.status} />
                  {selected.status === 'DRAFT' && (
                    <button type="button" className="btn btn-primary btn-sm" disabled={busy} onClick={() => void handleSubmitApp(selected)}>
                      <Send size={14} aria-hidden="true" />
                      Nộp hồ sơ
                    </button>
                  )}
                  {['DRAFT', 'SUBMITTED', 'DOCUMENT_CHECKING', 'UNDER_REVIEW'].includes(selected.status) && (
                    <button type="button" className="btn btn-danger btn-sm" disabled={busy} onClick={() => setCancelTarget(selected)}>
                      Hủy hồ sơ
                    </button>
                  )}
                </div>
              </div>

              <DossierTracker status={selected.status} />

              <div style={{ marginTop: 20 }}>
                <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', marginBottom: 10 }}>
                  <h3 style={{ fontSize: 15 }}>Danh mục giấy tờ bắt buộc (Document Service)</h3>
                  {selected.status !== 'DRAFT' && (
                    <button type="button" className="btn btn-ghost btn-sm" onClick={() => void loadChecklist(selected.id)}>
                      <RefreshCw size={13} aria-hidden="true" />
                      Cập nhật
                    </button>
                  )}
                </div>

                {selected.status === 'DRAFT' ? (
                  <p className="card-subtle" style={{ fontSize: 13 }}>
                    Nhấn <strong>Nộp hồ sơ</strong> để hệ thống phát sự kiện qua Kafka và tự động tạo 3 mục giấy tờ cần kiểm tra.
                  </p>
                ) : checklistLoading ? (
                  <p className="card-subtle" style={{ fontSize: 13 }}>Đang kiểm tra trạng thái giấy tờ...</p>
                ) : checklist.length === 0 ? (
                  <p className="card-subtle" style={{ fontSize: 13 }}>
                    Hồ sơ vừa nộp đang được xử lý bất đồng bộ qua Kafka. Hãy bấm <strong>Cập nhật</strong> sau vài giây.
                  </p>
                ) : (
                  <div className="grid-3">
                    {checklist.map((item) => (
                      <div key={item.id} className="card-subtle" style={{ display: 'flex', flexDirection: 'column', gap: 8 }}>
                        <span className="mono" style={{ fontSize: 11.5, color: 'var(--ink-muted)' }}>
                          {item.documentType}
                        </span>
                        <strong style={{ fontSize: 13.5 }}>{DOC_LABELS[item.documentType] ?? item.documentType}</strong>
                        <div>
                          <StatusStamp status={item.status} />
                        </div>
                      </div>
                    ))}
                  </div>
                )}
              </div>
            </section>
          )}

          <section>
            <h3 id="apps-table-caption" style={{ fontSize: 16, marginBottom: 10 }}>
              Danh sách tất cả hồ sơ ({applications.length})
            </h3>
            <div tabIndex={0} role="region" aria-labelledby="apps-table-caption" className="table-wrapper">
              <table className="ledger-table">
                <thead>
                  <tr>
                    <th>Mã hồ sơ</th>
                    <th>Ngành đăng ký</th>
                    <th>Trạng thái</th>
                    <th>Ngày tạo</th>
                    <th>Ghi chú</th>
                  </tr>
                </thead>
                <tbody>
                  {applications.map((app) => {
                    const prog = programMap.get(app.programId);
                    return (
                      <tr
                        key={app.id}
                        className={`selectable ${selected?.id === app.id ? 'selected' : ''}`}
                        onClick={() => setSelectedId(app.id)}
                      >
                        <th scope="row" className="mono" style={{ fontSize: 12.5 }}>
                          {app.id.slice(0, 8)}…
                        </th>
                        <td data-label="Ngành đăng ký">{prog ? `${prog.code} — ${prog.name}` : app.programId}</td>
                        <td data-label="Trạng thái">
                          <StatusStamp status={app.status} />
                        </td>
                        <td data-label="Ngày tạo" className="tabular">
                          {new Date(app.createdAt).toLocaleDateString('vi-VN')}
                        </td>
                        <td data-label="Ghi chú">{app.note || '—'}</td>
                      </tr>
                    );
                  })}
                </tbody>
              </table>
            </div>
          </section>
        </div>
      )}

      <ConfirmDialog
        open={Boolean(cancelTarget)}
        title="Xác nhận hủy hồ sơ?"
        description="Hồ sơ sau khi hủy sẽ chuyển sang trạng thái CANCELLED và ngừng xét duyệt. Bạn có chắc chắn muốn tiếp tục?"
        confirmLabel="Hủy hồ sơ"
        cancelLabel="Giữ lại"
        danger
        onConfirm={() => {
          if (cancelTarget) void handleCancelApp(cancelTarget);
        }}
        onClose={() => setCancelTarget(null)}
      />
    </div>
  );
}
