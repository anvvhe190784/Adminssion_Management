import { useEffect, useState } from 'react';
import { Bell, RefreshCw } from 'lucide-react';
import { ApiError } from '../api/client';
import { notificationApi } from '../api/endpoints';
import type { NotificationResponse } from '../api/types';
import { StatusStamp } from '../components/StatusStamp';

export function NotificationsPage() {
  const [items, setItems] = useState<NotificationResponse[]>([]);
  const [filter, setFilter] = useState<'ALL' | 'MISSING_DOCUMENTS' | 'ADMISSION_RESULT'>('ALL');
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');

  const loadNotifications = async () => {
    setLoading(true);
    setError('');
    try {
      const page = await notificationApi.listMine(0, 50);
      setItems(page.content);
    } catch (err) {
      setError(err instanceof ApiError ? err.message : 'Không thể tải hộp thư thông báo.');
    } finally {
      setLoading(false);
    }
  };

  useEffect(() => {
    void loadNotifications();
  }, []);

  const filtered = items.filter((n) => filter === 'ALL' || n.type === filter);

  return (
    <div>
      <section className="page-header">
        <div>
          <div className="page-kicker">Notification Service</div>
          <h1 className="page-title">Hộp thư thông báo</h1>
          <p style={{ marginTop: 6 }}>
            Nhận cảnh báo thiếu giấy tờ và kết quả xét tuyển được đồng bộ tự động qua Apache Kafka.
          </p>
        </div>
        <button type="button" className="btn btn-secondary" onClick={() => void loadNotifications()}>
          <RefreshCw size={15} aria-hidden="true" />
          Làm mới
        </button>
      </section>

      <div className="filter-chips" style={{ marginBottom: 20 }} role="group" aria-label="Lọc loại thông báo">
        {([
          ['ALL', 'Tất cả'],
          ['MISSING_DOCUMENTS', 'Thiếu giấy tờ'],
          ['ADMISSION_RESULT', 'Kết quả xét tuyển'],
        ] as const).map(([val, label]) => (
          <button
            key={val}
            type="button"
            className={`chip ${filter === val ? 'active' : ''}`}
            onClick={() => setFilter(val)}
          >
            {label}
          </button>
        ))}
      </div>

      {error && (
        <div className="alert alert-error" style={{ marginBottom: 16 }}>
          {error}
        </div>
      )}

      {loading ? (
        <div className="card empty-state">Đang tải thông báo...</div>
      ) : filtered.length === 0 ? (
        <div className="card empty-state">
          <Bell size={28} aria-hidden="true" style={{ opacity: 0.4, marginBottom: 8 }} />
          <p>Chưa có thông báo nào.</p>
        </div>
      ) : (
        <div style={{ display: 'flex', flexDirection: 'column', gap: 12 }}>
          {filtered.map((n) => (
            <article
              key={n.id}
              className="card"
              style={{
                borderLeft: `4px solid ${n.type === 'MISSING_DOCUMENTS' ? 'var(--warning)' : 'var(--success)'}`,
                display: 'flex',
                flexDirection: 'column',
                gap: 8,
              }}
            >
              <div style={{ display: 'flex', flexWrap: 'wrap', justifyContent: 'space-between', alignItems: 'center', gap: 8 }}>
                <div style={{ display: 'flex', alignItems: 'center', gap: 8 }}>
                  <StatusStamp status={n.type === 'MISSING_DOCUMENTS' ? 'MISSING' : 'APPROVED'}>
                    {n.type === 'MISSING_DOCUMENTS' ? 'Thiếu giấy tờ' : 'Kết quả xét tuyển'}
                  </StatusStamp>
                  <span className="mono" style={{ fontSize: 12, color: 'var(--ink-muted)' }}>
                    Hồ sơ: {n.applicationId.slice(0, 8)}…
                  </span>
                </div>
                <span className="tabular" style={{ fontSize: 12, color: 'var(--ink-muted)' }}>
                  {new Date(n.createdAt).toLocaleString('vi-VN')}
                </span>
              </div>

              <p style={{ color: 'var(--ink)', fontSize: 14.5 }}>{n.message}</p>

              {n.correlationId && (
                <div className="mono" style={{ fontSize: 11.5, color: 'var(--ink-muted)' }}>
                  Trace: {n.correlationId}
                </div>
              )}
            </article>
          ))}
        </div>
      )}
    </div>
  );
}
