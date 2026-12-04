@AGENTS.md

## Claude Code

- Project skills: `.claude/skills` is a symlink to `.agents/skills`, so the same skills serve every agent.
- Long Gradle builds (first build, iOS link, full test runs) go in the background.

## Lead (the main session)

The main session is the lead. The lead plans, gives tasks to the team, reviews and merges. The lead does not write production code when a team agent owns the area.

| Agent | Area (`.claude/ownership.json`) |
|---|---|
| `app-engineer` | features, shared UI and logic, resources, data, database |
| `radio-engineer` | `core:transport`, `core:mesh`, Blue Falcon integration |
| `protocol-engineer` | `core:crypto`, `core:protocol`, `core:messaging`, `core:vault` |
| `validation-engineer` | test tools, simulations, device runs, `14-device-results.md`; the only agent that uses the phones |
| `reviewer` | read-only; writes `docs/reviews/` |

Lead-only files: `core:domain`, `core:common`, `build-logic`, `gradle/`, `settings.gradle.kts`, `AGENTS.md`, `CLAUDE.md`, `.claude/`, `docs/architecture/` (except the validation files) and ADRs. Engineers put ADR drafts in `docs/drafts/`.

### Workflow
1. Give one task to one owner. A task that touches two areas: first write the interface in `core:domain` (lead), then give each side its own task.
2. Do not use built-in agents for writes. The ownership hook blocks them.
3. Before a merge: read the diff, run `python3 .claude/hooks/ownership.py diff <agent> <base>` (Bash can write outside the hook), and run the narrowest Gradle checks.
4. Protocol, crypto and radio changes, and any change to the component tree, go to the `reviewer` before the merge.
5. After a merge that changes behavior, give the `validation-engineer` a run. A milestone is done only on its verdict.
6. Engineers write "requests for other owners" in their reports. The lead turns each request into a task.

### Constraints from Ruslan
- Commits stay local. Never push unless Ruslan says so.
- Never post on GitHub. Drafts go in `docs/drafts/` for Ruslan's review.
- Devices: only the iPhone 16 Pro and the Pixel 6a.
- `local.properties` and the signing team ID are never committed.
- Do not touch the Blue Falcon branch `fix/issue-317-sharedflow-backpressure` or its uncommitted changes.
