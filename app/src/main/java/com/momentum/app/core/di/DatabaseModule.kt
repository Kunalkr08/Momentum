package com.momentum.app.core.di

import android.content.Context
import androidx.room.Room
import com.momentum.app.core.notification.ReminderAlarmScheduler
import com.momentum.app.data.local.MomentumDatabase
import com.momentum.app.data.local.dao.CategoryDao
import com.momentum.app.data.local.dao.DailyJournalDao
import com.momentum.app.data.local.dao.GoalDao
import com.momentum.app.data.local.dao.HabitDao
import com.momentum.app.data.local.dao.HabitLogDao
import com.momentum.app.data.local.dao.ReminderDao
import com.momentum.app.data.local.dao.FinanceDao
import com.momentum.app.data.local.dao.ActivityDao
import com.momentum.app.data.local.dao.AlarmDao
import com.momentum.app.data.repository.AlarmRepositoryImpl
import com.momentum.app.core.alarm.AndroidAlarmScheduler
import com.momentum.app.domain.repository.AlarmRepository
import com.momentum.app.domain.repository.AlarmScheduler
import com.momentum.app.data.local.dao.SyncIdentityDao
import com.momentum.app.data.local.dao.SyncMetadataDao
import com.momentum.app.data.local.dao.SyncOutboxDao
import com.momentum.app.data.repository.ActivityRepositoryImpl
import com.momentum.app.data.healthconnect.HealthConnectStepsDataSource
import com.momentum.app.data.sensor.AndroidActivityPermissionChecker
import com.momentum.app.data.sensor.StepCounterSensorDataSource
import com.momentum.app.data.repository.CategoryRepositoryImpl
import com.momentum.app.data.repository.DailyJournalRepositoryImpl
import com.momentum.app.data.repository.GoalRepositoryImpl
import com.momentum.app.data.repository.HabitLogRepositoryImpl
import com.momentum.app.data.repository.HabitRepositoryImpl
import com.momentum.app.data.repository.ReminderRepositoryImpl
import com.momentum.app.data.repository.FinanceRepositoryImpl
import com.momentum.app.domain.repository.CategoryRepository
import com.momentum.app.domain.repository.DailyJournalRepository
import com.momentum.app.domain.repository.GoalRepository
import com.momentum.app.domain.repository.HabitLogRepository
import com.momentum.app.domain.repository.HabitRepository
import com.momentum.app.domain.repository.ReminderRepository
import com.momentum.app.domain.repository.FinanceRepository
import com.momentum.app.domain.repository.ActivityRepository
import com.momentum.app.domain.repository.ActivityPermissionChecker
import com.momentum.app.domain.repository.HealthConnectStepsSource
import com.momentum.app.domain.repository.StepCounterSource
import com.momentum.app.domain.repository.ReminderScheduler
import com.momentum.app.data.sms.AndroidSmsInboxSource
import com.momentum.app.data.sms.BankSmsRepositoryImpl
import com.momentum.app.data.sms.SmsInboxSource
import com.momentum.app.domain.repository.BankSmsRepository
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object DatabaseProviders {
    @Provides
    @Singleton
    fun provideDatabase(@ApplicationContext context: Context): MomentumDatabase =
        MomentumDatabase.create(context)

    @Provides
    fun provideCategoryDao(database: MomentumDatabase): CategoryDao = database.categoryDao()

    @Provides
    fun provideHabitDao(database: MomentumDatabase): HabitDao = database.habitDao()

    @Provides
    fun provideHabitLogDao(database: MomentumDatabase): HabitLogDao = database.habitLogDao()

    @Provides
    fun provideGoalDao(database: MomentumDatabase): GoalDao = database.goalDao()

    @Provides
    fun provideReminderDao(database: MomentumDatabase): ReminderDao = database.reminderDao()

    @Provides
    fun provideDailyJournalDao(database: MomentumDatabase): DailyJournalDao = database.dailyJournalDao()

    @Provides
    fun provideFinanceDao(database: MomentumDatabase): FinanceDao = database.financeDao()

    @Provides
    fun provideActivityDao(database: MomentumDatabase): ActivityDao = database.activityDao()

    @Provides
    fun provideSyncIdentityDao(database: MomentumDatabase): SyncIdentityDao = database.syncIdentityDao()

    @Provides
    fun provideSyncOutboxDao(database: MomentumDatabase): SyncOutboxDao = database.syncOutboxDao()

    @Provides
    fun provideAlarmDao(database: MomentumDatabase): AlarmDao = database.alarmDao()

    /** The device clock; alarms read the time through it so tests can fix it. */
    @Provides
    fun provideClock(): java.time.Clock = DeviceClock

    @Provides
    fun provideSyncMetadataDao(database: MomentumDatabase): SyncMetadataDao = database.syncMetadataDao()
}

@Module
@InstallIn(SingletonComponent::class)
abstract class RepositoryBindings {
    @Binds
    abstract fun bindCategoryRepository(implementation: CategoryRepositoryImpl): CategoryRepository

    @Binds
    abstract fun bindHabitRepository(implementation: HabitRepositoryImpl): HabitRepository

    @Binds
    abstract fun bindHabitLogRepository(implementation: HabitLogRepositoryImpl): HabitLogRepository

    @Binds
    abstract fun bindGoalRepository(implementation: GoalRepositoryImpl): GoalRepository

    @Binds
    abstract fun bindReminderRepository(implementation: ReminderRepositoryImpl): ReminderRepository

    @Binds
    abstract fun bindReminderScheduler(implementation: ReminderAlarmScheduler): ReminderScheduler

    @Binds
    abstract fun bindAlarmRepository(implementation: AlarmRepositoryImpl): AlarmRepository

    @Binds
    abstract fun bindAlarmScheduler(implementation: AndroidAlarmScheduler): AlarmScheduler

    @Binds
    abstract fun bindDailyJournalRepository(implementation: DailyJournalRepositoryImpl): DailyJournalRepository

    @Binds
    abstract fun bindFinanceRepository(implementation: FinanceRepositoryImpl): FinanceRepository

    @Binds
    abstract fun bindBankSmsRepository(implementation: BankSmsRepositoryImpl): BankSmsRepository

    @Binds
    abstract fun bindSmsInboxSource(implementation: AndroidSmsInboxSource): SmsInboxSource

    @Binds
    abstract fun bindActivityRepository(implementation: ActivityRepositoryImpl): ActivityRepository

    @Binds
    abstract fun bindHealthConnectStepsSource(
        implementation: HealthConnectStepsDataSource,
    ): HealthConnectStepsSource

    @Binds
    abstract fun bindStepCounterSource(
        implementation: StepCounterSensorDataSource,
    ): StepCounterSource

    @Binds
    abstract fun bindActivityPermissionChecker(
        implementation: AndroidActivityPermissionChecker,
    ): ActivityPermissionChecker
}
