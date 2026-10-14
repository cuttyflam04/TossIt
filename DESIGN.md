---
name: TossIt
description: Trie tes photos d'un geste. Page de téléchargement Android, rassurante et ludique.
colors:
  brand-orange: "#FF6A00"
  orange-solid: "#F25C00"
  orange-ink: "#B84A00"
  orange-ink-dark: "#FF9A52"
  peach: "#FFE4D3"
  peach-dark: "#3A2214"
  ink: "#1A1410"
  ink-dark: "#F7EEE8"
  ink-soft: "#5C524C"
  ink-soft-dark: "#C9BBB2"
  ground: "#FFFFFF"
  ground-dark: "#120D0A"
  ground-2: "#FFF6F0"
  ground-2-dark: "#1C1410"
  dialog: "#F3EDEA"
  dialog-dark: "#2B2421"
  dialog-ink: "#1F1B18"
  dialog-ink-dark: "#F1E7E1"
  dialog-action: "#8C4A1E"
  dialog-action-dark: "#FFB68A"
  line: "#EADFD8"
  line-dark: "#34271F"
  photo-frame: "#FFFFFF"
typography:
  wordmark:
    fontFamily: "Roboto, system-ui, sans-serif"
    fontSize: "1.6rem"
    fontWeight: 900
    lineHeight: 1
    letterSpacing: "-0.03em"
  display:
    fontFamily: "Roboto, system-ui, sans-serif"
    fontSize: "clamp(2.6rem, 11vw, 5rem)"
    fontWeight: 900
    lineHeight: 0.98
    letterSpacing: "-0.035em"
  headline:
    fontFamily: "Roboto, system-ui, sans-serif"
    fontSize: "clamp(2rem, 7.5vw, 3.2rem)"
    fontWeight: 900
    lineHeight: 1.02
    letterSpacing: "-0.03em"
  title:
    fontFamily: "Roboto, system-ui, sans-serif"
    fontSize: "clamp(1.4rem, 5vw, 1.75rem)"
    fontWeight: 900
    lineHeight: 1.1
    letterSpacing: "-0.02em"
  cta:
    fontFamily: "Roboto, system-ui, sans-serif"
    fontSize: "1.25rem"
    fontWeight: 900
    lineHeight: 1
    letterSpacing: "-0.01em"
  body:
    fontFamily: "Roboto, system-ui, sans-serif"
    fontSize: "1.0625rem"
    fontWeight: 400
    lineHeight: 1.55
  body-small:
    fontFamily: "Roboto, system-ui, sans-serif"
    fontSize: "0.9375rem"
    fontWeight: 400
    lineHeight: 1.45
  label:
    fontFamily: "Roboto, system-ui, sans-serif"
    fontSize: "0.875rem"
    fontWeight: 500
    lineHeight: 1
    letterSpacing: "0.02em"
  dialog-title:
    fontFamily: "Roboto, system-ui, sans-serif"
    fontSize: "1.3rem"
    fontWeight: 400
    lineHeight: 1.25
rounded:
  pill: "999px"
  dialog: "28px"
  card: "22px"
  photo-small: "18px"
  tile: "12px"
  icon: "0.6rem"
spacing:
  gutter: "1.25rem"
  container: "68rem"
  section: "4rem"
  section-lg: "4.5rem"
  step-gap: "3.2rem"
  step-indent: "4.4rem"
components:
  button-download:
    backgroundColor: "{colors.orange-solid}"
    textColor: "{colors.ground}"
    typography: "{typography.cta}"
    rounded: "{rounded.pill}"
    height: "64px"
    width: "min(100%, 26rem)"
  lang-toggle-active:
    backgroundColor: "{colors.peach}"
    textColor: "{colors.ink}"
    typography: "{typography.label}"
    rounded: "{rounded.pill}"
    height: "40px"
  lang-toggle-inactive:
    textColor: "{colors.ink-soft}"
    typography: "{typography.label}"
    rounded: "{rounded.pill}"
  dialog-replica:
    backgroundColor: "{colors.dialog}"
    textColor: "{colors.dialog-ink}"
    rounded: "{rounded.dialog}"
    padding: "1.4rem 1.4rem 1rem"
    width: "21rem"
  dialog-action:
    textColor: "{colors.dialog-action}"
    rounded: "{rounded.pill}"
    padding: "0.7rem 0.9rem"
  settings-replica:
    backgroundColor: "{colors.ground}"
    textColor: "{colors.dialog-ink}"
    rounded: "{rounded.card}"
    padding: "1rem 1.2rem"
    width: "21rem"
  step-number:
    backgroundColor: "{colors.orange-solid}"
    textColor: "{colors.ground}"
    rounded: "{rounded.pill}"
    size: "3rem"
  photo-card:
    backgroundColor: "{colors.photo-frame}"
    rounded: "{rounded.card}"
    width: "clamp(10.5rem, 44vw, 15rem)"
  privacy-band:
    backgroundColor: "{colors.brand-orange}"
    textColor: "{colors.ink}"
    padding: "3.6rem 0"
  privacy-chip:
    backgroundColor: "{colors.ink}"
    textColor: "{colors.peach}"
    rounded: "{rounded.pill}"
    padding: "0.5rem 0.9rem"
---

# Design System: TossIt

## Overview

**Creative North Star: "The Friendly Walkthrough"**

TossIt's web surface is a reassuring installation manual dressed in the app's own playful orange. It shows every intimidating Android window in advance, exactly as it will appear, and circles the one button to touch. The voice is lively and light, never "pro": heavy Black-weight Roboto headlines, a full-width orange pill to download, and a deck of tilted photo-cards that throws itself around to prove what the app does before a word is read.

The system is mobile-first and single-column, warm-neutral (white and a near-black brown ink, never pure grey), with peach containers and one orange that carries both action and path. Depth is soft and photographic: cards and replicas float on long diffuse shadows, and the rest of the page stays flat. It deliberately refuses the "hero + button + row of feature cards" template; content is a numbered thread, a gesture compass and a single full-bleed privacy statement.

The palette derives from the Android app theme (`app/src/main/java/app/tossit/ui/Theme.kt`): brand orange `#FF6A00`, peach container `#FFE4D3`. On the web, dark mode keeps orange as its accent and warms every neutral toward brown; it does not adopt the app's violet dark accent (see Colors).

**Key Characteristics:**
- One orange for action and path; peach for selection and containers.
- Roboto only, self-hosted at 400 / 500 / 900; headlines and wordmark in Black with tight tracking.
- Faithful Material 3 replicas of real Android dialogs, with the target action ringed in breathing orange.
- Photo-cards with a white frame, 22px corners and the app icon's tilt.
- Soft diffuse shadows on floating objects only; sections separated by tone and hairlines.
- Light and dark from the same token names via `prefers-color-scheme`.

## Colors

A warm, single-accent palette: one confident orange over brown-tinted whites and inks.

### Primary
- **Brand Orange** (`brand-orange`): the logo's "It", the step thread, gesture arrows, feature icons, focus outlines, the tap rings, the settings switch, and the full-bleed privacy band. Never carries white text: it is a fill and stroke color.
- **Download Orange** (`orange-solid`): the slightly deeper orange behind white text: the download pill, step numbers, the toss stamp. White on it is 3.3:1, valid only because every label on it is Black-weight at 19px or more.
- **Readable Orange** (`orange-ink`, dark `orange-ink-dark`): orange as text on the ground: links and tip icons.

### Secondary
- **Peach** (`peach`, dark `peach-dark`): selected state of the language toggle, text selection, chip text on the privacy band.

### Neutral
- **Warm Ink** (`ink`, dark `ink-dark`): all headings and body text; also the privacy chip fill.
- **Soft Ink** (`ink-soft`, dark `ink-soft-dark`): ledes, captions, facts line, footer, inactive toggle.
- **Ground** (`ground`, dark `ground-dark`): page background.
- **Warm Ground** (`ground-2`, dark `ground-2-dark`): the installation-steps zone, set off by hairlines above and below.
- **Dialog Surface / Dialog Ink** (`dialog`, `dialog-ink` and dark pairs): Material 3 surface-container tones for the Android replicas.
- **Dialog Action** (`dialog-action`, dark `dialog-action-dark`): text buttons inside the replicas, mimicking M3 primary text buttons.
- **Hairline** (`line`, dark `line-dark`): section borders, toggle outline, settings-replica border, footer rule.
- **Photo Frame** (`photo-frame`): the white border of every photo-card, in both themes.

### Named Rules
**The One Orange Rule.** Orange means "this is the way": the action, the path, the place to touch. It is not decoration; no orange backgrounds behind body copy except the single privacy band.

**The Warm Neutral Rule.** Neutrals carry a brown tint (`#1A1410`, `#FFF6F0`, `#120D0A`). No pure greys, no pure black.

## Typography

**Display Font:** Roboto 900 (with system-ui, sans-serif)
**Body Font:** Roboto 400 (with system-ui, sans-serif)
**Label Font:** Roboto 500

**Character:** One family, three weights, matching the Android system font the visitor already knows. Black-weight headlines with negative tracking give the playful, chunky voice; Regular body keeps the instructions calm.

### Hierarchy
- **Wordmark** (900, 1.6rem, -0.03em): "Toss" in ink, "It" in brand orange, next to the app icon.
- **Display** (900, clamp(2.6rem, 11vw, 5rem), 0.98): the single page headline; its key phrase is set in brand orange, upright.
- **Headline** (900, clamp(2rem, 7.5vw, 3.2rem), 1.02): section titles.
- **Title** (900, clamp(1.4rem, 5vw, 1.75rem), 1.1): step names.
- **CTA** (900, 1.25rem, 1): download pill and toss stamp (stamp is uppercase, +0.04em).
- **Body** (400, 1.0625rem, 1.55): instructions, max ~48ch; ledes at 34–46ch.
- **Body Small** (400, 0.9375rem): facts line, "then" captions, tips, dialog replicas.
- **Label** (500, 0.875rem, +0.02em): language toggle, gesture captions, dialog actions (0.9375rem).
- **Dialog Title** (400, 1.3rem, 1.25): Android replica titles stay at Regular weight, as Material 3 does.

### Named Rules
**The Black Weight Rule.** Every heading, number and button label is weight 900 with negative tracking; every running sentence is 400. Weight 500 is reserved for small labels and replica UI.

**The Native Replica Rule.** Inside an Android replica, typography follows Material 3, not the page's brand voice: Regular titles, Medium text buttons.

## Layout

Mobile-first single column inside a centred container (`min(100% - 2.5rem, 68rem)`, a 1.25rem gutter each side). Sections breathe at 4–4.5rem vertical padding; the steps zone spans full bleed on the warm ground.

The installation steps hang off a vertical orange thread: numbers in 3rem circles at the left, content indented 4.4rem, 3.2rem between steps. The gesture compass is a 3x3 grid (max 30rem) with a tilted photo at the centre and the four actions at the cardinal points.

At 900px and up: the hero becomes two columns (pitch left, deck right), and each step becomes a two-column grid with text left and the 21rem replica column right. A QR code for phone hand-off appears only on wide, fine-pointer, hover-capable screens. The primary download control is at least 56px tall (built at 64px) and full width on phones.

## Elevation & Depth

A hybrid: the page is flat and separated by tone and 1px hairlines, while objects that represent things on the phone (photo-cards, dialog and settings replicas, the download pill) float on long, soft shadows.

### Shadow Vocabulary
- **Float** (`box-shadow: 0 18px 40px -18px rgba(20,12,8,.35), 0 2px 6px rgba(20,12,8,.08)`; dark `0 18px 40px -18px rgba(0,0,0,.8), 0 2px 6px rgba(0,0,0,.4)`): photo-cards, replicas, compass photo.
- **Pill** (`box-shadow: 0 12px 24px -12px rgba(20,12,8,.45)`): download button at rest; deepens to `0 16px 28px -12px rgba(20,12,8,.5)` on hover.
- **Stamp** (`box-shadow: 0 8px 18px -8px rgba(20,12,8,.45)`): the toss stamp.
- **Ground Halo** (`box-shadow: 0 0 0 6px var(--ground-2)`): step numbers cut a gap in the dashed thread.

### Named Rules
**The Things Float Rule.** Only representations of phone objects cast shadows. Sections, text and icons never do.

## Shapes

Soft and friendly throughout. Interactive controls and chips are full pills (999px). Android replicas use the Material 3 dialog corner (28px); photo-cards and the settings replica use 22px; the compass photo 18px; the app icon a squircle-ish 0.6rem. Photo-cards wear a thick white frame (6px, 5px on the compass) and sit tilted a few degrees (-7, 5, -3, 2; the compass photo -4deg), echoing the app icon. The step thread is a 4px rounded dashed line (14px dash, 8px gap).

## Components

### Buttons
- **Download pill:** the one primary action. Full pill, Download Orange fill, white Black-weight 1.25rem label with a download icon, min 64px tall, `min(100%, 26rem)` wide. Appears in the hero and again at the close.
- **Hover / Active:** lifts 2px with a deeper shadow over 0.2s on `cubic-bezier(.2,.9,.3,1.2)` (a slight overshoot); presses to `translateY(1px) scale(.99)`.
- **Focus:** global 3px brand-orange outline, 3px offset.

### Language toggle (segmented pill)
- **Style:** 1.5px hairline pill containing two pill buttons (min 40px tall); active one filled peach with ink text, inactive soft ink. Uses `aria-pressed`.

### Android dialog replica (Material 3)
- **Style:** Dialog Surface, 28px corners, Float shadow, max 21rem, optional 2.6rem app icon, Regular 1.3rem title, body at 85% opacity, right-aligned pill text buttons in Dialog Action color.
- **Tap target:** the button to touch carries a 3px brand-orange ring, inset -5px, that breathes (see Motion). Replicas are `aria-hidden`; the instruction text says the same thing.

### Settings screen replica
- **Style:** ground fill, 1px hairline border, 22px corners, Float shadow, max 21rem. Back-arrow header, app row with a browser glyph, and a toggle row separated by a faint rule. The switch is drawn on (52x32 brand-orange track, white 24px thumb) with a breathing orange outline at 4px offset.

### Step thread
- **Style:** ordered list with a dashed 4px brand-orange spine; 3rem Download Orange number discs with a ground halo; Title-level step name; body; the replica; a soft-ink "then" caption or an info tip with a Readable Orange icon.

### Gesture compass
- **Style:** a tilted framed photo at the centre, four direction cells (2.2rem orange icon, Black 1.05rem verb, soft-ink 0.875rem caption at max 13ch): up = file, down = delete, right = next, left = favourite (heart). Followed by a list of secondary features with 2.4rem orange line icons and a Black lead-in word.

### Privacy band
- **Style:** the only full-bleed brand-orange section. Lock icon, ink headline, ink body, and a row of ink pill chips with peach text ("no account / no ads / no Internet"). Ink on brand orange keeps contrast high in both themes; the band's colors do not switch with dark mode.

### Photo-card deck (signature)
- **Style:** four illustrated photos (drawn SVG, never real photos) stacked with 6px/5px offsets per depth, 3% scale step, individual tilts, white 6px frame, 22px corners, Float shadow; `clamp(10.5rem, 44vw, 15rem)` wide at 3:4.
- **Behaviour:** auto-tosses the top card every 2.4s in the order up, down, right; a pill stamp (Download Orange, white uppercase Black label with arrow icon) pops for 900ms naming the action. On touch the loop stops for good and the card follows the finger (rotating by x/12); release beyond 60px tosses it in the dominant direction, otherwise it settles back.

### Motion
- **Deck toss:** 520ms `cubic-bezier(.4,0,.9,.6)` (accelerating exit), 520px travel, rotation `dx*28 + dy*8` deg, fading to 0.2; the card then returns to the bottom and the stack re-lays over 450ms `cubic-bezier(.2,.8,.2,1)` (decelerating settle). Mirrors the app's Enter/Exit pairing in `Theme.kt`.
- **Stamp:** 900ms ease-out, scale 0.6 to 1, held, fades out.
- **Breathing tap ring:** `breathe` 1.8s ease-in-out infinite, opacity 1 to 0.35 and scale 1 to 1.08.
- **Reduced motion:** `prefers-reduced-motion: reduce` disables the auto-toss loop, the breathing rings and switch, and smooth scrolling. A toss the visitor starts with a gesture still animates, since it is direct feedback to their own movement. The deck's auto-loop also pauses while the tab is hidden.

## Do's and Don'ts

### Do:
- **Do** keep one primary action per viewport: the orange download pill, at least 56px tall and full width on phones.
- **Do** show any system window the visitor will meet as a faithful Material 3 replica, with the exact button to touch ringed in brand orange.
- **Do** put white text only on `orange-solid` and only at Black weight, 19px or larger; use `orange-ink` for orange text on the ground.
- **Do** use warm brown-tinted neutrals and define every color as a token with a dark-mode counterpart.
- **Do** frame photo-cards in white with 22px corners and a slight tilt, and use drawn illustrations rather than real people's photos.
- **Do** honour `prefers-reduced-motion` by stopping every looping animation.

### Don't:
- **Don't** use the "hero + button + row of feature cards" layout; explain features through gestures and the step thread.
- **Don't** put white text on brand orange `#FF6A00` (2.9:1).
- **Don't** add shadows to sections, text or icons; only phone objects float.
- **Don't** introduce a second typeface or weights other than 400, 500 and 900.
- **Don't** use jargon such as "APK" or "sideload" in visible copy.
- **Don't** show testimonials, ratings or user counts; none exist.
