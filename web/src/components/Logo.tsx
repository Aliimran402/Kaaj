import { BriefcaseBusiness } from 'lucide-react';
import type { Ref } from 'react';
import { useTranslation } from 'react-i18next';
import { Link } from 'react-router';

export function Logo({ inverse = false, ref }: { inverse?: boolean; ref?: Ref<HTMLAnchorElement> }) {
  const { t } = useTranslation();
  return (
    <Link ref={ref} to="/" aria-label={t('nav.home')} className="focus-ring flex min-h-touch shrink-0 items-center gap-2 rounded-lg max-[22rem]:gap-1">
      <span className={`grid size-8 place-items-center rounded-control sm:size-10 ${inverse ? 'bg-white text-brand' : 'bg-brand text-white'}`}>
        <BriefcaseBusiness aria-hidden className="size-5 sm:size-6" />
      </span>
      <span lang="en" className={`font-display text-2xl leading-none font-extrabold tracking-[-0.035em] max-[22rem]:text-xl sm:text-[1.75rem] ${inverse ? 'text-white' : 'text-ink'}`}>Kaaj</span>
    </Link>
  );
}
