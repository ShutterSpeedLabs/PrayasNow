package com.example.prayasnow.data

import androidx.room.*
import kotlinx.coroutines.flow.Flow

@Dao
interface QuizProgressDao {
    @Query("SELECT * FROM quiz_progress WHERE userId = :userId AND quizId = :quizId ORDER BY lastUpdated DESC LIMIT 1")
    suspend fun getLatestProgress(userId: String, quizId: String): QuizProgress?
    
    @Query("SELECT * FROM quiz_progress WHERE userId = :userId AND quizId = :quizId")
    suspend fun getProgress(userId: String, quizId: String): QuizProgress?
    
    @Query("SELECT * FROM quiz_progress WHERE userId = :userId ORDER BY lastUpdated DESC")
    suspend fun getAllProgressForUser(userId: String): List<QuizProgress>
    
    @Query("SELECT * FROM quiz_progress WHERE userId = :userId AND quizId LIKE :quizIdPattern ORDER BY lastUpdated DESC")
    suspend fun getProgressByQuizPattern(userId: String, quizIdPattern: String): List<QuizProgress>
    
    @Query("SELECT MAX(score) FROM quiz_progress WHERE userId = :userId AND quizId = :quizId AND completed = 1")
    suspend fun getBestScore(userId: String, quizId: String): Int?
    
    @Query("SELECT COUNT(*) FROM quiz_progress WHERE userId = :userId AND completed = 1")
    suspend fun getCompletedQuizCount(userId: String): Int
    
    @Query("SELECT * FROM quiz_progress WHERE userId = :userId AND completed = 0")
    suspend fun getIncompleteProgress(userId: String): List<QuizProgress>
    
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertProgress(progress: QuizProgress)
    
    @Update
    suspend fun updateProgress(progress: QuizProgress)
    
    @Query("DELETE FROM quiz_progress WHERE id = :progressId")
    suspend fun deleteProgressById(progressId: String)
    
    @Delete
    suspend fun deleteProgress(progress: QuizProgress)
    
    @Query("DELETE FROM quiz_progress WHERE userId = :userId")
    suspend fun deleteAllProgressForUser(userId: String)
    
    @Query("SELECT * FROM quiz_progress WHERE userId = :userId AND quizId = :quizId AND completed = 1 ORDER BY score DESC LIMIT 1")
    suspend fun getBestAttempt(userId: String, quizId: String): QuizProgress?
}