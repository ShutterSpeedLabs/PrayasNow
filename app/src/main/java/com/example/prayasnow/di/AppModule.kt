package com.example.prayasnow.di

import android.content.Context
import com.example.prayasnow.data.AppDatabase
import com.example.prayasnow.repository.AuthRepository
import com.example.prayasnow.repository.FirestoreProgressRepository
import com.example.prayasnow.repository.FirestoreQuizRepository
import com.example.prayasnow.repository.FirebaseQuizDataRepository
import com.example.prayasnow.repository.ProgressRepository
import com.example.prayasnow.repository.QuizRepository
import com.example.prayasnow.utils.FirebaseSeeder

import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.ktx.firestore
import com.google.firebase.ktx.Firebase
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object AppModule {
    
    @Provides
    @Singleton
    fun provideFirebaseAuth(): FirebaseAuth {
        return FirebaseAuth.getInstance()
    }
    
    @Provides
    @Singleton
    fun provideFirebaseFirestore(): FirebaseFirestore {
        return Firebase.firestore
    }
    
    @Provides
    @Singleton
    fun provideAppDatabase(@ApplicationContext context: Context): AppDatabase {
        return AppDatabase.getDatabase(context)
    }
    
    @Provides
    @Singleton
    fun provideAuthRepository(
        auth: FirebaseAuth,
        firestore: FirebaseFirestore,
        database: AppDatabase
    ): AuthRepository {
        return AuthRepository(auth, firestore, database)
    }
    
    @Provides
    @Singleton
    fun provideQuizRepository(firestore: FirebaseFirestore, database: AppDatabase): QuizRepository {
        return QuizRepository(firestore, database)
    }
    
    @Provides
    @Singleton
    fun provideFirestoreQuizRepository(firestore: FirebaseFirestore): FirestoreQuizRepository {
        return FirestoreQuizRepository(firestore)
    }
    
    @Provides
    @Singleton
    fun provideProgressRepository(firestore: FirebaseFirestore): ProgressRepository {
        return FirestoreProgressRepository(firestore)
    }
    
    @Provides
    @Singleton
    fun provideFirebaseQuizDataRepository(firestore: FirebaseFirestore): FirebaseQuizDataRepository {
        return FirebaseQuizDataRepository(firestore)
    }
    
    @Provides
    @Singleton
    fun provideFirebaseSeeder(firebaseQuizRepository: FirebaseQuizDataRepository): FirebaseSeeder {
        return FirebaseSeeder(firebaseQuizRepository)
    }

}