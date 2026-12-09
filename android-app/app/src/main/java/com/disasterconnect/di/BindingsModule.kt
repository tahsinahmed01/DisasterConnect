package com.disasterconnect.di

import com.disasterconnect.core.network.ServerConfig
import com.disasterconnect.data.repository.AuthRepository
import com.disasterconnect.data.repository.ReportRepository
import com.disasterconnect.domain.AdminStatsDataSource
import com.disasterconnect.domain.AuthGateway
import com.disasterconnect.domain.ServerEndpointConfig
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
abstract class BindingsModule {

    @Binds
    @Singleton
    abstract fun bindAuthGateway(impl: AuthRepository): AuthGateway

    @Binds
    @Singleton
    abstract fun bindAdminStatsDataSource(impl: ReportRepository): AdminStatsDataSource

    @Binds
    @Singleton
    abstract fun bindServerEndpointConfig(impl: ServerConfig): ServerEndpointConfig
}
