# Draft issue: Popup crashes on Android when an edge back swipe dismisses it (navigationevent 1.1.1)

Status: draft for Ruslan. Not posted. Target: Google Issue Tracker, Compose UI component (androidx.compose.ui:ui),
or JetBrains/compose-multiplatform if Ruslan prefers to ask for the dependency bump there.

The root bug is already fixed in navigationevent 1.2.0 ("Ignore navigation events dispatched to disconnected
inputs", b/515890298). The request is that Compose UI depend on navigationevent 1.2.0 or later, because
`androidx.compose.ui:ui-android:1.13.0` (and Compose Multiplatform 1.13.0) still bring 1.1.1. It may be enough to
point at b/515890298 instead of filing a new issue.

## Title
Popup: IllegalStateException "This input is not added to any dispatcher" when a back gesture starts as the popup
is dismissed (ui 1.13.0, navigationevent 1.1.1)

## Versions
- androidx.compose.ui:ui-android 1.13.0 (via Compose Multiplatform 1.13.0), material3 DropdownMenu
- androidx.navigationevent:navigationevent 1.1.1
- Pixel 6a, Android 16, gesture navigation, `android:enableOnBackInvokedCallback="true"`

## Steps
1. Show a focusable `Popup` (for example a material3 `DropdownMenu`, default `PopupProperties(focusable = true)`).
2. Start a back swipe from the screen edge, outside the menu.

## Expected
The menu closes. No crash.

## Actual
The touch-down outside the popup calls `onDismissRequest`, the popup leaves composition and
`PopupLayout` removes its `OnBackInvokedOverlayInput` (and disposes the dispatcher). The platform has already
posted `onBackStarted` to that input's `OnBackAnimationCallback`. When it runs,
`BackProgressAnimator.onBackStarted` calls `onBackProgressed` first, and
`NavigationEventInput.dispatchOnBackProgressed` throws:

```
java.lang.IllegalStateException: This input is not added to any dispatcher.
  at androidx.navigationevent.NavigationEventInput.dispatchOnBackProgressed(NavigationEventInput.kt:171)
  at androidx.navigationevent.OnBackInvokedInput$createOnBackAnimationCallback$1.onBackProgressed(OnBackInvokedInput.android.kt:101)
  at android.window.WindowOnBackInvokedDispatcher$OnBackInvokedCallbackWrapper$$ExternalSyntheticLambda4.onProgressUpdate
  at android.window.BackProgressAnimator.updateProgressValue(BackProgressAnimator.java:248)
  at android.window.BackProgressAnimator.onBackStarted(BackProgressAnimator.java:155)
  at android.window.WindowOnBackInvokedDispatcher$OnBackInvokedCallbackWrapper.lambda$onBackStarted$0(WindowOnBackInvokedDispatcher.java:729)
```

Minimal JVM reproduction of the library part (fails on 1.1.1, passes on 1.2.0):

```kotlin
val dispatcher = NavigationEventDispatcher()
val input = DirectNavigationEventInput()
dispatcher.addInput(input)
dispatcher.removeInput(input)
input.backProgressed(NavigationEvent()) // 1.1.1: IllegalStateException
```

## Workaround
Depend on `androidx.navigationevent:navigationevent:1.2.0` directly in the Android source set.
