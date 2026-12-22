import type { ApplicationStatus } from '../api/types';
import { StatusStamp } from './StatusStamp';

const STEPS: { key: ApplicationStatus | 'RESULT'; label: string; code: string }[] = [
  { key: 'DRAFT', label: 'Nháp', code: 'DRAFT' },
  { key: 'SUBMITTED', label: 'Đã nộp', code: 'SUBMITTED' },
  { key: 'DOCUMENT_CHECKING', label: 'Kiểm tra giấy tờ', code: 'DOCUMENT_CHECKING' },
  { key: 'UNDER_REVIEW', label: 'Đang xét duyệt', code: 'UNDER_REVIEW' },
  { key: 'RESULT', label: 'Kết quả', code: 'APPROVED / REJECTED' },
];

const ORDER: Record<ApplicationStatus, number> = {
  DRAFT: 0,
  SUBMITTED: 1,
  DOCUMENT_CHECKING: 2,
  UNDER_REVIEW: 3,
  APPROVED: 4,
  REJECTED: 4,
  CANCELLED: -1,
};

export function DossierTracker({ status }: { status: ApplicationStatus }) {
  if (status === 'CANCELLED') {
    return (
      <div className="alert alert-warning" style={{ margin: '16px 0' }}>
        <StatusStamp status="CANCELLED" />
        <span>Hồ sơ này đã được hủy và ngừng xử lý trong quy trình xét tuyển.</span>
      </div>
    );
  }

  const activeIdx = ORDER[status];

  return (
    <ol className="dossier-tracker" aria-label="Tiến trình xử lý hồ sơ" style={{ listStyle: 'none', padding: 0 }}>
      {STEPS.map((step, idx) => {
        let cls = 'tracker-step';
        if (idx < activeIdx) {
          cls += ' done';
        } else if (idx === activeIdx) {
          if (status === 'APPROVED') cls += ' done';
          else if (status === 'REJECTED') cls += ' rejected';
          else cls += ' current';
        }

        const displayLabel =
          step.key === 'RESULT' && status === 'APPROVED'
            ? 'Trúng tuyển'
            : step.key === 'RESULT' && status === 'REJECTED'
              ? 'Từ chối'
              : step.label;

        return (
          <li key={step.key} className={cls} aria-current={idx === activeIdx ? 'step' : undefined}>
            <span className="tracker-index">0{idx + 1}</span>
            <span className="tracker-label">{displayLabel}</span>
            <span className="tracker-code">{step.code}</span>
          </li>
        );
      })}
    </ol>
  );
}
