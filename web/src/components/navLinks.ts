import { useTranslation } from 'react-i18next';
import { useCurrentUser } from '../features/auth/api';

export type NavLink = { to: string; label: string };

/** The pages the signed-in user's role can open. Shown in the header (wide screens) and the account menu. */
export function useRoleLinks(): NavLink[] {
  const { t } = useTranslation();
  const { user } = useCurrentUser();
  if (user?.role === 'SEEKER') {
    return [
      { to: '/jobs', label: t('nav.findJobs') },
      { to: '/seeker/saved-jobs', label: t('nav.savedJobs') },
      { to: '/seeker/applications', label: t('nav.myApplications') },
      { to: '/seeker/profile', label: t('nav.myProfile') },
      { to: '/seeker/documents', label: t('nav.myDocuments') },
    ];
  }
  if (user?.role === 'EMPLOYER') {
    return [
      { to: '/employer/profile', label: t('nav.businessProfile') },
      { to: '/employer/jobs', label: t('nav.myJobs') },
    ];
  }
  if (user?.role === 'ADMIN') {
    return [
      { to: '/admin/verification', label: t('nav.verification') },
      { to: '/admin/documents', label: t('nav.documentReview') },
      { to: '/admin/cases', label: t('nav.cases') },
      { to: '/admin/users', label: t('nav.users') },
    ];
  }
  return [];
}
