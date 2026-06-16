package com.syncalarm.app.di

import android.content.Context
import com.syncalarm.app.AppConfig
import com.syncalarm.app.alarm.AlarmScheduler
import com.syncalarm.app.alarm.AlarmSoundPlayer
import com.syncalarm.core.scheduling.OccurrenceCalculator
import com.syncalarm.core.storage.AlarmStore
import com.syncalarm.data.auth.AuthTokenProvider
import com.syncalarm.data.auth.EncryptedTokenStore
import com.syncalarm.data.auth.GoogleAuthClient
import com.syncalarm.data.auth.LoginManager
import com.syncalarm.data.auth.SessionProvider
import com.syncalarm.data.auth.TokenStore
import com.syncalarm.data.rest.SyncApiClient
import com.syncalarm.data.rest.SyncApiFactory
import com.syncalarm.data.storage.StorageFactory
import com.syncalarm.data.sync.SyncEngine
import com.syncalarm.data.ws.SyncSocket
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

/** 앱 전역 싱글턴 배선. Windows의 Generic Host DI(App.xaml.cs ConfigureServices) 대응. */
@Module
@InstallIn(SingletonComponent::class)
object AppModule {

    @Provides @Singleton
    fun tokenStore(@ApplicationContext context: Context): TokenStore = EncryptedTokenStore(context)

    @Provides @Singleton
    fun sessionProvider(store: TokenStore): SessionProvider = SessionProvider(store)

    @Provides @Singleton
    fun authTokenProvider(session: SessionProvider): AuthTokenProvider = session

    @Provides @Singleton
    fun syncApiClient(tokens: AuthTokenProvider): SyncApiClient =
        SyncApiFactory.create(AppConfig.serverBaseUrl, tokens)

    @Provides @Singleton
    fun alarmStore(@ApplicationContext context: Context): AlarmStore = StorageFactory.createAlarmStore(context)

    @Provides @Singleton
    fun occurrenceCalculator(): OccurrenceCalculator = OccurrenceCalculator()

    @Provides @Singleton
    fun syncEngine(api: SyncApiClient, store: AlarmStore): SyncEngine = SyncEngine(api, store)

    @Provides @Singleton
    fun syncSocket(tokens: AuthTokenProvider): SyncSocket = SyncSocket(AppConfig.serverBaseUrl, tokens)

    @Provides @Singleton
    fun googleAuthClient(@ApplicationContext context: Context): GoogleAuthClient =
        GoogleAuthClient(context, AppConfig.googleServerClientId)

    @Provides @Singleton
    fun loginManager(google: GoogleAuthClient, api: SyncApiClient, session: SessionProvider): LoginManager =
        LoginManager(google, api, session)

    @Provides @Singleton
    fun alarmScheduler(
        @ApplicationContext context: Context,
        store: AlarmStore,
        calculator: OccurrenceCalculator,
    ): AlarmScheduler = AlarmScheduler(context, store, calculator)

    @Provides @Singleton
    fun alarmSoundPlayer(@ApplicationContext context: Context): AlarmSoundPlayer = AlarmSoundPlayer(context)
}
