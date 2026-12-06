import { describe, expect, it } from 'vitest';
import { distanceKm, roundKm } from './geo';

describe('distanceKm', () => {
  it('measures along the Earth: one degree of longitude at the equator is about 111 km', () => {
    expect(distanceKm({ lat: 0, lng: 0 }, { lat: 0, lng: 1 })).toBeCloseTo(111.19, 1);
    expect(distanceKm({ lat: 23.8069, lng: 90.3687 }, { lat: 23.8069, lng: 90.3687 })).toBe(0);
  });

  it('gives the distance across Dhaka, the same both ways', () => {
    const mirpur10 = { lat: 23.8069, lng: 90.3687 };
    const tongi = { lat: 23.8916, lng: 90.4023 };

    expect(roundKm(distanceKm(mirpur10, tongi))).toBe(10);
    expect(distanceKm(tongi, mirpur10)).toBeCloseTo(distanceKm(mirpur10, tongi), 9);
  });

  it('rounds to 100 m like search does', () => {
    expect(roundKm(3.249)).toBe(3.2);
    expect(roundKm(3.25)).toBe(3.3);
    expect(roundKm(0.04)).toBe(0);
  });
});
