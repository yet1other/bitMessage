# Chat: what Telegram for Android has and BitMessage does not

Date: 2026-12-08. Branch `feat/chat-telegram-ux`. Read from code on `main` 9fc76c1 plus this branch.
"Protocol" means the change needs a new message type or field on the wire, or new storage in core
(core/protocol, core/messaging, core/vault). Effort: S (under a day of UI), M (a few days), L (a milestone).

## Done on this branch (UI only)

| Feature | Telegram | BitMessage before | Now |
|---|---|---|---|
| Tap a message opens its menu | yes | long press | tap; menu does not copy the bubble, the real bubble shows through the scrim |
| Long press selects | yes | via menu "Select" | long press starts selection, tap toggles while selecting |
| Keyboard hides when the list is dragged | yes | no | yes |
| Floating date while scrolling | yes | no | pill at the top, fades 1 s after the scroll stops |
| Keyboard does not shift the whole screen (Samsung and others) | yes | window panned (no `adjustResize`) | `adjustResize` in the manifest |
| Frosted header over the chat list | yes | opaque status bar strip | blurred band under status bar and search bar (Haze 2.2.0) |

## Gaps

| Feature | Telegram | BitMessage | Protocol change | Effort |
|---|---|---|---|---|
| Double tap: quick reaction | yes | no | no (reactions exist) | S, but single tap then waits for the double-tap timeout |
| Swipe left to reply | yes | no (Reply in menu, M4) | no | S |
| Reply / quote | yes | model and quote block exist, Reply marked M4 | maybe (quote id on the wire) | M |
| Any emoji as reaction, several per message | yes | one of six (QuickReaction) | yes (REACTION not in protocol/DB yet) | M |
| Edit sent message | yes | no | yes | M |
| Delete for everyone | yes | delete on this phone only | yes | M |
| Forward | yes | sheet exists, M4 | maybe (forwarded-from field) | M |
| Pin message in chat | yes | no | yes for both sides, no for local-only pin | S local / M synced |
| Search inside a chat | yes | no | no (local DB search) | M |
| Jump to first unread, unread count on the scroll-down button | yes | "new messages" line exists, no count on the button | no | S |
| Typing indicator | yes | no | yes | M (costly over BLE) |
| Read receipts (two ticks) | yes | UI draws Sent, Delivered and Read; not checked whether peers send a read receipt | maybe | S/M |
| Online / last seen | yes | in range / out of range | no for range, yes for last seen | S/M |
| Voice messages | yes | recorder deferred (ADR-017) | yes (media) | L |
| Video notes (circles) | yes | no | yes (media) | L |
| Photos, video, files, albums | yes | Body.File/Album in model, attach is M7 | yes (media) | L |
| Stickers, GIFs | yes | no | yes | L |
| Link previews | yes | no | no if built on the receiver, but it leaks a network fetch | M |
| Text formatting (bold, italic, code, spoiler) | yes | no | yes (entities) or markdown in text | M |
| Mentions (@name) | yes | no (1:1 only today) | yes in groups | M |
| Drafts kept per chat | yes | unclear in store | no | S |
| Scheduled and silent send | yes | no | silent: yes (flag); scheduled: no, local only | M |
| Copy part of a text | yes | whole text only | no | S |
| Message translation | yes | no | no | M |
| Chat list: folders, archive, pin, mute | yes | archive page, pin and mute exist; no folders | no | S for folders UI |
| Chat wallpaper | yes | no | no | S |
| Multi-select actions: forward, delete, copy | yes | copy, forward, delete in selection | no | done |
| Send with Enter on hardware keyboard | setting | not checked | no | S |

## Not changed here, worth doing next

- Group chat and Live area screens still open the menu on long press (preview-only screens).
- The chat screen's own top bar could use the same frosted band (`frostedBarStyle` in ChatsContent.kt).
- Home pads about 80 dp too much at the bottom while searching with the keyboard open:
  NavigationSuiteScaffold consumes the nav bar inset while the keyboard pads too.
- iOS: the default `onFocusBehavior` of `ComposeUIViewController` was not checked on a device.
