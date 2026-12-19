package com.prem.tejas.ai.modelmanager.di

import com.prem.tejas.ai.modelmanager.data.download.AndroidDownloadServiceController
import com.prem.tejas.ai.modelmanager.data.download.AndroidNetworkPolicyChecker
import com.prem.tejas.ai.modelmanager.data.download.DownloadServiceController
import com.prem.tejas.ai.modelmanager.data.download.NetworkPolicyChecker
import com.prem.tejas.ai.modelmanager.data.local.ModelPreferencesDataSource
import com.prem.tejas.ai.modelmanager.data.local.SharedPreferencesModelPreferencesDataSource
import com.prem.tejas.ai.modelmanager.data.repository.ModelManagerRepositoryImpl
import com.prem.tejas.ai.modelmanager.data.runtime.DefaultModelActivationCoordinator
import com.prem.tejas.ai.modelmanager.data.runtime.ProcessRuntimeLifecycleCoordinator
import com.prem.tejas.ai.modelmanager.domain.repository.ModelManagerRepository
import com.prem.tejas.ai.modelmanager.domain.runtime.ActiveModelProvider
import com.prem.tejas.ai.modelmanager.domain.runtime.ModelActivationCoordinator
import com.prem.tejas.ai.modelmanager.domain.runtime.RuntimeLifecycleCoordinator
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import javax.inject.Qualifier
import javax.inject.Singleton

@Qualifier
@Retention(AnnotationRetention.BINARY)
annotation class ModelManagerIoDispatcher

@Module
@InstallIn(SingletonComponent::class)
abstract class AiModelManagerBindingsModule {

    @Binds
    @Singleton
    abstract fun bindModelManagerRepository(
        impl: ModelManagerRepositoryImpl
    ): ModelManagerRepository

    @Binds
    @Singleton
    abstract fun bindActiveModelProvider(
        impl: DefaultModelActivationCoordinator
    ): ActiveModelProvider

    @Binds
    @Singleton
    abstract fun bindModelActivationCoordinator(
        impl: DefaultModelActivationCoordinator
    ): ModelActivationCoordinator

    @Binds
    @Singleton
    abstract fun bindRuntimeLifecycleCoordinator(
        impl: ProcessRuntimeLifecycleCoordinator
    ): RuntimeLifecycleCoordinator

    @Binds
    @Singleton
    abstract fun bindModelPreferencesDataSource(
        impl: SharedPreferencesModelPreferencesDataSource
    ): ModelPreferencesDataSource

    @Binds
    @Singleton
    abstract fun bindNetworkPolicyChecker(
        impl: AndroidNetworkPolicyChecker
    ): NetworkPolicyChecker

    @Binds
    @Singleton
    abstract fun bindDownloadServiceController(
        impl: AndroidDownloadServiceController
    ): DownloadServiceController
}

@Module
@InstallIn(SingletonComponent::class)
object AiModelManagerProvidesModule {

    @Provides
    @ModelManagerIoDispatcher
    fun provideIoDispatcher(): CoroutineDispatcher = Dispatchers.IO
}

