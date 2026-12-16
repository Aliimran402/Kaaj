import { Search } from 'lucide-react';
import { useEffect, useRef } from 'react';
import { useTranslation } from 'react-i18next';
import { Link, NavLink, Outlet, ScrollRestoration, useLocation } from 'react-router';
import { useCurrentUser } from '../features/auth/api';
import { HeaderInbox } from '../features/messaging/HeaderInbox';
import { Footer } from './Footer';
import { IntroLogo } from './IntroLogo';
import { LanguageSwitch } from './LanguageSwitch';
import { Logo } from './Logo';
import { homeSections, useHomeLinks, useRoleLinks, type HomeSection, type NavLink as MenuLink } from './navLinks';
import { Button, ButtonLink, Container } from './ui';
import { useHeaderMenu } from './useHeaderMenu';
import { useHomeNavigation } from './useHomeNavigation';
import { UserMenu } from './UserMenu';

export function AppLayout() {
  const { t } = useTranslation();
  const { pathname, hash, key } = useLocation();
  const mainRef = useRef<HTMLElement>(null);
  const lastPath = useRef(pathname);

  // After moving to another page, start keyboard and screen-reader users at the new page's content.
  useEffect(() => {
    const changed = lastPath.current !== pathname;
    lastPath.current = pathname;
    const main = mainRef.current;
    if (!main) return;
    if (changed) main.focus({ preventScroll: true });
    if (pathname !== '/' || !homeSections.some((section) => hash === '#' + section)) return;

    // The session and review feed can arrive after the router restores the scroll position.
    function focusSection() {
      const target = document.getElementById(hash.slice(1));
      if (!target) return false;
      target.focus({ preventScroll: true });
      target.scrollIntoView?.({ block: 'start' });
      return true;
    }
    if (focusSection()) return;
    const observer = new MutationObserver(() => {
      if (focusSection()) observer.disconnect();
    });
    observer.observe(main, { childList: true, subtree: true });
    return () => observer.disconnect();
  }, [pathname, hash, key]);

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
  const { pathname } = useLocation();
  const { user, isLoading } = useCurrentUser();
  const { header, active } = useHomeNavigation();
  const sections = useHomeLinks();
  const roleLinks = useRoleLinks();
  const search = { to: '/jobs', label: t('nav.findJobs') };
  // Profile and document editing stay in the account menu, leaving room for the public sections.
  const primary = user?.role === 'SEEKER' ? roleLinks.slice(0, 3) : roleLinks;
  const links = user ? [...primary, ...sections.filter(({ section }) => section !== 'main')] : [...sections, search];
  const mobileLinkCount = user?.role === 'SEEKER' ? 3 : 2;
  return (
    <header ref={header} id="page-top" tabIndex={-1}
      className={`border-b border-line font-display outline-none ${active ? 'home-header sticky top-0 z-40' : 'bg-white'}`}>
      <Container className="flex min-h-16 flex-wrap items-center gap-x-1 gap-y-1 py-2 max-[22rem]:px-2 sm:gap-x-4 min-[72rem]:flex-nowrap min-[72rem]:py-4">
        {pathname === '/' || /^\/(login|register)\/?$/i.test(pathname)
          ? <IntroLogo key={pathname} loading={isLoading} />
          : <Logo />}
        <nav
          aria-label={t('nav.label')}
          className={`section-nav min-w-0 flex-1 max-[72rem]:order-last max-[72rem]:basis-full max-[72rem]:border-t max-[72rem]:border-line max-[72rem]:pt-1 ${user ? '' : 'max-md:hidden'}`}
        >
          <ul className="flex flex-wrap items-center justify-between min-[72rem]:justify-center min-[72rem]:gap-x-1">
            {links.map((link, index) => (
              <li
                key={link.to}
                className={user && index >= mobileLinkCount ? 'max-md:hidden' : ''}
              >
                <HeaderLink link={link} active={active} compact={!!user} />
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
            <UserMenu user={user} sections={sections} active={active} />
          ) : (
            <>
              <span aria-hidden className="mx-1 hidden h-6 w-px bg-line sm:block" />
              <ButtonLink to="/login" variant="ghost" className="ml-1 whitespace-nowrap max-md:bg-brand max-md:px-3 max-md:text-white max-md:hover:bg-brand-hover sm:ml-0">
                {t('account.signIn')}
              </ButtonLink>
              <ButtonLink to="/register" className="whitespace-nowrap max-md:hidden md:px-4">
                {t('account.createAccount')}
              </ButtonLink>
              <GuestMenu links={[search, ...sections]} active={active} />
            </>
          )}
        </div>
      </Container>
    </header>
  );
}

function HeaderLink({ link, active, compact, onClick }: {
  link: MenuLink; active?: HomeSection; compact?: boolean; onClick?: () => void;
}) {
  const className = `focus-ring nav-link min-w-touch focus-visible:-outline-offset-2 ${
    compact ? 'px-1.5 text-[.875rem]' : 'min-[72rem]:px-1.5 min-[72rem]:text-[.875rem]'
  }`;
  const label = (
    <span className="nav-label">
      {!compact && link.to === '/jobs' && <Search aria-hidden className="mr-1.5 size-4" />}
      {link.label}
      <span aria-hidden className="nav-indicator" />
    </span>
  );
  if (link.section) {
    return (
      <Link to={link.to} aria-current={active === link.section ? 'location' : undefined} className={className} onClick={onClick}>
        {label}
      </Link>
    );
  }
  return (
    <NavLink to={link.to} className={className} onClick={onClick}>
      {label}
    </NavLink>
  );
}

/** Keep the guest navigation and registration available when the header is too narrow. */
function GuestMenu({ links, active }: { links: MenuLink[]; active?: HomeSection }) {
  const { t } = useTranslation();
  const { open, setOpen, panelId, rootRef, buttonRef, closeWhenFocusLeaves } = useHeaderMenu();
  return (
    <div ref={rootRef} className="relative ml-1 md:hidden" onBlur={closeWhenFocusLeaves}>
      <button
        ref={buttonRef}
        type="button"
        aria-label={t('nav.label')}
        aria-expanded={open}
        aria-controls={panelId}
        className="focus-ring grid size-11 place-items-center rounded-control hover:bg-brand-soft aria-expanded:bg-brand-soft"
        onClick={() => setOpen(!open)}
      >
        <span className="menu-icon" aria-hidden>
          <span />
          <span />
          <span />
        </span>
      </button>
      <nav
        aria-label={t('nav.label')}
        id={panelId}
        hidden={!open}
        inert={!open}
        className="nav-panel absolute right-0 z-40 mt-2 grid max-h-[75dvh] w-64 overflow-y-auto rounded-panel border border-line bg-white p-2 shadow-lg"
      >
        {links.map((link) => (
          <HeaderLink key={link.to} link={link} active={active} onClick={() => setOpen(false)} />
        ))}
        <ButtonLink to="/register" className="mt-2" onClick={() => setOpen(false)}>
          {t('account.createAccount')}
        </ButtonLink>
      </nav>
    </div>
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
