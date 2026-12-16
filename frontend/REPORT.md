# TaskTide — Report (Track B)

## Part 1 — Written by me (the intern)

### My plan
I'm building the Tasks part of TaskTide: login, a tasks list with search and filters, and pages to create, edit and delete a task.

Before writing code I looked at the Figma design. I noticed the sidebar stays the same and only the right side changes, so I'll make the sidebar a shared layout and load each page inside it.

I split the work into steps: routes, login, API layer, tasks list, create form, edit and delete, status dropdown, loading/error/empty states, and then deploy.

I'm doing routes first because every page needs a URL before I can build it. I'm keeping /login outside the sidebar because someone who hasn't signed in shouldn't see the nav or a logout button. All the other pages will sit behind one protected route, so I don't repeat the token check on every page.

I'm skipping Board, Dashboard and People for now. They're bonus, and I'd rather finish the required part properly by Sunday than leave the whole app half working.

I'm using Jarvis to plan and build in small steps. I'll run each piece and try to understand it before moving to the next one. i have drafted this plan for now
<!-- How I planned the project with AI before writing code: the breakdown, the order, the structure. -->

### Step by step
<!-- Each main step, the prompts I used, what I kept or changed, and why. -->

### Hiccups and breakages
<!-- What broke, how I found it, how I fixed it. -->

### What I learned

## Part 2 — Agent log (written by Jarvis, do not edit)

### Trap register

| Trap | File | Planted | Found | Intern's explanation |
| --- | --- | --- | --- | --- |

### Sessions

#### Session 1 — 2026-12-16

**Setup (Phase 1)**
- **Intern asked:** `"create a frontend folder in the task-management-api folder and inside that folder we will develop the frontend"`; updated scope: `"Scope changed: build only the Tasks slice. Board, Dashboard and People are bonus."`; then provided Figma sidebar measurements after Figma MCP file access failed (`"Read the sidebar from Figma and finish the AppShell, run npm run dev and npm run build, then let's start Step 1."`)
- **Intern's baseline:** React 1.5/5, React Router 1.5/5, TanStack Query 1.5/5
- **What I did:** Scaffolded Vite (`react-ts`) inside `frontend/`, installed Mantine v9 (`@mantine/core`, `@mantine/hooks`, `@mantine/dates`, `@mantine/notifications`, `dayjs`), PostCSS plugins, `react-router`, `@tanstack/react-query`, `@tanstack/react-query-devtools`, and `zustand`. Configured `postcss.config.cjs`, `src/theme.ts` (`tide` palette), Inter font in `index.html`, `QueryClientProvider` + `MantineProvider` + `<Notifications />` in `src/main.tsx`, starter folders (`api`, `components`, `pages`, `store`, `hooks`), `.gitignore` (`.env*`), and `README.md` (`Track B`). Built `Sidebar` (`src/components/Sidebar/Sidebar.tsx`, `Sidebar.module.css`, `SidebarIcons.tsx`) and `AppShell` (`src/App.tsx`, `App.module.css`) from the provided Figma layout description (disabled search box, `Tasks` active state, bonus items wired to a local "Coming soon" placeholder pending Phase 2 routing). Updated the Figma URL in `AGENTS (1).md`. Verified `npm run build` (`tsc -b && vite build`, 562ms), `npm run lint` (`oxlint`, 0 warnings/0 errors), and started `npm run dev` (`http://localhost:5173/`).
- **Notes:** Automated browser check could not connect to Chrome (`DevToolsActivePort` missing); intern asked to verify `http://localhost:5173/` in browser console.
- **Trap planted:** None (Phase 1 setup).

**1. Routes, protected routes, and 404 (Step 1)**
- **Intern's plan:** Keep `/login` outside `AppShell`, wrap `AppLayout` in a single `ProtectedRoute`, redirect `/` to `/tasks`, and redirect unauthenticated users to `/login` before rendering.
- **Intern explained:** `<Navigate to="/login" replace />` when there is no token, `<Outlet />` when authenticated, and `<Navigate to="/tasks" replace />` for `/`.
- **What I did:** Created `ProtectedRoute` (`src/components/ProtectedRoute/ProtectedRoute.tsx`), placeholder pages (`LoginPage`, `TasksPage`, `TaskFormPage`, `TaskDetailPage`, `NotFoundPage`), updated `Sidebar` to use React Router `NavLink` + `useLocation`, and wired `BrowserRouter` + `Routes` in `src/App.tsx`. Verified `npm run build` (249ms) and `npm run lint` (0 errors/warnings).
- **Concepts:** React Router, layout routes (`Outlet`), protected routes, redirects (`Navigate`), 404 fallback (`*`).
- **Trap planted:** None in Step 1.

**2. Auth store and ProtectedRoute wiring (Step 2, part 1)**
- **Intern explained (Step 1 follow-up):** Without `replace`, pressing Back returns to `/tasks`, which redirects to `/login` in a loop; `replace` removes `/tasks` from history. Verified `/` -> `/login` and `/does-not-exist` -> 404.
- **Intern explained (Step 2 concepts):** Not `.env` because Vite bundles it into client JS; not `localStorage` because it persists across browser closes; `sessionStorage` scopes the token to the session, Zustand triggers React re-renders, and `queryClient.clear()` prevents stale cached tasks from leaking between sessions.
- **What I did:** Created `useAuthStore` (`src/store/authStore.ts`) reading/writing `sessionStorage` with `.trim()` on `setToken`, exported from `src/store/index.ts`, and updated `ProtectedRoute.tsx` to subscribe to `useAuthStore`. Verified `npm run build` (258ms) and `npm run lint` (0 errors/warnings).
- **Concepts:** Client state (Zustand), `sessionStorage`, reactive auth guard.
- **Trap planted:** None (never plant traps in token handling).

**3. Login form and logout (Step 2, part 2)**
- **What I did:** Built `LoginPage` (`src/pages/Login/LoginPage.tsx`, `LoginPage.module.css`) with a controlled `PasswordInput`, trim/empty validation, redirect to `/tasks` if already signed in, and wired `Sidebar` logout (`clearToken()`, `queryClient.clear()`, `navigate('/login', { replace: true })`). Verified `npm run build` (241ms) and `npm run lint` (0 errors/warnings).
- **Concepts:** Controlled inputs, semantic `<form onSubmit>`, `useQueryClient().clear()`.
- **Evidence:** Asked "why wrap the token input and Sign in button in a semantic `<form onSubmit={...}>` instead of just putting `onClick` on a button?"; answered "with a form I can press Enter to sign in, it's better for screen readers because they know it's a form, and `e.preventDefault()` prevents page reload on submit" (correct).
- **Trap planted:** None in Step 2.

