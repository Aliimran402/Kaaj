import type { AdminDocument, CredentialBadge, CredentialReading, SeekerDocument } from './types';

// Test data for the licence and certificate tests: made-up people and documents, never real ones.

const times = { createdAt: '2026-11-30T05:00:00Z', updatedAt: '2026-11-30T05:00:05Z', checkedAt: '2026-11-30T05:00:05Z' };

export const verifiedCertificate: SeekerDocument = {
  id: '0193c8b4-2c3d-7e4f-9a0b-1c2d3e4f5d01',
  type: 'PRIVATE_TRAINING_CERT',
  status: 'VERIFIED',
  reasons: [],
  codes: ['CERT:pickup-driver'],
  category: 'Pickup driving',
  expiresOn: '2028-11-30',
  expiringSoon: false,
  readName: 'MD. RAHIM MIA',
  fileName: 'course.jpg',
  fileUrl: null,
  fileIsPdf: false,
  note: null,
  ...times,
};

export const nameMismatch: SeekerDocument = {
  ...verifiedCertificate,
  id: '0193c8b4-2c3d-7e4f-9a0b-1c2d3e4f5d02',
  status: 'NEEDS_REVIEW',
  reasons: ['NAME_MISMATCH'],
  codes: [],
  readName: 'KARIM UDDIN',
  fileUrl: '/api/v1/seeker/documents/0193c8b4-2c3d-7e4f-9a0b-1c2d3e4f5d02/file',
};

export const rejectedCertificate: SeekerDocument = {
  ...verifiedCertificate,
  id: '0193c8b4-2c3d-7e4f-9a0b-1c2d3e4f5d03',
  type: 'PRIVATE_VOCATIONAL_CERT',
  status: 'REJECTED',
  reasons: ['UNREADABLE'],
  codes: [],
  category: null,
  expiresOn: null,
  readName: null,
  fileName: 'certificate.pdf',
  note: 'The certificate is cut off: upload the whole page',
};

export const expiredCertificate: SeekerDocument = {
  ...verifiedCertificate,
  id: '0193c8b4-2c3d-7e4f-9a0b-1c2d3e4f5d04',
  status: 'EXPIRED',
  reasons: ['EXPIRED'],
  codes: ['CERT:cook'],
  category: 'Motor Cycle',
  expiresOn: '2026-11-29',
};

export const pendingCertificate: SeekerDocument = {
  ...verifiedCertificate,
  id: '0193c8b4-2c3d-7e4f-9a0b-1c2d3e4f5d05',
  status: 'PENDING',
  codes: [],
  category: null,
  expiresOn: null,
  readName: null,
  fileName: 'course.pdf',
  fileUrl: '/api/v1/seeker/documents/0193c8b4-2c3d-7e4f-9a0b-1c2d3e4f5d05/file',
  fileIsPdf: true,
  checkedAt: null,
};

export const rahimBadge: CredentialBadge = {
  documentId: verifiedCertificate.id,
  type: 'PRIVATE_TRAINING_CERT',
  codes: ['CERT:pickup-driver'],
  category: 'Pickup driving',
  expiresOn: '2028-11-30',
};

export const karimReading: CredentialReading = {
  kind: 'PRIVATE_TRAINING_CERT',
  holderName: 'KARIM UDDIN',
  holderNameLatin: 'Karim Uddin',
  number: 'DK7654321L00009',
  category: 'Pickup driving',
  issueDate: '2021-06-01',
  expiryDate: '2028-11-30',
  confidence: { holderName: 0.96, number: 0.95, category: 0.93, issueDate: 0.9, expiryDate: 0.94 },
  unreadable: [],
};

/** A licence in the admin's queue: the name doesn't match the profile. */
export const reviewCertificate: AdminDocument = {
  id: nameMismatch.id,
  type: 'PRIVATE_TRAINING_CERT',
  status: 'NEEDS_REVIEW',
  reasons: ['NAME_MISMATCH'],
  codes: ['CERT:pickup-driver'],
  category: 'Pickup driving',
  expiresOn: '2028-11-30',
  reading: karimReading,
  profileName: 'Md. Rahim Mia',
  ownerEmail: 'rahim@example.com',
  nameScore: 0.62,
  fileName: 'course.jpg',
  fileUrl: `/api/v1/admin/documents/${nameMismatch.id}/file`,
  fileIsPdf: false,
  note: null,
  ...times,
  reviewedAt: null,
};

/** A certificate Gemini couldn't read: the admin fills in the trade. */
export const unreadCertificate: AdminDocument = {
  ...reviewCertificate,
  id: '0193c8b4-2c3d-7e4f-9a0b-1c2d3e4f5d06',
  type: 'PRIVATE_VOCATIONAL_CERT',
  reasons: ['UNREADABLE'],
  codes: [],
  category: null,
  expiresOn: null,
  reading: null,
  profileName: 'Nusrat Jahan',
  ownerEmail: 'nusrat@example.com',
  nameScore: null,
  fileName: 'certificate.pdf',
  fileUrl: '/api/v1/admin/documents/0193c8b4-2c3d-7e4f-9a0b-1c2d3e4f5d06/file',
  fileIsPdf: true,
};
