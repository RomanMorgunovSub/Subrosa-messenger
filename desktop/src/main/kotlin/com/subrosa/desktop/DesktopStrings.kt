package com.subrosa.desktop

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf

/** Desktop's localization system — mirrors the shape of Android's
 *  AppStrings.kt (interface + one object per language), but starts with a
 *  much smaller, curated key set covering the highest-traffic screens
 *  (chat list, profile/settings, chat input bar, common dialog actions)
 *  rather than a 1:1 port of Android's ~500 keys. Desktop had NO
 *  localization system at all before this — every string was hardcoded
 *  Russian across ~20 files. UserStorage.getLanguage()/setLanguage()
 *  already existed (default "ru") but were never wired to anything.
 *  Screens not yet migrated to `LocalStrings.current` keep their existing
 *  hardcoded Russian text — this is a first pass, not full coverage; see
 *  the language toggle in ProfileScreen for what's actually translated
 *  today. */
interface Strings {
    // Common actions, reused across many dialogs
    val cancel: String
    val close: String
    val save: String
    val saved: String
    val copy: String
    val copied: String
    val profileShareCode: String
    val delete: String
    val send: String
    val confirm: String
    val paste: String

    // Chats list
    val chatsMyId: String
    val chatsProfile: String
    val chatsAddContact: String
    val chatsNoContacts: String
    val chatsSearch: String
    val chatsGroupMembers: (Int) -> String
    val chatsAddContactTitle: String
    val chatsAddContactHint: String
    val chatsInviteLinkLabel: String
    val chatsLoadQrFromFile: String
    val chatsQrDecodeFailed: String
    val chatsInvalidLinkFormat: String
    val chatsInvalidOrExpiredLink: String
    val chatsOwnInviteCode: String
    val serversBuiltInMain: String
    fun serversUnnamed(index: Int): String
    val chatsSavedMessages: String
    val chatVideoPlaybackFailed: String
    val chatsYouPrefix: String
    val chatsMyInviteTitle: String
    val chatsCreateGroup: String

    // Profile / settings
    val profileTitle: String
    val profileChangePhoto: String
    val profileSectionIdentity: String
    val profileMyInvite: String
    val profileFingerprint: String
    val profileSectionServer: String
    val profileServers: String
    val profileServerUrl: String
    val profileServerUrlHint: String
    val profileAccessCode: String
    val profileAccessCodeHint: String
    val profileSectionBackup: String
    val profileBackupItem: String
    val profileBackupHint: String
    val profileSectionSecurity: String
    val profileChangePassword: String
    val profileTotp: String
    val profileTotpEnabled: String
    val profileTotpDisabled: String
    val profileAutoLock: String
    val profileAutoLockOff: String
    val profileAutoLock5min: String
    val profileAutoLock15min: String
    val profileAutoLock30min: String
    val profileAutoLock1h: String
    val profileExitOnDebugger: String
    val profileExitOnDebuggerHint: String
    val profileCoverTraffic: String
    val profileCoverTrafficOff: String
    val profileCoverTrafficModerate: String
    val profileCoverTrafficAggressive: String
    val profileTorToggle: String
    val profileTorToggleHint: String
    val profileHideIpCalls: String
    val profileHideIpCallsHint: String
    val profileHideIpCallsFailedNoTurn: String
    val profileDiagnostics: String
    val profileDiagnosticsHint: String
    val profileSectionNotifications: String
    val profileNotificationsEnabled: String
    val profileNotificationsEnabledHint: String
    val profileNotificationSound: String
    val profileNotificationSoundHint: String
    val profileSectionAbout: String
    val profileSecurityGuide: String
    val profileSecurityGuideHint: String
    val profileSourceCode: String
    val profileLanguage: String
    val profileNotMe: String
    val profileCompromised: String

    // Chat screen input bar
    val chatMessagePlaceholder: String
    val chatConnectingPlaceholder: String
    val chatAttach: String
    val chatVoiceOrVideo: String
    val chatKeyboard: String
    val chatMenu: String
    val chatVerifyKey: String
    val chatRestoreConnection: String
    val chatAutoDeleteMenu: String
    val chatDisappearMenu: String

    // Per-chat mute (ChatsScreen right-click "chat actions" dialog)
    val chatsActionsTitle: String
    val chatsActionMute: String
    val chatsActionInfo: String
    val chatsActionDelete: String
    val muteDialogTitle: String
    val muteOff: String
    val mute1h: String
    val mute2h: String
    val mute5h: String
    val mute8h: String
    val muteForever: String
    val muteStatusOff: String
    val muteStatusForever: String
    val muteStatusUntil: (String) -> String
    val contactInfoTitle: String
    val chatsDeleteTitle: String
    val chatsDeleteText: (String) -> String
    val contactInfoNotifications: String
    val muteSoundOnly: String
    val contactInfoSearch: String

    // Panic password
    val profilePanicPassword: String
    val profilePanicPasswordHint: String
    val profilePanicSetTitle: String
    val profilePanicSetInstruction: String
    val profilePanicSetLabel: String
    val profilePanicFieldLabel: String

    // ─── Security diagnostics (SecurityDiagnostics.kt) ───────────────────
    // Moved out of the screen itself on 2026-11-26: every line of it was a
    // hardcoded Russian literal, so the security self-test printed Russian
    // even with the interface set to English.
    val diagSectionPlatform: String
    val diagSectionCrypto: String
    val diagSectionStorage: String
    val diagSectionRuntime: String
    val diagJdwpAttached: String
    val diagJdwpNone: String
    fun diagProxyDetected(host: String): String
    val diagProxyNone: String
    val diagFridaOpen: String
    val diagFridaClosed: String
    fun diagVpnActive(name: String): String
    val diagVpnNone: String
    fun diagVpnError(message: String): String
    fun diagKeypairLoaded(prefix: String): String
    val diagKeypairEmpty: String
    fun diagKeypairError(message: String): String
    val diagRegenNA: String
    val diagRegenStable: String
    val diagRegenChanged: String
    fun diagRegenError(message: String): String
    val diagKeystoreNotEc: String
    val diagKeystoreMismatch: String
    fun diagKeystoreCurve(curve: String): String
    val diagKeystoreOk: String
    fun diagKeystoreError(message: String): String
    val diagDeleteNotRemoved: String
    val diagDeleteSameKey: String
    val diagDeleteOldDecrypts: String
    val diagDeleteOk: String
    fun diagDeleteError(message: String): String
    val diagEcdsaOk: String
    val diagEcdsaFail: String
    fun diagEcdsaError(message: String): String
    val diagForgeOtherMessage: String
    val diagForgeOtherKey: String
    val diagForgeRejected: String
    fun diagForgeError(message: String): String
    val diagAesOk: String
    val diagAesMismatch: String
    fun diagAesError(message: String): String
    val diagGcmTamperMissed: String
    val diagGcmTamperOk: String
    fun diagGcmTamperError(message: String): String
    val diagIvUnique: String
    fun diagIvDuplicates(count: Int): String
    val diagEcdhOk: String
    val diagEcdhMismatch: String
    fun diagEcdhError(message: String): String
    fun diagMlKemOk(secretBytes: Int, ciphertextBytes: Int): String
    val diagMlKemMismatch: String
    fun diagMlKemError(message: String): String
    val diagKdfNondeterministic: String
    val diagKdfInsensitive: String
    val diagKdfOk: String
    fun diagKdfError(message: String): String
    val diagHybridOk: String
    val diagHybridMismatch: String
    fun diagHybridError(message: String): String
    val diagGarbageAccepted: String
    fun diagGarbageRejected(exception: String): String
    fun diagPaddingOk(cipherBytes: Int, textBytes: Int): String
    fun diagPaddingWeak(cipherBytes: Int, textBytes: Int): String
    fun diagPaddingError(message: String): String
    fun diagGroupKeyLength(size: Int): String
    val diagGroupKeyNotRandom: String
    val diagGroupKeyOk: String
    val diagGroupKeyMemberMismatch: String
    fun diagGroupKeyError(message: String): String
    val diagGroupMsgRoundTrip: String
    val diagGroupMsgIv: String
    val diagGroupMsgTamper: String
    val diagGroupMsgWrongKey: String
    val diagGroupMsgOk: String
    fun diagGroupMsgError(message: String): String
    val diagX3dhNoSession: String
    val diagX3dhRoundTrip: String
    val diagX3dhReverse: String
    val diagX3dhRatchet: String
    val diagX3dhOk: String
    fun diagX3dhError(message: String): String
    val diagOutOfOrderOk: String
    fun diagOutOfOrderFail(d0: String, d1: String, d2: String): String
    fun diagOutOfOrderError(message: String): String
    fun diagIsolationBroken(text: String): String
    val diagIsolationOk: String
    fun diagIsolationError(message: String): String
    val diagReplayUnexpected: String
    val diagReplayAccepted: String
    val diagReplayRejected: String
    fun diagReplayError(message: String): String
    val diagInvalidCurveAccepted: String
    fun diagInvalidCurveRejected(exception: String): String
    fun diagInvalidCurveError(message: String): String
    fun diagPubKeyOk(size: Int): String
    fun diagPubKeyBadFormat(size: Int): String
    fun diagPubKeyError(message: String): String
    val diagSmkUnlocked: String
    val diagSmkLocked: String
    val diagIntegrityNoDomain: String
    val diagIntegrityDev: String
    fun diagIntegrityRegistered(hash: String): String
    fun diagIntegrityUnchanged(hash: String): String
    fun diagIntegrityChanged(stored: String, current: String): String
    fun diagIntegrityError(message: String): String
    val diagSecureDeleteOk: String
    val diagSecureDeleteFail: String
    fun diagSecureDeleteError(message: String): String
    val diagMlockActive: String
    val diagMlockUnavailable: String
    val diagScreenCaptureExcluded: String
    fun diagScreenCaptureUnprotected(api: String): String
    val diagKeyloggers: String
    fun diagSandboxActive(name: String): String
    val diagSandboxNone: String
}

object RuStrings : Strings {
    override val cancel = "Отмена"
    override val close = "Закрыть"
    override val save = "Сохранить"
    override val saved = "Сохранено"
    override val copy = "Копировать"
    override val copied = "Скопировано"
    override val profileShareCode = "Поделиться кодом"
    override val delete = "Удалить"
    override val send = "Отправить"
    override val confirm = "Подтвердить"
    override val paste = "Вставить"

    override val chatsMyId = "Мой ID"
    override val chatsProfile = "Профиль"
    override val chatsAddContact = "Добавить контакт"
    override val chatsNoContacts = "Нет контактов"
    override val chatsSearch = "Поиск"
    override val chatsGroupMembers = { n: Int -> "$n участников" }
    override val chatsAddContactTitle = "Добавить контакт"
    override val chatsAddContactHint = "Вставь инвайт-код (bc:…), полученный от другого пользователя."
    override val chatsInviteLinkLabel = "Ссылка-приглашение"
    override val chatsLoadQrFromFile = "Загрузить QR из файла…"
    override val chatsQrDecodeFailed = "Не удалось распознать QR-код в файле"
    override val chatsInvalidLinkFormat = "Неверный формат ссылки"
    override val chatsInvalidOrExpiredLink = "Подпись неверна или код устарел"
    override val chatsOwnInviteCode = "Это ваш аккаунт"
    override val serversBuiltInMain = "Основной сервер"
    override fun serversUnnamed(index: Int) = "Сервер $index"
    override val chatsSavedMessages = "Избранное"
    override val chatVideoPlaybackFailed = "Не удалось воспроизвести видео"
    override val chatsYouPrefix = "Вы:"
    override val chatsMyInviteTitle = "Мой инвайт-код"
    override val chatsCreateGroup = "Создать группу"

    override val profileTitle = "Профиль"
    override val profileChangePhoto = "Нажмите, чтобы изменить фото"
    override val profileSectionIdentity = "Идентификатор"
    override val profileMyInvite = "Мой инвайт-код"
    override val profileFingerprint = "Fingerprint"
    override val profileSectionServer = "Сервер"
    override val profileServers = "Серверы"
    override val profileServerUrl = "URL сервера"
    override val profileServerUrlHint = "Перезапустите приложение для применения"
    override val profileAccessCode = "Код доступа (если сервер требует)"
    override val profileAccessCodeHint = "Нужен только для регистрации первого аккаунта на защищённом сервере — одноразовый"
    override val profileSectionBackup = "Резервное копирование"
    override val profileBackupItem = "Экспорт / импорт бэкапа"
    override val profileBackupHint = "Зашифрованная копия переписки и ключа"
    override val profileSectionSecurity = "Безопасность"
    override val profileChangePassword = "Сменить пароль"
    override val profileTotp = "Двухфакторная защита (TOTP)"
    override val profileTotpEnabled = "Включено"
    override val profileTotpDisabled = "Выключено"
    override val profileAutoLock = "Автоблокировка"
    override val profileAutoLockOff = "Выключено"
    override val profileAutoLock5min = "5 минут"
    override val profileAutoLock15min = "15 минут"
    override val profileAutoLock30min = "30 минут"
    override val profileAutoLock1h = "1 час"
    override val profileExitOnDebugger = "Выход при обнаружении отладчика"
    override val profileExitOnDebuggerHint = "Завершить процесс при JDWP / Frida"
    override val profileCoverTraffic = "Маскировка трафика (cover traffic)"
    override val profileCoverTrafficOff = "Выключено"
    override val profileCoverTrafficModerate = "Умеренно (1 пакет / 5 сек)"
    override val profileCoverTrafficAggressive = "Агрессивно (1 пакет / сек)"
    override val profileTorToggle = "Маршрутизировать через Tor"
    override val profileTorToggleHint = "Перезапустите приложение для применения. Требует запущенный Tor (демон или Tor Browser) — иначе соединение не установится"
    override val profileHideIpCalls = "Скрывать IP во время звонков"
    override val profileHideIpCallsHint = "Выкл: звонок идёт напрямую — собеседник видит ваш IP, а для соединения запрашивается STUN на сервере проекта, который тоже видит ваш IP (раньше это был сервер Google). Вкл: только через relay — собеседник ваш IP не видит, но relay видит, качество может быть хуже"
    override val profileHideIpCallsFailedNoTurn = "Не удалось начать звонок: relay-сервер недоступен, а в этом режиме прямое соединение запрещено"
    override val profileDiagnostics = "Диагностика безопасности"
    override val profileDiagnosticsHint = "Проверка криптографии и окружения"
    override val profileSectionNotifications = "Уведомления"
    override val profileNotificationsEnabled = "Уведомления"
    override val profileNotificationsEnabledHint = "Всплывающее окно при новом сообщении, если приложение свёрнуто или не в фокусе"
    override val profileNotificationSound = "Звук уведомлений"
    override val profileNotificationSoundHint = "Короткий сигнал вместе со всплывающим окном"
    override val profileSectionAbout = "О приложении"
    override val profileSecurityGuide = "Гид по защите"
    override val profileSecurityGuideHint = "Как работают функции безопасности"
    override val profileSourceCode = "Исходный код (AGPL-3.0)"
    override val profileLanguage = "Язык"
    override val profileNotMe = "Это не я — экстренная очистка"
    override val profileCompromised = "Меня скомпрометировали"

    override val chatMessagePlaceholder = "Сообщение…"
    override val chatConnectingPlaceholder = "Устанавливаем защищённый канал…"
    override val chatAttach = "Прикрепить"
    override val chatVoiceOrVideo = "Голосовое / видео (зажать — запись, тап — сменить режим)"
    override val chatKeyboard = "Экранная клавиатура"
    override val chatMenu = "Меню"
    override val chatVerifyKey = "Проверить ключ"
    override val chatRestoreConnection = "Восстановить связь"
    override val chatAutoDeleteMenu = "Автоудаление (только на этом устройстве)"
    override val chatDisappearMenu = "Исчезающие сообщения (синхронизировано с собеседником)"

    override val chatsActionsTitle = "Чат"
    override val chatsActionMute = "Отключить звук"
    override val chatsActionInfo = "Открыть профиль"
    override val chatsActionDelete = "Удалить чат"
    override val muteDialogTitle = "Отключить уведомления"
    override val muteOff = "Не отключать"
    override val mute1h = "На 1 час"
    override val mute2h = "На 2 часа"
    override val mute5h = "На 5 часов"
    override val mute8h = "На 8 часов"
    override val muteForever = "Навсегда"
    override val muteStatusOff = "Не отключены"
    override val muteStatusForever = "Отключены навсегда"
    override val muteStatusUntil: (String) -> String = { "Отключены до $it" }
    override val contactInfoTitle = "Профиль"
    override val chatsDeleteTitle = "Удалить чат?"
    override val chatsDeleteText: (String) -> String = { "«$it» будет удалён. История переписки также будет удалена." }
    override val contactInfoNotifications = "Уведомления"
    override val muteSoundOnly = "Отключить звук уведомлений"
    override val contactInfoSearch = "Поиск по чату"

    override val profilePanicPassword = "Panic password"
    override val profilePanicPasswordHint = "Пароль для экстренного удаления всех данных"
    override val profilePanicSetTitle = "Panic password"
    override val profilePanicSetInstruction = "Сценарий использования:\n① В экстренной ситуации введите этот пароль вместо обычного — все данные будут безвозвратно уничтожены, приложение покажет фейковый мессенджер.\n② После перезапуска и обычный, и panic-пароль будут показывать фейковый мессенджер — обратного пути нет."
    override val profilePanicSetLabel = "Введите пароль для экстренного удаления данных"
    override val profilePanicFieldLabel = "Panic password"

    // ─── Security diagnostics (SecurityDiagnostics.kt) ───────────────────
    // Moved out of the screen itself on 2026-11-26: every line of it was a
    // hardcoded Russian literal, so the security self-test printed Russian
    // even with the interface set to English.
    override val diagSectionPlatform = "ПЛАТФОРМА"
    override val diagSectionCrypto = "КРИПТОГРАФИЯ"
    override val diagSectionStorage = "ХРАНИЛИЩЕ"
    override val diagSectionRuntime = "СРЕДА ВЫПОЛНЕНИЯ"
    override val diagJdwpAttached = "JDWP: отладчик подключён"
    override val diagJdwpNone = "JDWP: нет активного отладчика"
    override fun diagProxyDetected(host: String) = "Прокси: обнаружен ($host) — возможен MITM"
    override val diagProxyNone = "Прокси: системный прокси не настроен"
    override val diagFridaOpen = "Frida: порт 27042 открыт — возможна инструментация"
    override val diagFridaClosed = "Frida: порт 27042 закрыт"
    override fun diagVpnActive(name: String) = "VPN: возможен активный VPN-адаптер ($name) — возможен MITM"
    override val diagVpnNone = "VPN: признаков активного VPN-адаптера не найдено"
    override fun diagVpnError(message: String) = "VPN: не удалось проверить сетевые интерфейсы — $message"
    override fun diagKeypairLoaded(prefix: String) = "EC P-256 keypair: загружен ($prefix…)"
    override val diagKeypairEmpty = "EC P-256 keypair: пустой публичный ключ"
    override fun diagKeypairError(message: String) = "EC P-256 keypair: ошибка — $message"
    override val diagRegenNA = "Защита от перегенерации: ключей ещё нет — N/A"
    override val diagRegenStable = "Защита от перегенерации: повторный вызов не изменил ключ"
    override val diagRegenChanged = "Защита от перегенерации: ключ ИЗМЕНИЛСЯ после повторной генерации!"
    override fun diagRegenError(message: String) = "Защита от перегенерации: ошибка — $message"
    override val diagKeystoreNotEc = "Хранилище ключей: публичный ключ не ECPublicKey"
    override val diagKeystoreMismatch = "Хранилище ключей: пара ключей несогласована (sign ↔ verify не совпали)!"
    override fun diagKeystoreCurve(curve: String) = "Хранилище ключей: неожиданная кривая — $curve"
    override val diagKeystoreOk = "Хранилище ключей: PKCS12 (BEACON.p12), secp256r1, sign↔verify согласованы"
    override fun diagKeystoreError(message: String) = "Хранилище ключей: ошибка — $message"
    override val diagDeleteNotRemoved = "Удаление/восстановление: ключ НЕ удалился из PKCS12!"
    override val diagDeleteSameKey = "Удаление/восстановление: перегенерация вернула тот же ключ!"
    override val diagDeleteOldDecrypts = "Удаление/восстановление: сообщение под старым ключом расшифровалось НОВЫМ ключом!"
    override val diagDeleteOk = "Удаление/восстановление: удаление, перегенерация и инвалидация старых сообщений работают корректно"
    override fun diagDeleteError(message: String) = "Удаление/восстановление: ошибка теста — $message"
    override val diagEcdsaOk = "ECDSA sign/verify: успех"
    override val diagEcdsaFail = "ECDSA sign/verify: верификация не прошла"
    override fun diagEcdsaError(message: String) = "ECDSA: ошибка — $message"
    override val diagForgeOtherMessage = "Подделка подписи: подпись над ДРУГИМ сообщением была принята!"
    override val diagForgeOtherKey = "Подделка подписи: подпись от ЧУЖОГО ключа была принята!"
    override val diagForgeRejected = "Подделка подписи: обе попытки подмены отклонены"
    override fun diagForgeError(message: String) = "Подделка подписи: ошибка теста — $message"
    override val diagAesOk = "AES-256-GCM round-trip: успех"
    override val diagAesMismatch = "AES-256-GCM: расшифровка не совпала с оригиналом"
    override fun diagAesError(message: String) = "AES-256-GCM: ошибка — $message"
    override val diagGcmTamperMissed = "GCM tamper detection: подмена НЕ обнаружена!"
    override val diagGcmTamperOk = "GCM tamper detection: подмена данных обнаружена"
    override fun diagGcmTamperError(message: String) = "GCM tamper test: ошибка — $message"
    override val diagIvUnique = "IV уникальность: 100/100 уникальных IV (PRNG исправен)"
    override fun diagIvDuplicates(count: Int) = "IV уникальность: дубли ($count/100) — проблема PRNG!"
    override val diagEcdhOk = "ECDH симметрия: оба узла получают одинаковый секрет"
    override val diagEcdhMismatch = "ECDH: секреты не совпали!"
    override fun diagEcdhError(message: String) = "ECDH: ошибка — $message"
    override fun diagMlKemOk(secretBytes: Int, ciphertextBytes: Int) = "ML-KEM-768: encapsulate/decapsulate совпадают ($secretBytes байт секрета, $ciphertextBytes байт ciphertext)"
    override val diagMlKemMismatch = "ML-KEM: расшифрованный секрет не совпал с исходным!"
    override fun diagMlKemError(message: String) = "ML-KEM: ошибка — $message"
    override val diagKdfNondeterministic = "Hybrid KDF: недетерминирован — одинаковый вход дал разный результат!"
    override val diagKdfInsensitive = "Hybrid KDF: изменение классического секрета не повлияло на ключ!"
    override val diagKdfOk = "Hybrid KDF: детерминирован, чувствителен к обоим компонентам (classical + PQ)"
    override fun diagKdfError(message: String) = "Hybrid KDF: ошибка — $message"
    override val diagHybridOk = "Гибридное шифрование (ECDH+ML-KEM+AES-GCM): round-trip успешен"
    override val diagHybridMismatch = "Гибридное шифрование: расшифровка не совпала с оригиналом!"
    override fun diagHybridError(message: String) = "Гибридное шифрование: ошибка — $message"
    override val diagGarbageAccepted = "Расшифровка мусора: мусор расшифровался — не должно было!"
    override fun diagGarbageRejected(exception: String) = "Расшифровка мусора: отклонена ($exception)"
    override fun diagPaddingOk(cipherBytes: Int, textBytes: Int) = "Паддинг: короткое сообщение дополнено (шифротекст $cipherBytes байт против $textBytes байт текста)"
    override fun diagPaddingWeak(cipherBytes: Int, textBytes: Int) = "Паддинг: возможно недостаточен (шифротекст $cipherBytes байт против $textBytes байт текста)"
    override fun diagPaddingError(message: String) = "Паддинг: тест не выполнен — $message"
    override fun diagGroupKeyLength(size: Int) = "Групповой ключ: неверная длина — $size байт (ожидалось 32)"
    override val diagGroupKeyNotRandom = "Групповой ключ: генератор не случаен — два ключа совпали!"
    override val diagGroupKeyOk = "Групповой ключ: генерация (256 бит, случайна) и распределение участнику работают корректно"
    override val diagGroupKeyMemberMismatch = "Групповой ключ: расшифрованный ключ участника не совпал с оригиналом!"
    override fun diagGroupKeyError(message: String) = "Групповой ключ: ошибка — $message"
    override val diagGroupMsgRoundTrip = "Групповые сообщения: round-trip не совпал для одного из тестовых сообщений!"
    override val diagGroupMsgIv = "Групповые сообщения: IV не случаен — два шифротекста одного сообщения совпали!"
    override val diagGroupMsgTamper = "Групповые сообщения: GCM не поймал модификацию группового сообщения!"
    override val diagGroupMsgWrongKey = "Групповые сообщения: сообщение расшифровалось неверным ключом!"
    override val diagGroupMsgOk = "Групповые сообщения: round-trip, случайность IV, tamper-детект и неверный ключ — всё корректно"
    override fun diagGroupMsgError(message: String) = "Групповые сообщения: ошибка — $message"
    override val diagX3dhNoSession = "X3DH-сессия: сессия не установлена на одной из сторон!"
    override val diagX3dhRoundTrip = "X3DH-сессия: round-trip Alice→Bob не совпал!"
    override val diagX3dhReverse = "X3DH-сессия: обратное направление Bob→Alice не работает!"
    override val diagX3dhRatchet = "X3DH-сессия: ratchet не продвигается — одинаковый текст дал одинаковый шифротекст!"
    override val diagX3dhOk = "X3DH-сессия: инициация, двустороннее шифрование и продвижение ratchet работают корректно"
    override fun diagX3dhError(message: String) = "X3DH-сессия: ошибка — $message"
    override val diagOutOfOrderOk = "Out-of-order доставка: все 3 сообщения расшифрованы корректно вне порядка"
    override fun diagOutOfOrderFail(d0: String, d1: String, d2: String) = "Out-of-order доставка: провал (dec0='$d0', dec1='$d1', dec2='$d2')"
    override fun diagOutOfOrderError(message: String) = "Out-of-order доставка: ошибка — $message"
    override fun diagIsolationBroken(text: String) = "Изоляция сессий: посторонняя сессия расшифровала чужой шифротекст: '$text'!"
    override val diagIsolationOk = "Изоляция сессий: посторонний ключ не может расшифровать чужой шифротекст"
    override fun diagIsolationError(message: String) = "Изоляция сессий: ошибка — $message"
    override val diagReplayUnexpected = "Replay-атака: первая доставка вернула неожиданный текст"
    override val diagReplayAccepted = "Replay-атака: повторная доставка того же сообщения расшифровалась снова!"
    override val diagReplayRejected = "Replay-атака: повторное сообщение отклонено (ключ уже использован и удалён)"
    override fun diagReplayError(message: String) = "Replay-атака: ошибка теста — $message"
    override val diagInvalidCurveAccepted = "Invalid Curve Attack: точка не на кривой была ПРИНЯТА!"
    override fun diagInvalidCurveRejected(exception: String) = "Invalid Curve Attack: точка не на кривой отклонена ($exception)"
    override fun diagInvalidCurveError(message: String) = "Invalid Curve Attack: ошибка теста — $message"
    override fun diagPubKeyOk(size: Int) = "EC public key: формат X.509/DER корректен ($size байт)"
    override fun diagPubKeyBadFormat(size: Int) = "EC public key: неожиданный формат ($size байт)"
    override fun diagPubKeyError(message: String) = "EC public key: ошибка декодирования — $message"
    override val diagSmkUnlocked = "SMK: разблокирован — двойное шифрование сообщений активно"
    override val diagSmkLocked = "SMK: не разблокирован — войдите в аккаунт для активации"
    override val diagIntegrityNoDomain = "Целостность: protectionDomain недоступен"
    override val diagIntegrityDev = "Целостность: dev-режим (.class директория) — N/A"
    override fun diagIntegrityRegistered(hash: String) = "Целостность: хэш JAR зарегистрирован ($hash)"
    override fun diagIntegrityUnchanged(hash: String) = "Целостность: JAR не изменён ($hash)"
    override fun diagIntegrityChanged(stored: String, current: String) = "Целостность: ХЭШ ИЗМЕНИЛСЯ! $stored → $current"
    override fun diagIntegrityError(message: String) = "Целостность: ошибка — $message"
    override val diagSecureDeleteOk = "Безопасное удаление: 3-pass overwrite + fsync работает"
    override val diagSecureDeleteFail = "Безопасное удаление: файл не был удалён после wipe"
    override fun diagSecureDeleteError(message: String) = "Безопасное удаление: ошибка — $message"
    override val diagMlockActive = "Подкачка: mlock/VirtualLock активен — SMK заблокирован в RAM"
    override val diagMlockUnavailable = "Подкачка: mlock недоступен — секреты зануляются (SecureMemory), своп не блокирован"
    override val diagScreenCaptureExcluded = "Захват экрана: окно исключено из записи экрана"
    override fun diagScreenCaptureUnprotected(api: String) = "Захват экрана: защита не активна ($api)"
    override val diagKeyloggers = "Кейлоггеры: защита на уровне JVM невозможна — требует OS SELinux/AppArmor"
    override fun diagSandboxActive(name: String) = "Sandboxing: SecurityManager активен ($name)"
    override val diagSandboxNone = "Sandboxing: SecurityManager отсутствует — полные привилегии процесса"
}

object EnStrings : Strings {
    override val cancel = "Cancel"
    override val close = "Close"
    override val save = "Save"
    override val saved = "Saved"
    override val copy = "Copy"
    override val copied = "Copied"
    override val profileShareCode = "Share code"
    override val delete = "Delete"
    override val send = "Send"
    override val confirm = "Confirm"
    override val paste = "Paste"

    override val chatsMyId = "My ID"
    override val chatsProfile = "Profile"
    override val chatsAddContact = "Add contact"
    override val chatsNoContacts = "No contacts"
    override val chatsSearch = "Search"
    override val chatsGroupMembers = { n: Int -> "$n members" }
    override val chatsAddContactTitle = "Add contact"
    override val chatsAddContactHint = "Paste the invite code (bc:…) you got from another user."
    override val chatsInviteLinkLabel = "Invite link"
    override val chatsLoadQrFromFile = "Load QR from file…"
    override val chatsQrDecodeFailed = "Couldn't read a QR code in that file"
    override val chatsInvalidLinkFormat = "Invalid link format"
    override val chatsInvalidOrExpiredLink = "Signature invalid or code expired"
    override val chatsOwnInviteCode = "This is your own account"
    override val serversBuiltInMain = "Main server"
    override fun serversUnnamed(index: Int) = "Server $index"
    override val chatsSavedMessages = "Saved messages"
    override val chatVideoPlaybackFailed = "Could not play this video"
    override val chatsYouPrefix = "You:"
    override val chatsMyInviteTitle = "My invite code"
    override val chatsCreateGroup = "Create group"

    override val profileTitle = "Profile"
    override val profileChangePhoto = "Tap to change photo"
    override val profileSectionIdentity = "Identity"
    override val profileMyInvite = "My invite code"
    override val profileFingerprint = "Fingerprint"
    override val profileSectionServer = "Server"
    override val profileServers = "Servers"
    override val profileServerUrl = "Server URL"
    override val profileServerUrlHint = "Restart the app to apply"
    override val profileAccessCode = "Access code (if the server requires one)"
    override val profileAccessCodeHint = "Only needed to register the first account on a protected server — one-time use"
    override val profileSectionBackup = "Backup"
    override val profileBackupItem = "Export / import backup"
    override val profileBackupHint = "Encrypted copy of your messages and keys"
    override val profileSectionSecurity = "Security"
    override val profileChangePassword = "Change password"
    override val profileTotp = "Two-factor protection (TOTP)"
    override val profileTotpEnabled = "Enabled"
    override val profileTotpDisabled = "Disabled"
    override val profileAutoLock = "Auto-lock"
    override val profileAutoLockOff = "Off"
    override val profileAutoLock5min = "5 minutes"
    override val profileAutoLock15min = "15 minutes"
    override val profileAutoLock30min = "30 minutes"
    override val profileAutoLock1h = "1 hour"
    override val profileExitOnDebugger = "Exit on debugger detection"
    override val profileExitOnDebuggerHint = "Terminate the process on JDWP / Frida"
    override val profileCoverTraffic = "Traffic masking (cover traffic)"
    override val profileCoverTrafficOff = "Off"
    override val profileCoverTrafficModerate = "Moderate (1 packet / 5s)"
    override val profileCoverTrafficAggressive = "Aggressive (1 packet / s)"
    override val profileTorToggle = "Route via Tor"
    override val profileTorToggleHint = "Restart the app to apply. Requires Tor to be running (daemon or Tor Browser) — otherwise the connection won't be established"
    override val profileHideIpCalls = "Hide IP during calls"
    override val profileHideIpCallsHint = "Off: direct call — your contact sees your IP, and the project's own STUN server is queried to connect, which also sees your IP (this used to be Google's). On: relay only — your contact cannot see your IP, but the relay can, and quality may be worse"
    override val profileHideIpCallsFailedNoTurn = "Couldn't start the call: the relay server is unavailable, and this mode doesn't allow a direct connection"
    override val profileDiagnostics = "Security diagnostics"
    override val profileDiagnosticsHint = "Checks cryptography and environment"
    override val profileSectionNotifications = "Notifications"
    override val profileNotificationsEnabled = "Notifications"
    override val profileNotificationsEnabledHint = "Pop up a toast for a new message when the app is minimized or unfocused"
    override val profileNotificationSound = "Notification sound"
    override val profileNotificationSoundHint = "Short chime alongside the toast"
    override val profileSectionAbout = "About"
    override val profileSecurityGuide = "Security guide"
    override val profileSecurityGuideHint = "How the security features work"
    override val profileSourceCode = "Source code (AGPL-3.0)"
    override val profileLanguage = "Language"
    override val profileNotMe = "This isn't me — emergency wipe"
    override val profileCompromised = "I've been compromised"

    override val chatMessagePlaceholder = "Message…"
    override val chatConnectingPlaceholder = "Establishing secure channel…"
    override val chatAttach = "Attach"
    override val chatVoiceOrVideo = "Voice / video (hold to record, tap to switch mode)"
    override val chatKeyboard = "On-screen keyboard"
    override val chatMenu = "Menu"
    override val chatVerifyKey = "Verify key"
    override val chatRestoreConnection = "Restore connection"
    override val chatAutoDeleteMenu = "Auto-delete (this device only)"
    override val chatDisappearMenu = "Disappearing messages (synced with contact)"

    override val chatsActionsTitle = "Chat"
    override val chatsActionMute = "Mute"
    override val chatsActionInfo = "Open info"
    override val chatsActionDelete = "Delete chat"
    override val muteDialogTitle = "Mute notifications"
    override val muteOff = "Don't mute"
    override val mute1h = "For 1 hour"
    override val mute2h = "For 2 hours"
    override val mute5h = "For 5 hours"
    override val mute8h = "For 8 hours"
    override val muteForever = "Forever"
    override val muteStatusOff = "Not muted"
    override val muteStatusForever = "Muted forever"
    override val muteStatusUntil: (String) -> String = { "Muted until $it" }
    override val contactInfoTitle = "Profile"
    override val chatsDeleteTitle = "Delete chat?"
    override val chatsDeleteText: (String) -> String = { "\"$it\" will be deleted. The message history will be deleted too." }
    override val contactInfoNotifications = "Notifications"
    override val muteSoundOnly = "Mute notification sound"
    override val contactInfoSearch = "Search in chat"

    override val profilePanicPassword = "Panic password"
    override val profilePanicPasswordHint = "Password for emergency data deletion"
    override val profilePanicSetTitle = "Panic password"
    override val profilePanicSetInstruction = "How it works:\n① In an emergency, enter this password instead of your real one — all data is permanently destroyed and the app shows a fake messenger.\n② After that, both your real password and the panic password will show the fake messenger — there's no way back."
    override val profilePanicSetLabel = "Enter a password for emergency data deletion"
    override val profilePanicFieldLabel = "Panic password"

    // ─── Security diagnostics (SecurityDiagnostics.kt) ───────────────────
    // Moved out of the screen itself on 2026-11-26: every line of it was a
    // hardcoded Russian literal, so the security self-test printed Russian
    // even with the interface set to English.
    override val diagSectionPlatform = "PLATFORM"
    override val diagSectionCrypto = "CRYPTOGRAPHY"
    override val diagSectionStorage = "STORAGE"
    override val diagSectionRuntime = "RUNTIME"
    override val diagJdwpAttached = "JDWP: debugger attached"
    override val diagJdwpNone = "JDWP: no debugger attached"
    override fun diagProxyDetected(host: String) = "Proxy: detected ($host) — MITM possible"
    override val diagProxyNone = "Proxy: no system proxy configured"
    override val diagFridaOpen = "Frida: port 27042 open — instrumentation possible"
    override val diagFridaClosed = "Frida: port 27042 closed"
    override fun diagVpnActive(name: String) = "VPN: an active VPN adapter is likely ($name) — MITM possible"
    override val diagVpnNone = "VPN: no sign of an active VPN adapter"
    override fun diagVpnError(message: String) = "VPN: could not inspect the network interfaces — $message"
    override fun diagKeypairLoaded(prefix: String) = "EC P-256 keypair: loaded ($prefix…)"
    override val diagKeypairEmpty = "EC P-256 keypair: empty public key"
    override fun diagKeypairError(message: String) = "EC P-256 keypair: error — $message"
    override val diagRegenNA = "Regeneration guard: no keys yet — N/A"
    override val diagRegenStable = "Regeneration guard: a second call did not change the key"
    override val diagRegenChanged = "Regeneration guard: the key CHANGED after re-generation!"
    override fun diagRegenError(message: String) = "Regeneration guard: error — $message"
    override val diagKeystoreNotEc = "Key store: the public key is not an ECPublicKey"
    override val diagKeystoreMismatch = "Key store: the key pair is inconsistent (sign ↔ verify did not match)!"
    override fun diagKeystoreCurve(curve: String) = "Key store: unexpected curve — $curve"
    override val diagKeystoreOk = "Key store: PKCS12 (BEACON.p12), secp256r1, sign↔verify consistent"
    override fun diagKeystoreError(message: String) = "Key store: error — $message"
    override val diagDeleteNotRemoved = "Delete/restore: the key was NOT removed from PKCS12!"
    override val diagDeleteSameKey = "Delete/restore: regeneration returned the same key!"
    override val diagDeleteOldDecrypts = "Delete/restore: a message under the old key decrypted with the NEW key!"
    override val diagDeleteOk = "Delete/restore: deletion, regeneration and invalidation of old messages all work correctly"
    override fun diagDeleteError(message: String) = "Delete/restore: test error — $message"
    override val diagEcdsaOk = "ECDSA sign/verify: success"
    override val diagEcdsaFail = "ECDSA sign/verify: verification failed"
    override fun diagEcdsaError(message: String) = "ECDSA: error — $message"
    override val diagForgeOtherMessage = "Signature forgery: a signature over a DIFFERENT message was accepted!"
    override val diagForgeOtherKey = "Signature forgery: a signature from ANOTHER key was accepted!"
    override val diagForgeRejected = "Signature forgery: both substitution attempts were rejected"
    override fun diagForgeError(message: String) = "Signature forgery: test error — $message"
    override val diagAesOk = "AES-256-GCM round-trip: success"
    override val diagAesMismatch = "AES-256-GCM: the decryption did not match the original"
    override fun diagAesError(message: String) = "AES-256-GCM: error — $message"
    override val diagGcmTamperMissed = "GCM tamper detection: tampering was NOT detected!"
    override val diagGcmTamperOk = "GCM tamper detection: data tampering detected"
    override fun diagGcmTamperError(message: String) = "GCM tamper test: error — $message"
    override val diagIvUnique = "IV uniqueness: 100/100 unique IVs (PRNG healthy)"
    override fun diagIvDuplicates(count: Int) = "IV uniqueness: duplicates ($count/100) — PRNG problem!"
    override val diagEcdhOk = "ECDH symmetry: both ends derive the same secret"
    override val diagEcdhMismatch = "ECDH: the secrets did not match!"
    override fun diagEcdhError(message: String) = "ECDH: error — $message"
    override fun diagMlKemOk(secretBytes: Int, ciphertextBytes: Int) = "ML-KEM-768: encapsulate/decapsulate match ($secretBytes bytes of secret, $ciphertextBytes bytes of ciphertext)"
    override val diagMlKemMismatch = "ML-KEM: the decapsulated secret did not match the original!"
    override fun diagMlKemError(message: String) = "ML-KEM: error — $message"
    override val diagKdfNondeterministic = "Hybrid KDF: not deterministic — the same input produced a different result!"
    override val diagKdfInsensitive = "Hybrid KDF: changing the classical secret did not affect the key!"
    override val diagKdfOk = "Hybrid KDF: deterministic and sensitive to both components (classical + PQ)"
    override fun diagKdfError(message: String) = "Hybrid KDF: error — $message"
    override val diagHybridOk = "Hybrid encryption (ECDH+ML-KEM+AES-GCM): round-trip successful"
    override val diagHybridMismatch = "Hybrid encryption: the decryption did not match the original!"
    override fun diagHybridError(message: String) = "Hybrid encryption: error — $message"
    override val diagGarbageAccepted = "Garbage decryption: garbage decrypted — it should not have!"
    override fun diagGarbageRejected(exception: String) = "Garbage decryption: rejected ($exception)"
    override fun diagPaddingOk(cipherBytes: Int, textBytes: Int) = "Padding: a short message was padded (ciphertext $cipherBytes bytes against $textBytes bytes of text)"
    override fun diagPaddingWeak(cipherBytes: Int, textBytes: Int) = "Padding: possibly insufficient (ciphertext $cipherBytes bytes against $textBytes bytes of text)"
    override fun diagPaddingError(message: String) = "Padding: the test did not run — $message"
    override fun diagGroupKeyLength(size: Int) = "Group key: wrong length — $size bytes (32 expected)"
    override val diagGroupKeyNotRandom = "Group key: the generator is not random — two keys matched!"
    override val diagGroupKeyOk = "Group key: generation (256-bit, random) and distribution to a member work correctly"
    override val diagGroupKeyMemberMismatch = "Group key: the member's decrypted key did not match the original!"
    override fun diagGroupKeyError(message: String) = "Group key: error — $message"
    override val diagGroupMsgRoundTrip = "Group messages: the round-trip did not match for one of the test messages!"
    override val diagGroupMsgIv = "Group messages: the IV is not random — two ciphertexts of the same message matched!"
    override val diagGroupMsgTamper = "Group messages: GCM did not catch a modified group message!"
    override val diagGroupMsgWrongKey = "Group messages: a message decrypted with the wrong key!"
    override val diagGroupMsgOk = "Group messages: round-trip, IV randomness, tamper detection and wrong-key rejection are all correct"
    override fun diagGroupMsgError(message: String) = "Group messages: error — $message"
    override val diagX3dhNoSession = "X3DH session: no session was established on one of the two sides!"
    override val diagX3dhRoundTrip = "X3DH session: the Alice→Bob round-trip did not match!"
    override val diagX3dhReverse = "X3DH session: the reverse direction Bob→Alice does not work!"
    override val diagX3dhRatchet = "X3DH session: the ratchet does not advance — the same text produced the same ciphertext!"
    override val diagX3dhOk = "X3DH session: initiation, two-way encryption and ratchet advance all work correctly"
    override fun diagX3dhError(message: String) = "X3DH session: error — $message"
    override val diagOutOfOrderOk = "Out-of-order delivery: all 3 messages decrypted correctly out of order"
    override fun diagOutOfOrderFail(d0: String, d1: String, d2: String) = "Out-of-order delivery: failed (dec0='$d0', dec1='$d1', dec2='$d2')"
    override fun diagOutOfOrderError(message: String) = "Out-of-order delivery: error — $message"
    override fun diagIsolationBroken(text: String) = "Session isolation: an unrelated session decrypted another session's ciphertext: '$text'!"
    override val diagIsolationOk = "Session isolation: an unrelated key cannot decrypt another session's ciphertext"
    override fun diagIsolationError(message: String) = "Session isolation: error — $message"
    override val diagReplayUnexpected = "Replay attack: the first delivery returned unexpected text"
    override val diagReplayAccepted = "Replay attack: re-delivering the same message decrypted it a second time!"
    override val diagReplayRejected = "Replay attack: the repeated message was rejected (the key was already used and deleted)"
    override fun diagReplayError(message: String) = "Replay attack: test error — $message"
    override val diagInvalidCurveAccepted = "Invalid Curve Attack: a point off the curve was ACCEPTED!"
    override fun diagInvalidCurveRejected(exception: String) = "Invalid Curve Attack: a point off the curve was rejected ($exception)"
    override fun diagInvalidCurveError(message: String) = "Invalid Curve Attack: test error — $message"
    override fun diagPubKeyOk(size: Int) = "EC public key: X.509/DER format is correct ($size bytes)"
    override fun diagPubKeyBadFormat(size: Int) = "EC public key: unexpected format ($size bytes)"
    override fun diagPubKeyError(message: String) = "EC public key: decoding error — $message"
    override val diagSmkUnlocked = "SMK: unlocked — double encryption of messages is active"
    override val diagSmkLocked = "SMK: not unlocked — sign in to activate it"
    override val diagIntegrityNoDomain = "Integrity: protectionDomain is unavailable"
    override val diagIntegrityDev = "Integrity: dev mode (.class directory) — N/A"
    override fun diagIntegrityRegistered(hash: String) = "Integrity: the JAR hash has been registered ($hash)"
    override fun diagIntegrityUnchanged(hash: String) = "Integrity: the JAR is unchanged ($hash)"
    override fun diagIntegrityChanged(stored: String, current: String) = "Integrity: THE HASH CHANGED! $stored → $current"
    override fun diagIntegrityError(message: String) = "Integrity: error — $message"
    override val diagSecureDeleteOk = "Secure deletion: 3-pass overwrite + fsync works"
    override val diagSecureDeleteFail = "Secure deletion: the file was not removed after the wipe"
    override fun diagSecureDeleteError(message: String) = "Secure deletion: error — $message"
    override val diagMlockActive = "Swap: mlock/VirtualLock is active — the SMK is locked in RAM"
    override val diagMlockUnavailable = "Swap: mlock is unavailable — secrets are zeroed (SecureMemory), swap is not blocked"
    override val diagScreenCaptureExcluded = "Screen capture: the window is excluded from screen recording"
    override fun diagScreenCaptureUnprotected(api: String) = "Screen capture: protection is not active ($api)"
    override val diagKeyloggers = "Keyloggers: protection at the JVM level is impossible — it needs OS SELinux/AppArmor"
    override fun diagSandboxActive(name: String) = "Sandboxing: a SecurityManager is active ($name)"
    override val diagSandboxNone = "Sandboxing: no SecurityManager — the process has full privileges"
}

/** Backed by UserStorage.getLanguage()/setLanguage() (already existed,
 *  default "ru", just never wired to anything before this). */
object AppLanguage {
    var code by mutableStateOf(UserStorage.getLanguage())
        private set

    val strings: Strings
        get() = if (code == "en") EnStrings else RuStrings

    fun set(newCode: String) {
        code = newCode
        UserStorage.setLanguage(newCode)
    }

    fun toggle() = set(if (code == "en") "ru" else "en")
}

val LocalStrings = staticCompositionLocalOf<Strings> { RuStrings }
