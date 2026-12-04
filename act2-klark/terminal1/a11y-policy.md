# Kaveri Cloud Accessibility Policy (WCAG 2.1 AA)

Mandatory rules for every Kaveri Cloud web screen:
1. **Landmarks**: Every page MUST include a `<header>` and a `<main>` landmark with a single `<h1>`.
2. **Live Status Banner**: Any operational/sync banner MUST carry `role="status"` and `aria-live="polite"`.
3. **Data Tables**: Every `<table>` MUST include an `aria-label` (or `<caption>`), `<thead>` with `<th scope="col">`, and right-aligned numeric columns (`tabular-nums`).
4. **Interactive Controls**: Every `<button>` MUST have a clear visible label or `aria-label`, and MUST define a visible `:focus-visible` ring: `outline: 2px solid #38BDF8; outline-offset: 2px;`.
5. **Contrast & Color Independence**: Status badges MUST pair color (`#10B981` Active, `#F59E0B` Pending, `#EF4444` Suspended) with explicit text labels (never color alone) and maintain >= 4.5:1 text contrast on `#0F172A` / `#1E293B` surfaces.
