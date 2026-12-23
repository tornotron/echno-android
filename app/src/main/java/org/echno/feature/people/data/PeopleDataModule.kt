package org.echno.feature.people.data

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
abstract class PeopleDataModule {
    @Binds
    abstract fun bindPeopleRepository(repository: DefaultPeopleRepository): PeopleRepository

    companion object {
        @Provides
        @Singleton
        fun providePeopleApi(retrofit: Retrofit): PeopleApi = retrofit.create()
    }
}
