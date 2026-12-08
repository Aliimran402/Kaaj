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
