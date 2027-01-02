# 이북 앱 연동 방식

[English](APP_INTEGRATION.en.md)

이북 앱에서 읽는 책이 Readblio 에 자동으로 들어오게 하는 방식 두 가지입니다. 이북 앱 개발자가 읽는 문서입니다.

| | 1. 화면 읽기 | 2. 인텐트 |
|---|---|---|
| 방법 | Readblio 가 이북 앱 화면에서 책 정보를 읽음 | 이북 앱이 책 정보를 보냄 |
| 이북 앱이 할 일 | 메뉴에 책 제목 표시(가능하면 창 제목에도) | 읽는 상태가 바뀔 때 브로드캐스트 |
| 알 수 있는 것 | 제목, 화면에 있으면 저자·진행률·읽는 화 | 제목·저자·진행률·읽는 화·표지·책 링크 |
| 표지 | 서재 화면에서 잘라 옴 | 원본 |
| 홈에서 그 책 바로 열기 | 이 방식만으로는 안 됨 | 됨 |
| 사용자가 할 것 | 접근성 권한 켜기 | 처음 한 번 그 앱 허락 |
| 지금 상태 | **쓰는 중** | **초안**(아직 만들지 않음) |

둘 중 하나만 해도 됩니다. 둘 다 하는 앱은 더 정확한 인텐트를 우선합니다.

## 1. 화면 읽기(접근성)

Readblio 가 접근성으로 화면의 글자를 읽어 책을 알아냅니다. 앱마다 화면이 달라 Readblio 에도 그 앱을 읽는 코드를 더해야 합니다.

### 필수: 메뉴에 책 제목

읽는 화면에서 메뉴를 띄우면 책 제목이 보여야 합니다.

- 장 제목이 아니라 **책 제목**이어야 합니다. 둘 다 보이면 요소 id 로 구분되게 합니다.
- 그림이 아니라 **접근성으로 읽히는 글자**여야 합니다.
- 화면에서 `…` 로 줄이더라도 접근성 글자에는 **전체 제목**을 담습니다.
- 읽는 화면은 액티비티를 따로 두거나 고정된 요소 id 를 붙여 구분되게 합니다. 읽은 시간을 재는 데 씁니다.

```xml
<TextView android:id="@+id/reader_book_title" ... />
```

```kotlin
// Compose: 바깥 요소에 testTagsAsResourceId = true 를 함께 설정
Text(book.title, Modifier.testTag("reader_book_title"))
```

### 권장: 창 제목에도 책 제목

메뉴를 띄우지 않고 홈 버튼으로 나가거나 화면을 꺼도 책을 알 수 있습니다. 책을 바꾸면 창 제목도 함께 바꿉니다.

```kotlin
setTitle(book.title)                              // 액티비티
Modifier.semantics { paneTitle = book.title }     // Compose
```

### 있으면 좋은 것

| 정보 | 넣는 곳 | 쓰임 |
|---|---|---|
| 진행률 `42%` | 메뉴 | 홈의 진행률, 남은 시간 |
| 읽는 화 `112화` | 메뉴, 작품 제목과 다른 요소 | 만화·웹소설 |
| 저자 | 메뉴 또는 서재 | 제목이 같은 책 구분 |
| 제목과 표지 | 서재의 책 칸, 각각 고정된 요소 id | 누른 책 알기, 표지 가져오기 |

서재의 표지에는 `NEW` 나 `%` 같은 딱지를 겹치지 않는 편이 좋습니다. 화면에서 잘라 오므로 딱지도 함께 찍힙니다.

### 한계

- 사용자가 접근성 권한을 켜야 하고, 꺼져 있던 동안 읽은 책은 알 수 없습니다.
- 메뉴에만 제목이 있으면, 메뉴 없이 나갔을 때 어떤 책인지 놓칠 수 있습니다.

## 2. 인텐트(초안)

책을 열 때, 닫을 때, 진행률이 바뀔 때(쪽마다가 아니라 가끔) 브로드캐스트를 보냅니다. **아래 이름은 모두 임시이고, Readblio 에는 아직 받는 쪽이 없습니다.**

| 항목 | 형 | 필수 | 내용 |
|---|---|---|---|
| `version` | Int | ○ | 규칙의 판 번호, 지금은 `1` |
| `package` | String | ○ | 보내는 앱의 패키지 이름 |
| `book_id` | String | ○ | 그 앱 안에서 바뀌지 않는 책 번호 |
| `title` | String | ○ | 책 제목. 만화·웹소설은 작품 제목 |
| `state` | String | ○ | `opened` · `reading` · `closed` |
| `time` | Long | ○ | 그 일이 일어난 때(유닉스 시각, ms) |
| `author` | String | | 저자 |
| `progress` | Float | | 진행률 0~100 |
| `chapter` | String | | 읽는 화, `112화` |
| `open_uri` | String | | 그 책을 바로 여는 링크 |
| 표지 | `ClipData` | | `content://` 주소. 읽기 권한은 `grantUriPermission` 으로 따로 줌 |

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
    .putExtra("chapter", "112화")
    .putExtra("open_uri", "myreader://book/123")

// 표지: 내주는 Provider 는 grantUriPermissions="true"
state.clipData = ClipData.newRawUri("cover", coverUri)

// 받는 앱을 찾아 하나씩 지정해 보냄(지정하지 않으면 매니페스트 수신기에 오지 않음)
packageManager.queryBroadcastReceivers(state, 0).forEach {
    grantUriPermission(it.activityInfo.packageName, coverUri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
    sendBroadcast(Intent(state).setClassName(it.activityInfo.packageName, it.activityInfo.name))
}
```

```xml
<!-- 이북 앱의 매니페스트 -->
<queries>
    <intent><action android:name="org.example.reading.STATE" /></intent>
</queries>
```

### 규칙

- **매번 전체 상태**를 담습니다. 하나를 놓쳐도 다음 알림으로 맞춰집니다.
- 표지 그림을 인텐트에 직접 넣지 않습니다(크기 제한). 받는 앱은 알림을 처리하는 동안 바로 복사합니다.
- 표지 읽기 권한은 받는 앱마다 `grantUriPermission` 으로 줍니다. 인텐트에 `FLAG_GRANT_READ_URI_PERMISSION` 만 붙이면 브로드캐스트에서는 권한이 생기지 않습니다. 준 권한은 거두거나(`revokeUriPermission`) 기기를 다시 켤 때까지 남습니다. 거둔다면 받는 앱이 복사할 시간을 둡니다.
- 액션 이름에 `readblio` 를 넣지 않습니다. 다른 런처나 기록 앱도 받을 수 있게 합니다.
- Readblio 는 처음 보는 앱을 사용자에게 한 번 확인받고, 책 링크는 `package` 로 적힌 앱으로만 엽니다.

### 한계

- 기기가 Readblio 를 얼려 두었으면(BOOX) 알림을 놓칠 수 있습니다(시험하지 않음). 강제 종료된 상태에서는 예제처럼 수신기를 지정하면(`setClassName`) 오고, 패키지만 지정하면(`setPackage`) 오지 않습니다.
- `package` 는 보내는 쪽이 적은 값이라 거짓일 수 있습니다. 안드로이드 14 부터는 보내는 앱이 `BroadcastOptions.setShareIdentityEnabled(true)` 로 보내면 확인할 수 있습니다. 그 전 판까지 확인하려면 `PendingIntent` 를 함께 담아 그것을 만든 앱(`getCreatorPackage()`)을 봐야 하는데, 이 초안에는 넣지 않았습니다.

### 시험한 것

2027-01-02, 보내는 앱과 받는 앱을 만들어 안드로이드 11·14·16 에뮬레이터에서 위 예제를 시험했습니다. 세 판 모두 알림과 2MB 표지가 전달됐고, 항목의 내용과 책 링크 열기는 11·14 에서 확인했습니다. 실제 이북 앱과 전자잉크 기기에서는 시험하지 않았습니다.

### 정할 것

- 액션 이름
- 책을 편 채 홈으로 나가거나 화면을 끌 때도 `closed` 를 보낼지
- 놓친 기록을 나중에 읽을 수 있게 최근 책을 `ContentProvider` 로 내주는 것을 선택 항목으로 둘지
