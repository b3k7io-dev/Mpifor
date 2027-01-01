---
name: style
description: Loader and schema specification for user-cloned video style skills stored in skills/user/
category: style
---

# Cloned Video Style Loader (@style)

Use this skill to apply any reusable style saved via `save_style_skill(name, spec)` under `skills/user/<slug>/SKILL.md`.

## Style Specification Schema
Each cloned style defines:
- **Palette**: 5 hex colors (ground, primary, highlight, accent, text)
- **Typography**: font family, weight, case, tracking
- **Caption Style**: spring pop / kinetic word / clean lower-third / neon pill
- **Pacing**: average cut duration in seconds (e.g. `1.8s` fast, `3.2s` measured)
- **Camera Motion**: smooth zoom / whip pan / punch-in / HUD drift
- **Audio Target**: e.g. `-14 LUFS`, crisp whoosh/pop hits

When the user enables `@style` or clicks **Apply** in **Templates / My Styles**, inject the style's tokens into the active HyperFrames CSS variables (`--mp-bg`, `--mp-primary`, `--mp-highlight`, `--mp-accent`, `--mp-text`) and adjust scene durations accordingly.
