package com.example.prayasnow.repository

import com.example.prayasnow.data.QuizProgress

interface ProgressRepository {
    suspend fun saveQuizProgress(userId: String, quizId: String, progress: QuizProgress)
    suspend fun getQuizProgress(userId: String, quizId: String): QuizProgress?
    suspend fun loadProgressLocally(userId: String, quizId: String): QuizProgress?
    suspend fun canReattempt(userId: String, quizId: String): Boolean
    suspend fun getBestScore(userId: String, quizId: String): Int
    suspend fun getAllProgressForUser(userId: String): List<QuizProgress>
}