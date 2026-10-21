#!/usr/bin/env node
/**
 * Seeds the content collections the app actually reads:
 *   subjects/{id}, quizzes/{id}, questions/{id}   (each question carries quizId)
 *
 * Usage:
 *   npm install firebase-admin
 *   node scripts/seed_quiz_data.js /path/to/serviceAccountKey.json
 *
 * Set ADMIN_UID=<firebase uid> to also create admins/{uid}; that document is what
 * unlocks the admin panel, and Firestore rules deny all client writes to it.
 *
 * Fixed document ids make this safe to re-run against a test project: existing sample
 * documents are overwritten. User profiles, progress and attempts are never touched.
 */
const path = require('path');
const admin = require('firebase-admin');

const credentialPath = process.argv[2] || process.env.GOOGLE_APPLICATION_CREDENTIALS;
if (!credentialPath) {
  console.error('Usage: node scripts/seed_quiz_data.js <serviceAccountKey.json>');
  process.exit(1);
}

admin.initializeApp({
  credential: admin.credential.cert(require(path.resolve(credentialPath))),
});

const db = admin.firestore();
const now = admin.firestore.Timestamp.now();

const subjects = [
  {
    id: 'mathematics',
    name: 'Mathematics',
    description: 'Arithmetic, fractions and everyday number sense.',
    iconName: 'Calculate',
    color: '#1565C0',
    sortOrder: 0,
  },
  {
    id: 'science',
    name: 'Science',
    description: 'Living things, matter and the world around us.',
    iconName: 'Science',
    color: '#2E7D32',
    sortOrder: 1,
  },
];

const quizzes = [
  {
    id: 'math_basics',
    subjectId: 'mathematics',
    title: 'Basic Mathematics',
    description: 'Ten quick questions on arithmetic.',
    difficulty: 'EASY',
    timeLimit: 10, // minutes; 0 means untimed
    questions: [
      { q: 'What is 2 + 2?', options: ['3', '4', '5', '6'], a: '4', why: '2 + 2 = 4.' },
      { q: 'What is 5 x 7?', options: ['25', '30', '35', '40'], a: '35', why: '5 multiplied by 7 is 35.' },
      { q: 'What is 100 / 4?', options: ['20', '25', '30', '35'], a: '25', why: '100 divided by 4 is 25.' },
      { q: 'What is 15 - 8?', options: ['5', '6', '7', '8'], a: '7', why: '15 minus 8 is 7.' },
      { q: 'What is 3 squared?', options: ['6', '9', '12', '15'], a: '9', why: '3 x 3 = 9.' },
      { q: 'What is 1/2 + 1/4?', options: ['1/6', '1/3', '3/4', '1/2'], a: '3/4', why: '2/4 + 1/4 = 3/4.' },
      { q: 'What is 20% of 150?', options: ['20', '25', '30', '35'], a: '30', why: '0.20 x 150 = 30.' },
      { q: 'What comes next: 2, 4, 8, 16, ...?', options: ['20', '24', '32', '64'], a: '32', why: 'Each number doubles.' },
      { q: 'Area of a 5 by 4 rectangle?', options: ['9', '18', '20', '25'], a: '20', why: 'Area = length x width.' },
      { q: 'What is pi to two decimal places?', options: ['3.12', '3.14', '3.16', '3.18'], a: '3.14', why: 'Pi is about 3.14159.' },
    ],
  },
  {
    id: 'science_basics',
    subjectId: 'science',
    title: 'General Science',
    description: 'Ten questions on matter, space and the human body.',
    difficulty: 'EASY',
    timeLimit: 10,
    questions: [
      { q: 'What is the chemical formula for water?', options: ['CO2', 'H2O', 'NaCl', 'O2'], a: 'H2O', why: 'Water has two hydrogen atoms and one oxygen atom.' },
      { q: 'Which planet is called the Red Planet?', options: ['Venus', 'Mars', 'Jupiter', 'Saturn'], a: 'Mars', why: 'Iron oxide on its surface makes Mars look red.' },
      { q: 'Which organelle is the powerhouse of the cell?', options: ['Nucleus', 'Mitochondria', 'Ribosome', 'Golgi apparatus'], a: 'Mitochondria', why: 'Mitochondria generate most of the cell ATP.' },
      { q: 'Which force keeps us on the ground?', options: ['Magnetism', 'Friction', 'Gravity', 'Tension'], a: 'Gravity', why: 'Gravity pulls bodies towards the centre of the Earth.' },
      { q: 'What is the chemical symbol for gold?', options: ['Au', 'Ag', 'Fe', 'Pb'], a: 'Au', why: 'Au comes from the Latin aurum.' },
      { q: 'What is the hardest natural substance?', options: ['Gold', 'Iron', 'Diamond', 'Quartz'], a: 'Diamond', why: 'Diamond tops the Mohs hardness scale.' },
      { q: 'What gas makes up most of the atmosphere?', options: ['Oxygen', 'Carbon dioxide', 'Nitrogen', 'Hydrogen'], a: 'Nitrogen', why: 'Nitrogen is about 78% of the atmosphere.' },
      { q: 'What is the speed of light?', options: ['300,000 km/h', '300,000 m/s', '300,000,000 km/h', '300,000,000 m/s'], a: '300,000,000 m/s', why: 'Light travels about 299,792,458 m/s in a vacuum.' },
      { q: 'What is the chemical formula for table salt?', options: ['NaCl', 'H2O', 'CO2', 'C6H12O6'], a: 'NaCl', why: 'Table salt is sodium chloride.' },
      { q: 'What is the largest organ of the human body?', options: ['Liver', 'Brain', 'Skin', 'Heart'], a: 'Skin', why: 'Skin is the largest organ by surface area and weight.' },
    ],
  },
];

async function seed() {
  const batch = db.batch();
  const pointsPerQuestion = 10;

  for (const subject of subjects) {
    const quizCount = quizzes.filter((quiz) => quiz.subjectId === subject.id).length;
    batch.set(db.collection('subjects').doc(subject.id), {
      ...subject,
      categories: [],
      quizCount,
      difficulty: 'EASY',
      isActive: true,
      createdAt: now,
      updatedAt: now,
    });
  }

  for (const quiz of quizzes) {
    const questionIds = quiz.questions.map((_, index) => `${quiz.id}_q${index + 1}`);

    quiz.questions.forEach((item, index) => {
      const id = questionIds[index];
      batch.set(db.collection('questions').doc(id), {
        id,
        quizId: quiz.id,
        subjectId: quiz.subjectId,
        quizTitle: quiz.title,
        question: item.q,
        options: item.options,
        correctAnswer: item.a,
        explanation: item.why,
        difficulty: quiz.difficulty,
        tags: [],
        imageUrl: '',
        points: pointsPerQuestion,
        createdAt: now,
        updatedAt: now,
        createdBy: 'seed',
        isActive: true,
        version: 1,
      });
    });

    batch.set(db.collection('quizzes').doc(quiz.id), {
      id: quiz.id,
      title: quiz.title,
      description: quiz.description,
      subjectId: quiz.subjectId,
      category: '',
      questionIds,
      totalQuestions: questionIds.length,
      totalPoints: questionIds.length * pointsPerQuestion,
      timeLimit: quiz.timeLimit,
      difficulty: quiz.difficulty,
      tags: [],
      thumbnailUrl: '',
      isPublished: true,
      isActive: true,
      createdAt: now,
      updatedAt: now,
      createdBy: 'seed',
      version: 1,
      metadata: {},
    });
  }

  const adminUid = process.env.ADMIN_UID;
  if (adminUid) {
    batch.set(db.collection('admins').doc(adminUid), { createdAt: now, source: 'seed' });
  }

  await batch.commit();
  console.log(`Seeded ${subjects.length} subjects, ${quizzes.length} quizzes and ` +
    `${quizzes.reduce((sum, quiz) => sum + quiz.questions.length, 0)} questions.`);
  if (adminUid) console.log(`Granted admin access to ${adminUid}.`);
}

seed().catch((error) => {
  console.error('Seeding failed:', error);
  process.exitCode = 1;
});
