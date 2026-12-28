package org.echno.feature.invitation.data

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
abstract class InvitationDataModule {
    @Binds
    abstract fun bindInvitationRepository(repository: DefaultInvitationRepository): InvitationRepository

    companion object {
        @Provides
        @Singleton
        fun provideInvitationApi(retrofit: Retrofit): InvitationApi = retrofit.create()
    }
}
