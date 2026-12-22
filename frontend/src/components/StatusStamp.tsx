import type { ReactNode } from 'react';

const STATUS_META: Record<string, { label: string; tone: string }> = {
  OPEN: { label: 'Đang mở', tone: 'stamp-success' },
  CLOSED: { label: 'Đã đóng', tone: 'stamp-neutral' },
  DRAFT: { label: 'Nháp', tone: 'stamp-neutral' },
  SUBMITTED: { label: 'Đã nộp', tone: 'stamp-info' },
  DOCUMENT_CHECKING: { label: 'Kiểm tra giấy tờ', tone: 'stamp-warning' },
  UNDER_REVIEW: { label: 'Đang xét duyệt', tone: 'stamp-warning' },
  APPROVED: { label: 'Trúng tuyển', tone: 'stamp-success' },
  REJECTED: { label: 'Từ chối', tone: 'stamp-error' },
  CANCELLED: { label: 'Đã hủy', tone: 'stamp-neutral' },
  PENDING: { label: 'Đang chờ', tone: 'stamp-warning' },
  UPLOADED: { label: 'Đã tải lên', tone: 'stamp-info' },
  VERIFIED: { label: 'Đã xác minh', tone: 'stamp-success' },
  MISSING: { label: 'Thiếu giấy tờ', tone: 'stamp-error' },
  SENT: { label: 'Đã gửi', tone: 'stamp-success' },
  FAILED: { label: 'Lỗi gửi', tone: 'stamp-error' },
};

export function StatusStamp({ status, children }: { status: string; children?: ReactNode }) {
  const meta = STATUS_META[status] ?? { label: status, tone: 'stamp-neutral' };
  return (
    <span className={`stamp ${meta.tone}`}>
      {children ?? meta.label}
    </span>
  );
}
