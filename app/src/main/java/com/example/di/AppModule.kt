package com.example.di

import android.content.Context
import android.net.ConnectivityManager
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.preferencesDataStore
import androidx.room.Room
import androidx.work.WorkManager
import com.example.data.local.PdfLibraryDatabase
import com.example.data.local.dao.AnnotationDao
import com.example.data.local.dao.BookmarkDao
import com.example.data.local.dao.FolderDao
import com.example.data.local.dao.PdfFileDao
import com.example.data.local.dao.SyncQueueDao
import com.example.data.remote.DriveApiService
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import okhttp3.OkHttpClient
import okhttp3.logging.HttpLoggingInterceptor
import retrofit2.Retrofit
import retrofit2.converter.moshi.MoshiConverterFactory
import java.util.concurrent.TimeUnit
import javax.inject.Named
import javax.inject.Singleton

private val Context.settingsStore: DataStore<Preferences> by preferencesDataStore(name = "pdf_library_settings")
private val Context.authStore: DataStore<Preferences> by preferencesDataStore(name = "pdf_library_auth")
private val Context.securityStore: DataStore<Preferences> by preferencesDataStore(name = "pdf_library_security")

/**
 * Provides application-wide singletons for Room, DataStore, OkHttp, Retrofit, and WorkManager.
 */
@Module
@InstallIn(SingletonComponent::class)
object AppModule {

    @Provides
    @Singleton
    fun provideDatabase(@ApplicationContext context: Context): PdfLibraryDatabase =
        Room.databaseBuilder(
            context,
            PdfLibraryDatabase::class.java,
            "pdf_library.db"
        )
            .addMigrations(
                com.example.data.local.MIGRATION_1_2,
                com.example.data.local.MIGRATION_2_3,
                com.example.data.local.MIGRATION_3_4,
                com.example.data.local.MIGRATION_4_5,
                com.example.data.local.MIGRATION_5_6
            )
            .fallbackToDestructiveMigration(dropAllTables = true)
            .build()

    @Provides
    fun providePdfFileDao(db: PdfLibraryDatabase): PdfFileDao = db.pdfFileDao()

    @Provides
    fun provideFolderDao(db: PdfLibraryDatabase): FolderDao = db.folderDao()

    @Provides
    fun provideAnnotationDao(db: PdfLibraryDatabase): AnnotationDao = db.annotationDao()

    @Provides
    fun provideBookmarkDao(db: PdfLibraryDatabase): BookmarkDao = db.bookmarkDao()

    @Provides
    fun provideSyncQueueDao(db: PdfLibraryDatabase): SyncQueueDao = db.syncQueueDao()

    @Provides
    fun provideTranslationCacheDao(db: PdfLibraryDatabase): com.example.data.local.dao.TranslationCacheDao =
        db.translationCacheDao()

    @Provides
    fun provideActivityLogDao(db: PdfLibraryDatabase): com.example.data.local.dao.ActivityLogDao =
        db.activityLogDao()

    @Provides
    @Singleton
    @Named("settings_datastore")
    fun provideSettingsDataStore(@ApplicationContext context: Context): DataStore<Preferences> =
        context.settingsStore

    @Provides
    @Singleton
    @Named("auth_datastore")
    fun provideAuthDataStore(@ApplicationContext context: Context): DataStore<Preferences> =
        context.authStore

    @Provides
    @Singleton
    @Named("security_datastore")
    fun provideSecurityDataStore(@ApplicationContext context: Context): DataStore<Preferences> =
        context.securityStore

    @Provides
    @Singleton
    fun provideMoshi(): Moshi = Moshi.Builder()
        .addLast(KotlinJsonAdapterFactory())
        .build()

    @Provides
    @Singleton
    fun provideOkHttpClient(): OkHttpClient {
        // Never log Authorization headers or OAuth tokens
        val logging = HttpLoggingInterceptor().apply {
            level = HttpLoggingInterceptor.Level.BASIC
            redactHeader("Authorization")
        }
        return OkHttpClient.Builder()
            .addInterceptor(logging)
            .connectTimeout(30, TimeUnit.SECONDS)
            .readTimeout(60, TimeUnit.SECONDS)
            .writeTimeout(60, TimeUnit.SECONDS)
            .build()
    }

    @Provides
    @Singleton
    fun provideRetrofit(okHttpClient: OkHttpClient, moshi: Moshi): Retrofit =
        Retrofit.Builder()
            .baseUrl("https://www.googleapis.com/")
            .client(okHttpClient)
            .addConverterFactory(MoshiConverterFactory.create(moshi))
            .build()

    @Provides
    @Singleton
    fun provideDriveApiService(retrofit: Retrofit): DriveApiService =
        retrofit.create(DriveApiService::class.java)

    @Provides
    @Singleton
    fun provideWorkManager(@ApplicationContext context: Context): WorkManager =
        WorkManager.getInstance(context)

    @Provides
    @Singleton
    fun provideConnectivityManager(@ApplicationContext context: Context): ConnectivityManager =
        context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
}
