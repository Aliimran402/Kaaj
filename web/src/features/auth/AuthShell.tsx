import { ArrowRight, HandCoins, MessageCircle, ShieldCheck } from 'lucide-react';
import type { ReactNode } from 'react';
import { useTranslation } from 'react-i18next';
import employerSmall from '../../assets/kaaj-auth-employer-480.webp';
import employer from '../../assets/kaaj-auth-employer-960.webp';
import loginSmall from '../../assets/kaaj-auth-login-480.webp';
import login from '../../assets/kaaj-auth-login-960.webp';
import seekerSmall from '../../assets/kaaj-auth-seeker-480.webp';
import seeker from '../../assets/kaaj-auth-seeker-960.webp';
import signupSmall from '../../assets/kaaj-auth-signup-480.webp';
import signup from '../../assets/kaaj-auth-signup-960.webp';
import { Button } from '../../components/ui';
import type { SignUpRole } from './api';
import './auth.css';

type AuthShellProps = {
  title: string;
  subtitle: ReactNode;
  children: ReactNode;
  registration?: { role?: SignUpRole };
};

export function AuthShell({ title, subtitle, children, registration }: AuthShellProps) {
  const scenes = registration ? signupScenes : loginScenes;
  return (
    <div className="sm:px-6 sm:py-8">
      <div className="auth-shell mx-auto grid grid-cols-1 overflow-hidden bg-white sm:max-w-xl sm:rounded-[1.25rem] sm:border sm:border-line sm:shadow-search min-[58rem]:max-w-5xl min-[58rem]:grid-cols-[1.1fr_1fr]">
        <div className="auth-form self-center px-4 pt-6 pb-4 min-[390px]:px-5 sm:px-10 sm:pt-9 sm:pb-6 lg:px-12">
          <div className="auth-heading mb-5">
            <h1 className="font-display text-[1.625rem] leading-tight font-extrabold tracking-tight sm:text-[2rem]">{title}</h1>
            <div className="mt-1.5 text-sm text-muted sm:text-base">{subtitle}</div>
          </div>
          {children}
        </div>
        <WhyKaaj>
          <div className="auth-art isolate grid overflow-hidden bg-inherit" aria-hidden="true">
            {scenes.map(({ role, small, large }) => (
              <img
                key={small}
                className="auth-scene col-start-1 row-start-1 w-full bg-inherit"
                data-active={role === registration?.role}
                src={small}
                srcSet={`${small} 480w, ${large} 960w`}
                sizes="(min-width: 58rem) 488px, (min-width: 36rem) 576px, 100vw"
                width="480"
                height="320"
                fetchPriority={role === registration?.role ? 'auto' : 'low'}
                draggable={false}
                alt=""
              />
            ))}
          </div>
        </WhyKaaj>
      </div>
    </div>
  );
}

const loginScenes = [{ role: undefined, small: loginSmall, large: login }] as const;
const signupScenes = [
  { role: undefined, small: signupSmall, large: signup },
  { role: 'SEEKER', small: seekerSmall, large: seeker },
  { role: 'EMPLOYER', small: employerSmall, large: employer },
] as const;

export function AuthSubmit({ loading, children }: { loading: boolean; children: ReactNode }) {
  return (
    <Button type="submit" size="lg" className="group w-full" loading={loading}>
      {children}
      {!loading && (
        <ArrowRight
          aria-hidden
          className="size-5 motion-safe:transition-transform motion-safe:group-hover:translate-x-1 motion-safe:group-focus-visible:translate-x-1"
        />
      )}
    </Button>
  );
}

function WhyKaaj({ children }: { children: ReactNode }) {
  const { t } = useTranslation();
  const points = [
    { icon: HandCoins, title: t('auth.why.wages.title'), text: t('auth.why.wages.text') },
    { icon: ShieldCheck, title: t('auth.why.safe.title'), text: t('auth.why.safe.text') },
    { icon: MessageCircle, title: t('auth.why.private.title'), text: t('auth.why.private.text') },
  ];
  return (
    <aside aria-labelledby="why-kaaj" className="flex flex-col justify-between bg-[#eaf2ff]">
      <div className="px-4 pt-6 pb-4 min-[390px]:px-5 sm:px-8 sm:pt-9 lg:px-10">
        <h2 id="why-kaaj" className="font-display text-2xl font-extrabold tracking-tight">
          {t('auth.why.title')}
        </h2>
        <ul className="mt-5 space-y-4">
          {points.map(({ icon: Icon, title, text }) => (
            <li key={title} className="flex gap-3.5">
              <span className="mt-0.5 grid size-10 shrink-0 place-items-center rounded-full bg-white text-brand">
                <Icon aria-hidden className="size-5" />
              </span>
              <span>
                <span className="block font-bold">{title}</span>
                <span className="mt-0.5 block text-sm text-[#3b5272]">{text}</span>
              </span>
            </li>
          ))}
        </ul>
      </div>
      {children}
    </aside>
  );
}
