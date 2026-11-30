// Model: the shapes of the credential module's data (M1-1), matching the server's view records (DocumentViews.java).

export const DOCUMENT_TYPES = ['DRIVING_LICENCE', 'VOCATIONAL_CERT', 'TRAINING_CERT'] as const;
export type DocumentType = (typeof DOCUMENT_TYPES)[number];

export type DocumentStatus = 'PENDING' | 'VERIFIED' | 'NEEDS_REVIEW' | 'REJECTED' | 'EXPIRED';

/** Why the automatic check didn't verify a document (ReasonCode.java). */
export const REASON_CODES = [
  'UNREADABLE',
  'WRONG_TYPE',
  'NAME_MISSING',
  'NAME_MISMATCH',
  'NO_PROFILE',
  'LOW_CONFIDENCE',
  'NUMBER_FORMAT',
  'CATEGORY_UNKNOWN',
  'EXPIRY_MISSING',
  'EXPIRED',
  'DUPLICATE',
] as const;
export type ReasonCode = (typeof REASON_CODES)[number];

/** BRTA vehicle classes, lightest first (DocumentCode.LicenceClass). */
export const LICENCE_CLASSES = ['MOTORCYCLE', 'THREE_WHEELER', 'LIGHT', 'MEDIUM', 'HEAVY'] as const;
export type LicenceClass = (typeof LICENCE_CLASSES)[number];

/** DocumentViews.DocumentView: one of the job seeker's own documents (GET /api/v1/seeker/documents). */
export type SeekerDocument = {
  id: string;
  type: DocumentType;
  status: DocumentStatus;
  reasons: ReasonCode[];
  /** What it proves, once verified (or what it proved, once expired): DocumentCodes. */
  codes: string[];
  /** The licence classes or the trade as printed. */
  category: string | null;
  /** The last valid day, "2028-11-30". */
  expiresOn: string | null;
  expiringSoon: boolean;
  /** The name Gemini read on it, to explain a name mismatch. */
  readName: string | null;
  fileName: string | null;
  /** While the photo is kept (until the result is final). */
  fileUrl: string | null;
  fileIsPdf: boolean;
  /** The admin's note; on a rejection, the reason. */
  note: string | null;
  createdAt: string;
  updatedAt: string;
  checkedAt: string | null;
};

/** DocumentViews.BadgeView: a "Verified Skill/Licence" badge (GET /api/v1/seeker/documents/badges). */
export type CredentialBadge = {
  documentId: string;
  type: DocumentType;
  codes: string[];
  category: string | null;
  expiresOn: string | null;
};

/** CredentialReading.java: what Gemini read on a document. Unread fields are empty strings. */
export type CredentialReading = {
  kind: DocumentType | 'OTHER';
  holderName: string;
  holderNameLatin: string;
  number: string;
  category: string;
  licenceType: 'PROFESSIONAL' | 'NON_PROFESSIONAL' | 'NOT_SHOWN';
  issueDate: string;
  expiryDate: string;
  confidence: {
    holderName: number | null;
    number: number | null;
    category: number | null;
    issueDate: number | null;
    expiryDate: number | null;
  } | null;
  unreadable: string[];
};

/** DocumentViews.AdminDocumentView: a document in the admin's queue. */
export type AdminDocument = {
  id: string;
  type: DocumentType;
  status: DocumentStatus;
  reasons: ReasonCode[];
  /** The rules' suggestion while in review; what it proves once verified. */
  codes: string[];
  category: string | null;
  expiresOn: string | null;
  reading: CredentialReading | null;
  profileName: string | null;
  ownerEmail: string | null;
  /** 0–1: how close the name on the document is to the profile's name. */
  nameScore: number | null;
  fileName: string | null;
  /** Admins only: /api/v1/admin/documents/{id}/file, while the photo is kept. */
  fileUrl: string | null;
  fileIsPdf: boolean;
  note: string | null;
  createdAt: string;
  updatedAt: string;
  checkedAt: string | null;
  reviewedAt: string | null;
};

/** The admin queue's tabs. */
export const QUEUE_STATUSES = ['NEEDS_REVIEW', 'VERIFIED', 'REJECTED'] as const;
export type QueueStatus = (typeof QUEUE_STATUSES)[number];

/** AdminDocumentController.DecisionRequest */
export type DocumentDecision = {
  decision: 'VERIFIED' | 'REJECTED';
  note: string | null;
  codes: string[];
  expiresOn: string | null;
};
