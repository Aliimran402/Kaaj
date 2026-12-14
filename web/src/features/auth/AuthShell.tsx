import { HandCoins, MessageCircle, ShieldCheck } from 'lucide-react';
import type { ReactNode } from 'react';
import { useTranslation } from 'react-i18next';
import { Card, Container } from '../../components/ui';

/** Banner with the page title, the form card, and (on wide screens, beside it) why Kaaj is safe. */
export function AuthShell({ title, subtitle, children }: { title: string; subtitle: ReactNode; children: ReactNode }) {
  return (
    <Container className="py-5 sm:py-10 lg:py-14">
      <div className="mx-auto grid max-w-xl grid-cols-1 items-start gap-6 lg:max-w-5xl lg:grid-cols-[minmax(0,36rem)_1fr] lg:gap-16">
        <Card className="sm:p-8">
          <h1 className="page-title">{title}</h1>
          <div className="mt-1 mb-6 text-sm text-muted">{subtitle}</div>
          {children}
        </Card>
        <WhyKaaj />
      </div>
    </Container>
  );
}

function WhyKaaj() {
  const { t } = useTranslation();
  const points = [
    { icon: HandCoins, title: t('auth.why.wages.title'), text: t('auth.why.wages.text') },
    { icon: ShieldCheck, title: t('auth.why.safe.title'), text: t('auth.why.safe.text') },
    { icon: MessageCircle, title: t('auth.why.private.title'), text: t('auth.why.private.text') },
  ];
  return (
    <aside aria-labelledby="why-kaaj" className="px-2 py-4 lg:pt-10">
      <h2 id="why-kaaj" className="section-title">
        {t('auth.why.title')}
      </h2>
      <ul className="mt-5 space-y-5">
        {points.map(({ icon: Icon, title, text }) => (
          <li key={title} className="flex gap-3">
            <span className="mt-0.5 shrink-0 text-brand">
              <Icon aria-hidden className="size-5" />
            </span>
            <span>
              <span className="block font-semibold text-ink">{title}</span>
              <span className="mt-1 block text-sm text-muted">{text}</span>
            </span>
          </li>
        ))}
      </ul>
    </aside>
  );
}
