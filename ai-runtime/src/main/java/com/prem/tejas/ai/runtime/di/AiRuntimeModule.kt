package com.prem.tejas.ai.runtime.di

import com.prem.tejas.ai.runtime.LocalModelRuntime
import com.prem.tejas.ai.runtime.engine.LlamaCppLocalModelRuntime
import com.prem.tejas.ai.runtime.memory.AndroidMemoryAvailabilityProvider
import com.prem.tejas.ai.runtime.memory.MemoryAvailabilityProvider
import com.prem.tejas.ai.runtime.nativebridge.JniLlamaNativeBridge
import com.prem.tejas.ai.runtime.nativebridge.LlamaNativeEngine
import com.prem.tejas.ai.runtime.validation.ModelFileValidator
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

/** Hilt DI bindings for the isolated `:ai-runtime` offline local inference module. */
@Module
@InstallIn(SingletonComponent::class)
abstract class AiRuntimeModule {

    @Binds
    @Singleton
    abstract fun bindMemoryAvailabilityProvider(
        impl: AndroidMemoryAvailabilityProvider
    ): MemoryAvailabilityProvider

    @Binds
    @Singleton
    abstract fun bindLocalModelRuntime(
        impl: LlamaCppLocalModelRuntime
    ): LocalModelRuntime

    companion object {
        @Provides
        @Singleton
        fun provideModelFileValidator(): ModelFileValidator = ModelFileValidator()

        @Provides
        @Singleton
        fun provideLlamaNativeEngine(): LlamaNativeEngine = JniLlamaNativeBridge()
    }
}

