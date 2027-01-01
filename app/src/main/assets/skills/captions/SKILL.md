---
name: captions
description: Word-by-word kinetic captions synchronized to TinyASR JSON word timestamps
category: typography
---

# Kinetic Captions (@captions)

Use this skill to turn TinyASR transcription output into punchy, word-synchronized Reels/Shorts subtitles.

## Expected TinyASR Input Format
```json
{
  "language": "ru",
  "duration_sec": 45.0,
  "text": "Full punctuated transcript...",
  "words": [
    { "word": "Make", "start": 0.42, "end": 0.78, "confidence": 0.96 },
    { "word": "it", "start": 0.80, "end": 0.98, "confidence": 0.94 },
    { "word": "snap", "start": 1.00, "end": 1.48, "confidence": 0.98 }
  ]
}
```

## Layout & Sync Rules
1. Group words into short visual phrases (2–4 words per card, max 20 characters per line).
2. Position captions in the lower safe zone (`bottom: 300px` on `1080×1920`).
3. Highlight the active word where `word.start <= t < word.end` with:
   - Electric blue `#2B7FFF` pill background or `#22D3EE` cyan accent text
   - Slight pop scale `1.08` with spring settle
4. Never animate opacity with `setTimeout` — compute active word purely from `seek(t)`.
5. Use crisp dark glass backing (`rgba(7, 11, 20, 0.72)`) or strong text outline for legibility over bright footage.
