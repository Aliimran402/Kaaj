import { ShieldCheck } from 'lucide-react';
import { useEffect, useRef } from 'react';
import { useTranslation } from 'react-i18next';
import { NavLink, Outlet, ScrollRestoration, useLocation } from 'react-router';
import { useCurrentUser } from '../features/auth/api';
import { HeaderInbox } from '../features/messaging/HeaderInbox';
import { formatNumber } from '../lib/format';
import { LanguageSwitch } from './LanguageSwitch';
import { Logo } from './Logo';
import { useRoleLinks } from './navLinks';
import { Button, ButtonLink, Container } from './ui';
import { UserMenu } from './UserMenu';

/** Links in the header. Add your feature's pages here (role-specific pages go in useRoleLinks, navLinks.ts). */
function useNavLinks() {
  const { t } = useTranslation();
  const { user } = useCurrentUser();
  // Job search is open to guests too; job seekers have it among their own links.
  const guestLinks = user ? [] : [{ to: '/jobs', label: t('nav.findJobs') }];
  return [...guestLinks, ...useRoleLinks(), { to: '/#how-it-works', label: t('nav.howItWorks') }];
}

export function AppLayout() {
  const { t } = useTranslation();
  const { pathname } = useLocation();
  const mainRef = useRef<HTMLElement>(null);
  const lastPath = useRef(pathname);

  // After moving to another page, start keyboard and screen-reader users at the new page's content.
  useEffect(() => {
    if (lastPath.current === pathname) return;
    lastPath.current = pathname;
    mainRef.current?.focus({ preventScroll: true });
  }, [pathname]);

  return (
    <div className="flex min-h-dvh flex-col">
      <a
        href="#main"
        className="focus-ring sr-only z-50 rounded-lg bg-white px-4 py-2 font-semibold text-brand focus:not-sr-only focus:fixed focus:top-3 focus:left-3"
      >
        {t('nav.skipToContent')}
      </a>
      <Header />
      <ServerUnreachableNotice />
      <main id="main" ref={mainRef} tabIndex={-1} className="flex-1 outline-none">
        <Outlet />
      </main>
      <Footer />
      <ScrollRestoration />
    </div>
  );
}

function Header() {
  const { t } = useTranslation();
  const { user, isLoading } = useCurrentUser();
  const links = useNavLinks();
  const { hash } = useLocation();
  // Other role links remain available in the account menu on small screens.
  const mobileLinkCount = user?.role === 'SEEKER' ? 3 : 2;
  return (
    <header className="border-b border-line bg-white">
      <Container className="flex min-h-16 flex-wrap items-center gap-x-1 gap-y-1 py-2 sm:gap-x-4 sm:py-3 xl:flex-nowrap">
        <Logo />
        <nav
          aria-label={t('nav.label')}
          className={`min-w-0 flex-1 ${
            user ? 'max-xl:order-last max-xl:basis-full max-xl:border-t max-xl:border-line max-xl:pt-1' : 'max-md:hidden'
          }`}
        >
          <ul className="flex flex-wrap items-center max-sm:justify-between">
            {links.map((link, index) => (
              <li
                key={link.to}
                className={link.to.includes('#') ? (user ? 'max-[1400px]:hidden' : 'max-lg:hidden') :
                  index >= mobileLinkCount ? 'max-sm:hidden' : ''}
              >
                <NavLink
                  to={link.to}
                  aria-current={link.to.includes('#') && !hash ? false : 'page'}
                  className={`focus-ring nav-link focus-visible:-outline-offset-2 ${user?.role === 'SEEKER' ? 'xl:px-1.5 xl:text-[.875rem]' : ''}`}
                >
                  {link.label}
                </NavLink>
              </li>
            ))}
          </ul>
        </nav>
        <div className="ml-auto flex items-center gap-0 sm:gap-2">
          {/* M3-4: messages and notifications, with their unread counts */}
          {user && <HeaderInbox user={user} />}
          <LanguageSwitch />
          {isLoading ? (
            <span aria-hidden className="size-11 animate-pulse rounded-full bg-page" />
          ) : user ? (
            <UserMenu user={user} />
          ) : (
            <>
              <ButtonLink to="/login" variant="secondary" className="ml-2 px-3 whitespace-nowrap sm:px-4">
                {t('account.signIn')}
              </ButtonLink>
              {/* max-sm:hidden, not "hidden sm:inline-flex": the button's own inline-flex would win over hidden */}
              <ButtonLink to="/register" className="whitespace-nowrap max-sm:hidden">
                {t('account.createAccount')}
              </ButtonLink>
            </>
          )}
        </div>
      </Container>
    </header>
  );
}

/** Shown when GET /me fails for a reason other than "not signed in", e.g. the backend isn't running. */
function ServerUnreachableNotice() {
  const { t } = useTranslation();
  const { isError, refetch } = useCurrentUser();
  if (!isError) return null;
  return (
    <div role="status" className="border-b border-warning/30 bg-warning-soft text-warning">
      <Container className="flex flex-wrap items-center gap-x-4 gap-y-1 py-2 text-sm">
        <p className="font-medium">{t('errors.serverUnreachable')}</p>
        <Button variant="ghost" className="min-h-touch px-2 text-warning" onClick={() => void refetch()}>
          {t('common.tryAgain')}
        </Button>
      </Container>
    </div>
  );
}

const THIS_YEAR = new Date().getFullYear();

function Footer() {
  const { t, i18n } = useTranslation();
  const year = formatNumber(THIS_YEAR, i18n.resolvedLanguage ?? 'bn', { useGrouping: false });
  return (
    <footer className="border-t border-line bg-white">
      <Container className="flex flex-col gap-3 py-6 sm:flex-row sm:items-center sm:justify-between">
        <div>
          <p className="font-bold text-ink">{t('app.title')}</p>
          <p className="text-sm text-muted">{t('footer.copyright', { year })}</p>
        </div>
        <p className="flex items-center gap-2 text-sm font-medium text-muted">
          <ShieldCheck aria-hidden className="size-4 text-brand" />
          {t('footer.freeForWorkers')}
        </p>
      </Container>
    </footer>
  );
}
