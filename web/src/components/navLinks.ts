import { useTranslation } from 'react-i18next';
import { useLocation } from 'react-router';
import { useCurrentUser } from '../features/auth/api';

export const homeSections = ['main', 'latest-jobs', 'latest-reviews', 'how-it-works', 'footer-help'] as const;
export type HomeSection = (typeof homeSections)[number];
export type NavLink = { to: string; label: string; section?: HomeSection };

/** Keep the selected job type when moving between sections of the same homepage. */
export function useHomeLinks(): NavLink[] {
  const { t } = useTranslation();
  const { user, isError } = useCurrentUser();
  const { pathname, search } = useLocation();
  const home = pathname === '/' ? '/' + search : '/';
  const labels = {
    main: t('nav.start'),
    'latest-jobs': t('home.hero.latest'),
    'latest-reviews': t('reviews.title'),
    'how-it-works': t('nav.howItWorks'),
    'footer-help': t('nav.faq'),
  };
  return homeSections
    .filter((id) => {
      if (id === 'latest-jobs') return !user && !isError;
      if (id === 'latest-reviews') return user?.role !== 'ADMIN' && !isError;
      return true;
    })
    .map((section) => ({ section, label: labels[section], to: `${home}#${section}` }));
}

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
      { to: '/seeker/offer-check', label: t('offer.title') },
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
