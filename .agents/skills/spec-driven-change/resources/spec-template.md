# Spec: <Feature or Fix Title>

- **Status:** Draft (Pending User Approval)
- **Date:** YYYY-MM-DD
- **Branch:** `<feat|fix>/<short-slug>`

## 1. Requirement

### Problem Statement
Briefly describe the problem or user need.

### Functional Requirements
- [ ] FR-1: ...
- [ ] FR-2: ...

### Non-Functional Requirements
- Light and dark theme support (where applicable).
- Thread safety and lifecycle guards (`!isFinishing && !isDestroyed`).
- Minimal, scoped changes consistent with existing Compose / Material 3 architecture.

### Out of Scope / Non-Goals
- ...

## 2. Solution

### Proposed Approach
Explain the chosen technical solution clearly and concisely.

### Alternatives Considered
- **Option A:** ... (why rejected/deferred)

### Static Analysis Findings
- **Files inspected:** ...
- **Reusable helpers/components:** ...
- **Risks & gaps:** ...

## 3. Design

### Affected Files & Symbols
| File | Change | Summary |
| :--- | :--- | :--- |
| `app/src/main/kotlin/...` | Modify / Add | ... |

### Data & State Design
Describe models, state holders, Compose `remember`/state keys, persistence, or intent extras.

### UI / UX Design
Describe layout, colors (light & dark), typography, empty/loading/error states, and accessibility.

### Edge Cases & Error Handling
- Empty/null/blank inputs: ...
- Permissions / lifecycle / backgrounding: ...
- Legacy vs Compose paths: ...

## 4. Implementation Plan

Ordered checklist for execution after approval:
1. [ ] Create branch from latest `origin/main`.
2. [ ] ...
3. [ ] ...
4. [ ] Update `mychanges.md` (features and bug fixes only; skip docs/framework-only changes — heading `### <mon dd> - v<major>.<minor>`, short bullets).

## 5. Test Plan

### Automated / Build & Static Checks
- `.\gradlew.bat :app:assembleFossDebug` (or `:app:compileFossDebugKotlin`)
- `.\gradlew.bat :app:detekt` (check for new issues in modified files)
- `.\gradlew.bat :app:lintFossDebug` (when applicable)

### Manual & Edge-Case Scenarios
| # | Scenario | Expected Result |
| :- | :--- | :--- |
| 1 | ... | ... |
| 2 | ... | ... |

### Regression Checks
- Neighboring flows to re-verify: ...

## 6. Validation Plan

### Acceptance Criteria
- [ ] AC-1: ...
- [ ] AC-2: ...

### Live Device / Emulator Verification
- Deploy to connected emulator/device (e.g., `emulator-5554`).
- Verify screenshots/UI state in both light and dark modes (if UI changed).
- Exercise all manual scenarios from the Test Plan.
- Check `logcat` for crashes, exceptions, or unexpected warnings.

### Delivery Checklist
- [ ] Full `git diff` reviewed.
- [ ] Defects fixed and re-verified.
- [ ] `mychanges.md` updated using heading `### <mon dd> - v<major>.<minor>` and short bullets (if feature or bug fix; skipped for docs/framework-only changes).
- [ ] Committed cleanly, pushed to `origin`, and PR created (or link provided).
