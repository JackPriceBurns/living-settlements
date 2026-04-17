# Changelog

All notable changes to Living Settlements are documented in this file.

## [0.1.2] - 2026-04-18

### Fixed
- Partnerships were being silently deleted whenever a partner went to sleep (or was otherwise temporarily off the active list), which let other settlers start courting a "partnered" villager. Partnerships are now only removed when a partner truly leaves the settlement.

## [0.1.1] - 2026-04-15

### Changed
- Updated for Necesse 1.2.0 compatibility
- Renamed the villager dialogue option to "How do you get along with the others?" to match vanilla phrasing

## [0.1.0] - 2026-02-07

### Added
- Initial release
- Personality traits: Shy, Loud, Romantic, Grumpy, Kind, Stoic, Perfectionist, Lazy, Cheerful
- Asymmetric friendship scores between settlers (-100 to +100)
- Proximity-based relationship changes with personality compatibility
- Neighbor happiness effects based on bed proximity
- Romance and partnership system with multi-phase courtship
- Timed mood effects for new partnerships, breakups, and loneliness
- Thought bubbles when settlers interact
- In-game commands: `/livingsettlements reset`, `dump`, `court`
