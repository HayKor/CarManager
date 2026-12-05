# Reminders Device Review Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: use superpowers:subagent-driven-development or superpowers:executing-plans. Track execution with omp `todo`; the checkboxes here describe the steps and are not the progress ledger.

**Goal:** исправить Settings, удержание Garage, индикацию и Snooze, редактор записи и числовой формат уведомлений по результатам проверки на устройстве.

**Architecture:** оставить расчёт статуса в domain, Decompose/MVI — для состояния и навигации, Room — для правил и snooze, WorkManager — для уведомлений. Добавить пакетное наблюдение за статусами Garage и один общий путь отложенных уведомлений для двух точек входа.

**Tech Stack:** Android, Kotlin 2.4.21, Amper, Compose Multiplatform, Decompose 3.6.2, Metro, Room3, WorkManager, JUnit 4.

**Spec:** [Reminders: исправления после проверки на устройстве](../specs/2026-12-05-reminders-review-design.md).

## Global Constraints

- Android only; команды через `./kotlin`. Без новых зависимостей, хранилищ, изменений схемы Room, разрешений или расписания WorkManager.
- `Value` и чистый `Reducer` для состояния, `Flow` для разовых событий, навигация колбэками. Android-операции в app, не в domain. Сверить ссылки экспортируемых символов перед заменой сигнатур.
- Английские строки в `core/resources/composeResources/values/strings.xml`. Группы строк: `cmSegmentShape(index, count)` и `CmSegmentedGap`; закрепить правило в `AGENTS.md`.
- Сохранить приоритеты `Default / Custom / Off`, правила расчёта, логику overrides и интерфейс уведомлений. Не трогать исходный untracked-план `docs/plans/2026-12-04-reminders.md`.
- Баги с существующим покрытием проверять целевыми тестами; добавлять регрессии, только если они ловят наблюдаемый сбой. Интеграционный прогон — Pixel 9 Pro и `./kotlin check`.

## Review Focus

- Отключённое правило после ручной правки интервала не включается, разрешение не запрашивается (1).
- Переход на дальнюю вкладку не пересоздаёт Garage и не сбрасывает поиск или позицию списка (1/6).
- Смена `Custom → Off`, удаление записи или изменение пробега обновляют худший статус только затронутой машины, независимо от фильтра Garage (2).
- Snooze при отказе базы не отменяет уведомление; обработка push и Snooze не оставляет устаревшее уведомление; к истечению кнопка снова доступна (4/6).
- Подтверждение даты возвращает тот же локальный календарный день в зоне не UTC; отмена и сворачивание Next time не сохраняют нетронутый override (5/6).

## Files and ownership

| Задача | Зона |
|---|---|
| 1 | `feature/reminders/src/component/RemindersSettingsContract.kt`, `DefaultRemindersSettingsComponent.kt`, `ReminderRuleEditorState.kt`, `feature/reminders/src/ui/RemindersSettingsScreen.kt`; `app/src/ru/haykor/carmanager/feature/main/{ui/MainScreen.kt,component/MainComponent.kt,component/DefaultMainComponent.kt,component/DefaultMainComponentFactory.kt}`; `app/src/ru/haykor/carmanager/root/{component/RootComponent.kt,component/DefaultRootComponent.kt,ui/RootContent.kt}`; `AGENTS.md`, строки Settings |
| 2 | `core/domain/src/usecase/ObserveGarageReminderLevelsUseCase.kt` (новый), `core/domain/src/repository/ServiceRecordRepository.kt`, `core/data/src/local/dao/ServiceRecordDao.kt`, `core/data/src/repository/DefaultServiceRecordRepository.kt`; `feature/garage/src/{component/DefaultGarageComponent.kt,component/GarageContract.kt,ui/GarageScreen.kt}`; `core/ui/src/CarCard.kt`, общий цвет и иконка предупреждения |
| 3 | `feature/car/src/ui/CarScreen.kt`, `feature/reminders/src/ui/CarRemindersScreen.kt`, `app/src/ru/haykor/carmanager/reminders/ReminderNotifier.kt`, `core/resources/composeResources/values/strings.xml` и иконка срока |
| 4 | `core/domain/src/repository/{ReminderRepository.kt,CarReminderSnoozer.kt}` (второй новый); `core/data/src/{local/dao/ReminderLogDao.kt,repository/DefaultReminderRepository.kt}`; `app/src/ru/haykor/carmanager/reminders/{ReminderRunner.kt,ReminderSnoozer.kt,SnoozeWorker.kt,ReminderNotificationOperations.kt}` (последний новый), `app/src/ru/haykor/carmanager/di/AppGraph.kt`; `feature/car/src/{component/CarContract.kt,component/DefaultCarComponent.kt,ui/CarScreen.kt}`; строка snooze |
| 5 | `feature/serviceEditor/src/ui/ServiceEditorScreen.kt`; `core/design-system/src/{CmCalendarDialog.kt,CmDatePickerDialog.kt,CmDateRangePickerDialog.kt}` (первые два новые) |

Тесты и fixtures перечислены в задачах. Интегрировать в порядке 1–5, где пересекаются `strings.xml`, `CarScreen.kt`, ресурсы бейджа; при параллельной работе разделить эти файлы или ставить задачи в разные волны.

---

### 1. Settings → Reminder rules и удержание вкладок

**Review:** per-task — concurrency (state/Room acknowledgements, overlapping saves).

**Интерфейсы:** `MainComponent.Child.Settings(val onOpenReminderRules: () -> Unit)` и аргумент `onOpenReminderRules` у `MainComponent.Factory.create`. `RemindersSettingsComponent.Factory.create(ctx: ComponentContext, onBack: () -> Unit): RemindersSettingsComponent`. Верхний уровень визуализирует секцию, а существующий компонент правил создаётся только для `Config.ReminderRules` / `RootComponent.Child.ReminderRules`.

- [ ] **Регрессии.** В `app/test/ru/haykor/carmanager/feature/main/component/DefaultMainComponentTest.kt` удержать ссылку Garage, установить запрос, выбрать Settings и вернуться; компонент тот же, запрос неизменен, фабрика Garage не вызвана повторно. В существующих `DefaultRemindersSettingsComponentTest.kt` и `RemindersSettingsReducerTest.kt`: изменение `10_000 → 12_000` у выключенного Oil Change оставляет `enabled=false`; `Toggled(repair, true)` без интервалов не запрашивает разрешение до успешного сохранения и не включает при отмене; сохранение одной строки не меняет соседнюю и не откатывает визуальное состояние после завершения Room-записи.
- [ ] **RED.** `./kotlin test -m app --include-classes 'ru.haykor.carmanager.feature.main.component.DefaultMainComponentTest' --include-classes 'ru.haykor.carmanager.feature.reminders.component.*Settings*'`. Ожидание: пересоздание Garage и/или непрохождение изменённых контрактов.
- [ ] **Навигация.** `childPages` получает `pageStatus` с `RESUMED` для `selectedIndex`, `CREATED` для остальных. `HorizontalPager` оставляет стабильные ключи и saveable-состояние; подтвердить возврат к позиции, не удерживать все Compose-деревья без необходимости. Settings: секция `Reminders` + один `CmNavRow` `Reminder rules`, без `TopAppBar` с `Settings`, соблюсти status-bar insets. Корневой путь `Config.ReminderRules` сериализуется, открывает прежнюю логику на отдельном экране и возвращается в Settings.
- [ ] **Состояние и UI правил.** Разделить обычное редактирование и редактор при включении без интервалов: `ReminderRuleEditorState.enabledOnSave` задаётся текущим `enabled`, при включении без интервалов — `true`. `RemindersSettingsEvent.RuleEnabled` отправляется только после сохранённого перехода off→on. Экран реагирует на событие через `ObserveAsEvents`, проверяет разрешение и сохраняет ссылку на системные настройки. Вывести пять сегментированных строк (`itemsIndexed`, `CmSegmentedGap`), родительский `toggleable` и пассивный `Switch` (`onCheckedChange = null`), независимый `IconButton` Edit. Запись одной категории не отключает остальные. Отразить значение ожидающего переключения до подтверждения наблюдением Room, откатить при ошибке; не ждать scheduler для завершения UI-состояния. Не позволять второму действию по тому же правилу обгонять первое; если пишутся разные правила, упорядочить DB side effects и `scheduler.sync()` без блокировки отображения. Добавить правило о формах в раздел UI `AGENTS.md`.
- [ ] **GREEN.** Повторить целевые тесты, проверить карточки и Back на эмуляторе в задаче 6. Зафиксировать диапазон: `fix(reminders): separate category rules settings and retain tabs`.

### 2. Бейджи Garage от общей доменной оценки

**Интерфейсы:** `ServiceRecordRepository.observeAll(): Flow<List<ServiceRecord>>`, `ServiceRecordDao.observeAll(): Flow<List<ServiceRecordEntity>>`, `ObserveGarageReminderLevelsUseCase.invoke(): Flow<Map<CarId, ReminderLevel>>`, `GarageState.reminderLevels: Map<CarId, ReminderLevel>`, `GarageMutation.ReminderLevelsChanged(val levels: Map<CarId, ReminderLevel>)`, `CarCard(..., reminderLevel: ReminderLevel? = null)`.

- [ ] **Регрессии.** `app/test/ru/haykor/carmanager/core/domain/usecase/ObserveGarageReminderLevelsUseCaseTest.kt`: две машины, Oil Change и более срочная категория на первой; первая имеет `OVERDUE`, вторая `SOON`; `Off` для более срочной категории понижает первую до `SOON`; изменение её пробега или удаление последней записи её категории убирает бейдж при переходе в OK. Второй машине ничто не меняет статус. В `DefaultGarageComponentTest.kt` проверить, что поиск меняет набор карточек, но не теряет статус вернувшейся карточки. Обновить `FakeServiceRecordRepository.kt` и вызовы конструктора.
- [ ] **RED.** `./kotlin test -m app --include-classes 'ru.haykor.carmanager.core.domain.usecase.ObserveGarageReminderLevelsUseCaseTest'`; ожидание: отсутствует пакетный путь.
- [ ] **Наблюдение.** Один поток истории (без join категорий), уже существующие потоки машин, категорий и правил. Один `Clock.now()` на снимок. Сгруппировать записи и правила до обхода машин; брать худший статус из того же `buildReminderStatuses` / `ReminderCalculator`, что у экрана машины, не включать `OK` в результирующую карту. Не привязывать вычисление к debounce или числу отображаемых карточек. Обновлять Garage через reducer независимо от результата поиска. Убрать неиспользуемый параметр `CarRepository` из конструктора Garage при миграции.
- [ ] **Бейдж.** `CarCard` передаёт `reminderLevel` в аватар; Garage — единственный текущий передающий caller. Жёлтый Soon с доступным описанием; красный Overdue с контрастным восклицательным знаком из Compose drawable и доступным описанием; нет бейджа для OK/null. Создать токен жёлтого с контрастной парой для светлой/тёмной темы; Overdue — существующие error-токены. Задать цветовую пару через один общий helper для задачи 3.
- [ ] **GREEN.** Целевой тест выше и `./kotlin test -m app --include-classes 'ru.haykor.carmanager.feature.garage.component.*'`. Зафиксировать диапазон: `feat(reminders): surface severity on garage cards`.

### 3. Чипы на экране машины и числовой формат

**Интерфейсы:** `reminders_km_left`, `reminders_km_overdue`, `reminders_days_left`, `reminders_days_overdue`, `reminders_notification_more` принимают локализованную строку `%1$s`, оба потребителя используют `core.ui.formatNumber(Long): String`.

- [ ] **Repro.** На исходной сборке после включения Oil Change карточка Nissan и `adb -e shell dumpsys notification --noredact` показали `3867 km overdue`; `dumpsys` содержит `android.text` и `android.bigText`. Это RED для формата, повтор не нужен.
- [ ] **UI.** В `ReminderRow` использовать центрирование по вертикали и чип с доступным текстом и иконкой. Для OK — check, Soon — иконка времени и цвет из задачи 2, Overdue — warning и error. Строки `CarRemindersScreen` заменить на сегментированные `CmNavRow` с шевроном, оставить режим и интервал в содержимом и не менять `Default / Custom / Off`.
- [ ] **Формат.** Перевести ресурсы на `%1$s`, форматировать абсолютное значение числа через `formatNumber` во всех call sites, включая `ReminderNotifier.itemDescription`; знак/значение порога, `≈` и уведомительное действие сохранить. Обновить `+N more` тем же способом.
- [ ] **GREEN.** В задаче 6 видны `3,867 km overdue` или другой заведомо четырёхзначный срок с разделителем установленной локали; статус центрирован и читаем на длинной строке; системное уведомление содержит тот же формат. Зафиксировать диапазон: `fix(reminders): clarify car statuses and group reminder numbers`.

### 4. Snooze в приложении и общем канале уведомлений

**Review:** per-task — concurrency (snooze vs. posting to Android).

**Интерфейсы:** `fun interface CarReminderSnoozer { suspend fun snooze(carId: CarId): DataResult<Long, DataError> }`, успех содержит `until`; `ReminderRepository.observeSnoozedUntil(carId: CarId): Flow<Long?>`; `CarIntent.SnoozeClicked`, `CarEvent.SnoozeFailed(val error: DataError)`; существующее `reminders_snooze` и новый ресурс `Snoozed until %1$s`.

- [ ] **Регрессии.** В `DefaultCarComponentTest.kt`: при `OVERDUE` вызов snooze сохраняет срок, отображает его и не скрывает `OVERDUE`; ошибка оставляет кнопку и выдаёт `SnoozeFailed`; если записанный срок истёк, доступно повторное действие. В `DefaultReminderRepositoryTest.kt`: observer выбранного автомобиля видит upsert/clear и не получает срок другой машины; обновить `FakeReminderRepository.kt` и вызовы конструктора Car. Сохранить существующий `ReminderNotificationPlannerTest` для подавления и одной сводки после expiry.
- [ ] **RED.** `./kotlin test -m app --include-classes 'ru.haykor.carmanager.feature.car.component.DefaultCarComponentTest'`; ожидание: отсутствует snooze intent/state.
- [ ] **Общий writer.** Связать существующий Android `ReminderSnoozer` с доменным `CarReminderSnoozer` через Metro, дать обоим входам тот же writer. DAO: `SELECT until FROM reminder_snoozes WHERE carId = :carId`, без изменения схемы. Сериализовать `ReminderRunner.run()` от snapshot до post/cancel и `ReminderSnoozer.snooze()` от upsert до cancel через один `@SingleIn(AppScope::class)` mutex (`ReminderNotificationOperations`). Не отменять notification при ошибке DB. `SnoozeWorker` отражает `DataResult.Failure` как failure. Результат success даёт `clock.now() + 7.days`; обе точки входа используют то же вычисление.
- [ ] **Экран.** `CarState` хранит отдельное состояние snooze через reducer, обрабатывает один запрос за раз. Наблюдать `observeSnoozedUntil` по ID и снять snoozed-состояние локально при истечении без ожидания нового push (заменяемый `transformLatest`/lifecycle timer от инжектируемого `Clock`). Кнопка показывается при `SOON`/`OVERDUE`, исчезает в пользу `Snoozed until …` до истечения, не маскирует статус и не зависит от Android-разрешения. Использовать текущий обработчик UI ошибок и `formatDate`.
- [ ] **GREEN.** Тест Car выше, `./kotlin test -m app --include-classes 'ru.haykor.carmanager.core.domain.reminder.ReminderNotificationPlannerTest'`, `./kotlin test -m app-debug --include-classes 'ru.haykor.carmanager.core.data.repository.DefaultReminderRepositoryTest'`. Проверить приложение и уведомление в задаче 6. Зафиксировать диапазон: `feat(reminders): snooze a car from its reminder section`.

### 5. Next time: раскрытие и диалог даты

**Интерфейсы:** `CmDatePickerDialog(initialDateMillis: Long, confirmLabel: String, dismissLabel: String, onConfirm: (Long) -> Unit, onDismiss: () -> Unit)`; результат — начало выбранного локального календарного дня. Single/range используют общий внутренний layout `CmCalendarDialog`, сохраняя различие в режимах и возвращаемых датах.

- [ ] **Repro.** На исходном APK Next time открывает стандартный M3 `DatePickerDialog`. Существующие тесты `DefaultServiceEditorComponentTest.kt` фиксируют отсутствие нетронутого override, сохранение существующего и reset; не добавлять тест на наличие modifier.
- [ ] **Диалог.** Извлечь общий адаптивный chrome `BasicAlertDialog` / `Surface` / кнопки из `CmDateRangePickerDialog`; тот же диапазонный UI продолжает работать. Single использует M3 `DatePicker` внутри нового `CmDatePickerDialog` и те же преобразования между UTC календаря и локальной датой, без повторного сдвига в `DatePickerField`. Оба поля записи используют общий `DatePickerField`; Cancel не посылает `DatePicked`/`NextDueDatePicked`. Не менять правила валидатора.
- [ ] **Моушен.** Выделить целую нажимаемую строку с ограниченным формой ripple и одним click action для семантики. `AnimatedVisibility` с вертикальным раскрытием/сворачиванием для полей, анимированный поворот шеврона из того же `expanded`. Стабильные горизонтальные размеры под `LookaheadScope`; никакого анимируемого `padding`. Не слать intents при открытии или закрытии поля кроме `NextDueExpanded`.
- [ ] **GREEN.** `./kotlin test -m app --include-classes 'ru.haykor.carmanager.feature.serviceEditor.component.DefaultServiceEditorComponentTest'`. Проверить узкую ширину, оба вида диалогов и смену часового пояса в задаче 6. Зафиксировать диапазон: `fix(reminders): animate next service controls and unify date dialogs`.

### 6. Сквозная проверка Android и финальная проверка

- [ ] Собрать `./kotlin build -m app-debug`; установить свежий APK из build на Pixel 9 Pro (`adb -e install -r`, не очищать пользовательскую БД). Для независимого сценария разрешений использовать изолированное состояние эмулятора; не менять настройки физического устройства.
- [ ] **Settings / tabs:** получить `Reminders → Reminder rules → все пять категорий`, Back на Settings; включить и выключить Oil Change нажатием строки, отдельным Edit изменить выключенное правило без его включения. Открыть категорию без интервалов, Cancel и Save; проверить запрос разрешения после включения и вид баннера при отказе. Записать переключение на видео (или кадрами) и проверить отсутствие скачка соседних строк. Установить фильтр Garage с несколькими результатами, прокрутить, уйти напрямую в Settings и вернуться: тот же фильтр и позиция без пустого кадра.
- [ ] **Сроки / Garage / push / Snooze:** одна машина OK, другая Soon, третья Overdue, или заставить одну пройти все три порога. Сравнить статусы Garage и машины, сменить mode на Off и вернуть Default, проверить локальный формат четырёхзначного значения в UI и `android.bigText`. Проверить, что `Snooze 7 days` на экране машины снимает её системное уведомление и не скрывает `Overdue`; инициировать ещё одну проверку и убедиться, что уведомление не восстановилось. Пройти действие на самом уведомлении для другой машины, открыть её и увидеть срок Snooze. Отдельно проверить tap уведомления и Back, не ожидать реального семь дней — expiry закрыт детерминированным тестом.
- [ ] **Редактор:** раскрыть/свернуть Next time, проверить ограничение ripple и анимацию в записи экрана. Открыть date picker Next time, подтвердить день в зоне не UTC, проверить отображение и повторное открытие, отменить вторую правку и убедиться, что дата не изменилась. Проверить обе даты записи, узкий экран и диапазонный picker Search после изменения общей оболочки. Добавить запись без override и обновить оставшееся напоминание.
- [ ] Запустить `./kotlin check`, получить `Build successful`; если проверка не проходит, обработать конкретный сбой до отчёта. По итогам — результаты выполненных сценариев и явные ограничения. Для запрошенных коммитов использовать `eval commit`, не `git add`/`git commit`.
