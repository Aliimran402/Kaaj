import 'leaflet/dist/leaflet.css';
import L from 'leaflet';
import { LocateFixed, MapPin, X } from 'lucide-react';
import { useEffect, useId, useRef, useState } from 'react';
import { useTranslation } from 'react-i18next';
import { localDigits } from '../lib/format';
import { Button } from './ui';

export type Point = { lat: number; lng: number };

// Tongi, Gazipur: a sensible start when nothing is pinned yet.
const DEFAULT_CENTER: Point = { lat: 23.8916, lng: 90.4023 };

type MapPickerProps = {
  value: Point | null;
  onChange?: (point: Point | null) => void;
  readOnly?: boolean;
  height?: number;
};

/**
 * Pick one point on a map: Leaflet with OpenStreetMap tiles (free; the attribution must stay visible).
 * Leaflet is used directly instead of through react-leaflet, which keeps the bundle small.
 */
export function MapPicker({ value, onChange, readOnly = false, height = 260 }: MapPickerProps) {
  const { t, i18n } = useTranslation();
  const language = i18n.resolvedLanguage ?? 'bn';
  const container = useRef<HTMLDivElement>(null);
  const map = useRef<L.Map | null>(null);
  const [location, setLocation] = useState<'idle' | 'waiting' | 'failed'>('idle');
  const [tilesUnavailable, setTilesUnavailable] = useState(false);
  const tiles = useRef<L.TileLayer | null>(null);
  const positionRequest = useRef(0);
  const hintId = useId();
  const marker = useRef<L.CircleMarker | null>(null);
  const onChangeRef = useRef(onChange);
  const startRef = useRef(value);

  useEffect(() => {
    onChangeRef.current = onChange;
  });

  // Create the map once.
  useEffect(() => {
    if (!container.current) return;
    const start = startRef.current ?? DEFAULT_CENTER;
    const element = container.current;
    const reduceMotion = window.matchMedia?.('(prefers-reduced-motion: reduce)').matches;
    const instance = L.map(element, {
      scrollWheelZoom: false, zoomAnimation: !reduceMotion, fadeAnimation: !reduceMotion,
    }).setView(
      [start.lat, start.lng],
      startRef.current ? 15 : 12,
    );
    const layer = L.tileLayer('https://tile.openstreetmap.org/{z}/{x}/{y}.png', {
      maxZoom: 19,
      attribution: '&copy; <a href="https://www.openstreetmap.org/copyright">OpenStreetMap</a>',
    }).addTo(instance);
    tiles.current = layer;
    layer.on('tileerror', () => setTilesUnavailable(true));
    function pinCenter(event: KeyboardEvent) {
      if (event.key !== 'Enter' || event.target !== element) return;
      event.preventDefault();
      selectPoint(instance.getCenter());
    }
    if (!readOnly) {
      element.addEventListener('keydown', pinCenter);
      instance.on('click', (event: L.LeafletMouseEvent) => {
        selectPoint(event.latlng);
      });
    }
    map.current = instance;
    const observer = typeof ResizeObserver !== 'undefined'
      ? new ResizeObserver(() => instance.invalidateSize({ animate: false }))
      : null;
    observer?.observe(element);
    return () => {
      observer?.disconnect();
      element.removeEventListener('keydown', pinCenter);
      layer.off();
      tiles.current = null;
      instance.remove();
      map.current = null;
      marker.current = null;
    };
  }, [readOnly]);

  useEffect(() => {
    const controls = container.current?.querySelectorAll('.leaflet-control-zoom a');
    controls?.forEach((control, index) => {
      const text = t(index === 0 ? 'map.zoomIn' : 'map.zoomOut');
      control.setAttribute('title', text);
      control.setAttribute('aria-label', text);
    });
  }, [t, readOnly]);

  // Keep the pin in step with the value.
  useEffect(() => {
    const instance = map.current;
    if (!instance) return;
    if (!value) {
      marker.current?.remove();
      marker.current = null;
      return;
    }
    const latLng: L.LatLngExpression = [value.lat, value.lng];
    if (marker.current) marker.current.setLatLng(latLng);
    else {
      const brand = getComputedStyle(instance.getContainer()).getPropertyValue('--color-brand').trim();
      marker.current = L.circleMarker(latLng, {
        radius: 10,
        color: brand,
        weight: 3,
        fillColor: brand,
        fillOpacity: 0.45,
      }).addTo(instance);
    }
  }, [value]);

  function selectPoint(point: Point | null) {
    positionRequest.current++;
    setLocation('idle');
    onChangeRef.current?.(point ? { lat: round(point.lat), lng: round(point.lng) } : null);
  }

  function pinMyLocation() {
    const instance = map.current;
    if (!instance) return;
    const request = ++positionRequest.current;
    setLocation('waiting');
    navigator.geolocation.getCurrentPosition(
      ({ coords }) => {
        if (map.current !== instance || positionRequest.current !== request) return;
        const point = { lat: coords.latitude, lng: coords.longitude };
        selectPoint(point);
        instance.setView([point.lat, point.lng], 15, { animate: false });
      },
      () => {
        if (map.current === instance && positionRequest.current === request) setLocation('failed');
      },
      { timeout: 10000, maximumAge: 60000 },
    );
  }

  return (
    <div className="space-y-2">
      <div
        ref={container}
        role="region"
        aria-label={t('map.label')}
        aria-describedby={readOnly ? undefined : hintId}
        style={{ height }}
        className="focus-ring z-0 overflow-hidden rounded-xl border border-field"
      />
      {tilesUnavailable && (
        <div role="status" className="text-sm text-warning">
          {t('map.unavailable')}
          <Button variant="ghost" onClick={() => { setTilesUnavailable(false); tiles.current?.redraw(); }}>
            {t('common.tryAgain')}
          </Button>
        </div>
      )}
      {!readOnly && (
        <div className="flex flex-wrap items-center gap-x-2 gap-y-1 text-sm text-muted">
          <span id={hintId} className="sr-only">{t('map.keyboard')}</span>
          <span role="status" className="flex basis-full items-center gap-1.5">
            <MapPin aria-hidden className="size-4 shrink-0 text-brand" />
            {value
              ? t('map.pinned', { lat: localDigits(String(value.lat), language), longitude: localDigits(String(value.lng), language) })
              : t('map.hint')}
          </span>
          {'geolocation' in navigator && (
            <Button variant="secondary" loading={location === 'waiting'} className="px-2" onClick={pinMyLocation}>
              <LocateFixed aria-hidden className="size-4" />
              {location === 'waiting' ? t('map.locating') : t('map.myLocation')}
            </Button>
          )}
          {value && (
            <Button variant="ghost" className="px-2" onClick={() => selectPoint(null)}>
              <X aria-hidden className="size-4" />
              {t('map.clear')}
            </Button>
          )}
          {location === 'failed' && <p role="alert" className="basis-full text-danger">{t('map.failed')}</p>}
        </div>
      )}
    </div>
  );
}

/** About 10 m: plenty for a business or a job site. */
function round(n: number): number {
  return Math.round(n * 10_000) / 10_000;
}
