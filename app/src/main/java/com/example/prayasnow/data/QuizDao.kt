package com.example.prayasnow.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query

/**
 * Read cache for takeable questions. Content is written by the admin panel straight to
 * Firestore; this table only exists so a quiz that was opened before still works offline.
 *
 * The previous admin-side CRUD and `syncStatus` helpers were removed with the move to a
 * single writer; nothing in the app ever called them.
 */
@Dao
interface QuizDao {
    @Query("SELECT * FROM quizzes WHERE quizId = :quizId AND isActive = 1 ORDER BY timestamp ASC")
    suspend fun getQuestionsForQuiz(quizId: String): List<Quiz>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertQuizzes(quizzes: List<Quiz>)

    @Query("DELETE FROM quizzes WHERE quizId = :quizId")
    suspend fun deleteQuestionsForQuiz(quizId: String)
}
