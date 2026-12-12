// Model (browser): the admin users page's data, as identity/internal/UserViews.java sends it.

/** The accounts an admin can see and delete here (UserAdminService.MANAGED); admin accounts never appear. */
export const MANAGED_ROLES = ['SEEKER', 'EMPLOYER'] as const;
export type ManagedRole = (typeof MANAGED_ROLES)[number];

/** One account: how they sign in, never the password hash or the Google ID itself. */
export type AdminUser = {
  id: string;
  email: string;
  role: ManagedRole;
  status: 'ACTIVE' | 'SUSPENDED';
  emailVerified: boolean;
  /** Signs in with Google. */
  google: boolean;
  /** Has a Kaaj password. */
  password: boolean;
  createdAt: string;
};

/** A deletion's reason, in characters after trimming (UserAdminService.REASON_MIN and REASON_MAX). */
export const DELETE_REASON_MIN = 10;
export const DELETE_REASON_MAX = 500;

/** Ready-made reasons the admin can start from, per account type; each fills the reason field, which stays editable. */
export const QUICK_DELETE_REASONS = {
  SEEKER: ['request', 'duplicate', 'fakeDocuments', 'abuse'],
  EMPLOYER: ['request', 'duplicate', 'scam', 'fakeBusiness', 'abuse'],
} as const satisfies Record<ManagedRole, readonly string[]>;
export type QuickDeleteReason = (typeof QUICK_DELETE_REASONS)[ManagedRole][number];

/**
 * How long the deleted account's email can't make a new account (UserAdminService.BLOCK_MIN_SECONDS and
 * BLOCK_MAX_SECONDS): the admin chooses, 30 seconds to 1 day.
 */
export const BLOCK_MIN_SECONDS = 30;
export const BLOCK_MAX_SECONDS = 86_400;

/** The units the admin picks the block in, in seconds. */
export const BLOCK_UNITS = { seconds: 1, minutes: 60, hours: 3600 } as const;
export type BlockUnit = keyof typeof BLOCK_UNITS;

/** Ready-made block lengths: 30 seconds, 1 hour and 1 day. */
export const QUICK_BLOCKS = [
  { key: 'seconds30', amount: 30, unit: 'seconds' },
  { key: 'hour1', amount: 1, unit: 'hours' },
  { key: 'day1', amount: 24, unit: 'hours' },
] as const satisfies readonly { key: string; amount: number; unit: BlockUnit }[];

/** The block in seconds, or null when the amount isn't a whole number from 30 seconds to 1 day. */
export function blockSeconds(amount: string, unit: BlockUnit): number | null {
  if (!/^\d+$/.test(amount.trim())) return null;
  const seconds = Number(amount.trim()) * BLOCK_UNITS[unit];
  return seconds >= BLOCK_MIN_SECONDS && seconds <= BLOCK_MAX_SECONDS ? seconds : null;
}

/** The message key for a reason the server would refuse, or null when it is fine. */
export function deleteReasonError(reason: string): 'reasonRequired' | 'reasonTooShort' | 'reasonTooLong' | null {
  const why = reason.trim();
  if (!why) return 'reasonRequired';
  if (why.length < DELETE_REASON_MIN) return 'reasonTooShort';
  if (why.length > DELETE_REASON_MAX) return 'reasonTooLong';
  return null;
}
