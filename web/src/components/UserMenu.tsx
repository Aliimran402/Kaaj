import { ChevronDown, ChevronRight, LogOut } from 'lucide-react';
import { useTranslation } from 'react-i18next';
import { Link, useNavigate } from 'react-router';
import { useLogout, type Me } from '../features/auth/api';
import { useRoleLinks, type HomeSection, type NavLink } from './navLinks';
import { Badge } from './ui';
import { useHeaderMenu } from './useHeaderMenu';

/** The signed-in user's menu in the header: who is signed in, their pages (on phones the only menu), and sign out. */
export function UserMenu({ user, sections, active }: { user: Me; sections: NavLink[]; active?: HomeSection }) {
  const { t } = useTranslation();
  const roleLinks = useRoleLinks();
  const { open, setOpen, panelId, rootRef, buttonRef, closeWhenFocusLeaves } = useHeaderMenu();
  const logout = useLogout();
  const navigate = useNavigate();

  function signOut() {
    if (logout.isPending) return;
    logout.mutate(undefined, {
      onSuccess: () => {
        setOpen(false);
        void navigate('/');
      },
    });
  }

  return (
    <div ref={rootRef} className="relative" onBlur={closeWhenFocusLeaves}>
      <button
        ref={buttonRef}
        type="button"
        aria-expanded={open}
        aria-controls={panelId}
        aria-label={t('account.menu')}
        onClick={() => setOpen((value) => !value)}
        className="focus-ring flex min-h-touch min-w-touch items-center justify-center gap-1.5 rounded-full bg-white sm:px-1.5 text-sm font-semibold text-ink hover:bg-brand-soft"
      >
        <span aria-hidden className="grid size-8 place-items-center rounded-full bg-brand text-sm font-bold text-white uppercase">
          {user.email.charAt(0)}
        </span>
        <span className="hidden whitespace-nowrap md:inline min-[72rem]:hidden">{t('account.menu')}</span>
        <ChevronDown aria-hidden className={`hidden size-4 text-muted motion-safe:transition-transform sm:block ${open ? 'rotate-180' : ''}`} />
      </button>

      <div
        id={panelId}
        hidden={!open}
        inert={!open}
        className="nav-panel absolute right-0 z-40 mt-2 max-h-[75dvh] overflow-y-auto w-72 max-w-[calc(100vw-2rem)] rounded-xl border border-line bg-white p-2 shadow-lg"
      >
        <div className="space-y-1.5 px-3 py-2">
          <p className="text-xs text-muted">{t('account.signedInAs')}</p>
          <p className="truncate font-semibold text-ink">{user.email}</p>
          <Badge>{t(`account.role.${user.role}`)}</Badge>
        </div>
        <div className="my-1 h-px bg-line" />
        {roleLinks.map((link) => (
          <Link
            key={link.to}
            to={link.to}
            onClick={() => setOpen(false)}
            className="focus-ring flex min-h-11 w-full items-center justify-between gap-2 rounded-lg px-3 text-sm font-semibold text-ink hover:bg-page"
          >
            {link.label}
            <ChevronRight aria-hidden className="size-4 text-muted" />
          </Link>
        ))}
        {roleLinks.length > 0 && <div className="my-1 h-px bg-line" />}
        <div className="md:hidden">
          {sections.map(({ to, label, section }) => (
            <Link key={to} to={to} aria-current={active && active === section ? 'location' : undefined}
              onClick={() => setOpen(false)}
              className="focus-ring nav-link w-full px-3 text-sm">
              {label}
            </Link>
          ))}
          <div className="my-1 h-px bg-line" />
        </div>
        {logout.isError && (
          <p role="alert" className="px-3 py-2 text-sm text-danger">
            {t('account.signOutFailed')}
          </p>
        )}
        <button
          type="button"
          onClick={signOut}
          aria-disabled={logout.isPending || undefined}
          className="focus-ring flex min-h-11 w-full items-center gap-2 rounded-lg px-3 text-sm font-semibold text-ink hover:bg-page"
        >
          <LogOut aria-hidden className="size-4 text-muted" />
          {logout.isPending ? t('account.signingOut') : t('account.signOut')}
        </button>
      </div>
    </div>
  );
}
