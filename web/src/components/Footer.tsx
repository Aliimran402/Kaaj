import { ArrowUp, ChevronDown, Globe, Minus, Plus, ShieldCheck } from 'lucide-react';
import { useTranslation } from 'react-i18next';
import { Link } from 'react-router';
import { useCurrentUser } from '../features/auth/api';
import { currentLanguage, LANGUAGES, setLanguage, type Language } from '../i18n';
import { formatNumber } from '../lib/format';
import { Logo } from './Logo';
import { useHomeLinks, useRoleLinks, type NavLink } from './navLinks';
import { Container } from './ui';

const questions = ['apply', 'verified', 'report'] as const;
const thisYear = new Date().getFullYear();

function FooterLinks({ title, links }: { title: string; links: NavLink[] }) {
  return (
    <nav aria-label={title}>
      <h2 className="mb-2 font-bold text-white">{title}</h2>
      {links.map(({ to, label }) => (
        <Link key={to} to={to}
          className="focus-ring flex min-h-touch w-fit items-center rounded py-1 text-sm font-medium text-blue-100 underline-offset-4 hover:text-white hover:underline">
          {label}
        </Link>
      ))}
    </nav>
  );
}

function QuickAnswers() {
  const { t } = useTranslation();
  return (
    <section className="col-span-2 sm:col-span-1" aria-labelledby="footer-help">
      <h2 id="footer-help" tabIndex={-1} className="mb-2 font-bold text-white">{t('footer.help')}</h2>
      {questions.map((topic) => (
        <details key={topic} name="kaaj-help" className="group border-b border-white/20">
          <summary className="focus-ring flex min-h-touch cursor-pointer list-none items-center justify-between gap-3 rounded py-2 text-sm font-medium text-blue-100 hover:text-white [&::-webkit-details-marker]:hidden">
            {t(`footer.${topic}.question`)}
            <Plus aria-hidden className="size-4 shrink-0 group-open:hidden" />
            <Minus aria-hidden className="hidden size-4 shrink-0 group-open:block" />
          </summary>
          <p className="pb-4 pr-2 text-sm leading-relaxed text-blue-100/90">{t(`footer.${topic}.answer`)}</p>
        </details>
      ))}
    </section>
  );
}

function backToTop() {
  document.getElementById('page-top')?.focus({ preventScroll: true });
  const reduced = window.matchMedia?.('(prefers-reduced-motion: reduce)').matches;
  window.scrollTo({ top: 0, behavior: reduced ? 'instant' : 'smooth' });
}

export function Footer() {
  const { t } = useTranslation();
  const { user } = useCurrentUser();
  const homeLinks = useHomeLinks();
  const roleLinks = useRoleLinks();
  const language = currentLanguage();
  const year = formatNumber(thisYear, language, { useGrouping: false });
  const explore = [
    { to: '/jobs', label: t('footer.jobs') },
    ...homeLinks.filter(({ section }) => section === 'latest-reviews' || section === 'how-it-works'),
  ];
  const account = user ? roleLinks.filter(({ to }) => to !== '/jobs') : [
    { to: '/register?role=SEEKER', label: t('footer.worker') },
    { to: '/register?role=EMPLOYER', label: t('footer.employer') },
    { to: '/login', label: t('footer.login') },
  ];
  if (user?.role === 'EMPLOYER') {
    account.push({ to: '/employer/jobs/new', label: t('employerJobs.list.post') });
  }

  return (
    <footer className="bg-ink text-white">
      <Container className="grid grid-cols-2 gap-x-5 gap-y-6 pt-7 sm:grid-cols-[1fr_1fr_1.7fr] sm:gap-x-8 sm:pt-10 lg:grid-cols-[1.35fr_0.85fr_1fr_1.55fr] lg:pt-12">
        <div className="col-span-full flex flex-col items-start sm:max-lg:flex-row sm:max-lg:items-center sm:max-lg:gap-6 lg:col-span-1">
          <Logo inverse />
          <p className="mt-3 text-sm text-blue-100 sm:max-lg:mt-0 lg:max-w-52 lg:text-base">{t('app.tagline')}</p>
          <p className="mt-3 flex items-center gap-2 text-sm font-semibold text-emerald-200 sm:max-lg:mt-0 sm:max-lg:ml-auto">
            <ShieldCheck aria-hidden className="size-5 shrink-0" />
            {t('footer.freeForWorkers')}
          </p>
        </div>
        <FooterLinks title={t('footer.explore')} links={explore} />
        <FooterLinks title={t(user ? 'footer.account' : 'footer.start')} links={account} />
        <QuickAnswers />
      </Container>
      <div aria-hidden className="footer-skyline" />
      <div className="border-t border-white/15 bg-[#0c1e35]">
        <Container className="flex flex-wrap items-center justify-between gap-x-4 gap-y-2 py-3 sm:py-4">
          <p className="text-xs text-blue-100 max-sm:order-last max-sm:basis-full sm:text-sm">
            {t('footer.copyright', { year })}
          </p>
          <div className="flex w-full items-center justify-between gap-5 sm:w-auto sm:gap-8">
            <label className="relative flex items-center">
              <Globe aria-hidden className="pointer-events-none absolute left-3 size-4" />
              <select
                className="focus-ring min-h-touch cursor-pointer appearance-none rounded-control border border-white/30 bg-transparent pr-9 pl-9 text-sm font-semibold hover:border-white/70"
                aria-label={t('language.label')}
                value={language}
                onChange={(event) => setLanguage(event.target.value as Language)}
              >
                {LANGUAGES.map((value) => (
                  <option key={value} lang={value} value={value} className="bg-white text-ink">{t(`language.${value}`)}</option>
                ))}
              </select>
              <ChevronDown aria-hidden className="pointer-events-none absolute right-3 size-4" />
            </label>
            <button className="focus-ring group flex min-h-touch items-center gap-3 rounded-full text-sm font-semibold" type="button" onClick={backToTop}>
              {t('footer.top')}
              <span className="grid size-11 place-items-center rounded-full bg-white/10 group-hover:bg-white group-hover:text-ink motion-safe:transition-colors">
                <ArrowUp aria-hidden className="size-5" />
              </span>
            </button>
          </div>
        </Container>
      </div>
    </footer>
  );
}
