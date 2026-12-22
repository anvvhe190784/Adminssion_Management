import { useEffect, useState } from 'react';
import { CheckCircle2, RefreshCw, XCircle } from 'lucide-react';
import { ApiError } from '../api/client';
import { applicationApi, documentApi, reviewApi } from '../api/endpoints';
import type {
  ApplicationResponse,
  DocumentChecklistResponse,
  DocumentStatus,
  ReviewResponse,
} from '../api/types';
import { StatusStamp } from '../components/StatusStamp';

export function StaffWorkspacePage() {
  const [tab, setTab] = useState<'documents' | 'reviews'>('documents');
  const [applications, setApplications] = useState<ApplicationResponse[]>([]);
  const [reviews, setReviews] = useState<ReviewResponse[]>([]);
  const [selectedAppId, setSelectedAppId] = useState<string | null>(null);
  const [checklist, setChecklist] = useState<DocumentChecklistResponse[]>([]);
  const [draftStatuses, setDraftStatuses] = useState<Record<string, DocumentStatus>>({});
  const [score, setScore] = useState('85');
  const [reason, setReason] = useState('');
  const [loading, setLoading] = useState(true);
  const [busy, setBusy] = useState(false);
  const [notice, setNotice] = useState('');
  const [error, setError] = useState('');

  const loadData = async () => {
    setLoading(true);
    setError('');
    try {
      const [appPage, revPage] = await Promise.all([
        applicationApi.list(0, 50),
        reviewApi.list(0, 50),
      ]);
      setApplications(appPage.content);
      setReviews(revPage.content);
      if (!selectedAppId && appPage.content[0]) {
        setSelectedAppId(appPage.content[0].id);
      }
    } catch (err) {
      setError(err instanceof ApiError ? err.message : 'Không thể tải danh sách xét duyệt.');
    } finally {
      setLoading(false);
    }
  };

  const loadChecklist = async (appId: string) => {
    try {
      const items = await documentApi.getByApplication(appId);
      setChecklist(items);
      const map: Record<string, DocumentStatus> = {};
      items.forEach((it) => {
        map[it.documentType] = it.status === 'PENDING' ? 'VERIFIED' : it.status;
      });
      setDraftStatuses(map);
    } catch {
      setChecklist([]);
      setDraftStatuses({});
    }
  };

  useEffect(() => {
    void loadData();
  }, []);

  useEffect(() => {
    if (selectedAppId && tab === 'documents') {
      void loadChecklist(selectedAppId);
    }
  }, [selectedAppId, tab]);

  const handleVerifyDocs = async () => {
    if (!selectedAppId || checklist.length === 0) return;
    setBusy(true);
    setError('');
    setNotice('');
    try {
      const items = checklist.map((c) => ({
        documentType: c.documentType,
        status: draftStatuses[c.documentType] ?? c.status,
      }));
      await documentApi.verify(selectedAppId, items);
      setNotice('Đã lưu kết quả xác minh giấy tờ và phát sự kiện DocumentVerifiedEvent qua Kafka.');
      await loadChecklist(selectedAppId);
      await loadData();
    } catch (err) {
      setError(err instanceof ApiError ? err.message : 'Không thể cập nhật trạng thái giấy tờ.');
    } finally {
      setBusy(false);
    }
  };

  const handleDecision = async (applicationId: string, decision: 'APPROVED' | 'REJECTED') => {
    setBusy(true);
    setError('');
    setNotice('');
    try {
      await reviewApi.submitDecision(applicationId, {
        decision,
        score: score ? Number(score) : undefined,
        reason: reason.trim() || undefined,
      });
      setNotice(`Đã ghi nhận quyết định ${decision} cho hồ sơ ${applicationId.slice(0, 8)}…`);
      setReason('');
      await loadData();
    } catch (err) {
      setError(err instanceof ApiError ? err.message : 'Không thể gửi quyết định xét duyệt.');
    } finally {
      setBusy(false);
    }
  };

  const selectedReview = reviews.find((r) => r.applicationId === selectedAppId) ?? null;

  return (
    <div>
      <section className="page-header">
        <div>
          <div className="page-kicker">Hội đồng Tuyển sinh &amp; Quản trị</div>
          <h1 className="page-title">Bàn xét duyệt &amp; xác minh</h1>
          <p style={{ marginTop: 6 }}>
            Kiểm tra danh mục giấy tờ, chấm điểm đánh giá và ban hành quyết định trúng tuyển.
          </p>
        </div>
        <button type="button" className="btn btn-secondary" onClick={() => void loadData()}>
          <RefreshCw size={15} aria-hidden="true" />
          Làm mới
        </button>
      </section>

      <div className="tabs" role="tablist" aria-label="Phân khu tác nghiệp">
        <button
          type="button"
          role="tab"
          aria-selected={tab === 'documents'}
          className={`tab-btn ${tab === 'documents' ? 'active' : ''}`}
          onClick={() => setTab('documents')}
        >
          Xác minh giấy tờ ({applications.length})
        </button>
        <button
          type="button"
          role="tab"
          aria-selected={tab === 'reviews'}
          className={`tab-btn ${tab === 'reviews' ? 'active' : ''}`}
          onClick={() => setTab('reviews')}
        >
          Hội đồng xét duyệt ({reviews.length})
        </button>
      </div>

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

      {loading ? (
        <div className="card empty-state">Đang tải hàng đợi hồ sơ...</div>
      ) : (
        <div className="split-2">
          <div tabIndex={0} role="region" aria-label="Hàng đợi hồ sơ cần xử lý" className="table-wrapper">
            <table className="ledger-table">
              <thead>
                <tr>
                  <th>Mã hồ sơ</th>
                  <th>Trạng thái</th>
                  <th>Ngày cập nhật</th>
                </tr>
              </thead>
              <tbody>
                {(tab === 'documents' ? applications : reviews).map((row) => {
                  const id = 'applicationId' in row ? row.applicationId : row.id;
                  return (
                    <tr
                      key={row.id}
                      className={`selectable ${selectedAppId === id ? 'selected' : ''}`}
                      onClick={() => setSelectedAppId(id)}
                    >
                      <th scope="row" className="mono" style={{ fontSize: 12.5 }}>
                        {id.slice(0, 8)}…
                      </th>
                      <td data-label="Trạng thái">
                        <StatusStamp status={row.status} />
                      </td>
                      <td data-label="Ngày cập nhật" className="tabular">
                        {new Date(row.updatedAt).toLocaleString('vi-VN')}
                      </td>
                    </tr>
                  );
                })}
              </tbody>
            </table>
          </div>

          <section className="card">
            {!selectedAppId ? (
              <div className="empty-state">Chọn một hồ sơ ở bảng bên trái để bắt đầu xử lý.</div>
            ) : tab === 'documents' ? (
              <>
                <div className="mono" style={{ fontSize: 12, color: 'var(--ink-muted)', marginBottom: 4 }}>
                  HỒ SƠ: {selectedAppId}
                </div>
                <h3 style={{ marginBottom: 16 }}>Xác minh danh mục giấy tờ</h3>
                {checklist.length === 0 ? (
                  <p className="card-subtle">Hồ sơ này chưa có checklist giấy tờ (cần được nộp trước đó).</p>
                ) : (
                  <div style={{ display: 'flex', flexDirection: 'column', gap: 12 }}>
                    {checklist.map((item) => (
                      <div key={item.id} className="field" style={{ marginBottom: 0 }}>
                        <label htmlFor={`doc-${item.documentType}`}>{item.documentType}</label>
                        <select
                          id={`doc-${item.documentType}`}
                          value={draftStatuses[item.documentType] ?? item.status}
                          onChange={(e) =>
                            setDraftStatuses((prev) => ({
                              ...prev,
                              [item.documentType]: e.target.value as DocumentStatus,
                            }))
                          }
                        >
                          <option value="VERIFIED">Đã xác minh (VERIFIED)</option>
                          <option value="MISSING">Thiếu giấy tờ (MISSING)</option>
                          <option value="PENDING">Đang chờ (PENDING)</option>
                        </select>
                      </div>
                    ))}
                    <button type="button" className="btn btn-primary" disabled={busy} onClick={() => void handleVerifyDocs()}>
                      {busy ? 'Đang gửi...' : 'Lưu kết quả xác minh'}
                    </button>
                  </div>
                )}
              </>
            ) : (
              <>
                <div className="mono" style={{ fontSize: 12, color: 'var(--ink-muted)', marginBottom: 4 }}>
                  HỒ SƠ: {selectedAppId}
                </div>
                <h3 style={{ marginBottom: 12 }}>Đánh giá &amp; Quyết định xét tuyển</h3>
                {selectedReview && selectedReview.status !== 'PENDING' ? (
                  <div className="alert alert-info">
                    Hồ sơ đã có quyết định: <StatusStamp status={selectedReview.status} />
                  </div>
                ) : (
                  <div style={{ display: 'flex', flexDirection: 'column', gap: 12 }}>
                    <div className="field" style={{ marginBottom: 0 }}>
                      <label htmlFor="review-score">Điểm đánh giá (0–100)</label>
                      <input
                        id="review-score"
                        type="number"
                        min={0}
                        max={100}
                        value={score}
                        onChange={(e) => setScore(e.target.value)}
                      />
                    </div>
                    <div className="field" style={{ marginBottom: 0 }}>
                      <label htmlFor="review-reason">Nhận xét / Lý do</label>
                      <textarea
                        id="review-reason"
                        maxLength={1000}
                        placeholder="Ghi chú quyết định của hội đồng..."
                        value={reason}
                        onChange={(e) => setReason(e.target.value)}
                      />
                    </div>
                    <div style={{ display: 'flex', gap: 10 }}>
                      <button
                        type="button"
                        className="btn btn-success"
                        style={{ flex: 1 }}
                        disabled={busy}
                        onClick={() => void handleDecision(selectedAppId, 'APPROVED')}
                      >
                        Phê duyệt (APPROVED)
                      </button>
                      <button
                        type="button"
                        className="btn btn-danger"
                        style={{ flex: 1 }}
                        disabled={busy}
                        onClick={() => void handleDecision(selectedAppId, 'REJECTED')}
                      >
                        Từ chối (REJECTED)
                      </button>
                    </div>
                  </div>
                )}
              </>
            )}
          </section>
        </div>
      )}
    </div>
  );
}
