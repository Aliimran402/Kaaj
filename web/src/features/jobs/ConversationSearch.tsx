import { MapPin, X } from 'lucide-react';
import { useState } from 'react';
import { useTranslation } from 'react-i18next';
import { Button, ErrorAlert, TextAreaField, TextField } from '../../components/ui';
import { WAGE_PERIODS } from '../seeker-profile/types';
import { useInterpretSearch, useSearchSettings } from './api';
import { editSearch, type PendingSearch } from './conversation';
import { FilterSheet } from './FilterSheet';
import { countFilters, NO_FILTERS, type JobFilters } from './filters';
import { useSearchText } from './searchText';
import type { HomeArea } from './types';

type Props = {
  filters: JobFilters;
  home: HomeArea | null;
  isSeeker: boolean;
  onApply: (filters: JobFilters) => void;
};

/** Mounted per confirmed search so browser navigation or manual edits also discard unfinished turns. */
export function ConversationSearch({ filters, home, isSeeker, onApply }: Props) {
  const { t } = useTranslation();
  const searchText = useSearchText();
  const settings = useSearchSettings(isSeeker);
  const interpret = useInterpretSearch();
  const [text, setText] = useState('');
  const [area, setArea] = useState('');
  const [useAi, setUseAi] = useState(false);
  const [pending, setPending] = useState<PendingSearch | null>(null);
  const [map, setMap] = useState(false);
  const [unknown, setUnknown] = useState(false);
  const refining = Boolean(filters.q || countFilters(filters));

  function finish(next: JobFilters) {
    setText('');
    setPending(null);
    setMap(false);
    setUseAi(false);
    onApply(next);
  }

  function resolve(draft: PendingSearch) {
    const { next, askArea, askPeriod } = draft;
    if (askArea || askPeriod || draft.shiftOptions.length || draft.jobTypeOptions.length
      || (next.radiusKm != null && !next.point && (!home || next.area))) {
      setPending(draft);
    } else {
      finish(!next.point && !home && next.sort === 'NEAREST' ? { ...next, sort: 'NEWEST' } : next);
    }
  }

  function send() {
    if (!text.trim() || interpret.isPending) return;
    setUnknown(false);
    interpret.mutate({ text: text.trim(), useAi: isSeeker && useAi }, {
      onSuccess: (edit) => {
        const draft = editSearch(filters, edit);
        if (draft) resolve(draft);
        else setUnknown(true);
      },
    });
  }

  if (pending) {
    const { next } = pending;
    return (
      <div className="mt-4 max-w-2xl space-y-2" aria-live="polite">
        {pending.askArea ? (
          <form className="space-y-2" onSubmit={(event) => {
            event.preventDefault();
            if (area.trim()) resolve({ ...pending, askArea: false, next: { ...next, area: area.trim(), point: null } });
          }}>
            <TextField label={t('conversation.whichArea')} maxLength={120} value={area} onChange={(e) => setArea(e.target.value)} />
            <div className="flex flex-wrap gap-2">
              <Button type="submit" disabled={!area.trim()}>{t('conversation.useArea')}</Button>
              <Button variant="secondary" onClick={() => resolve({ ...pending, askArea: false, next: { ...next, area: '' } })}>
                {t('conversation.anywhere')}
              </Button>
            </div>
          </form>
        ) : pending.shiftOptions.length > 0 ? (
          <>
            <p className="font-semibold">{t('conversation.whichShift')}</p>
            <div className="flex flex-wrap gap-2">
              {pending.shiftOptions.map((shift) => (
                <Button key={shift} variant="secondary" onClick={() => resolve({ ...pending, shiftOptions: [], next: { ...next, shift } })}>
                  {t(`seekerProfile.shiftNames.${shift}`)}
                </Button>
              ))}
            </div>
          </>
        ) : pending.jobTypeOptions.length > 0 ? (
          <>
            <p className="font-semibold">{t('conversation.whichJobType')}</p>
            <div className="flex flex-wrap gap-2">
              {pending.jobTypeOptions.map((jobType) => (
                <Button key={jobType} variant="secondary" onClick={() => resolve({ ...pending, jobTypeOptions: [], next: { ...next, jobType } })}>
                  {t(`seekerProfile.jobTypes.${jobType}`)}
                </Button>
              ))}
            </div>
          </>
        ) : pending.askPeriod ? (
          <>
            <p className="font-semibold">{t('conversation.period', { pay: searchText.number(next.wageMin!) })}</p>
            <div className="flex flex-wrap gap-2">
              {WAGE_PERIODS.map((wagePeriod) => (
                <Button key={wagePeriod} variant="secondary" onClick={() => resolve({ ...pending, askPeriod: false, next: { ...next, wagePeriod } })}>
                  {t(`seekerProfile.wage.periods.${wagePeriod}`)}
                </Button>
              ))}
            </div>
          </>
        ) : (
          <>
            <p className="font-semibold [overflow-wrap:anywhere]">
              {t(next.area ? 'conversation.fromArea' : 'conversation.from', { area: next.area, km: searchText.number(next.radiusKm!) })}
            </p>
            <Button aria-haspopup="dialog" onClick={() => setMap(true)}>
              <MapPin aria-hidden className="size-4" />{t('conversation.pin')}
            </Button>
            {map && <FilterSheet startOnMap filters={next} home={home} isSeeker={isSeeker} onClose={() => setMap(false)} onApply={finish} />}
          </>
        )}
        <Button variant="ghost" onClick={() => setPending(null)}>{t('conversation.cancel')}</Button>
      </div>
    );
  }

  return (
    <form className="mt-4 max-w-2xl space-y-2" onSubmit={(e) => { e.preventDefault(); send(); }}>
      {filters.q && (
        <Button variant="secondary" className="max-w-full" onClick={() => onApply({ ...filters, q: '' })} aria-label={t('jobSearch.filters.remove', { name: filters.q })}>
          <span className="truncate">{filters.q}</span><X aria-hidden className="size-4" />
        </Button>
      )}
      <TextAreaField
        label={t(refining ? 'conversation.followUp' : 'conversation.label')}
        rows={2}
        maxLength={500}
        placeholder={t(refining ? 'conversation.changeExample' : 'conversation.example')}
        value={text}
        disabled={interpret.isPending}
        onChange={(e) => { setText(e.target.value); setUnknown(false); }}
      />
      {isSeeker && settings.data?.aiEnabled && (
        <label className="flex min-h-11 cursor-pointer items-center gap-2 text-sm">
          <input type="checkbox" className="size-5 shrink-0 accent-brand" checked={useAi} onChange={(e) => setUseAi(e.target.checked)} />
          {t('conversation.ai')}
        </label>
      )}
      {unknown && <p role="alert" className="text-sm text-ink">{t('conversation.unknown')}</p>}
      <ErrorAlert error={interpret.error} />
      <div className="flex flex-wrap gap-2">
        <Button type="submit" loading={interpret.isPending} disabled={!text.trim()}>{t('conversation.apply')}</Button>
        {refining && <Button variant="secondary" onClick={() => finish(NO_FILTERS)}>{t('conversation.reset')}</Button>}
      </div>
    </form>
  );
}
