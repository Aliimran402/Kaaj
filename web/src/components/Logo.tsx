import { BriefcaseBusiness } from 'lucide-react';
import { useTranslation } from 'react-i18next';
import { Link } from 'react-router';

export function Logo() {
  const { t } = useTranslation();
  return (
    <Link to="/" aria-label={t('nav.home')} className="focus-ring flex min-h-touch shrink-0 items-center gap-2 rounded-lg">
      <span className="grid size-8 sm:size-9 place-items-center rounded-lg bg-brand text-white">
        <BriefcaseBusiness aria-hidden className="size-5" />
      </span>
      <span className="text-[1.4rem] font-bold tracking-tight text-ink sm:text-2xl">Kaaj</span>
    </Link>
  );
}
