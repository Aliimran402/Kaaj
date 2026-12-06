import { fireEvent, screen, within } from '@testing-library/react';
import { describe, expect, it, vi } from 'vitest';
import { mockApi, renderApp } from '../../test/utils';
import { FilterSheet } from './FilterSheet';
import { NO_FILTERS, type JobFilters } from './filters';
import { MIRPUR_10, TAXONOMY } from './testData';
import type { HomeArea } from './types';

// The map is Leaflet, which jsdom can't draw: a button stands in for tapping Mirpur 10 on it.
vi.mock('../../components/MapPicker', () => ({
  MapPicker: ({ value, onChange }: { value: unknown; onChange?: (point: { lat: number; lng: number }) => void }) => (
    <button type="button" onClick={() => onChange?.({ lat: 23.8069, lng: 90.3687 })}>
      {value ? 'Place chosen' : 'Tap Mirpur 10 on the map'}
    </button>
  ),
}));

const home: HomeArea = { area: 'Mirpur 10', ...MIRPUR_10 };

function renderSheet({
  filters = NO_FILTERS,
  homeArea = null,
  isSeeker = false,
}: { filters?: JobFilters; homeArea?: HomeArea | null; isSeeker?: boolean } = {}) {
  mockApi(TAXONOMY);
  const onApply = vi.fn();
  const onClose = vi.fn();
  const view = renderApp('/', {
    routes: [
      {
        path: '/',
        element: (
          <FilterSheet filters={filters} home={homeArea} isSeeker={isSeeker} onApply={onApply} onClose={onClose} />
        ),
      },
    ],
  });
  return { ...view, onApply, onClose };
}

const showResults = () => screen.getByRole('button', { name: 'Show results' });

describe('FilterSheet', () => {
  it('lets a guest choose every filter: category, a place and distance, lowest pay per day, job type and shift', async () => {
    const { user, onApply } = renderSheet();

    expect(screen.getByRole('dialog', { name: 'Filters' })).toHaveFocus();
    await screen.findByRole('option', { name: 'Pickup / truck driver' });
    await user.selectOptions(screen.getByLabelText('Category'), 'pickup-driver');

    const slider = screen.getByLabelText('How far');
    expect(slider).toBeDisabled();
    expect(screen.getByText('Choose a place on the map first to set a distance.')).toBeInTheDocument();
    await user.click(await screen.findByRole('button', { name: 'Tap Mirpur 10 on the map' }));
    expect(slider).toBeEnabled();
    fireEvent.change(slider, { target: { value: '4' } });
    expect(slider).toHaveAttribute('aria-valuetext', 'Within 10 km');

    await user.type(screen.getByLabelText('Taka'), '৭০০'); // Bangla digits from a Bangla keyboard
    await user.selectOptions(screen.getByLabelText('Paid'), 'DAILY');
    await user.click(within(screen.getByRole('group', { name: 'Job type' })).getByRole('radio', { name: 'Full-time' }));
    await user.click(within(screen.getByRole('group', { name: 'Shift' })).getByRole('radio', { name: 'Night' }));
    await user.click(showResults());

    expect(onApply).toHaveBeenCalledWith({
      ...NO_FILTERS,
      occupation: 'pickup-driver',
      point: { lat: 23.8069, lng: 90.3687 },
      radiusKm: 10,
      wageMin: 700,
      wagePeriod: 'DAILY',
      jobType: 'FULL_TIME',
      shift: 'NIGHT',
    });
  });

  it('measures from the job seeker’s home area, or from a place they choose on the map', async () => {
    const { user, onApply } = renderSheet({ homeArea: home, isSeeker: true });

    expect(screen.getByRole('radio', { name: 'My home area (Mirpur 10)' })).toBeChecked();
    const slider = screen.getByLabelText('How far');
    fireEvent.change(slider, { target: { value: '3' } });
    await user.click(showResults());
    expect(onApply).toHaveBeenLastCalledWith({ ...NO_FILTERS, radiusKm: 5 });

    await user.click(screen.getByRole('radio', { name: 'A place on the map' }));
    expect(slider).toBeDisabled();
    await user.click(showResults());
    expect(screen.getByText('Tap the map to choose the place.')).toBeInTheDocument();
    expect(onApply).toHaveBeenCalledTimes(1);

    await user.click(await screen.findByRole('button', { name: 'Tap Mirpur 10 on the map' }));
    await user.click(showResults());
    expect(onApply).toHaveBeenLastCalledWith({ ...NO_FILTERS, point: { lat: 23.8069, lng: 90.3687 }, radiusKm: 5 });
  });

  it('tells a job seeker without a home pin where to add it', async () => {
    renderSheet({ isSeeker: true });

    expect(screen.getByText(/Pin your home area on your profile/)).toBeInTheDocument();
    expect(screen.getByRole('link', { name: 'Go to your profile' })).toHaveAttribute('href', '/seeker/profile/edit');
    expect(screen.queryByRole('radio', { name: /My home area/ })).not.toBeInTheDocument();
  });

  it('refuses a pay that is not a number, and "Clear all" keeps only the search words', async () => {
    const { user, onApply } = renderSheet({
      filters: { ...NO_FILTERS, q: 'driver', occupation: 'driver', jobType: 'PART_TIME', shift: 'DAY', wageMin: 15000 },
    });

    const pay = screen.getByLabelText('Taka');
    expect(pay).toHaveValue('15000');
    expect(screen.getByRole('radio', { name: 'Part-time' })).toBeChecked();
    await user.clear(pay);
    await user.type(pay, 'a lot');
    await user.click(showResults());
    expect(screen.getByText('Write the amount in numbers, e.g. 22000.')).toBeInTheDocument();
    expect(onApply).not.toHaveBeenCalled();

    await user.click(screen.getByRole('button', { name: 'Clear all' }));
    expect(pay).toHaveValue('');
    await user.click(showResults());
    expect(onApply).toHaveBeenCalledWith({ ...NO_FILTERS, q: 'driver' });
  });

  it('closes with Escape or the close button without applying, and keeps Tab inside', async () => {
    const { user, onApply, onClose } = renderSheet();

    showResults().focus();
    await user.tab();
    expect(screen.getByRole('button', { name: 'Close' })).toHaveFocus();

    await user.keyboard('{Escape}');
    expect(onClose).toHaveBeenCalledTimes(1);
    await user.click(screen.getByRole('button', { name: 'Close' }));
    expect(onClose).toHaveBeenCalledTimes(2);
    expect(onApply).not.toHaveBeenCalled();
  });
});
