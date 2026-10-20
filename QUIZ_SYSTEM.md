# PrayasNow Quiz System

This document provides an overview of the quiz system implementation in the PrayasNow Android application.

## Features

- Dynamic quiz loading from Firestore
- Per-user quiz progress tracking
- Multiple questions per quiz
- Real-time feedback on answers
- Quiz results with explanations
- Offline support for attempted quizzes

## Data Structure

### Firestore Collections

#### `quizzes` Collection
- **Document ID**: Unique quiz ID (e.g., `math_quiz_1`)
- **Fields**:
  - `title`: String - Title of the quiz
  - `description`: String - Description of the quiz
  - `subject`: String - Subject/category of the quiz
  - `difficulty`: String - Difficulty level (beginner/intermediate/advanced)
  - `timeLimit`: Number - Time limit in seconds
  - `questions`: Array - List of question objects
    - `question`: String - The question text
    - `options`: Array - List of answer options
    - `answer`: String - The correct answer
    - `explanation`: String - Explanation of the answer

#### `users/{userId}/quiz_progress` Collection
- **Document ID**: Quiz ID
- **Fields**:
  - `quizId`: String - Reference to the quiz
  - `score`: Number - Current score
  - `currentQuestionIndex`: Number - Last attempted question index
  - `userAnswers`: Map - User's answers (question index → answer)
  - `lastUpdated`: Timestamp - Last update time
  - `completed`: Boolean - Whether the quiz is completed

## Setup Instructions

### 1. Firebase Configuration

1. Create a new Firebase project in the [Firebase Console](https://console.firebase.google.com/)
2. Add an Android app to your Firebase project
3. Download the `google-services.json` file and place it in the `app/` directory
4. Enable Firestore Database in your Firebase project
5. Deploy the security rules from `firestore.rules`

### 2. Add Sample Data

1. Install the required dependencies:
   ```bash
   npm install firebase-admin
   ```

2. Create a service account key:
   - Go to Firebase Console > Project Settings > Service Accounts
   - Click "Generate New Private Key"
   - Save the JSON file as `serviceAccountKey.json` in the `scripts/` directory

3. Run the seed script:
   ```bash
   node scripts/seed_quiz_data.js
   ```

## Implementation Details

### Key Components

1. **Repositories**
   - `QuizRepository`: Handles quiz data operations
   - `ProgressRepository`: Manages user progress tracking

2. **ViewModels**
   - `QuizListViewModel`: Manages the quiz list screen state
   - `QuizViewModel`: Handles quiz taking logic and state

3. **UI Components**
   - `QuizListScreen`: Displays available quizzes
   - `QuizTakingScreen`: Handles the quiz taking experience
   - `QuizResultScreen`: Shows quiz results and review

### Navigation

The quiz system uses a navigation graph with the following routes:
- `quiz_list`: List of available quizzes
- `quiz_taking/{quizId}`: Quiz taking screen
- `quiz_result/{quizId}`: Quiz results screen

## Security Rules

Security rules are defined in `firestore.rules` and enforce:
- Read access to quizzes for all authenticated users
- Write access to quizzes for admin users only
- Users can only read/write their own progress data

## Testing

### Unit Tests
Run the test suite with:
```bash
./gradlew test
```

### UI Tests
Run UI tests with:
```bash
./gradlew connectedAndroidTest
```

## Future Improvements

1. Add more question types (multiple correct answers, matching, etc.)
2. Implement quiz categories and filtering
3. Add leaderboards and achievements
4. Support for images in questions
5. Quiz timer with auto-submit
6. Offline support for quiz attempts
7. Quiz analytics and reporting
