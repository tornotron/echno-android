package org.echno.feature.project.data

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
abstract class ProjectDataModule {
    @Binds
    abstract fun bindProjectRepository(repository: DefaultProjectRepository): ProjectRepository

    companion object {
        @Provides
        @Singleton
        fun provideProjectApi(retrofit: Retrofit): ProjectApi = retrofit.create()
    }
}
