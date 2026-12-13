export const MAP_PROVIDERS = ['osm', 'maptiler'] as const;

export type MapProvider = (typeof MAP_PROVIDERS)[number];
