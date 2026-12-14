import { useInfiniteQuery, useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { apiFetch } from '../../lib/api';
import type { CursorPage } from '../employer-profile/types';
import type { AdminUser, ManagedRole } from './types';

// Controller (browser): the admin's list of accounts, and suspending, changing or deleting one, through
// AdminUserController.

const PATH = '/api/v1/admin/users';
export const adminUsersKey = ['admin-users'] as const;

/** One tab (job seekers or employers), newest first, 20 at a time; `query` searches the email. */
export function useUsers(role: ManagedRole, query: string) {
  return useInfiniteQuery({
    queryKey: [...adminUsersKey, 'list', role, query],
    initialPageParam: null as string | null,
    queryFn: ({ pageParam, signal }) => {
      const params = new URLSearchParams({ role, size: '20' });
      if (query) params.set('q', query);
      if (pageParam) params.set('cursor', pageParam);
      return apiFetch<CursorPage<AdminUser>>(`${PATH}?${params}`, { signal });
    },
    getNextPageParam: (last) => last.nextCursor,
  });
}

/** How many job seekers and employers there are. */
export function useUserCounts() {
  return useQuery({
    queryKey: [...adminUsersKey, 'counts'],
    queryFn: ({ signal }) => apiFetch<Record<ManagedRole, number>>(`${PATH}/counts`, { signal }),
  });
}

/**
 * Deletes the account and everything that belongs to it. The admin's reason is required and is emailed to the person;
 * `blockSeconds` (30 to 86,400) is how long their email can't make a new account. Can't be undone.
 */
export function useDeleteUser() {
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: ({ user, reason, blockSeconds }: { user: AdminUser; reason: string; blockSeconds: number }) =>
      apiFetch<void>(`${PATH}/${user.id}`, { method: 'DELETE', body: { reason: reason.trim(), blockSeconds } }),
    // Everything cached may mention the account: its business in the verification queue, its documents in the
    // review queue, its posts in search. Mark it all out of date; this page's list reloads at once.
    onSuccess: () => queryClient.invalidateQueries(),
  });
}

/** What the admin does to an account from its row, besides deleting it. */
export type AccountAction = 'suspend' | 'reactivate' | 'role';

/**
 * Suspends or reactivates the account (a suspended employer's posts go offline, and come back paused), or changes a
 * job seeker into an employer or back. The reason is required and kept in the audit log. Returns the account as it is
 * now.
 */
export function useAccountAction() {
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: ({ user, action, reason }: { user: AdminUser; action: AccountAction; reason: string }) =>
      action === 'role'
        ? apiFetch<AdminUser>(`${PATH}/${user.id}/role`, {
            method: 'PUT',
            body: { role: otherRole(user.role), reason: reason.trim() },
          })
        : apiFetch<AdminUser>(`${PATH}/${user.id}/${action}`, { method: 'POST', body: { reason: reason.trim() } }),
    // A suspension takes posts offline, and a role change moves the account to the other tab: reload everything.
    onSuccess: () => queryClient.invalidateQueries(),
  });
}

/** The role a change of account type gives: a job seeker becomes an employer, and the other way round. */
export function otherRole(role: ManagedRole): ManagedRole {
  return role === 'SEEKER' ? 'EMPLOYER' : 'SEEKER';
}
