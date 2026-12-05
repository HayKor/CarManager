# Reminders Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Добавить напоминания о сервисе: правила «км и/или месяцы» на трёх уровнях, статусы OK / Soon / Overdue на экране машины и push-сводку по машине с snooze.

**Architecture:** Чистый доменный калькулятор считает статусы из `Car`, `ServiceRecord`, `ReminderRule` и `Clock`; статусы не хранятся. Room v3 добавляет правила, лог уведомлений и snooze. Android-слой на WorkManager раз в сутки считает переходы, пишет лог и обновляет одну сводку на carId. UI — Decompose/MVI: новая вкладка Settings, блок на экране машины, экран правил машины и секция «Next time» в редакторе записи.

**Tech Stack:** Kotlin 2.4.21, Amper, Compose Multiplatform, Decompose 3.6.2, Metro, Room3 3.0.3, WorkManager 2.12.0, kotlinx-datetime, JUnit4 + kotlin.test.

**Spec:** `/home/arthur/Obsidian/01_Projects/CarManager/Plans/reminders-implementation-plan.md` (черновик). Решения, принятые в интервью, и уточнения ниже являются обязательной частью этого плана.

## Global Constraints

- Только Amper: никаких `settings.gradle*` / `build.gradle*`, `./kotlin`, не `./gradlew`.
- MVI + Decompose: `Value<T>` для состояния, `Flow<Event>` для one-shot, чистый `Reducer`; без ViewModel/Navigation-Compose/Hilt/Koin.
- `core/domain` без Android, Room, Compose, Decompose. `Clock` инжектится, не вызывается из domain/data/feature.
- Все пользовательские строки — в `core/resources/composeResources/values/strings.xml`; в том числе текст уведомлений и кнопок.
- Room: версия 3, явная миграция 2→3, `exportSchema = true`; destructive fallback не добавлять. Существующие машины и записи должны выжить.
- `minSdk 26`, `targetSdk 36`; `POST_NOTIFICATIONS` запрашивается только на API 33+.
- WorkManager только 2.12.0; точные alarm-разрешения не добавлять. Допустим сдвиг периодической работы на часы.
- Все новые модули добавляются в `project.yaml`; `feature/*` не зависит от другого `feature/*`.
- Финальная проверка — `./kotlin check`.

## Product Decisions (fixed in interview)

| Тема | Решение |
|---|---|
| Где настраивать дефолты | Третья вкладка **Settings**. |
| Стартовые правила | Интервалы предзаполнены, но все правила **выключены**. Включение запрашивает `POST_NOTIFICATIONS`. |
| Дефолтные интервалы | Oil Change 10 000 км / 6 мес; Scheduled Maintenance 15 000 / 12 мес; Brake Service 30 000 / 24 мес; Tire Replacement и Repair — без интервалов. |
| Блок на экране машины | Только активные: включённое правило + хотя бы одна запись. Пустой блок скрыт. Вход в правила машины — в overflow топбара (и в заголовке блока, когда он виден). |
| Правила машины | Отдельный экран со всеми категориями: `Default` / `Custom` / `Off`. Custom — полная замена дефолта, пустое измерение выключено. |
| Next time у записи | Свёрнутая секция. Абсолютные значения сохраняются только если пользователь изменил поле; иначе `null` и запись следует правилу. Одноразовый срок требует включённого правила. |
| Обновление пробега | Быстрый диалог с карточки пробега: `mileage` + `mileageUpdatedAt = today`. |
| Push | Сводка **на машину**, один notification id на carId; лог переходов — по паре машина+категория. |
| Переходы | OK→Soon, Soon→Overdue, OK→Overdue, первая оценка Soon/Overdue. Повтора на том же уровне нет. |
| Snooze | `Snooze 7 days` откладывает всю машину, включая новые переходы; после истечения — одна актуальная сводка. |
| Действия push | Только `Snooze 7 days`. `Add record` не добавляем. Тап открывает экран машины. |
| Время проверки | PeriodicWork 24 ч с initial delay до ближайших 10:00 локального времени. |
| Разрешение отклонено | In-app статусы работают; показываем баннер «Notifications off» с переходом в системные настройки. |
| Порог Soon | 10% эффективного интервала по каждому измерению: `remaining <= 10%` — Soon, `remaining <= 0` — Overdue. |
| Экстраполяция пробега | Точки за 12 месяцев, минимум 2 точки и ≥30 дней между крайними, положительный темп. Иначе только фактический `car.mileage`. Оценка помечается «≈». |
| Anchor | Последняя запись категории по `date`; tie-break `createdAt`, затем `id`. |
| Категории | Пять существующих, без создания/переименования. |
| Категории ↔ дефолты | Сопоставление `ReminderDefaults` по `ServiceCategory.name` (5 фиксированных имён). |
| Статус на границе суток | Не пересчитывается ровно в полночь; актуализируется при следующем изменении/проверке (MVP). |
| Язык | Английский, как остальные строки приложения. |

## Review Focus

- Миграция существующей v2 БД не теряет машины/записи; `mileageUpdatedAt` заполняется датой последней записи; схема совпадает с Room. Тест — Task 3.
- Приоритет правил: car `Off` не должен проваливаться в category default; car `Custom` работает при выключенном дефолте. Тесты — Task 1, Task 6.
- Ложная «просрочка» из-за старого пробега: без темпа нет оценки; оценка помечается «≈»; ручное понижение не даёт отрицательный темп. Тесты — Task 2.
- Спам уведомлений: одно на машину за переход, без повторов; snooze глушит новые переходы; при отказе в разрешении лог не пишется. Тесты — Task 6.
- Границы и конец месяца: ровно 10% — Soon, ровно 0 — Overdue, 31 Aug + 6 months. Тесты — Task 2.
- `CarEntity.mileageUpdatedAt` в `CarDao.searchCarsAndRecords`: забытый `car_mileageUpdatedAt` в SELECT ломает маппинг поиска. Существующие search-тесты — Task 3.
- Per-record override не «замораживает» правило, пока поле не изменено; смена категории сбрасывает override. Тесты — Task 11.

## File Structure

```
core/domain/src/
  model/ReminderRule.kt                 ReminderRule, ReminderLevel, ReminderStatus, MileagePoint
  model/ReminderNotification.kt         ReminderLog, ReminderSnooze, ReminderNotification(Item), ReminderPlan
  reminder/ReminderCalculator.kt        resolveRule, estimateRate, anchorOf, calculate
  reminder/ReminderNotificationPlanner.kt
  repository/ReminderRuleRepository.kt
  repository/ReminderRepository.kt      snapshot + apply + snooze
  repository/ReminderScheduler.kt       interface, implemented in app
  usecase/ObserveCarRemindersUseCase.kt
  usecase/CheckRemindersUseCase.kt
  usecase/UpdateCarMileageUseCase.kt
  usecase/SaveReminderRuleUseCase.kt
  model/Car.kt                          + mileageUpdatedAt
  model/ServiceRecord.kt                + nextDueKm / nextDueDate
  model/ServiceRecordDraft.kt           + nextDueKm / nextDueDate
  model/ServiceRecordFormInput.kt       + nextDueKm / nextDueDate, RecordField additions
  model/FieldError.kt                   + next-due errors
  error/ReminderRuleError.kt
  usecase/SaveServiceRecordUseCase.kt    pass newCarMileageAt
  repository/ServiceRecordRepository.kt  signature + date
  repository/CarRepository.kt            updateMileage

core/data/src/
  local/entity/reminder/ReminderCategoryRuleEntity.kt
  local/entity/reminder/ReminderCarRuleEntity.kt
  local/entity/reminder/ReminderLogEntity.kt
  local/entity/reminder/ReminderSnoozeEntity.kt
  local/dao/ReminderRuleDao.kt
  local/dao/ReminderLogDao.kt
  local/entity/car/CarEntity.kt          + mileageUpdatedAt
  local/entity/service/ServiceRecordEntity.kt + nextDueKm / nextDueDate
  local/migration/Migrations.kt           MIGRATION_2_3
  local/AppDatabase.kt                   version 3, new entities/DAOs
  local/dao/CarDao.kt                    get/getAll/updateMileage/search SELECT
  local/dao/ServiceRecordDao.kt          getAll, setCarMileage with date
  local/dao/ServiceCategoryDao.kt        getAll
  mapper/ReminderMappers.kt
  mapper/CarMappers.kt                   mileageUpdatedAt
  mapper/ServiceRecordMappers.kt         nextDue fields
  model/CarUpdate.kt                     + mileageUpdatedAt
  model/ServiceRecordUpdate.kt           + nextDue fields
  repository/DefaultCarRepository.kt     create/update/updateMileage dates
  repository/DefaultServiceRecordRepository.kt
  repository/DefaultReminderRuleRepository.kt
  repository/DefaultReminderRepository.kt

feature/reminders/ (new module)
  src/component/RemindersSettingsContract.kt
  src/component/DefaultRemindersSettingsComponent.kt
  src/component/CarRemindersContract.kt
  src/component/DefaultCarRemindersComponent.kt
  src/component/ReminderRuleEditorState.kt
  src/ui/RemindersSettingsScreen.kt
  src/ui/CarRemindersScreen.kt
  src/ui/ReminderRuleDialog.kt

feature/car/src/
  component/CarContract.kt               reminders section + mileage dialog
  component/DefaultCarComponent.kt       new use cases + scheduler + callback
  component/CarComponent.kt              factory callback
  ui/CarScreen.kt                        block, dialog, overflow entry

feature/serviceEditor/src/
  component/ServiceEditorContract.kt     nextDue state/intents
  component/DefaultServiceEditorComponent.kt
  ui/ServiceEditorScreen.kt              "Next time" section

feature/carEditor/src/component/DefaultCarEditorComponent.kt
  requestImmediateCheck after a successful save

app/src/ru/haykor/carmanager/
  di/AppGraph.kt                         + reminderRunner / reminderSnoozer
  ReminderDefaults.kt                    seed-name -> intervals
  reminders/WorkManagerReminderScheduler.kt
  reminders/ReminderWorker.kt
  reminders/SnoozeWorker.kt
  reminders/ReminderActionReceiver.kt
  reminders/ReminderRunner.kt
  reminders/ReminderSnoozer.kt
  reminders/ReminderNotifier.kt
  reminders/ReminderChannel.kt
  reminders/ReminderStartupTask.kt
  MainActivity.kt                        notification deep link
  root/component/RootComponent.kt        + CarReminders + openCar
  root/component/DefaultRootComponent.kt
  root/ui/RootContent.kt
  feature/main/component/*                Settings tab
  feature/main/ui/MainScreen.kt

app-debug / app-release
  src/AndroidManifest.xml                POST_NOTIFICATIONS, receiver, singleTop
  src/.../DatabaseSeeder.kt              defaults + mileage dates
  src/.../ReleaseDatabaseSeeder.kt       defaults

core/resources/composeResources/values/strings.xml
libs.versions.toml
project.yaml
app/module.yaml
```

---

### Task 1: Domain rule resolution and mileage rate

**Files:**
- Create: `core/domain/src/model/ReminderRule.kt`
- Create: `core/domain/src/reminder/ReminderCalculator.kt`
- Create: `app/test/ru/haykor/carmanager/core/domain/reminder/ReminderRuleResolverTest.kt`
- Create: `app/test/ru/haykor/carmanager/core/domain/reminder/ReminderRateTest.kt`
- Modify: `core/domain/src/model/Car.kt` (+ `mileageUpdatedAt: Long? = null`)
- Modify: `core/domain/src/model/ServiceRecord.kt` (+ `nextDueKm: Long? = null`, `nextDueDate: Long? = null`)

**Interfaces:**
- Produces:
```kotlin
data class ReminderRule(
    val categoryId: ServiceCategoryId,
    val carId: CarId?,        // null = category default
    val intervalKm: Long?,
    val intervalMonths: Int?,
    val enabled: Boolean,
)

enum class ReminderLevel { OK, SOON, OVERDUE }

data class MileagePoint(val date: LocalDate, val mileage: Long)

object ReminderCalculator {
    fun resolveRule(categoryId: ServiceCategoryId, carId: CarId, rules: List<ReminderRule>): ReminderRule?
    fun estimateRate(points: List<MileagePoint>, today: LocalDate): Double?   // km/day
    fun anchorOf(records: List<ServiceRecord>, categoryId: ServiceCategoryId, zone: TimeZone): ServiceRecord?
}
```
- `Car` and `ServiceRecord` get nullable fields with defaults so existing constructors and tests keep compiling.
- `resolveRule`: car rule wins; a car rule with `enabled = false` is returned, **not** replaced by the category rule; the caller checks `enabled`. Category rule likewise.
- `estimateRate`: keep points in `[today - 12 months, today]`; dedupe by date taking the maximum mileage; require ≥2 points, ≥30 days between the oldest and newest, and a positive rate; return `(newest.mileage - oldest.mileage) / days`, else `null`. `calculate` builds the points and, for a same-date record and car point, uses the car point (the current odometer statement).
- `anchorOf`: filter by category; max `date`, tie by `createdAt`, then `id.value`. The `zone` parameter is unused (`date` compares epoch millis); drop it from the signature.

- [ ] **Step 1: Write the failing resolver/rate tests**

```kotlin
class ReminderRuleResolverTest {
    @Test fun `car rule wins over category rule`()
    @Test fun `disabled car rule does not fall back to category`()
    @Test fun `disabled category rule is returned for the caller to reject`()
    @Test fun `no rule returns null`()
}

class ReminderRateTest {
    @Test fun `rate uses oldest and newest points inside twelve months`() {
        // 2026-01-01: 100_000; 2026-04-11: 110_000 (100 days); today 2026-06-15 -> 100 km/day
        assertEquals(100.0, ReminderCalculator.estimateRate(points, LocalDate(2026, 6, 15))!!, 0.001)
    }
    @Test fun `fewer than two points yields null`()
    @Test fun `points less than thirty days apart yield null`()
    @Test fun `negative rate yields null`()
    @Test fun `future points are ignored`()
    @Test fun `same-day duplicate keeps the maximum mileage`()
    @Test fun `points older than twelve months are ignored`()
}
```

- [ ] **Step 2: Run resolver/rate tests; expect compile failure**

Run: `./kotlin test -m app --include-classes 'ru.haykor.carmanager.core.domain.reminder.ReminderRuleResolverTest'`
Expected: FAIL — `ReminderRule` / `ReminderCalculator` unresolved.

- [ ] **Step 3: Implement model and calculator functions**

Use `kotlinx.datetime.LocalDate`, `TimeZone`, `DateTimeUnit`, `minus`/`plus`. `estimateRate` takes `kotlin.time.Duration`/`DateTimeUnit.DAY` for the day span. Do not use Android APIs.

- [ ] **Step 4: Run resolver/rate tests**

Run: `./kotlin test -m app --include-classes 'ru.haykor.carmanager.core.domain.reminder.*'`
Expected: PASS.

- [ ] **Step 5: Commit**

```bash
git add core/domain/src/model/ReminderRule.kt core/domain/src/reminder/ReminderCalculator.kt \
  core/domain/src/model/Car.kt core/domain/src/model/ServiceRecord.kt \
  app/test/ru/haykor/carmanager/core/domain/reminder
git commit -m "feat(reminders): add rule resolution and mileage rate"
```

---

### Task 2: Domain status calculation

**Files:**
- Modify: `core/domain/src/model/ReminderRule.kt` (+ `ReminderStatus`)
- Modify: `core/domain/src/reminder/ReminderCalculator.kt` (+ `calculate`)
- Create: `app/test/ru/haykor/carmanager/core/domain/reminder/ReminderStatusTest.kt`

**Interfaces:**
- Produces:
```kotlin
data class ReminderStatus(
    val category: ServiceCategory,
    val rule: ReminderRule,
    val anchor: ServiceRecord,
    val level: ReminderLevel,
    val dueKm: Long?,
    val remainingKm: Long?,
    val dueDate: Long?,          // epoch millis at local start of day
    val remainingDays: Long?,
    val currentMileage: Long,
    val isMileageEstimated: Boolean,
)

object ReminderCalculator {
    fun calculate(
        category: ServiceCategory,
        rule: ReminderRule,
        anchor: ServiceRecord,
        car: Car,
        records: List<ServiceRecord>,
        today: LocalDate,
        zone: TimeZone,
    ): ReminderStatus?
}
```
- Returns `null` if `rule.enabled == false`, both intervals are `null`, or no usable due point exists.
- Due km: `anchor.nextDueKm ?: anchor.atMileage + intervalKm`, only when `intervalKm != null`. Due date: `anchor.nextDueDate ?: anchor.date.plusMonths(intervalMonths)`, only when `intervalMonths != null`. Overrides are per-field.
- Effective interval for the 10% threshold = `dueKm - anchor.atMileage` (km) and `dueDate.date - anchor.date.date` (days); if ≤0, threshold 0.
- Current mileage: if `car.mileageUpdatedAt != null`, `today > updatedDate`, and `estimateRate(...)` is positive, use `car.mileage + rate * days` rounded; `isMileageEstimated = true`. Otherwise `car.mileage` and `false`.
- Level per dimension: `remaining <= 0` → OVERDUE; `remaining <= interval * 0.1` → SOON; else OK. Overall level = worst dimension.
- `remainingKm`/`remainingDays` may be negative.

- [ ] **Step 1: Write failing status tests**

Cover the draft §6 matrix with exact dates and values:

```kotlin
class ReminderStatusTest {
    @Test fun `mileage only - exactly ten percent left is Soon`()      // 109_000 of 100_000+10_000
    @Test fun `mileage only - exactly zero left is Overdue`()           // 110_000
    @Test fun `date only - six months and eighteen days`()              // 31 Jan + 6 = 31 Jul
    @Test fun `both dimensions - worst level wins`()
    @Test fun `nextDueKm overrides only the mileage dimension`()        // date still from rule
    @Test fun `nextDueDate overrides only the date dimension`()
    @Test fun `override threshold uses the effective gap`()             // nextDueKm 120_000 -> 20% gap
    @Test fun `month end plus six months clamps to the last day`()      // 2026-08-31 -> 2027-02-28
    @Test fun `null mileageUpdatedAt uses the actual mileage`()
    @Test fun `estimated mileage is used and flagged`()
    @Test fun `fewer than two rate points disables estimation`()
    @Test fun `manually lowered mileage does not produce a negative rate`()
    @Test fun `same-date record and car point use the car point`()
    @Test fun `disabled rule returns null`()
    @Test fun `rule without intervals returns null`()
    @Test fun `anchor selection prefers the latest date then createdAt`()
}
```

- [ ] **Step 2: Run status tests; expect compile failure**

Run: `./kotlin test -m app --include-classes 'ru.haykor.carmanager.core.domain.reminder.ReminderStatusTest'`
Expected: FAIL — `ReminderStatus` / `calculate` unresolved.

- [ ] **Step 3: Implement `calculate` and `ReminderStatus`**

Use `Instant.fromEpochMilliseconds(...).toLocalDateTime(zone).date`; write due date back with `date.atStartOfDayIn(zone).toEpochMilliseconds()`. Use `plus(intervalMonths, DateTimeUnit.MONTH)`.

- [ ] **Step 4: Run all domain reminder tests**

Run: `./kotlin test -m app --include-classes 'ru.haykor.carmanager.core.domain.reminder.*'`
Expected: PASS.

- [ ] **Step 5: Commit**

```bash
git add core/domain/src/model/ReminderRule.kt core/domain/src/reminder/ReminderCalculator.kt \
  app/test/ru/haykor/carmanager/core/domain/reminder/ReminderStatusTest.kt
git commit -m "feat(reminders): add pure status calculator"
```

---

### Task 3: Room schema v3, entities, DAOs, migration

**Review:** per-task — data migration

**Files:**
- Create: `core/data/src/local/entity/reminder/ReminderCategoryRuleEntity.kt`
- Create: `core/data/src/local/entity/reminder/ReminderCarRuleEntity.kt`
- Create: `core/data/src/local/entity/reminder/ReminderLogEntity.kt`
- Create: `core/data/src/local/entity/reminder/ReminderSnoozeEntity.kt`
- Create: `core/data/src/local/dao/ReminderRuleDao.kt`
- Create: `core/data/src/local/dao/ReminderLogDao.kt`
- Modify: `core/data/src/local/entity/car/CarEntity.kt`
- Modify: `core/data/src/local/entity/service/ServiceRecordEntity.kt`
- Modify: `core/data/src/local/dao/CarDao.kt` (search SELECT + `get`/`getAll`/`updateMileage`)
- Modify: `core/data/src/local/dao/ServiceRecordDao.kt` (`getAll`, `setCarMileage` date)
- Modify: `core/data/src/local/dao/ServiceCategoryDao.kt` (`getAll`)
- Modify: `core/data/src/local/AppDatabase.kt`
- Modify: `core/data/src/local/di/DatabaseModule.kt`
- Modify: `core/data/src/local/migration/Migrations.kt`
- Create: `app-debug/test/ru/haykor/carmanager/core/data/local/migration/Migration2To3Test.kt`
- Create: `app-debug/test/ru/haykor/carmanager/core/data/local/dao/ReminderDaoTest.kt`

**Interfaces:**
```kotlin
@Entity(tableName = "reminder_category_rules", foreignKeys = [...])
data class ReminderCategoryRuleEntity(
    @PrimaryKey val categoryId: ServiceCategoryId,
    val intervalKm: Long?,
    val intervalMonths: Int?,
    val enabled: Boolean,
)

@Entity(tableName = "reminder_car_rules", primaryKeys = ["carId", "categoryId"], indices = [Index("categoryId")], foreignKeys = [...])
data class ReminderCarRuleEntity(val carId: CarId, val categoryId: ServiceCategoryId, ...)

@Entity(tableName = "reminder_logs", primaryKeys = ["carId", "categoryId"], indices = [Index("categoryId"), Index("anchorRecordId")], foreignKeys = [...])
data class ReminderLogEntity(val carId: CarId, val categoryId: ServiceCategoryId, val anchorRecordId: ServiceRecordId, val lastLevel: String)

@Entity(tableName = "reminder_snoozes", foreignKeys = [...])
data class ReminderSnoozeEntity(@PrimaryKey val carId: CarId, val until: Long)

@Dao interface ReminderRuleDao { ... }
@Dao abstract class ReminderLogDao { ... }
```
- Two rule tables avoid SQLite `UNIQUE(categoryId, NULL)` duplicating category defaults. `ReminderCategoryRuleDao` has `@Insert(onConflict = IGNORE)` for seeding and `@Insert(onConflict = REPLACE)` for user edits.
- FKs: rules → car/category `CASCADE`; log → car `CASCADE`, category `CASCADE`, anchor record `CASCADE`; snooze → car `CASCADE`.
- `CarEntity` + `mileageUpdatedAt: Long? = null`; `ServiceRecordEntity` + `nextDueKm: Long? = null`, `nextDueDate: Long? = null`.
- `CarDao.searchCarsAndRecords` must select `c.mileageUpdatedAt AS car_mileageUpdatedAt`; otherwise the `@Embedded CarEntity` mapping breaks.
- `ServiceRecordDao.setCarMileage(carId, mileage, mileageAt)` sets both `mileage` and `mileageUpdatedAt`; `insertWithCarMileage`/`updateWithCarMileage` take `newCarMileageAt`.
- Migration SQL (exact order):

```sql
ALTER TABLE cars ADD COLUMN mileageUpdatedAt INTEGER
ALTER TABLE service_records ADD COLUMN nextDueKm INTEGER
ALTER TABLE service_records ADD COLUMN nextDueDate INTEGER
CREATE TABLE reminder_category_rules (...)
CREATE TABLE reminder_car_rules (...)
CREATE INDEX index_reminder_car_rules_categoryId ...
CREATE TABLE reminder_logs (...)
CREATE INDEX index_reminder_logs_categoryId ...
CREATE INDEX index_reminder_logs_anchorRecordId ...
CREATE TABLE reminder_snoozes (...)
UPDATE cars SET mileageUpdatedAt = (SELECT MAX(date) FROM service_records WHERE service_records.carId = cars.id)
```
Use `IF NOT EXISTS` for tables/indexes and the exact Room column affinities/FK actions (`ON UPDATE NO ACTION ON DELETE CASCADE`). `intervalMonths` is nullable.

- [ ] **Step 1: Write the failing migration test**

Create a temp v2 DB with `cars`, `service_records`, `service_categories`; insert one car with two records (dates `2026-01-01`, `2026-03-01`) and one car without records. Run `MIGRATION_2_3.migrate(connection)` in `runBlocking`. Assert:
- `PRAGMA table_info(cars)` contains `mileageUpdatedAt`; record columns exist.
- All four new tables exist.
- First car's `mileageUpdatedAt == 2026-03-01`; second is NULL.
- New record columns are NULL.
- Insert a log and snooze; delete the anchor record → log row is gone; delete the car → rule/log/snooze rows are gone. Enable `PRAGMA foreign_keys = ON` before the deletes; otherwise SQLite does not cascade.

Use `BundledSqliteNative.install()` in `@Before`, a temp file, and cleanup in `finally`.

- [ ] **Step 2: Run migration test; expect compile failure**

Run: `./kotlin test -m app-debug --include-classes 'ru.haykor.carmanager.core.data.local.migration.Migration2To3Test'`
Expected: FAIL — `MIGRATION_2_3` unresolved.

- [ ] **Step 3: Implement entities, DAOs, migration, version bump**

`AppDatabase(version = 3)` adds the four entities and `reminderRuleDao()` / `reminderLogDao()`. `DatabaseModule` adds `MIGRATION_2_3` and DAO providers. `ReminderLogDao.apply` is `@Transaction` and takes upserts/deletes/snooze clears.

- [ ] **Step 4: Run migration and DAO tests**

Run: `./kotlin test -m app-debug --include-classes 'ru.haykor.carmanager.core.data.local.migration.Migration2To3Test'`
Run: `./kotlin test -m app-debug --include-classes 'ru.haykor.carmanager.core.data.local.dao.ReminderDaoTest'`
Expected: PASS.

- [ ] **Step 5: Run the existing search tests**

Run: `./kotlin test -m app-debug --include-classes 'ru.haykor.carmanager.core.data.local.dao.CarDaoSearch*'`
Expected: PASS; this catches the missing `car_mileageUpdatedAt` SELECT alias.

- [ ] **Step 6: Commit**

```bash
git add core/data/src/local core/data/src/local/di app-debug/test/ru/haykor/carmanager/core/data/local
git commit -m "feat(reminders): add room v3 schema and migration"
```

---

### Task 4: Car/record persistence, mileage dates, quick update use case

**Files:**
- Modify: `core/data/src/mapper/CarMappers.kt`
- Modify: `core/data/src/mapper/ServiceRecordMappers.kt`
- Modify: `core/data/src/model/CarUpdate.kt`
- Modify: `core/data/src/model/ServiceRecordUpdate.kt`
- Modify: `core/data/src/local/dao/CarDao.kt` (if not completed in Task 3)
- Modify: `core/data/src/repository/DefaultCarRepository.kt`
- Modify: `core/data/src/repository/DefaultServiceRecordRepository.kt`
- Modify: `core/domain/src/repository/CarRepository.kt`
- Modify: `core/domain/src/repository/ServiceRecordRepository.kt`
- Modify: `core/domain/src/model/ServiceRecordDraft.kt` (+ `nextDueKm: Long? = null`, `nextDueDate: Long? = null`)
- Modify: `core/domain/src/usecase/SaveServiceRecordUseCase.kt`
- Create: `core/domain/src/usecase/UpdateCarMileageUseCase.kt`
- Create: `app/test/ru/haykor/carmanager/core/domain/usecase/UpdateCarMileageUseCaseTest.kt`
- Modify: `app/test/ru/haykor/carmanager/core/domain/usecase/SaveServiceRecordUseCaseTest.kt`
- Modify: `app/test/ru/haykor/carmanager/core/domain/fixtures/FakeCarRepository.kt`
- Modify: `app/test/ru/haykor/carmanager/core/domain/fixtures/FakeServiceRecordRepository.kt`
- Create: `app-debug/test/ru/haykor/carmanager/core/data/repository/DefaultCarRepositoryTest.kt`

**Interfaces:**
- `CarRepository` adds `suspend fun updateMileage(id: CarId, mileage: Long): EmptyResult<DataError>`.
- `ServiceRecordRepository.createWithMileage` / `updateWithMileage` gain `newCarMileageAt: Long?` (the record date). `SaveServiceRecordUseCase` passes `draft.date` whenever `newCarMileage != null`.
- `DefaultCarRepository.create` sets `mileageUpdatedAt = now` and `updatedAt = now`.
- `DefaultCarRepository.update`: load the current entity; if `draft.mileage != current.mileage`, set `mileageUpdatedAt = now`; otherwise keep the existing date. Return failure if the car is gone.
- `DefaultCarRepository.updateMileage`: DAO `UPDATE cars SET mileage=:mileage, mileageUpdatedAt=:at, updatedAt=:at WHERE id=:id`; 0 rows → `DataError.Local.Unknown`.
- `UpdateCarMileageUseCase`:
```kotlin
@Inject
class UpdateCarMileageUseCase(private val cars: CarRepository) {
    suspend operator fun invoke(id: CarId, mileage: Long): EmptyResult<DataError>
}
```
- Mappers carry `mileageUpdatedAt`, `nextDueKm`, `nextDueDate`.
- `ServiceRecordDraft.toEntity` / `toUpdate` and `ServiceRecordEntity.toDomain` map new fields.

- [ ] **Step 1: Write failing repository/use-case tests**

`UpdateCarMileageUseCaseTest`: delegates to `CarRepository.updateMileage(id, 123_456)`.
`SaveServiceRecordUseCaseTest`: when the saved record raises car mileage, the fake receives `newCarMileageAt == draft.date`; with `KEEP_CAR`/no raise it receives `null`.
`DefaultCarRepositoryTest` (in-memory Room; `app-debug` tests cannot see `app/test` fixtures, so add a local `FixedClock` in `app-debug/test`):
- `create` stores `mileageUpdatedAt == now`.
- `update` with a different mileage stores `now`.
- `update` with the same mileage keeps the old `mileageUpdatedAt`.
- `updateMileage` stores the value and `today`.

- [ ] **Step 2: Run tests; expect compile failure**

Run: `./kotlin test -m app --include-classes 'ru.haykor.carmanager.core.domain.usecase.UpdateCarMileageUseCaseTest'`
Run: `./kotlin test -m app-debug --include-classes 'ru.haykor.carmanager.core.data.repository.DefaultCarRepositoryTest'`
Expected: FAIL — new signatures unresolved.

- [ ] **Step 3: Implement mappings, repository methods, use case**

Keep `safeCall`; do not catch `CancellationException` manually. Update every `when` and fake that implements the changed interfaces.

- [ ] **Step 4: Run the changed tests**

Run: `./kotlin test -m app --include-classes 'ru.haykor.carmanager.core.domain.usecase.*'`
Run: `./kotlin test -m app-debug --include-classes 'ru.haykor.carmanager.core.data.repository.DefaultCarRepositoryTest'`
Expected: PASS.

- [ ] **Step 5: Commit**

```bash
git add core/data/src core/domain/src app/test app-debug/test
git commit -m "feat(reminders): persist mileage dates and next-due fields"
```

---

### Task 5: Reminder repositories, snapshot, and default seeding

**Files:**
- Create: `core/domain/src/model/ReminderNotification.kt`
- Create: `core/domain/src/repository/ReminderRuleRepository.kt`
- Create: `core/domain/src/repository/ReminderRepository.kt`
- Create: `core/domain/src/error/ReminderRuleError.kt`
- Create: `core/data/src/mapper/ReminderMappers.kt`
- Create: `core/data/src/repository/DefaultReminderRuleRepository.kt`
- Create: `core/data/src/repository/DefaultReminderRepository.kt`
- Create: `app-debug/test/ru/haykor/carmanager/core/data/repository/DefaultReminderRepositoryTest.kt`
- Create: `app-debug/test/ru/haykor/carmanager/core/data/repository/DefaultReminderRuleRepositoryTest.kt`
- Modify: `app-debug/src/ru/haykor/carmanager/DatabaseSeeder.kt`
- Modify: `app-release/src/ru/haykor/carmanager/ReleaseDatabaseSeeder.kt`
- Create: `app/src/ru/haykor/carmanager/ReminderDefaults.kt` (shared by debug and release; public, because both app modules import it)
- Create: `app/test/ru/haykor/carmanager/ReminderDefaultsTest.kt`

**Interfaces:**
```kotlin
data class ReminderLog(val carId: CarId, val categoryId: ServiceCategoryId,
                       val anchorRecordId: ServiceRecordId, val lastLevel: ReminderLevel)
data class ReminderSnooze(val carId: CarId, val until: Long)
data class ReminderNotificationItem(val categoryName: String, val level: ReminderLevel,
                                    val dueKm: Long?, val remainingKm: Long?,
                                    val dueDate: Long?, val remainingDays: Long?,
                                    val isMileageEstimated: Boolean)
data class ReminderNotification(val car: Car, val items: List<ReminderNotificationItem>)
data class ReminderPlan(val notifications: List<ReminderNotification>,
                        val cancelCarIds: List<CarId>,
                        val logUpserts: List<ReminderLog>,
                        val logDeletes: List<Pair<CarId, ServiceCategoryId>>,
                        val snoozeClears: List<CarId>)

data class ReminderSnapshot(val cars: List<Car>, val records: List<ServiceRecord>,
                            val categories: List<ServiceCategory>, val rules: List<ReminderRule>,
                            val logs: List<ReminderLog>, val snoozes: List<ReminderSnooze>)

interface ReminderRuleRepository {
    fun observeRules(): Flow<List<ReminderRule>>
    suspend fun setCategoryRule(categoryId: ServiceCategoryId, intervalKm: Long?, intervalMonths: Int?, enabled: Boolean): EmptyResult<DataError>
    suspend fun setCarRule(carId: CarId, categoryId: ServiceCategoryId, intervalKm: Long?, intervalMonths: Int?, enabled: Boolean): EmptyResult<DataError>
    suspend fun clearCarRule(carId: CarId, categoryId: ServiceCategoryId): EmptyResult<DataError>
}

interface ReminderRepository {
    suspend fun loadSnapshot(): DataResult<ReminderSnapshot, DataError>
    suspend fun apply(plan: ReminderPlan): EmptyResult<DataError>
    suspend fun snooze(carId: CarId, until: Long): EmptyResult<DataError>
}
```
- `DefaultReminderRuleRepository` combines `observeCategoryRules()` and `observeCarRules()`; maps to a single list.
- `DefaultReminderRepository.loadSnapshot` uses `safeCall` and the new `getAll` DAO queries; `apply` uses `ReminderLogDao.apply` in a transaction; `snooze` upserts.
- `ReminderDefaults` maps seed names to intervals:
  `Oil Change -> 10_000 / 6`, `Scheduled Maintenance -> 15_000 / 12`, `Brake Service -> 30_000 / 24`; others absent. Insert with `@Insert(onConflict = IGNORE)` so user edits are never overwritten. Categories are matched by `ServiceCategory.name` (fixed five, no rename); the seeder resolves each name to its `ServiceCategoryId` before inserting `ReminderCategoryRuleEntity(categoryId = ...)`.
- Seeders: ensure categories exist; then insert missing category rules via `ReminderRuleDao.insertCategoryIfAbsent` (`@Insert(onConflict = IGNORE)`); then (debug) insert demo cars/records if none. Set each demo car's `mileageUpdatedAt` to its latest record date. **Do not** early-return before rule seeding.
- `ReminderRuleError`:
```kotlin
sealed interface ReminderRuleError : AppError {
    data object AtLeastOneIntervalRequired : ReminderRuleError
    data object InvalidInterval : ReminderRuleError
    data class Data(val error: DataError) : ReminderRuleError
}
```

- [ ] **Step 1: Write failing repository tests**

`DefaultReminderRuleRepositoryTest`: category rule upsert/observe; car rule upsert/observe; clear car; a second category insert with the same categoryId does not duplicate; `observeRules` emits both scopes.
`DefaultReminderRepositoryTest`: snapshot loads all six collections; `apply` upserts a log, deletes a log, and clears a snooze atomically; `snooze` persists the timestamp; a failed FK insert rolls back the transaction.
`ReminderDefaults` test: exactly three names have intervals with the values above.

- [ ] **Step 2: Run tests; expect compile failure**

Run: `./kotlin test -m app-debug --include-classes 'ru.haykor.carmanager.core.data.repository.DefaultReminder*'`
Expected: FAIL — interfaces/implementations unresolved.

- [ ] **Step 3: Implement repositories, mappers, seeders**

Map `lastLevel` with `ReminderLevel.entries.firstOrNull { it.name == value } ?: ReminderLevel.OK`; store `.name`.

- [ ] **Step 4: Run repository tests**

Run: `./kotlin test -m app-debug --include-classes 'ru.haykor.carmanager.core.data.repository.DefaultReminder*'`
Expected: PASS.

- [ ] **Step 5: Verify both seeders compile and `./kotlin build`**

Run: `./kotlin build`
Expected: BUILD SUCCESSFUL.

- [ ] **Step 6: Commit**

```bash
git add core/domain/src/model/ReminderNotification.kt core/domain/src/repository/Reminder* \
  core/domain/src/error/ReminderRuleError.kt core/data/src app-debug/src app-release/src app-debug/test
git commit -m "feat(reminders): add repositories and default rules"
```

---

### Task 6: Reminder use cases and notification planner

**Files:**
- Create: `core/domain/src/usecase/SaveReminderRuleUseCase.kt`
- Create: `core/domain/src/usecase/ObserveCarRemindersUseCase.kt`
- Create: `core/domain/src/usecase/CheckRemindersUseCase.kt`
- Create: `core/domain/src/reminder/ReminderNotificationPlanner.kt`
- Create: `app/test/ru/haykor/carmanager/core/domain/usecase/SaveReminderRuleUseCaseTest.kt`
- Create: `app/test/ru/haykor/carmanager/core/domain/usecase/ClearCarReminderRuleUseCaseTest.kt`
- Create: `app/test/ru/haykor/carmanager/core/domain/usecase/ObserveCarRemindersUseCaseTest.kt`
- Create: `app/test/ru/haykor/carmanager/core/domain/usecase/CheckRemindersUseCaseTest.kt`
- Create: `app/test/ru/haykor/carmanager/core/domain/reminder/ReminderNotificationPlannerTest.kt`
- Create: `app/test/ru/haykor/carmanager/core/domain/fixtures/FakeReminderRuleRepository.kt`
- Create: `app/test/ru/haykor/carmanager/core/domain/fixtures/FakeReminderRepository.kt`

**Interfaces:**
```kotlin
@Inject
class SaveReminderRuleUseCase(private val repo: ReminderRuleRepository) {
    suspend operator fun invoke(target: ReminderRuleTarget, intervalKm: Long?, intervalMonths: Int?, enabled: Boolean): EmptyResult<ReminderRuleError>
}

sealed interface ReminderRuleTarget {
    data class Category(val categoryId: ServiceCategoryId) : ReminderRuleTarget
    data class Car(val carId: CarId, val categoryId: ServiceCategoryId) : ReminderRuleTarget
}

@Inject
class ClearCarReminderRuleUseCase(private val repo: ReminderRuleRepository) {
    suspend operator fun invoke(carId: CarId, categoryId: ServiceCategoryId): EmptyResult<ReminderRuleError>
}

@Inject
class ObserveCarRemindersUseCase(...) {
    operator fun invoke(carId: CarId): Flow<List<ReminderStatus>>
}

data class ReminderCheckResult(val notifications: List<ReminderNotification>, val cancelCarIds: List<CarId>)

@Inject
class CheckRemindersUseCase(private val repo: ReminderRepository, private val clock: Clock) {
    suspend operator fun invoke(notificationsEnabled: Boolean): DataResult<ReminderCheckResult, DataError>
}

object ReminderNotificationPlanner {
    fun plan(
        cars: List<Car>,
        statuses: List<ReminderStatus>,
        logs: List<ReminderLog>,
        snoozes: List<ReminderSnooze>,
        now: Long,
        notificationsEnabled: Boolean,
    ): ReminderPlan
}
```
- `SaveReminderRuleUseCase`: if `enabled`, require at least one of km/months; each provided value must be `> 0` (`km <= 9_999_999`, `months <= 120`). `enabled = false` may keep intervals.
- `ObserveCarRemindersUseCase`: combine car, records, categories, rules; pick the anchor per category; resolve the rule; calculate; return statuses sorted by severity then smallest remaining. A category without a record or with a disabled/absent rule is omitted.
- `CheckRemindersUseCase`: load snapshot; build statuses exactly like `ObserveCarRemindersUseCase` but for all cars; call the planner; apply the plan; return notifications/cancellations. Do not write logs when `notificationsEnabled = false`.
- `ReminderNotificationPlanner` rules:
  - If `notificationsEnabled = false` → empty plan.
  - Snoozed car (`until > now`): no notification, no log writes; if no active statuses, cancel + clear snooze.
  - Snooze expired: clear snooze; if any active statuses, force one summary; if none, cancel the car notification and upsert OK log entries (no notification).
  - First evaluation (no log or anchor id changed) with an active status → notify.
  - Level increase (`OK→Soon`, `Soon→Overdue`, `OK→Overdue`) → notify.
  - Level decrease or same → no notification; upsert the log; when all statuses OK, cancel the car notification.
  - Notification items = all active statuses for that car, Overdue first; the body is a summary, not only the changed category.
  - Delete logs for (car, category) pairs with no current status.
  - `cancelCarIds` includes cars with no active statuses.

- [ ] **Step 1: Write failing planner/use-case tests**

Planner:
```kotlin
@Test fun `first Soon evaluation notifies and writes the log`()
@Test fun `same level on the next run does not notify`()
@Test fun `OK to Soon notifies`()
@Test fun `Soon to Overdue notifies`()
@Test fun `Overdue to Soon does not notify and updates the log`()
@Test fun `returning to OK cancels the car notification`()
@Test fun `anchor change is a first evaluation`()
@Test fun `snooze suppresses notifications and logs, expiry sends one summary`()
@Test fun `snooze expired with no active statuses cancels and updates the log`()
@Test fun `permission off returns an empty plan`()
@Test fun `car summary contains every active category`()
@Test fun `logs for disabled rules are deleted`()
```
Use cases:
- `ObserveCarRemindersUseCaseTest`: combined flow emits after a record change; disabled rule hidden; no record hidden; sorted statuses.
- `CheckRemindersUseCaseTest`: snapshot failure propagates; apply failure propagates; successful plan returns notifications; no permission → no apply of logs.
- `SaveReminderRuleUseCaseTest`: enabled with both intervals null → `AtLeastOneIntervalRequired`; zero/negative → `InvalidInterval`; disabled with nulls succeeds; category/car targets call the right repository methods.
- `ClearCarReminderRuleUseCaseTest`: clears the car rule; a repository failure maps to `ReminderRuleError.Data`.

- [ ] **Step 2: Run tests; expect compile failure**

Run: `./kotlin test -m app --include-classes 'ru.haykor.carmanager.core.domain.reminder.ReminderNotificationPlannerTest'`
Expected: FAIL — planner unresolved.

- [ ] **Step 3: Implement planner and use cases**

`CheckRemindersUseCase` uses `clock.now().toLocalDateTime(TimeZone.currentSystemDefault()).date`; the planner receives `clock.now().toEpochMilliseconds()`.

- [ ] **Step 4: Run all reminder domain/use-case tests**

Run: `./kotlin test -m app --include-classes 'ru.haykor.carmanager.core.domain.reminder.*'`
Run: `./kotlin test -m app --include-classes 'ru.haykor.carmanager.core.domain.usecase.*Reminder*'`
Expected: PASS.

- [ ] **Step 5: Commit**

```bash
git add core/domain/src/reminder core/domain/src/usecase core/domain/src/repository \
  app/test/ru/haykor/carmanager/core/domain
git commit -m "feat(reminders): add reminder use cases and transition planner"
```

---

### Task 7: Android notifications, WorkManager, scheduler, deep link

**Files:**
- Modify: `libs.versions.toml` (`work = "2.12.0"`, `androidx-work-runtime`)
- Modify: `app/module.yaml` (`$libs.androidx.work.runtime`, `$libs.androidx.core.ktx`)
- Create: `core/domain/src/repository/ReminderScheduler.kt`
- Create: `app/src/ru/haykor/carmanager/reminders/ReminderChannel.kt`
- Create: `app/src/ru/haykor/carmanager/reminders/ReminderNotifier.kt`
- Create: `app/src/ru/haykor/carmanager/reminders/ReminderRunner.kt`
- Create: `app/src/ru/haykor/carmanager/reminders/ReminderSnoozer.kt`
- Create: `app/src/ru/haykor/carmanager/reminders/ReminderWorker.kt`
- Create: `app/src/ru/haykor/carmanager/reminders/SnoozeWorker.kt`
- Create: `app/src/ru/haykor/carmanager/reminders/ReminderActionReceiver.kt`
- Create: `app/src/ru/haykor/carmanager/reminders/WorkManagerReminderScheduler.kt`
- Create: `app/src/ru/haykor/carmanager/reminders/ReminderStartupTask.kt`
- Modify: `app/src/ru/haykor/carmanager/di/AppGraph.kt`
- Modify: `app/src/ru/haykor/carmanager/MainActivity.kt`
- Modify: `app/src/ru/haykor/carmanager/root/component/RootComponent.kt`
- Modify: `app/src/ru/haykor/carmanager/root/component/DefaultRootComponent.kt`
- Modify: `app-debug/src/AndroidManifest.xml`
- Modify: `app-release/src/AndroidManifest.xml`
- Create: `app/test/ru/haykor/carmanager/reminders/DailyScheduleTest.kt`

**Interfaces:**
```kotlin
interface ReminderScheduler {
    suspend fun sync()
    fun requestImmediateCheck()
}

interface AppGraph {
    val rootComponentFactory: RootComponent.Factory
    val startupTasks: Set<StartupTask>
    val reminderRunner: ReminderRunner
    val reminderSnoozer: ReminderSnoozer
}
```
- `ReminderChannel`: id `service_reminders`, importance `IMPORTANCE_DEFAULT`; name/description from compose resources via suspend `getString`.
- `ReminderNotifier`:
  - `areNotificationsEnabled()` = `NotificationManagerCompat.areNotificationsEnabled()` and channel importance != NONE.
  - `ensureChannel()`.
  - `post(ReminderNotification)` builds one notification per car: title = `car.title`; body = active items joined with ` · `; `setSmallIcon(android.R.drawable.stat_notify_sync)` (the notifier lives in `app` and cannot reference the app modules' `R`); content `PendingIntent` to `MainActivity` with `EXTRA_CAR_ID`; one action `Snooze 7 days` to `ReminderActionReceiver`; `setAutoCancel(true)`; notify with `carId.value.hashCode()`.
  - `cancel(carId)`.
  - Catch `SecurityException` on post.
- `ReminderRunner`: call `ensureChannel()` first; if notifications are enabled → `check(true)`, post/cancel; if disabled → `check(false)` and do nothing. Return `Boolean`; the worker maps to `Result.success()` / `Result.retry()`.
- `ReminderSnoozer`: `repo.snooze(carId, clock.now().toEpochMilliseconds() + 7.days)` and `notifier.cancel(carId)`.
- `WorkManagerReminderScheduler`:
  - `sync()`: if any enabled rule → enqueue unique periodic `"reminder-periodic"` with 24h interval, 1h flex, initial delay to the next 10:00 local; else cancel.
  - `requestImmediateCheck()`: enqueue unique one-time `"reminder-immediate"` with 2s delay and `REPLACE`.
  - Extract `fun nextDailyRunDelayMillis(now: Instant, zone: TimeZone, hour: Int = 10): Long` into a testable top-level function.
- `ReminderStartupTask` (`@ContributesIntoSet`): `ensureChannel()`, then `runCatching { scheduler.sync() }` so a startup DB error does not cancel the other startup tasks. Do not enqueue an immediate check before seeders finish.
- `ReminderWorker`/`SnoozeWorker` use `applicationContext.appGraph`.
- `ReminderActionReceiver`: action `ru.haykor.carmanager.action.SNOOZE_REMINDER`, `exported=false`; enqueue `SnoozeWorker` with carId.
- `MainActivity`: `android:launchMode="singleTop"` in both manifests; store `rootComponent`; `handleIntent` reads `EXTRA_CAR_ID`, calls `RootComponent.openCar`, removes the extra; override `onNewIntent`.
- `RootComponent.openCar(carId)`: no-op if `childStack.value.active.configuration == Config.Car(carId)`; otherwise `navigation.popWhile { it !is Config.Main }` then `navigation.pushNew(Config.Car(carId))`.
- Manifest: `<uses-permission android:name="android.permission.POST_NOTIFICATIONS"/>` and `<receiver android:name="ru.haykor.carmanager.reminders.ReminderActionReceiver" android:exported="false">` with the snooze action filter in **both** app manifests. Use the full class name; the app modules' namespaces are `ru.haykor.carmanager.debug` / `ru.haykor.carmanager`.
- Use `android.R.drawable.stat_notify_sync` as the small icon; a branded drawable can replace it later without touching the notification logic.
- DI: `WorkManagerReminderScheduler` is `@Inject @ContributesBinding(AppScope::class)` bound to the domain `ReminderScheduler` interface; `ReminderRunner` and `ReminderSnoozer` are `@Inject` singletons exposed on `AppGraph` (`Context` is available for injection).
- `MainActivity` must handle `EXTRA_CAR_ID` on both the cold start (`onCreate`) and warm start (`onNewIntent`) through a shared `handleIntent(intent)` that calls `RootComponent.openCar` and removes the extra.

- [ ] **Step 1: Write the failing schedule test**

```kotlin
class DailyScheduleTest {
    @Test fun `before ten schedules today`()      // 09:30 -> 30 min
    @Test fun `at or after ten schedules tomorrow`() // 10:00 -> 24h
    @Test fun `handles a different zone`()
}
```

- [ ] **Step 2: Run schedule test; expect compile failure**

Run: `./kotlin test -m app --include-classes 'ru.haykor.carmanager.reminders.DailyScheduleTest'`
Expected: FAIL — function unresolved.

- [ ] **Step 3: Implement Android notification infrastructure**

Use `CoroutineWorker`, `OneTimeWorkRequestBuilder`, `PeriodicWorkRequestBuilder`, `enqueueUniquePeriodicWork`. `getString(Res.string...)` is suspend; all notifier entry points that format text are suspend. Add:
`reminders_notification_channel_name`, `reminders_notification_channel_description`,
`reminders_snooze`, `reminders_status_soon`, `reminders_status_overdue`,
`reminders_km_left`, `reminders_days_left`, `reminders_km_overdue`, `reminders_days_overdue`,
`reminders_estimated`, `reminders_notification_item` (`%1$s: %2$s`),
`reminders_notification_more` (`+%1$d more`).

- [ ] **Step 4: Run schedule test and build**

Run: `./kotlin test -m app --include-classes 'ru.haykor.carmanager.reminders.DailyScheduleTest'`
Run: `./kotlin build`
Expected: PASS, BUILD SUCCESSFUL.

- [ ] **Step 5: Commit**

```bash
git add libs.versions.toml app/module.yaml core/domain/src/repository/ReminderScheduler.kt \
  app/src/ru/haykor/carmanager app-debug/src app-release/src app/test
git commit -m "feat(reminders): add workmanager checks and notifications"
```

---

### Task 8: Settings tab (new `feature/reminders` module)

**Files:**
- Create: `feature/reminders/module.yaml`
- Modify: `project.yaml`
- Modify: `app/module.yaml`
- Create: `feature/reminders/src/component/RemindersSettingsContract.kt`
- Create: `feature/reminders/src/component/DefaultRemindersSettingsComponent.kt`
- Create: `feature/reminders/src/component/ReminderRuleEditorState.kt`
- Create: `feature/reminders/src/ui/RemindersSettingsScreen.kt`
- Create: `feature/reminders/src/ui/ReminderRuleDialog.kt`
- Modify: `app/src/ru/haykor/carmanager/feature/main/component/MainComponent.kt`
- Modify: `app/src/ru/haykor/carmanager/feature/main/component/DefaultMainComponent.kt`
- Modify: `app/src/ru/haykor/carmanager/feature/main/component/DefaultMainComponentFactory.kt`
- Modify: `app/src/ru/haykor/carmanager/feature/main/ui/MainScreen.kt`
- Modify: `app/src/ru/haykor/carmanager/root/component/DefaultRootComponent.kt`
- Create: `app/test/ru/haykor/carmanager/feature/reminders/component/RemindersSettingsReducerTest.kt`
- Create: `app/test/ru/haykor/carmanager/feature/reminders/component/DefaultRemindersSettingsComponentTest.kt`
- Create: `app/test/ru/haykor/carmanager/core/domain/fixtures/FakeReminderScheduler.kt`

**Interfaces:**
```kotlin
data class RemindersSettingsState(
    val isLoading: Boolean = true,
    val rows: List<CategoryRuleRow> = emptyList(),
    val editor: ReminderRuleEditorState? = null,
    val isSaving: Boolean = false,
)
data class CategoryRuleRow(val category: ServiceCategory, val rule: ReminderRule?)

sealed interface RemindersSettingsIntent {
    data class Toggled(val categoryId: ServiceCategoryId, val enabled: Boolean) : ...
    data class EditClicked(val categoryId: ServiceCategoryId) : ...
    data class IntervalKmChanged(val value: String) : ...
    data class IntervalMonthsChanged(val value: String) : ...
    data object SaveClicked : ...
    data object EditorDismissed : ...
}
sealed interface RemindersSettingsEvent {
    data class SaveFailed(val error: ReminderRuleError) : RemindersSettingsEvent
}
interface RemindersSettingsComponent {
    val state: Value<RemindersSettingsState>
    val events: Flow<RemindersSettingsEvent>
    fun accept(intent: RemindersSettingsIntent)
    fun interface Factory { fun create(ctx: ComponentContext): RemindersSettingsComponent }
}
```
- `DefaultRemindersSettingsComponent` observes `ServiceCategoryRepository.observeAll()` and `ReminderRuleRepository.observeRules()`, keeps only `carId == null`.
- Toggle on with no intervals → open the editor. Toggle off → `SaveReminderRuleUseCase(enabled=false)` with the existing intervals.
- Editor save: parse text to `Long?`/`Int?`; validate in the use case; on success `scheduler.sync()` + `scheduler.requestImmediateCheck()`.
- The screen requests `POST_NOTIFICATIONS` on API 33+ when a rule is enabled and notifications are off; after the result it enqueues an immediate check. Show a `Notifications off` banner with `Settings.ACTION_APP_NOTIFICATION_SETTINGS`.
- UI: Scaffold, title Settings, section Reminders, rows with category name + interval summary + Switch; tap row opens an `AlertDialog`/`ModalBottomSheet` with two `FormTextField`s (km, months) and Save. Use `LocalSpacing`, `CmSectionHeader`.
- Module yaml: same as the feature template, plus `$libs.androidx.activity.compose` for the permission launcher.
- `MainTab` becomes `Garage, Search, Settings`; `MainComponent.Child.Settings`; `MainScreen` branch and `topLevelDestinations` entry with `Res.drawable.tune` and `Res.string.title_settings`; `MainComponent.Factory.create` takes a `settings: (ComponentContext) -> RemindersSettingsComponent`; `DefaultRootComponent` creates it via `RemindersSettingsComponent.Factory`.

- [ ] **Step 1: Write failing reducer/component tests**

```kotlin
class RemindersSettingsReducerTest {
    @Test fun `toggle off saves disabled with the same intervals`()
    @Test fun `toggle on without intervals opens the editor`()
    @Test fun `editor with blank km and months shows AtLeastOneIntervalRequired`()
    @Test fun `editor save trims and parses km and months`()
}

class DefaultRemindersSettingsComponentTest {
    @Test fun `observes category defaults only`()
    @Test fun `saving a rule calls scheduler sync and immediate check`()
    @Test fun `a repository failure emits SaveFailed`()
}
```

- [ ] **Step 2: Run tests; expect compile failure**

Run: `./kotlin test -m app --include-classes 'ru.haykor.carmanager.feature.reminders.*'`
Expected: FAIL — new module/types unresolved.

- [ ] **Step 3: Implement module, component, UI, tab wiring**

Add `title_settings` and the settings strings. Ensure the third tab's back behavior still switches to Garage via the existing `tabBackCallback`.

- [ ] **Step 4: Run tests and build**

Run: `./kotlin test -m app --include-classes 'ru.haykor.carmanager.feature.reminders.*'`
Run: `./kotlin build`
Expected: PASS, BUILD SUCCESSFUL.

- [ ] **Step 5: Commit**

```bash
git add feature/reminders project.yaml app/module.yaml app/src app/test
git commit -m "feat(reminders): add settings tab for category defaults"
```

---

### Task 9: Per-car rules screen and root route

**Files:**
- Create: `feature/reminders/src/component/CarRemindersContract.kt`
- Create: `feature/reminders/src/component/DefaultCarRemindersComponent.kt`
- Create: `feature/reminders/src/ui/CarRemindersScreen.kt`
- Modify: `app/src/ru/haykor/carmanager/root/component/RootComponent.kt`
- Modify: `app/src/ru/haykor/carmanager/root/component/DefaultRootComponent.kt`
- Modify: `app/src/ru/haykor/carmanager/root/ui/RootContent.kt`
- Create: `app/test/ru/haykor/carmanager/feature/reminders/component/CarRemindersReducerTest.kt`
- Create: `app/test/ru/haykor/carmanager/feature/reminders/component/DefaultCarRemindersComponentTest.kt`

**Interfaces:**
```kotlin
data class CarRemindersState(
    val carTitle: String = "",
    val rows: List<CarRuleRow> = emptyList(),
    val editor: CarRuleEditorState? = null,
    val isSaving: Boolean = false,
)
data class CarRuleRow(val category: ServiceCategory, val mode: RuleMode, val effectiveRule: ReminderRule?)
enum class RuleMode { DEFAULT, CUSTOM, OFF }

sealed interface CarRemindersEvent {
    data class SaveFailed(val error: ReminderRuleError) : CarRemindersEvent
}

interface CarRemindersComponent {
    val state: Value<CarRemindersState>
    val events: Flow<CarRemindersEvent>
    fun accept(intent: CarRemindersIntent)
    fun interface Factory {
        fun create(ctx: ComponentContext, carId: CarId, onBack: () -> Unit): CarRemindersComponent
    }
}
```
- Mapping: no car rule → `DEFAULT`; car rule `enabled=true` → `CUSTOM`; `enabled=false` → `OFF`. `CarRuleEditorState` is defined in `CarRemindersContract.kt` (not listed separately above).
- `DEFAULT` shows the category default; `CUSTOM` shows the car intervals; `OFF` shows "Off". The UI formats `effectiveRule` with string resources; the component keeps structured data, no preformatted user text.
- Save:
  - `DEFAULT` → `ClearCarReminderRuleUseCase`.
  - `OFF` → `SaveReminderRuleUseCase(enabled=false)` (keep existing intervals).
  - `CUSTOM` → validate at least one interval; `enabled=true`.
  - After success: `scheduler.sync()` + `requestImmediateCheck()`.
- The screen requests notification permission when the user saves `CUSTOM` and notifications are off; the editor dialog uses the same `ReminderRuleDialog` as Settings.
- Root: `Config.CarReminders(carId)`, `Child.CarReminders`, factory injection, `RootContent` branch (default fade). No entry yet; Task 10 adds it.

- [ ] **Step 1: Write failing tests**

`CarRemindersReducerTest`: mode mapping; custom with both blank is invalid; off keeps intervals; default clears.
`DefaultCarRemindersComponentTest`: observes car/categories/rules; saves default/off/custom through the use case; scheduler called; failure emits an event.

- [ ] **Step 2: Run tests; expect compile failure**

Run: `./kotlin test -m app --include-classes 'ru.haykor.carmanager.feature.reminders.component.CarReminders*'`
Expected: FAIL — types unresolved.

- [ ] **Step 3: Implement the screen and root route**

UI: Scaffold with car title, back; five category rows; tap opens the editor dialog with a segmented `Default / Custom / Off`, two interval fields, Save/Cancel. Use the shared dialog composable.

- [ ] **Step 4: Run tests and build**

Run: `./kotlin test -m app --include-classes 'ru.haykor.carmanager.feature.reminders.component.CarReminders*'`
Run: `./kotlin build`
Expected: PASS.

- [ ] **Step 5: Commit**

```bash
git add feature/reminders/src app/src/ru/haykor/carmanager/root app/test/ru/haykor/carmanager/feature/reminders
git commit -m "feat(reminders): add per-car rule editor"
```

---

### Task 10: Car screen reminders block, mileage dialog, entry point

**Files:**
- Modify: `feature/car/src/component/CarContract.kt`
- Modify: `feature/car/src/component/DefaultCarComponent.kt`
- Modify: `feature/car/src/component/CarComponent.kt`
- Modify: `feature/car/src/ui/CarScreen.kt`
- Modify: `feature/carEditor/src/component/DefaultCarEditorComponent.kt`
- Modify: `app/src/ru/haykor/carmanager/root/component/DefaultRootComponent.kt`
- Modify: `app/test/ru/haykor/carmanager/feature/car/component/DefaultCarComponentTest.kt`
- Modify: `app/test/ru/haykor/carmanager/feature/carEditor/component/DefaultCarEditorComponentTest.kt`
- Modify: `core/resources/composeResources/values/strings.xml`

**Interfaces:**
- `CarState` adds:
```kotlin
val remindersSection: RemindersSection = RemindersSection.Loading
val mileageDialog: MileageDialog = MileageDialog.Hidden

sealed interface RemindersSection {
    data object Loading : RemindersSection
    data class Loaded(val items: List<ReminderStatus>) : RemindersSection
}
sealed interface MileageDialog {
    data object Hidden : MileageDialog
    data class Editing(val value: String, val error: Boolean = false) : MileageDialog
    data object Saving : MileageDialog
}
```
- New intents: `ReminderRulesClicked`, `UpdateMileageClicked`, `MileageChanged(value)`, `MileageSaveClicked`, `MileageDialogDismissed`.
- New mutations: `RemindersLoaded(items)`, `ShowMileageDialog`, `MileageChanged`, `MileageError`, `MileageSaving`, `HideMileageDialog`.
- `DefaultCarComponent` injects `ObserveCarRemindersUseCase`, `UpdateCarMileageUseCase`, `ReminderScheduler`; merges the reminders flow; on mileage save calls the use case, then `scheduler.requestImmediateCheck()` and hides the dialog. The observed car updates the card.
- `CarComponent.Factory.create` adds `onOpenReminderRules: () -> Unit`; `DefaultRootComponent` pushes `Config.CarReminders(carId)`.
- `DefaultCarEditorComponent` injects `ReminderScheduler` and calls `requestImmediateCheck()` after a successful create/update (the repository already updates `mileageUpdatedAt` when the mileage changed).
- UI:
  - When `RemindersSection.Loaded` is non-empty, insert a `Reminders` section **before** service history: `CmSectionHeader` + `TextButton("Edit rules")`; rows use `cmSegmentShape` and show category, status, remaining km/date, `≈` when estimated. Overdue uses `MaterialTheme.colorScheme.error`.
  - When empty, no block.
  - Car summary mileage card gets an edit icon/clickable affordance → `UpdateMileageClicked`; `AlertDialog` with a numeric field, error text, Save/Cancel.
  - Top-bar overflow menu always includes `Reminders` (alongside Delete) → `ReminderRulesClicked`, so the rules screen is reachable when the block is hidden.
- Strings: reminders section, edit rules, status labels, remaining/overdue, estimated, update mileage, errors.

- [ ] **Step 1: Write failing component tests**

```kotlin
@Test fun `reminders flow renders active statuses`()
@Test fun `empty reminders leave the block hidden`()
@Test fun `mileage dialog saves and requests an immediate check`()
@Test fun `invalid mileage shows an error and does not call the use case`()
@Test fun `reminder rules intent calls the callback`()
// DefaultCarEditorComponentTest:
@Test fun `successful car save requests an immediate reminder check`()
```

- [ ] **Step 2: Run tests; expect compile failure**

Run: `./kotlin test -m app --include-classes 'ru.haykor.carmanager.feature.car.component.DefaultCarComponentTest'`
Expected: FAIL — new state/intents unresolved.

- [ ] **Step 3: Implement state, reducer, component, UI**

Use `FormTextField` for the mileage input; parse to `Long`, range `0..9_999_999`. Do not hardcode user-visible strings.

- [ ] **Step 4: Run tests and build**

Run: `./kotlin test -m app --include-classes 'ru.haykor.carmanager.feature.car.component.DefaultCarComponentTest'`
Run: `./kotlin build`
Expected: PASS.

- [ ] **Step 5: Commit**

```bash
git add feature/car/src app/src/ru/haykor/carmanager/root \
  app/test/ru/haykor/carmanager/feature/car core/resources
git commit -m "feat(reminders): show statuses on the car screen"
```

---

### Task 11: Service editor "Next time" section

**Files:**
- Modify: `core/domain/src/model/ServiceRecordFormInput.kt`
- Modify: `core/domain/src/model/FieldError.kt`
- Modify: `core/domain/src/ServiceRecordDraftParser.kt`
- Modify: `core/domain/src/usecase/GetInitialServiceEditorDataUseCase.kt`
- Modify: `feature/serviceEditor/src/component/ServiceEditorContract.kt`
- Modify: `feature/serviceEditor/src/component/DefaultServiceEditorComponent.kt`
- Modify: `feature/serviceEditor/src/ui/ServiceEditorScreen.kt`
- Modify: `app/test/ru/haykor/carmanager/core/domain/ServiceRecordDraftParserTest.kt`
- Modify: `app/test/ru/haykor/carmanager/feature/serviceEditor/component/DefaultServiceEditorComponentTest.kt`
- Modify: `core/resources/composeResources/values/strings.xml`

**Interfaces:**
- `RecordField` adds `NEXT_DUE_KM`, `NEXT_DUE_DATE`.
- `ServiceRecordFormInput` adds `nextDueKm: String = ""`, `nextDueDate: Long? = null`.
- `RecordFieldError` adds `NextDueBeforeRecord` (km or date before the record).
- `ServiceRecordDraftParser`:
  - `nextDueKm` optional, whole number `>= 0`; if present, must be `> atMileage`.
  - `nextDueDate` optional; if present, its local date must be `> date`'s local date.
  - `parse` fills `ServiceRecordDraft.nextDueKm/nextDueDate` (`null` when blank).
- `ServiceEditorData` adds `rules: List<ReminderRule>`; `GetInitialServiceEditorDataUseCase` loads `ReminderRuleRepository.observeRules().first()`.
- `ServiceEditorState.Form` adds `rules: List<ReminderRule> = emptyList()` and `nextDue: NextDueState = NextDueState(rule = null)`. The reducer resolves the category rule from `rules` with `ReminderCalculator.resolveRule`, so category changes stay pure. The defaults keep previews and existing test constructors compiling.
```kotlin
data class NextDueState(
    val rule: ReminderRule?,       // active resolved rule for the current category
    val kmText: String = "",
    val date: Long? = null,
    val kmTouched: Boolean = false,
    val dateTouched: Boolean = false,
    val expanded: Boolean = false,
)
```
- Component behavior:
  - `ServiceRecordFormInput.nextDueKm/nextDueDate` is the source of truth; `NextDueState` is display/touched state. Any next-due edit writes the field into `input`, so `isDirty` and the parser see it.
  - On load: resolve the rule for the record's category; if an active rule exists, show the section. If the record already has an override, display it; otherwise display the computed prefill (`atMileage + intervalKm`, `recordDate + intervalMonths`) as untouched display text. A new record's input starts blank.
  - While untouched, recompute the prefill when `AT_MILEAGE`, date, or category changes. Do not write the prefill into `input`.
  - `NEXT_DUE_KM`/date edits mark the field touched and write the value into `input`. A "Reset to rule" intent clears both touched flags and both input fields; the display falls back to the computed prefill.
  - On category change: clear both input next-due fields, reset `nextDue` (untouched, collapsed), and re-resolve the rule.
  - On save: the parser reads `input`; an untouched create record has blank fields → `null`; an untouched edit keeps the saved override that was loaded into `input`.
  - After a successful save/delete: `scheduler.requestImmediateCheck()`.
  - If no active rule: show `Set a reminder rule in Settings` (no navigation); no editable fields. If the edited record has saved overrides, keep them in `input` unchanged and pass them through.
- UI: collapsible `Next time` section after the record section; collapsed summary `From rule: 110 000 km / 12 Jun`; expanded `FormTextField` for km and the existing `DatePickerField`; "Reset to rule" text button.
- The category change resets overrides; the form's `isDirty` only changes when touches happen.

- [ ] **Step 1: Write failing parser/component tests**

Parser:
```kotlin
@Test fun `next due km must be greater than record mileage`()
@Test fun `next due date must be after the record date`()
@Test fun `blank next due fields parse to null`()
@Test fun `next due km is optional`()
```
Component:
```kotlin
@Test fun `prefills next due from the active rule`()
@Test fun `expanded but untouched values are not saved on create`()
@Test fun `unchanged edit preserves existing overrides`()
@Test fun `edited next due km is saved, untouched date stays null`()
@Test fun `category change resets the next due overrides`()
@Test fun `no rule shows the settings hint and disables fields`()
@Test fun `save requests an immediate reminder check`()
```

- [ ] **Step 2: Run tests; expect compile failure**

Run: `./kotlin test -m app --include-classes 'ru.haykor.carmanager.core.domain.ServiceRecordDraftParserTest'`
Expected: FAIL — new fields/errors unresolved.

- [ ] **Step 3: Implement parser, state, component, UI**

Reuse `ServiceEditorScreen`'s date picker helpers. Add strings.

- [ ] **Step 4: Run parser/editor tests**

Run: `./kotlin test -m app --include-classes 'ru.haykor.carmanager.core.domain.ServiceRecordDraftParserTest'`
Run: `./kotlin test -m app --include-classes 'ru.haykor.carmanager.feature.serviceEditor.*'`
Expected: PASS.

- [ ] **Step 5: Commit**

```bash
git add core/domain/src feature/serviceEditor/src app/test core/resources
git commit -m "feat(reminders): add next-time overrides to the record editor"
```

---

### Task 12: Full verification and manual QA

**Files:**
- No new files. Fix anything the checks surface.

- [ ] **Step 1: Run all checks**

Run: `./kotlin check`
Expected: BUILD SUCCESSFUL, all unit tests and ktlint pass.

- [ ] **Step 2: Verify the migration on a copy of a real v2 database**

Copy an existing `app.db` (v2) into a temp directory, open it through the app once, and confirm:
- Cars and records are present.
- `cars.mileageUpdatedAt` equals the latest record date per car (NULL when no records).
- `reminder_category_rules` contains the three prefilled defaults, all `enabled = 0`.

- [ ] **Step 3: Manual scenarios**

1. Open Settings → enable Oil Change (10 000 km / 6 months) → allow notifications. Add a car/record so the status is OK.
2. Set the car mileage so 1 000 km remain → status becomes Soon; trigger an immediate check (toggle a rule or save a record) → exactly one notification. The daily worker fires around 10:00 local; WorkManager may delay it.
3. Tap the notification → the car screen opens once; back goes to the previous screen.
4. Tap the notification action `Snooze 7 days` → notification disappears; trigger the check again → no notification; after expiry, one summary.
5. Set a per-car Custom rule → other cars keep the category default; `Off` suppresses only that car; `Default` clears the override.
6. Add a new record in the category → status resets to OK; the old notification is canceled.
7. Deny notifications → in-app statuses still work; Settings shows the banner; granting later and requesting a check produces the first notification.
8. Set the default to only km, then only months, then both; verify the Next time section and statuses.
9. Add a record with an explicit next-due km only; the date still comes from the rule; empty/unchanged override is not stored.
10. Reboot the device → the periodic worker is scheduled and the statuses are still correct.

- [ ] **Step 4: Final commit (only if verification fixes were needed)**

Stage the exact files changed by the fixes, never `git add -A`:

```bash
git add <files changed by the fixes>
git commit -m "chore(reminders): final verification fixes"
```

---

## Self-Review Notes

- **Spec coverage:** every draft section maps to a task: data model (Tasks 3–5), calculator (1–2), mileage tracking (4, 10), UI (8–11), notifications (7), tests (each task), manual scenarios (12).
- **Calls made for the user:** Settings is a third tab; defaults prefilled but off; per-car block is active-only with an overflow entry; per-record overrides are per-field and explicit-only; snooze is car-wide; no `Add record` action; daily 10:00 periodic work; two rule tables to avoid SQLite NULL uniqueness; notification body is a per-car summary.
- **Type consistency:** `ReminderRule`, `ReminderStatus`, `ReminderPlan`, `ReminderSnapshot`, `ReminderNotification`, `ReminderScheduler` names are used identically across tasks.
- **Review marks:** only Task 3 (data migration) has a per-task review mark; all other behavior is covered by unit tests or the final manual pass.
