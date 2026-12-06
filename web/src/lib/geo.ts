/** A point on the map, in degrees (the same shape as MapPicker's Point). */
export type LatLng = { lat: number; lng: number };

/** The Earth's mean radius, in km. */
const EARTH_RADIUS_KM = 6371.0088;

/**
 * The distance between two points along the Earth's surface, in km (the haversine formula, on a sphere). Within
 * Bangladesh it is within about 0.5% of PostGIS's distances on the WGS 84 spheroid, which search uses.
 */
export function distanceKm(a: LatLng, b: LatLng): number {
  const radians = (degrees: number) => (degrees * Math.PI) / 180;
  const dLat = radians(b.lat - a.lat);
  const dLng = radians(b.lng - a.lng);
  const h = Math.sin(dLat / 2) ** 2 + Math.cos(radians(a.lat)) * Math.cos(radians(b.lat)) * Math.sin(dLng / 2) ** 2;
  return 2 * EARTH_RADIUS_KM * Math.asin(Math.min(1, Math.sqrt(h)));
}

/** Rounded to 100 m, like the distances search sends. */
export function roundKm(km: number): number {
  return Math.round(km * 10) / 10;
}
