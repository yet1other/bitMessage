# Review: PR #1 (Material 3 Expressive design port), component tree

Date: 2026-12-08 · Reviewer · Read only; no build run (lead and an engineer are building).

- Range: `b2665fb..d606855` (22c3775, cf4ac8b, 5eca292), merged on `main`. 434 files, +35 570 / -1 128.
- Later commits 5b5e3d0 (deps) and 9397663 (compileSdk): checked only for the tree. 5b5e3d0 changes
  `ProfileContent.kt` (Material API rename, no tree change). Out of scope but noted: 5b5e3d0 also bumps Blue Falcon
  3.8.0 -> 3.8.1, a radio change that had no radio review.
- Rules: `.claude/agents/app-engineer.md` (component tree), `AGENTS.md` "Principles", "Components and DI",
  "Adding a feature", `docs/architecture/01-module-graph.md`, `12-milestones.md`, ADR-006, ADR-007.

## How I sampled

- Every `build.gradle.kts` under `feature/` (all 15), `shared/logic/build.gradle.kts`, `settings.gradle.kts`, the
  build-logic diff.
- Every `interface …Component` in `feature/*/src/commonMain` (58 interfaces), checked by script for a
  `Default…`, a `Preview…`, a `fun interface Factory`, a `@Binds` in a bindings container, and an `Output`.
- Read in full: `feature:tab:main` (all main sources and the diff), `feature:root`, `DefaultChatComponent`,
  `ChatComponent`, `ChatStateMapper`, `ChatStore*`, `DefaultChatsComponent`, `ChatsStore*`, `ChatsStateMapper`
  (parts), `DefaultProfileComponent`, `ProfileStoreFactory`, `ProfileBindings`, `DefaultSettingsComponent`,
  `ChoiceComponent`, `DefaultChoiceComponent`, `DefaultThemeComponent`, `ConfirmComponent`,
  `MessageInfo*`, `DefaultPeopleComponent` diff, the Output types of the six new modules.
- UI: every `Preview…Component(` call in `shared/ui/src/commonMain` (118) checked by script to sit inside a
  preview function (all do); every `mutableStateOf` / `rememberSaveable` outside previews (6) read; imports of
  `data`, `database` and the radio/protocol packages in `feature/` and `shared/ui` searched.
- Strings: all `values/strings*.xml` vs `values-ru/strings*.xml` keys compared by script; Russian plurals checked
  for `one`/`few`/`many`; UI searched for literal English text.
- Ownership: `python3 .claude/hooks/ownership.py diff app-engineer b2665fb` plus `git diff --name-only` of the
  PR range (the script diffs against the working tree, so it also lists 5b5e3d0 and 9397663 files).

## What holds

1. `feature:root` is unchanged in `commonMain`. It selects `Waiting`, `Onboarding`, `Tab` from the identity state;
   no feature store (`DefaultRootComponent.kt:47-62`). Only `RootComponentTest` changed (new `TabComponent` members).
2. `feature:tab:main` keeps the tab `ChildStack` with `bringToFront` (`DefaultTabComponent.kt:55-70`) and the
   `ChildPanels` hosts. New: `PeoplePanelComponent` (People + Profile) and an `extra` panel (Profile) in
   `ChatsPanelComponent`; `TabComponent.openChat` brings Chats to front and opens the chat in the completion
   callback. Tests cover each route and the back order (`ChatsPanelComponentTest`, `PeoplePanelComponentTest`,
   `TabComponentTest.openChatShowsTheChatsTabWithThatChat`, `messageOnAProfileInPeopleOpensThatChatInTheChatsTab`).
3. No leaf feature module depends on another feature module. The six new modules and `chat`, `onboarding`,
   `tab:chats`, `tab:people`, `tab:outbox`, `tab:settings` apply only `local.feature`. Composers: `feature:root`
   (onboarding, tab:main) and `feature:tab:main` (the four tabs, `chat`, new `profile`).
4. The components that have a Default use `instanceKeeper.getStore` (`DefaultChatComponent.kt:53`,
   `DefaultChatsComponent.kt:46`, `DefaultProfileComponent.kt:31`, `DefaultMessageInfoComponent.kt:26`), map the
   model in `mapper/`, and leave through one `Output` callback. Overlays with a Default are `childSlot` children
   owned by the component that shows them (chat menu/sheet, chats network sheet, settings dialogs). No store holds
   "dialog open" state (`ChatStore`, `ChatsStore`, `ProfileStore`, `MessageInfoStore` checked).
5. No feature or UI file imports `data`, `database`, `transport`, `mesh`, `crypto`, `protocol`, `messaging` or
   `vault` (the only hit is the pre-existing `IosApp.kt:8` radio entry). The PR touches no file in those modules
   or in `core:domain`. Status maps 1:1 from `DeliveryStatus` (Queued, Sending, Sent, Delivered) in
   `ChatFormat.kt:33-39` and `ChatsStateMapper.kt:107-112`; Read and Failed are Preview only.
6. Strings: 890 keys in English, 890 in Russian, same set; all Russian plurals have `one`, `few`, `many`. No literal
   English UI text outside previews and KDoc.
7. UI: no Preview component is built outside a preview function. The 6 `remember` states are view state (menu
   anchor, FAB expanded, drag offset, key held); the wipe hold timing is in the component.

## Findings

### Blocker

None.

### Major

**M1. The component tree changed without an ADR, a reviewer pass or a doc update.**
- Files: `feature/tab/main/.../panel/chats/ChatsPanelComponent.kt:20` (third panel `Extra`),
  `feature/tab/main/.../panel/people/PeoplePanelComponent.kt` (new), `.../tab/TabComponent.kt:21,32`
  (`model`, `openChat`), `feature/tab/main/build.gradle.kts:13` (`api(projects.feature.profile)`).
- Evidence: `app-engineer.md` "Component tree (do not change it without an ADR)"; CLAUDE.md workflow step 4.
  No ADR from 031 on exists (`docs/architecture/adr/` ends at 030), `docs/drafts/` has no draft for it, and
  `docs/architecture/01-module-graph.md:99` still says "`ChildPanels` for Chats + C3 chat and Settings + subpage".
  `docs/areas/app.md` has no entry for the port, although `settings.gradle.kts:66` says the new modules are
  explained there.
- Check: `ls docs/architecture/adr/03[1-9]*` is empty; `git log b2665fb..d606855 -- docs/` is empty.

**M2. Five modules are speculative: contracts and Previews only, built into the app, not reachable.**
- Files: `settings.gradle.kts:67-72`, `shared/logic/build.gradle.kts:29-34`; modules `feature:groupchat`,
  `feature:live`, `feature:media`, `feature:wipe`, `feature:pairing`.
- Evidence: none of them has a `Default…Component`, a store, a `di/…Bindings` or a test; no composer depends on
  them (`feature/root/build.gradle.kts`, `feature/tab/main/build.gradle.kts`); the only callers are their own
  `…Content` screens in `shared/ui`. `shared/logic` takes them as `api`, so their classes, previews and sample
  data ship in every APK and in the `SharedUI` framework. AGENTS.md "Principles": "Build only what a feature
  needs today. No speculative abstractions, modules or targets"; `12-milestones.md:4`: "A module … appears only in
  the milestone that needs it" (live M3, media M7, wipe M9, pairing M10).
- Across the tree, 33 of 58 component interfaces have no Default (script table in "How I sampled"). In modules
  that are reachable these are slot or page children left empty by the Default (fine as a pattern); in the five
  modules above the whole module is unreachable.
- Check: `git grep -l "feature.groupchat\|feature.live\|feature.media\|feature.wipe\|feature.pairing" -- feature/`
  returns only files inside those modules; a Metro graph test that asks `AppGraph` for `GroupComponent.Factory`
  fails (no binding).

**M3. `feature:groupchat` contradicts the module graph.**
- File: `settings.gradle.kts:68`; commit cf4ac8b.
- Evidence: `docs/architecture/01-module-graph.md:101` puts "C4 group chat" in `:feature:chat`; the graph at
  line 18 has no group module. A module boundary change needs an ADR (AGENTS.md "Architecture documents").
- Check: compare `include` lines with `01-module-graph.md` table; no ADR covers it.

**M4. Full pages are `ChildSlot` children inside leaf components, not panels or stack entries.**
- Files: `feature/tab/chats/.../ChatsComponent.kt:28` (`pageSlot`: Archive),
  `feature/profile/.../ProfileComponent.kt:33,131-133` (`pageSlot`: Verify),
  `feature/groupchat/.../GroupComponent.kt:42,280` (`pageSlot`: Members, with its own slots).
- Evidence: AGENTS.md "Navigation models": screens in a `ChildStack`, a list with its detail in `ChildPanels`; a
  `ChildSlot` is for a dialog or sheet. The same PR does it right for Settings: subpages are
  `SettingsComponent.Page` details of `SettingsPanelComponent` (`DefaultSettingsPanelComponent.kt:31-37`). A page in
  a slot gets no predictive back animation from the panel host, no two-pane placement, and a leaf ends up owning
  navigation to a screen. All three Defaults leave the slot empty today, so nothing runs this yet, but the
  interfaces fix the shape for M3, M5, M6.
- Check: `git grep -n "pageSlot" -- 'feature/*Component.kt'`; a panel test that opens Verify on a wide window and
  expects it beside the profile cannot be written against `ProfileComponent`.

**M5. Message plaintext is written into saved component state.**
- File: `feature/chat/.../DefaultChatComponent.kt:150-152` (activation) and `:191` (`@Serializable data class
  Message(val key: String, val text: String, …)`).
- Evidence: the menu config carries the full message text so it "survives a config change". Slot configs go to the
  `StateKeeper`: on Android the Activity's saved-state bundle, on iOS the archive written by
  `application(_:shouldSaveSecureApplicationState:)` (AGENTS.md "Components and DI"). That copy is outside the
  database: SQLCipher (ADR-006, M11) will not cover it, the emergency wipe (`06-storage.md:85`, C11) does not delete
  it, and it is outside the `db/` file protection and backup exclusion of ADR-007. `09-errors-observability.md:26`
  lists plaintext with what must not leave its store. The menu can rebuild the bubble from `key` and the store.
- Test: in `ChatComponentTest`, long-press a message, call `stateKeeper.save()` on the `DefaultComponentContext`, and
  assert the serialized state does not contain the message text.

**M6. Lead-only files changed in the app PR.**
- Files: `build-logic/convention/.../ComposeMultiplatformPlugin.kt:24-29`, `settings.gradle.kts:66-72`.
- Evidence: CLAUDE.md "Lead-only files: … `build-logic`, `settings.gradle.kts`". The plugin change opts every
  Compose module into `ExperimentalMaterial3Api` and `ExperimentalMaterial3ExpressiveApi`, so no module shows an
  experimental-API use any more; that is a lead decision. (The `ownership.py` run also lists
  `configureKotlinMultiplatform.kt` and `gradle/libs.versions.toml`; those come from 9397663 and 5b5e3d0.)
- Check: `git diff --name-only b2665fb..d606855 | python3 .claude/hooks/ownership.py …` or the run above.

### Minor

- m1. `ChoiceComponent` (`dialog/choice/ChoiceComponent.kt:10`) and `ConfirmComponent` (`dialog/confirm/ConfirmComponent.kt:7`)
  have no `fun interface Factory`; `DefaultThemeComponentFactory` builds `DefaultChoiceComponent` directly.
  `DefaultChoiceComponent.kt:15` keeps the selection in a plain `MutableValue`, so a choice made before process
  death is lost. Test: select an option, save and restore the state keeper, expect the option.
- m2. Time is read once per store emission: `DefaultChatComponent.kt:58`, `DefaultChatsComponent.kt:48`
  (`Clock.System.now()`, not the injected `WallClock`), `DefaultMessageInfoComponent.kt:30`. "Today" stays "Today"
  past midnight until a new message arrives, and `ChatsComponent` cannot be tested with a fixed clock. Test: fake
  `WallClock`, advance past midnight without a store change, expect "Yesterday".
- m3. `DefaultSettingsComponent.kt:45` reads `settings.about` from the repository in the component, outside the store.
- m4. People is empty in M2 (`DefaultPeopleComponent.kt:15`), so the People -> Profile route in
  `PeoplePanelComponent` is reachable only from tests, and People says nobody is here while the Chats chip
  (`ChatsStateMapper.kt:62-63`) counts nearby peers. The chip counts chats with `nearby`, not peers in the area.
- m5. M2 delivery wording: the composer says "Message (goes to Outbox)" whenever the peer is not nearby
  (`ChatStateMapper.kt:54`) and queued bubbles say "Queued in the Outbox" (`:80`), but the Outbox tab is empty until
  M4 (`DefaultOutboxComponent.kt:15`). After 3 failed handshakes the message stays Queued while the peer is nearby
  (`04-state-machines.md:79`): the bubble says Outbox, the composer does not. Device check: block the handshake on
  one phone, send, compare composer and bubble.
- m6. Person identity in the contracts: `LiveComponent.Output.OpenProfile(chat: ChatId)` (`LiveComponent.kt:151`)
  assumes every Live area author has a private chat; `PeerKey` (live) and `MemberKey` (groupchat) are feature-local
  identity types for what should be a `core:domain` type. Decide in `core:domain` before M3.
- m7. `ChatComponent` has Album and File bodies and tiles but no intent or `Output` to open the media viewer;
  `GroupComponent` has `onPhotoClicked` and `Output.OpenMedia`.
- m8. Scope pulled forward without a validation run: message info (M4) and the network chip and sheet (M3) have
  Defaults in M2. They read only existing repositories, but the validation engineer has not run them.
- m9. `DeliveryStatusIcon` (`shared/ui/.../common/DeliveryStatusIcon.kt:47`) is now used only by
  `DesignSystemPreview`; dead in production.
- m10. Lead docs out of date: AGENTS.md module table lacks the six modules and still describes `feature:tab:main`
  as "Chats + Chat, Settings + subpage".

## Where the six new modules are attached (item 7)

| Module | Attached by | Reachable in the app | Data |
|---|---|---|---|
| `feature:profile` | `feature:tab:main`: Chats panel `extra` (from chat title or chat menu "View profile"), People panel details | Yes, from a chat. From People: no (People is empty in M2) | Real: `ChatRepository.chat(id)` via `ProfileStoreFactory`. Menu, Block dialog, Verify page: Preview only |
| `feature:groupchat` | nothing (only `shared/logic` build dependency) | No | Preview only |
| `feature:live` | nothing | No | Preview only |
| `feature:media` | nothing | No | Preview only |
| `feature:wipe` | nothing (Settings `onEmergencyWipeClicked` is `Unit`) | No | Preview only |
| `feature:pairing` | nothing | No | Preview only |

Also new in reachable modules with real data: `MessageInfoComponent` (ChatRepository), `NetworkSheetComponent`
(ChatsStore: ChatRepository + BluetoothAccess), `MyQrCodeComponent`, `ThemeComponent`. Preview only:
chat Delete, Attach, EmojiPicker, Forward, Reactions, VoiceRecorder; chats Archive; people NewChat, NewGroup;
settings AvatarCrop, ChatsAndMedia, Network, Notifications, Privacy, BlockedPeers, ProfilePhoto, Confirm.

## Item 9: core layers and M2 behaviour

No file in `core:transport`, `core:mesh`, `core:crypto`, `core:protocol`, `core:messaging` or `core:vault` changed,
and no feature imports them. Delivery status mapping is 1:1 with the domain. The Chats store now calls
`BluetoothAccess.request()` / `openSettings()` from the Bluetooth card (`ChatsStoreFactory.kt:50-57`), an existing
domain interface already used by onboarding. Remaining M2 risks are m5 (Outbox wording) and M5 (plaintext in saved
state).

## Report claims (commit 22c3775) without evidence

- "Sheets, dialogs, menus and pages are childSlot children": true, and it is the M4 finding for pages.
- `settings.gradle.kts:66` "(docs/areas/app.md)": `docs/areas/app.md` has no entry for the port.
- The commit names the new module `feature:group`; it is `feature:groupchat` after cf4ac8b.
- No test or Gradle run is stated in the commits; 5eca292 says CI found compile errors after the first push.

## Verdict for the tree

**Acceptable after fixes.** The composers, the dependency direction, the Defaults that exist, and the strings
are right. Fix M5 and M4 before any of those pages gets a Default, and record the tree change before more work
builds on it.

## Fixes for the app-engineer, in order

1. M5: drop the message text from `MenuConfig.Message`; keep only the key and rebuild the bubble from the store
   (close the menu if the message is gone). Add the state-keeper test above.
2. M1, M3 (with the lead): write an ADR draft in `docs/drafts/` for the tree change (Profile in the Chats `extra`
   panel, `PeoplePanelComponent`, `TabComponent.openChat` and `model`) and for `feature:groupchat` vs
   `01-module-graph.md`; add the dated notes to `docs/areas/app.md`.
3. M4: move pages out of leaf slots: Archive as a details or stack entry owned by `feature:tab:main`, Verify as a
   panel or stack entry next to Profile, Members likewise; keep `ChildSlot` for dialogs, sheets and menus.
4. M2 (lead decides): remove `feature:groupchat`, `live`, `media`, `wipe`, `pairing` from the build (or keep the
   designs outside the app source sets) until their milestone, or record the exception in the ADR from step 2.
5. M6: hand the experimental opt-in back to the lead (per module `optIn` or a lead-owned plugin change).
6. m1: add `Factory` to `ChoiceComponent` and `ConfirmComponent`; save the choice in the state keeper.
7. m2: inject `WallClock` into `DefaultChatsComponent`; refresh day labels on a day change.
8. m5: hide the Outbox wording until the Outbox exists, or base it on the delivery state, not on `nearby`.
9. m3, m6, m7, m9: settings `about` through the store; person identity request to the lead for `core:domain`;
   media output on `ChatComponent`; delete `DeliveryStatusIcon` if unused.
