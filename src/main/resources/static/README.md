# PaperTrail 3D — marketing site

A 3D, scroll-driven marketing site for **PaperTrail** (Paperless World — document management system).
Warm paper-and-ink design system: paper `#F5F0E6`, ink `#1D1712`, rust `#B0511F`,
forest `#2F5240`, brass `#97742A`. Zero blue. Fraunces + Inter + JetBrains Mono.

## What's inside

- **Hero** — live Three.js scene: paper documents rising in a stream, brass orbit rings,
  dust motes, mouse parallax.
- **The Trail** — pinned scroll section; the camera dollies through 4 3D stations
  (Upload → SHA-256 → Versions → Audit) with captions and progress dots.
- **Roles** — 3D tilt cards for Administrator / Employee / Auditor.
- **Security** — dark panel with the security checklist (BCrypt, JWT, RBAC, append-only logs).
- Stats counters, CTA, footer.
- Lenis smooth scrolling, scroll reveals, magnetic buttons.

## Run it (needs a local server — ES modules don't work over file://)

```bash
cd papertrail-app-source
node server.js
# open http://localhost:3000
```

Or use VS Code's **Live Server** extension / Kiro's live preview.

## Notes

- Fully self-contained: Three.js, Lenis and all fonts are vendored locally
  (`js/vendor/`, `fonts/`) — works offline.
- `?shot=<section-id>` query param jumps straight to a section (e.g. `?shot=security`)
  — handy for screenshots.
- Respects `prefers-reduced-motion` (renders one static 3D frame, no animation loops).
