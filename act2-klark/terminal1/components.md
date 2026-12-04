# Kaveri Cloud Component Standards

## Status Badge (`status-badge`)
- Pill shape (`border-radius: 9999px`), `font-weight: 600`, `font-size: 0.75rem`, `padding: 4px 10px`.
- Exact semantic colors from `tokens.json`:
  - **Active**: `#10B981` (emerald)
  - **Pending**: `#F59E0B` (amber)
  - **Suspended**: `#EF4444` (red)
- Must include explicit text (`Active`, `Pending`, `Suspended`) — never dot-only.

## Data Table (`kaveri-table`)
- Card container: background `#1E293B`, border `1px solid #334155`, `border-radius: 12px`.
- Uppercase `<th>` headers with `scope="col"`, muted text `#94A3B8`.
- Numeric columns (MRR, counts, percentages) use `font-variant-numeric: tabular-nums`.

## KPI Card (`kaveri-kpi-card`)
- Surface `#1E293B`, border `1px solid #334155`, `border-radius: 12px`, padding `24px`.
- Structure: muted label (`#94A3B8`) → bold metric value (`#F8FAFC`, `tabular-nums`) → delta/status line using semantic color (`#10B981` positive / `#F59E0B` caution / `#EF4444` negative).
- Primary CTA buttons use `#2563EB` (`brand_primary`), `border-radius: 8px`, and `:focus-visible` ring `2px solid #38BDF8`.
