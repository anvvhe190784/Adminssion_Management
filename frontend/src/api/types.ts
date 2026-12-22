export type Role = 'APPLICANT' | 'REVIEWER' | 'ADMIN';

export interface ApplicantResponse {
  id: string;
  email: string;
  fullName: string;
  phone: string | null;
  role: Role;
  createdAt: string;
}

export interface AuthResponse {
  accessToken: string;
  refreshToken: string;
  expiresInSeconds: number;
  applicant: ApplicantResponse;
}

export interface PageResponse<T> {
  content: T[];
  totalElements: number;
  totalPages: number;
  number: number;
  size: number;
}

export type ProgramStatus = 'OPEN' | 'CLOSED';

export interface ProgramResponse {
  id: string;
  code: string;
  name: string;
  description: string | null;
  quota: number;
  enrolledCount: number;
  remainingQuota: number;
  status: ProgramStatus;
  updatedAt: string;
}

export type ApplicationStatus =
  | 'DRAFT'
  | 'SUBMITTED'
  | 'DOCUMENT_CHECKING'
  | 'UNDER_REVIEW'
  | 'APPROVED'
  | 'REJECTED'
  | 'CANCELLED';

export interface ApplicationResponse {
  id: string;
  applicantId: string;
  programId: string;
  status: ApplicationStatus;
  note: string | null;
  submittedAt: string | null;
  createdAt: string;
  updatedAt: string;
}

export type DocumentStatus = 'PENDING' | 'UPLOADED' | 'VERIFIED' | 'MISSING';

export interface DocumentChecklistResponse {
  id: string;
  applicationId: string;
  applicantId: string;
  documentType: string;
  status: DocumentStatus;
  createdAt: string;
  updatedAt: string;
}

export type ReviewStatus = 'PENDING' | 'APPROVED' | 'REJECTED';

export interface ReviewResponse {
  id: string;
  applicationId: string;
  applicantId: string;
  status: ReviewStatus;
  reviewerId: string | null;
  score: number | null;
  reason: string | null;
  createdAt: string;
  updatedAt: string;
}

export interface NotificationResponse {
  id: string;
  eventId: string;
  applicantId: string;
  applicationId: string;
  type: string;
  message: string;
  status: 'SENT' | 'FAILED';
  correlationId: string | null;
  createdAt: string;
}

export interface ProblemDetail {
  title?: string;
  status?: number;
  detail?: string;
  correlationId?: string;
  invalidFields?: Record<string, string>;
}

export interface TraceRecord {
  correlationId: string;
  method: string;
  path: string;
  status: number;
  timestamp: string;
}
