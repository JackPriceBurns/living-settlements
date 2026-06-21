# Changelog

All notable changes to Living Settlements are documented in this file.

## [0.1.5] - 2026-06-21

### Added
- Brazilian Portuguese (pt-BR) localization. Thanks to Lucas Pedro Bernardo Silva Palharini (@pipas2309) — the project's first contributor!

## [0.1.4] - 2026-05-07

### Fixed
- The courtship lock previously assumed every `humanInteractRequest` we submitted was accepted, but vanilla rejects it whenever the target is already in another interaction (a player chatting with them, a vanilla settler-to-settler interaction in progress, or a stale lock from a prior session). When that rejection was silent, cancelling the courtship would later clobber whatever lock the target *did* hold — releasing someone else's interaction. `lockSettlerInteraction` now reports whether the request was actually accepted, and we only flag the courtship's locked-state when we genuinely took ownership.

## [0.1.3] - 2026-05-07

### Fixed
- Settler AI could become permanently stuck (frozen, unable to move or fight) after a courtship was cancelled because one of the participants went to sleep mid-courtship. The vanilla "being interacted with" lock was placed on the sleeping settler's AI blackboard but never released, so on waking up — typically when a raid alarm forced everyone awake at once — affected settlers stayed locked in `HumanInteractWithSettlerAINode` and could only be recovered by reloading the world. Larger settlements (more frequent courtships, more sleep cycles) made this much more likely to surface.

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
