# Integrating a reading app with Readblio

[한국어](APP_INTEGRATION.md)

Readblio is a home screen app for e-ink devices that shows the books you are reading. This document is for developers of reading apps. It describes two ways to have books read in your app added to Readblio automatically.

| | 1. Screen reading | 2. Intent |
|---|---|---|
| How it works | Readblio reads book info from your app's screen | Your app sends book info |
| What your app does | Shows the book title in the reader menu (ideally in the window title too) | Sends a broadcast when the reading state changes |
| What Readblio gets | Title, plus author, progress and chapter if they are on screen | Title, author, progress, chapter, cover and book link |
| Cover | Cropped from the library screen | Original image |
| Opening the book from Home | Not with this method alone | Yes |
| What the user does | Turns on accessibility access | Approves your app once |
| Status | **In use** | **Draft** (not built yet) |

Either one is enough. If an app supports both, Readblio will prefer the intent, which is more accurate.

## 1. Screen reading (accessibility)

Readblio reads the text on screen through Android's accessibility service to work out which book is open. Every app's screen is different, so Readblio also needs some code of its own for each app.

### Required: the book title in the menu

When the user opens the menu on the reading screen, the book title must be there.

- It must be the **book title**, not the chapter title. If both are shown, give them different view IDs.
- It must be **text that accessibility services can read**, not just drawn as an image.
- If the title is shortened with `…` on screen, the accessibility text must still contain the **full title**.
- The reading screen must be identifiable, either as its own activity or by a fixed view ID. Readblio uses this to measure reading time.

```xml
<TextView android:id="@+id/reader_book_title" ... />
```

```kotlin
// Compose: also set testTagsAsResourceId = true on a parent element
Text(book.title, Modifier.testTag("reader_book_title"))
```

### Recommended: the book title in the window title too

This lets Readblio identify the book even if the user leaves with the Home button or turns the screen off without opening the menu. Update the window title whenever the book changes.

```kotlin
setTitle(book.title)                              // Activity
Modifier.semantics { paneTitle = book.title }     // Compose
```

### Nice to have

| Info | Where | Used for |
|---|---|---|
| Progress, `42%` | Menu | Progress and time left on Home |
| Current chapter, `Chapter 112` | Menu, in a separate element from the series title | Comics and web novels |
| Author | Menu or library | Telling apart books with the same title |
| Title and cover | Each book in the library, with fixed view IDs | Knowing which book was tapped, getting the cover |

Please avoid placing badges such as `NEW` or `%` over covers in the library. Covers are cropped from the screen, so the badges end up in the picture.

### Limitations

- The user has to turn on accessibility access. Books read while it is off can't be identified.
- If the title appears only in the menu, Readblio may miss the book when the user leaves without opening the menu.

## 2. Intent (draft)

Send a broadcast when a book is opened, when it is closed, and when progress changes (now and then, not on every page). **All names below are placeholders, and Readblio does not receive these broadcasts yet.**

| Field | Type | Required | Description |
|---|---|---|---|
| `version` | Int | ○ | Version of this spec, currently `1` |
| `package` | String | ○ | Package name of the sending app |
| `book_id` | String | ○ | An ID for the book that never changes within your app |
| `title` | String | ○ | Book title. For comics and web novels, the series title |
| `state` | String | ○ | `opened` · `reading` · `closed` |
| `time` | Long | ○ | When it happened, in Unix time (ms) |
| `author` | String | | Author |
| `progress` | Float | | Progress, 0–100 |
| `chapter` | String | | Current chapter, e.g. `Chapter 112` |
| `open_uri` | String | | A link that opens this book directly |
| Cover | `ClipData` | | A `content://` URI. Grant read permission separately with `grantUriPermission` |

```kotlin
val state = Intent("org.example.reading.STATE")
    .putExtra("version", 1)
    .putExtra("package", packageName)
    .putExtra("book_id", book.id)
    .putExtra("title", book.title)
    .putExtra("state", "opened")
    .putExtra("time", System.currentTimeMillis())
    .putExtra("author", book.author)
    .putExtra("progress", 42.5f)
    .putExtra("chapter", "Chapter 112")
    .putExtra("open_uri", "myreader://book/123")

// Cover: the provider serving it needs grantUriPermissions="true"
state.clipData = ClipData.newRawUri("cover", coverUri)

// Find the receiving apps and address each one
// (manifest receivers don't get broadcasts that name no app)
packageManager.queryBroadcastReceivers(state, 0).forEach {
    grantUriPermission(it.activityInfo.packageName, coverUri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
    sendBroadcast(Intent(state).setClassName(it.activityInfo.packageName, it.activityInfo.name))
}
```

```xml
<!-- Your app's manifest -->
<queries>
    <intent><action android:name="org.example.reading.STATE" /></intent>
</queries>
```

### Rules

- Send the **full state every time**. If one broadcast is missed, the next one corrects it.
- Don't put the cover image itself in the intent, because intents have a size limit. The receiving app copies the cover right away, while handling the broadcast.
- Grant read permission for the cover to each receiving app with `grantUriPermission`. Adding only `FLAG_GRANT_READ_URI_PERMISSION` to the intent does not grant anything for broadcasts. The permission lasts until you revoke it (`revokeUriPermission`) or the device restarts. If you revoke it, leave the receiving app time to copy the cover.
- The action name won't contain `readblio`, so that other launchers and reading trackers can use it too.
- Readblio will ask the user once before accepting a new app, and will open book links only in the app named in `package`.

### Limitations

- Broadcasts can be missed if the device has frozen Readblio (BOOX; not tested). If Readblio has been force-stopped, broadcasts still arrive when you name the receiver as in the example (`setClassName`), but not when you name only the package (`setPackage`).
- `package` is filled in by the sender, so it could be false. On Android 14 and later it can be verified if the sender uses `BroadcastOptions.setShareIdentityEnabled(true)`. Verifying it on earlier versions would mean including a `PendingIntent` and checking which app created it (`getCreatorPackage()`), which this draft leaves out.

### What has been tested

On 2 January 2027 we tested the example above with a small sender app and receiver app on Android 11, 14 and 16 emulators. The broadcast and a 2 MB cover arrived on all three. We checked the contents of every field and opening the book link on 11 and 14. It has not been tested with a real reading app or on an e-ink device.

### Still to decide

- The action name
- Whether to send `closed` when the user goes Home or turns the screen off with a book still open
- Whether to add an optional `ContentProvider` listing recent books, so that missed records can be read later
