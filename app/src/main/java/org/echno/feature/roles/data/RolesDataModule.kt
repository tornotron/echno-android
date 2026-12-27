package org.echno.feature.roles.data

import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton
import retrofit2.Retrofit
import retrofit2.create

@Module
@InstallIn(SingletonComponent::class)
abstract class RolesDataModule {
    @Binds
    abstract fun bindRolesRepository(repository: DefaultRolesRepository): RolesRepository

    companion object {
        @Provides
        @Singleton
        fun provideRolesApi(retrofit: Retrofit): RolesApi = retrofit.create()
    }
}
