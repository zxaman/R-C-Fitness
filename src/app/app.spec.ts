import { ACTIVITY_OPTIONS, ACTIVITY_TYPES } from './core/models/activity-type';

describe('Phase 1 foundation', () => {
  it('contains only the approved activity types', () => {
    expect(ACTIVITY_TYPES).toEqual(['running', 'walking', 'cycling']);
    expect(ACTIVITY_OPTIONS.map((option) => option.type)).toEqual([...ACTIVITY_TYPES]);
  });

  it('provides a description for each activity option', () => {
    expect(ACTIVITY_OPTIONS).toHaveLength(3);
    expect(ACTIVITY_OPTIONS.every((option) => option.description.length > 0)).toBe(true);
  });
});
