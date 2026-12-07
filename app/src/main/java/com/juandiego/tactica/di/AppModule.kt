package com.juandiego.tactica.di

import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.juandiego.tactica.data.repository.FirebaseAuthRepository
import com.juandiego.tactica.data.repository.FirestoreDirectoryRepository
import com.juandiego.tactica.data.repository.FirestoreLiveMatchRepository
import com.juandiego.tactica.data.repository.FirestoreTeamRepository
import com.juandiego.tactica.domain.repository.AuthRepository
import com.juandiego.tactica.domain.repository.DirectoryRepository
import com.juandiego.tactica.domain.repository.LiveMatchRepository
import com.juandiego.tactica.domain.repository.TeamRepository
import com.juandiego.tactica.domain.rules.Clock
import com.juandiego.tactica.domain.rules.SystemClockImpl
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

/** Proveedores de Firebase y del reloj (objetos externos que Hilt no sabe construir). */
@Module
@InstallIn(SingletonComponent::class)
object FirebaseModule {
    @Provides
    @Singleton
    fun provideFirebaseAuth(): FirebaseAuth = FirebaseAuth.getInstance()

    @Provides
    @Singleton
    fun provideFirestore(): FirebaseFirestore = FirebaseFirestore.getInstance()

    @Provides
    @Singleton
    fun provideClock(): Clock = SystemClockImpl
}

/** Une cada contrato del dominio con su implementación en Firebase. */
@Module
@InstallIn(SingletonComponent::class)
abstract class RepositoryModule {
    @Binds
    @Singleton
    abstract fun bindAuthRepository(impl: FirebaseAuthRepository): AuthRepository

    @Binds
    @Singleton
    abstract fun bindTeamRepository(impl: FirestoreTeamRepository): TeamRepository

    @Binds
    @Singleton
    abstract fun bindDirectoryRepository(impl: FirestoreDirectoryRepository): DirectoryRepository

    @Binds
    @Singleton
    abstract fun bindLiveMatchRepository(impl: FirestoreLiveMatchRepository): LiveMatchRepository
}
