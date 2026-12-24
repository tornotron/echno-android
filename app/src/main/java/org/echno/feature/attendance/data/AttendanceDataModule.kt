package org.echno.feature.attendance.data

import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton
import org.echno.feature.attendance.device.FusedLocationReader
import org.echno.feature.attendance.device.LocationReader
import retrofit2.Retrofit
import retrofit2.create

@Module
@InstallIn(SingletonComponent::class)
abstract class AttendanceDataModule {
    @Binds
    abstract fun bindAttendanceRepository(repository: DefaultAttendanceRepository): AttendanceRepository

    @Binds
    abstract fun bindLocationReader(reader: FusedLocationReader): LocationReader

    companion object {
        @Provides
        @Singleton
        fun provideAttendanceApi(retrofit: Retrofit): AttendanceApi = retrofit.create()
    }
}
