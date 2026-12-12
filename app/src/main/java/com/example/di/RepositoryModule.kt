package com.example.di

import com.example.data.preferences.AuthRepositoryImpl
import com.example.data.preferences.SecurityRepositoryImpl
import com.example.data.preferences.SettingsRepositoryImpl
import com.example.data.repository.AnnotationRepositoryImpl
import com.example.data.repository.FolderRepositoryImpl
import com.example.data.repository.PdfRepositoryImpl
import com.example.data.repository.SyncRepositoryImpl
import com.example.data.repository.TranslationRepositoryImpl
import com.example.domain.repository.AnnotationRepository
import com.example.domain.repository.AuthRepository
import com.example.domain.repository.FolderRepository
import com.example.domain.repository.PdfRepository
import com.example.domain.repository.SecurityRepository
import com.example.domain.repository.SettingsRepository
import com.example.domain.repository.SyncRepository
import com.example.domain.repository.TranslationRepository
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

/**
 * Binds domain repository contracts to their concrete data-layer implementations.
 */
@Module
@InstallIn(SingletonComponent::class)
abstract class RepositoryModule {

    @Binds
    @Singleton
    abstract fun bindPdfRepository(impl: PdfRepositoryImpl): PdfRepository

    @Binds
    @Singleton
    abstract fun bindFolderRepository(impl: FolderRepositoryImpl): FolderRepository

    @Binds
    @Singleton
    abstract fun bindAnnotationRepository(impl: AnnotationRepositoryImpl): AnnotationRepository

    @Binds
    @Singleton
    abstract fun bindSyncRepository(impl: SyncRepositoryImpl): SyncRepository

    @Binds
    @Singleton
    abstract fun bindAuthRepository(impl: AuthRepositoryImpl): AuthRepository

    @Binds
    @Singleton
    abstract fun bindSettingsRepository(impl: SettingsRepositoryImpl): SettingsRepository

    @Binds
    @Singleton
    abstract fun bindTranslationRepository(impl: TranslationRepositoryImpl): TranslationRepository

    @Binds
    @Singleton
    abstract fun bindSecurityRepository(impl: SecurityRepositoryImpl): SecurityRepository

    @Binds
    @Singleton
    abstract fun bindActivityLogRepository(
        impl: com.example.data.repository.ActivityLogRepositoryImpl
    ): com.example.domain.repository.ActivityLogRepository
}
