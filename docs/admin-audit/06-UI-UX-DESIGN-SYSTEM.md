# VARELLION — Admin UI/UX Design System Specification
## Luxury Brand Visual Tokens, Interaction Paradigms & Component Standards

> **Auditor Role:** Design Systems Architect & Luxury UX Lead  
> **Brand Identity:** High-End Egyptian Leather Goods & Luxury Men's Accessories  
> **Target:** Admin Dashboard (`/admin/**`)

---

## 1. Visual Token Palette (The Obsidian & Gold Identity)

VARELLION's administration system is an extension of its luxury storefront. It avoids generic, sterile grey admin templates in favor of a commanding, calm, executive dark theme.

### 1.1 Color Palette
- **Obsidian Dark (Canvas / Background):** `#090A0C` (Deepest canvas) and `#111317` (Card & Panel background).
- **Brushed Egyptian Gold (Primary Accent):**
  - Default: `#876725`
  - Highlight / Hover: `#C5A059`
  - Subtle Gold Border: `rgba(197, 160, 89, 0.2)`
  - Glow / Badge: `rgba(135, 103, 37, 0.15)`
- **Borders & Dividers:** `rgba(255, 255, 255, 0.08)` (Subtle, crisp separation).
- **Typography Colors:**
  - Headings & Primary Text: `#F3F4F6` (Warm Platinum White)
  - Secondary Text: `#9CA3AF` (Muted Slate)
  - Tertiary / Hints: `#6B7280`

### 1.2 Status Color Accents
- **Success / Delivered (`#10B981`):** Deep emerald badge `rgba(16, 185, 129, 0.15)` with `#34D399` text.
- **Warning / Pending (`#F59E0B`):** Warm amber badge `rgba(245, 158, 11, 0.15)` with `#FBBF24` text.
- **Destructive / Cancelled (`#EF4444`):** Ruby crimson badge `rgba(239, 68, 68, 0.15)` with `#F87171` text.
- **Info / Shipped (`#3B82F6`):** Sapphire badge `rgba(59, 130, 246, 0.15)` with `#60A5FA` text.

---

## 2. Typography Hierarchy

- **Brand Headings, KPIs & Currency:** **`Cinzel`** (Serif, Royal Egyptian luxury feel).
  - Used for large figures (e.g. `٤٨,٥٠٠ ج.م` / `EGP 48,500`), page titles, and executive KPI cards.
- **Body, UI Controls & Tables:** **`Tajawal`** (Sans-serif, highly legible Arabic and Latin font).
  - Used for table rows, form inputs, button labels, and system notifications.

---

## 3. Core Component Standards

### 3.1 The Admin Shell (Sidebar & Navigation)
- **Desktop Sidebar:** Fixed width `260px`, right-aligned for RTL layout. Sticks to viewport height (`h-screen`).
  - Dark glassmorphic background (`backdrop-blur-md bg-[#111317]/90 border-l border-white/5`).
  - Active navigation state: Gold accent border indicator, soft golden gradient background (`bg-gradient-to-r from-[#876725]/20 to-transparent`), bold text.
- **Mobile Navigation:** Hidden by default. Accessed via a top-bar hamburger button opening a smooth sliding drawer (`Sheet` component) with backdrop overlay.
- **Top Header:** Height `64px`. Displays breadcrumb path, store return link, admin profile badge, and logout trigger.

### 3.2 Data Tables
- Clean borders without heavy gridlines.
- Sticky header row with uppercase muted labels.
- Row hover transition (`hover:bg-white/[0.02]`).
- Right-aligned numbers and prices with explicit currency symbols (`ج.م`).
- Integrated pagination bar with "Showing X to Y of Z items" and page controls.

### 3.3 Forms & Dialogs
- Modal dialogs with dark backdrop (`bg-black/80 backdrop-blur-sm`).
- Accessible keyboard dismissal (`Escape` key) and focus traps.
- Input focus rings: Soft brushed gold ring (`focus-visible:ring-[#876725]`).
- Buttons:
  - **Primary:** Solid Gold (`bg-[#876725] hover:bg-[#9E7A2E] text-white`).
  - **Secondary:** Outline (`border border-white/10 hover:bg-white/5 text-gray-200`).
  - **Destructive:** Dark Red with border (`border border-red-500/30 hover:bg-red-500/10 text-red-400`).

### 3.4 Feedback States
- **Loading:** Skeleton placeholders matching exact component shapes (never a generic full-page spinner).
- **Empty States:** Custom illustrated empty state with action button (e.g. "لا توجد طلبات معلقة حالياً").
- **Errors:** Non-blocking toast notifications for operational errors, inline red text for form validation.
