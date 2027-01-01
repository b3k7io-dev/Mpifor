---
name: stickman
description: Articulated SVG stickman character rig with joint transform-origin and 9 built-in poses
category: animation
---

# SVG Stickman Animator (@stickman)

Use this skill to animate expressive neon or clean-line SVG stickman characters inside HyperFrames compositions.

## Joint Rig Structure
Every stickman MUST use nested `<g>` groups with explicit `transform-origin` at each anatomical joint:
- `#sm-root` (center of mass at pelvis `(0, 0)`)
  - `#sm-torso` (origin `0px 0px` — leans forward/back)
    - `#sm-head` (origin `0px -56px` — head circle `cx="0" cy="-76" r="18"`)
    - `#sm-arm-l` (origin `0px -48px`) -> `#sm-forearm-l` (origin `-24px -26px`)
    - `#sm-arm-r` (origin `0px -48px`) -> `#sm-forearm-r` (origin `24px -26px`)
  - `#sm-leg-l` (origin `0px 0px`) -> `#sm-shin-l` (origin `-18px 34px`)
  - `#sm-leg-r` (origin `0px 0px`) -> `#sm-shin-r` (origin `18px 34px`)

Use `stroke="#3B82F6"` (or `#22D3EE` cyan highlight), `stroke-width="8"`, `stroke-linecap="round"`, `stroke-linejoin="round"`, and a subtle blue glow `<filter>`.

## Built-in Pose Library (angles in degrees)
| Pose | torso | head | armL / foreL | armR / foreR | legL / shinL | legR / shinR | rootY |
|------|-------|------|--------------|--------------|--------------|--------------|-------|
| `idle` | 0 | 0 | 18 / -10 | -18 / 10 | 8 / -4 | -8 / 4 | 0 |
| `talk` | -4 | 6 | 38 / -52 | -28 / 42 | 8 / -4 | -8 / 4 | -2 |
| `walk` | 8 | -4 | 32 / -20 | -30 / 18 | -24 / 18 | 26 / -12 | -6 |
| `run` | 18 | -8 | 58 / -48 | -56 / 44 | -44 / 42 | 46 / -30 | -14 |
| `point` | 6 | 4 | 15 / -10 | -92 / 6 | 10 / -6 | -14 / 8 | 0 |
| `jump` | -8 | -10 | -125 / -18 | 125 / 18 | 42 / -65 | -38 / 60 | -54 |
| `shrug` | 0 | 8 | 62 / -88 | -62 / 88 | 10 / -4 | -10 / 4 | 0 |
| `facepalm` | 12 | 22 | 12 / -10 | -118 / -110 | 8 / -4 | -8 / 4 | 4 |
| `panic` | -12 | -10 | -145 / -35 | 145 / 35 | 28 / -32 | -28 / 32 | -10 |

Interpolate poses deterministically inside `window.__timelines[id].seek(t)` using smooth easing (cubic ease-out or damped spring overshoot). Add a dashed ground arc beneath the feet during `jump`!
