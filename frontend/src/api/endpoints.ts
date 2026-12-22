import { apiRequest } from './client';
import type {
  ApplicantResponse,
  ApplicationResponse,
  ApplicationStatus,
  AuthResponse,
  DocumentChecklistResponse,
  DocumentStatus,
  NotificationResponse,
  PageResponse,
  ProgramResponse,
  ProgramStatus,
  ReviewResponse,
  ReviewStatus,
} from './types';

export const authApi = {
  register: (payload: { email: string; password: string; fullName: string; phone?: string }) =>
    apiRequest<AuthResponse>('/api/v1/auth/register', { method: 'POST', body: payload, auth: false }),
  login: (payload: { email: string; password: string }) =>
    apiRequest<AuthResponse>('/api/v1/auth/login', { method: 'POST', body: payload, auth: false }),
  logout: (refreshToken: string | null) =>
    apiRequest<void>('/api/v1/auth/logout', { method: 'POST', body: { refreshToken } }),
};

export const applicantApi = {
  me: () => apiRequest<ApplicantResponse>('/api/v1/applicants/me'),
  updateMe: (payload: { fullName: string; phone?: string }) =>
    apiRequest<ApplicantResponse>('/api/v1/applicants/me', { method: 'PUT', body: payload }),
};

export const programApi = {
  list: (page = 0, size = 20) =>
    apiRequest<PageResponse<ProgramResponse>>(`/api/v1/programs?page=${page}&size=${size}`, { auth: false }),
  get: (id: string) =>
    apiRequest<ProgramResponse>(`/api/v1/programs/${id}`, { auth: false }),
  create: (payload: { code: string; name: string; description?: string; quota: number }) =>
    apiRequest<ProgramResponse>('/api/v1/programs', { method: 'POST', body: payload }),
  update: (id: string, payload: { name: string; description?: string; quota: number; status: ProgramStatus }) =>
    apiRequest<ProgramResponse>(`/api/v1/programs/${id}`, { method: 'PUT', body: payload }),
};

export const applicationApi = {
  list: (page = 0, size = 20) =>
    apiRequest<PageResponse<ApplicationResponse>>(`/api/v1/applications?page=${page}&size=${size}`),
  get: (id: string) => apiRequest<ApplicationResponse>(`/api/v1/applications/${id}`),
  create: (payload: { programId: string; note?: string }, idempotencyKey?: string) =>
    apiRequest<ApplicationResponse>('/api/v1/applications', {
      method: 'POST',
      body: payload,
      headers: idempotencyKey ? { 'Idempotency-Key': idempotencyKey } : undefined,
    }),
  submit: (id: string) =>
    apiRequest<ApplicationResponse>(`/api/v1/applications/${id}/submit`, { method: 'POST' }),
  cancel: (id: string) =>
    apiRequest<ApplicationResponse>(`/api/v1/applications/${id}/cancel`, { method: 'POST' }),
  updateStatus: (id: string, status: ApplicationStatus) =>
    apiRequest<ApplicationResponse>(`/api/v1/applications/${id}/status`, {
      method: 'PATCH',
      body: { status },
    }),
};

export const documentApi = {
  getByApplication: (applicationId: string) =>
    apiRequest<DocumentChecklistResponse[]>(`/api/v1/documents/application/${applicationId}`),
  verify: (applicationId: string, items: { documentType: string; status: DocumentStatus }[]) =>
    apiRequest<DocumentChecklistResponse[]>(`/api/v1/documents/application/${applicationId}/verify`, {
      method: 'POST',
      body: { items },
    }),
};

export const reviewApi = {
  list: (page = 0, size = 20) =>
    apiRequest<PageResponse<ReviewResponse>>(`/api/v1/reviews?page=${page}&size=${size}`),
  getByApplication: (applicationId: string) =>
    apiRequest<ReviewResponse>(`/api/v1/reviews/application/${applicationId}`),
  submitDecision: (
    applicationId: string,
    payload: { decision: ReviewStatus; score?: number; reason?: string }
  ) =>
    apiRequest<ReviewResponse>(`/api/v1/reviews/application/${applicationId}/decision`, {
      method: 'POST',
      body: payload,
    }),
};

export const notificationApi = {
  listMine: (page = 0, size = 20) =>
    apiRequest<PageResponse<NotificationResponse>>(`/api/v1/notifications/me?page=${page}&size=${size}`),
};
