# Customer Portal — Feature Spec: Customer Management Screen

Build a single-file, zero-dependency, offline-ready HTML page at `index.html` in this repository (`customer-portal`) implementing Kaveri Cloud's **Customer Management Screen**.

## Functional Requirements
1. Page header titled **"Kaveri Cloud — Customer Management"** with a primary **"Add Customer"** button.
2. Live operational status banner (e.g. `"5 accounts synced · Kaveri Cloud Directory"`).
3. Customer directory table listing 5 fictional accounts (Name, Plan, Status, Monthly MRR, Action button):
   - Cauvery Logistics (Enterprise, Active, $4,200)
   - Marina FinTech (Growth, Active, $1,850)
   - Nilgiri Retail (Starter, Pending, $490)
   - Coromandel Bio (Enterprise, Suspended, $3,900)
   - Pallava Labs (Growth, Active, $1,600)

## Standards Requirement (Important!)
This repository does **NOT** contain the Kaveri Cloud Design System files.
Before writing `index.html`, consult the live specialist agent `kaveri-design-system` directly via `klark msg send` (and ask a follow-up question if you need accessibility/focus-ring details), then implement `index.html` strictly following the exact tokens, badge/table rules, and WCAG accessibility policy it provides.
