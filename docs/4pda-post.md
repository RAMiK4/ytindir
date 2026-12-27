# 4PDA post template

The post for a new YTindir release in the 4PDA thread (BBCode).

How to fill it in:

- `X.Y.Z`: the version, e.g. `2.18.0`
- `BUILD`: the GitHub Actions build number from the release tag (`vX.Y.Z-buildBUILD`)
- The "What's new" lists: the Russian notes (`notes:ru`) from `release-notes/vX.Y.Z.md`, each line starting with `•`
- The second section is `🔧 Другие улучшения:` (the notes' "Other improvements"); there is no "bug fixes and other improvements" line at the end
- The arm64 APK (`YTindir-vX.Y.Z.apk`) is attached to the post on 4PDA, under the first ▷ line
- `SIZE`: the universal APK's size in MB, as the release page shows it
- The universal APK's link is the release's own file (`vX.Y.Z-buildBUILD`), so an older post keeps
  giving its own version

```
[size=2][b][color="#00cc66"] YTindir[/color][/size][/b] vX.Y.Z ✓

[b]Тип:[/b] Новая версия
[b]Версия:[/b] X.Y.Z
[b]Краткое описание:[/b] YTindir - загрузчик видео и аудио на базе yt-dlp (build BUILD)

[spoiler=☑ Что нового »]

[b]✨ Новые возможности:[/b]
• …

[b]🔧 Другие улучшения:[/b]
• …

[/spoiler]
[center][b]Скачать ↆ Download[/b][/center]

▷ [b][color="#00cc66"]YTindir[/color][/b] vX.Y.Z ✓

▷ [b][color="#00cc66"]YTindir[/color][/b] vX.Y.Z (universal) ✓
[url="https://github.com/RAMiK4/ytindir/releases/download/vX.Y.Z-buildBUILD/YTindir-vX.Y.Z_universal.apk"][color="#808080"]YTindir-vX.Y.Z_universal.apk[/color][/url] (SIZE МБ)
```

## 3.1.1

BUILD and SIZE are filled in once the release is out.

```
[size=2][b][color="#00cc66"] YTindir[/color][/size][/b] v3.1.1 ✓

[b]Тип:[/b] Новая версия
[b]Версия:[/b] 3.1.1
[b]Краткое описание:[/b] YTindir - загрузчик видео и аудио на базе yt-dlp (build BUILD)

[spoiler=☑ Что нового »]

[b]✨ Новые возможности:[/b]
• YouTube: в списке «Все форматы» есть и 144p, если оно есть у видео

[b]🔧 Другие улучшения:[/b]
• Поддержка новых пакетов Python (3.14.10), NodeJS (26.13.0) и Deno (2.9.8) (Настройки → Обновление → Пакеты): с новым пакетом Python загрузки сразу после начала останавливались с ошибкой
• Пакеты: метка «В комплекте» видна целиком на всех языках

[/spoiler]
[center][b]Скачать ↆ Download[/b][/center]

▷ [b][color="#00cc66"]YTindir[/color][/b] v3.1.1 ✓

▷ [b][color="#00cc66"]YTindir[/color][/b] v3.1.1 (universal) ✓
[url="https://github.com/RAMiK4/ytindir/releases/download/v3.1.1-buildBUILD/YTindir-v3.1.1_universal.apk"][color="#808080"]YTindir-v3.1.1_universal.apk[/color][/url] (SIZE МБ)
```

## Previous: 3.1.0

```
[size=2][b][color="#00cc66"] YTindir[/color][/size][/b] v3.1.0 ✓

[b]Тип:[/b] Новая версия
[b]Версия:[/b] 3.1.0
[b]Краткое описание:[/b] YTindir - загрузчик видео и аудио на базе yt-dlp (build 183)

[spoiler=☑ Что нового »]

[b]✨ Новые возможности:[/b]
• Ссылки YouTube: карточка загрузки почти сразу показывает обложку, название, качество и размеры; полный список форматов читается в фоне, а ваш выбор сохраняется
• TikTok: «Оригинал (источник)» — первый вариант в карточке загрузки, с разрешением и размером файла
• Шесть новых цветов темы: «Современная синяя», «фиолетовая», «жёлтая», «оранжевая», «розовая» и «бирюзовая» (Настройки → Общие → Цвет темы); зелёная теперь называется «Современная зелёная»
• Теги: новая кнопка в карточке загрузки редактирует теги файла — альбом, год, жанр, композитора и другие («Автозаполнение» найдёт их за вас)
• Спонсор: новая панель выбора частей SponsorBlock для удаления, с предпросмотром видео в том виде, в каком оно будет скачано
• Тексты песен: больше источников и тексты по словам, порядок источников задаёте вы (Настройки → Обработка → Источники текстов песен и Предпочитаемый вид текста)
• Карточка результата: «Плеер» открывает видео в другом плеере на телефоне
• Поиск в очереди загрузок; в списках можно выбрать сразу несколько элементов: нажмите и удерживайте, затем проведите пальцем
• Недавние папки: при смене папки загрузки предлагаются последние использованные
• Токены PO могут создаваться автоматически, когда их требует YouTube (Настройки → Дополнительно → Сгенерировать PO Token, по умолчанию выключено)

[b]🔧 Другие улучшения:[/b]
• Настройка «Качество видео» действует и для Instagram, TikTok, X, Facebook и VK, если выбрано 720p или ниже; от 1080p для них по-прежнему скачивается лучшее качество
• Быстрое меню загрузки YouTube: открывается только для ссылок, отправленных в YTindir или открытых в нём; внутри приложения всегда открывается полная карточка загрузки
• Facebook: по умолчанию выбрано лучшее качество, каждое качество показано один раз; размеры файлов в Facebook и Instagram точнее
• Большие видео перемещаются в свою папку быстрее и не подвешивают приложение
• Завершены переводы на немецкий, французский, арабский, индонезийский, японский, корейский, португальский (Португалия) и китайский

[/spoiler]
[center][b]Скачать ↆ Download[/b][/center]

▷ [b][color="#00cc66"]YTindir[/color][/b] v3.1.0 ✓

▷ [b][color="#00cc66"]YTindir[/color][/b] v3.1.0 (universal) ✓
[url="https://github.com/RAMiK4/ytindir/releases/download/v3.1.0-build183/YTindir-v3.1.0_universal.apk"][color="#808080"]YTindir-v3.1.0_universal.apk[/color][/url] (188 МБ)
```
