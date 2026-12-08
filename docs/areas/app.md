# app area notes

## Decisions

## Pitfalls
- 2026-12-08: Compose 1.13.0 brings navigationevent 1.1.1. A focusable Popup (our DropdownMenus) crashes on Android when an edge back swipe dismisses it (V1B6/crash-a). shared/ui androidMain pins navigationevent 1.2.0 (b/515890298); DisconnectedBackInputTest guards it. Remove the pin when Compose brings 1.2.0+.
- 2026-12-08: Check navigationevent and activity versions after every Compose update: Popup and Dialog back handling go through navigationevent inputs since ui 1.10.

## Open items
- 2026-12-04: Open: TabComponent needs openChat(id) (bring Chats to front and open details) for People and for notifications in M8.
- 2026-12-04: Open: architecture tests (Konsist) for the component-tree rules in .claude/agents/app-engineer.md. Needs a lead decision to add the dependency.
