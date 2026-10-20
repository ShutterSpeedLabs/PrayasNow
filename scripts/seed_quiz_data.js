const admin = require('firebase-admin');
const serviceAccount = require('../path/to/your/serviceAccountKey.json');

// Initialize Firebase Admin SDK
admin.initializeApp({
  credential: admin.credential.cert(serviceAccount)
});

const db = admin.firestore();

// Sample quiz data
const sampleQuizzes = [
  {
    id: 'math_quiz_1',
    title: 'Basic Mathematics',
    description: 'Test your basic math skills',
    subject: 'mathematics',
    difficulty: 'beginner',
    timeLimit: 600, // 10 minutes in seconds
    questions: [
      {
        question: 'What is 2 + 2?',
        options: ['3', '4', '5', '6'],
        answer: '4',
        explanation: 'The sum of 2 and 2 is 4.'
      },
      {
        question: 'What is 5 × 7?',
        options: ['25', '30', '35', '40'],
        answer: '35',
        explanation: '5 multiplied by 7 equals 35.'
      },
      {
        question: 'What is 100 ÷ 4?',
        options: ['20', '25', '30', '35'],
        answer: '25',
        explanation: '100 divided by 4 equals 25.'
      },
      {
        question: 'What is 15 - 8?',
        options: ['5', '6', '7', '8'],
        answer: '7',
        explanation: '15 minus 8 equals 7.'
      },
      {
        question: 'What is 3²?',
        options: ['6', '9', '12', '15'],
        answer: '9',
        explanation: '3 squared (3 × 3) equals 9.'
      },
      {
        question: 'What is 1/2 + 1/4?',
        options: ['1/6', '1/3', '3/4', '1/2'],
        answer: '3/4',
        explanation: '1/2 equals 2/4. 2/4 + 1/4 = 3/4.'
      },
      {
        question: 'What is 20% of 150?',
        options: ['20', '25', '30', '35'],
        answer: '30',
        explanation: '20% of 150 is 0.20 × 150 = 30.'
      },
      {
        question: 'What is the next number in the sequence: 2, 4, 8, 16, ...?',
        options: ['20', '24', '32', '64'],
        answer: '32',
        explanation: 'Each number is multiplied by 2 to get the next number (2×2=4, 4×2=8, 8×2=16, 16×2=32).'
      },
      {
        question: 'What is the area of a rectangle with length 5 and width 4?',
        options: ['9', '18', '20', '25'],
        answer: '20',
        explanation: 'Area of a rectangle = length × width = 5 × 4 = 20.'
      },
      {
        question: 'What is the value of π (pi) to two decimal places?',
        options: ['3.12', '3.14', '3.16', '3.18'],
        answer: '3.14',
        explanation: 'The value of π is approximately 3.14159... which rounds to 3.14 to two decimal places.'
      }
    ]
  },
  {
    id: 'science_quiz_1',
    title: 'General Science',
    description: 'Test your general science knowledge',
    subject: 'science',
    difficulty: 'beginner',
    timeLimit: 600, // 10 minutes in seconds
    questions: [
      {
        question: 'What is the chemical symbol for water?',
        options: ['CO2', 'H2O', 'NaCl', 'O2'],
        answer: 'H2O',
        explanation: 'Water is composed of two hydrogen atoms and one oxygen atom, hence H₂O.'
      },
      {
        question: 'Which planet is known as the Red Planet?',
        options: ['Venus', 'Mars', 'Jupiter', 'Saturn'],
        answer: 'Mars',
        explanation: 'Mars is often called the Red Planet due to iron oxide (rust) on its surface.'
      },
      {
        question: 'What is the powerhouse of the cell?',
        options: ['Nucleus', 'Mitochondria', 'Ribosome', 'Golgi Apparatus'],
        answer: 'Mitochondria',
        explanation: 'Mitochondria are known as the powerhouse of the cell because they generate most of the cell\'s supply of ATP.'
      },
      {
        question: 'What force keeps us on the ground?',
        options: ['Magnetism', 'Friction', 'Gravity', 'Tension'],
        answer: 'Gravity',
        explanation: 'Gravity is the force that attracts a body toward the center of the Earth.'
      },
      {
        question: 'What is the chemical symbol for gold?',
        options: ['Au', 'Ag', 'Fe', 'Pb'],
        answer: 'Au',
        explanation: 'The chemical symbol for gold is Au, from the Latin word \'aurum\'.'
      },
      {
        question: 'What is the hardest natural substance on Earth?',
        options: ['Gold', 'Iron', 'Diamond', 'Quartz'],
        answer: 'Diamond',
        explanation: 'Diamond is the hardest known natural material on the Mohs scale.'
      },
      {
        question: 'What is the main gas that makes up the Earth\'s atmosphere?',
        options: ['Oxygen', 'Carbon Dioxide', 'Nitrogen', 'Hydrogen'],
        answer: 'Nitrogen',
        explanation: 'Nitrogen makes up about 78% of the Earth\'s atmosphere.'
      },
      {
        question: 'What is the speed of light?',
        options: ['300,000 km/h', '300,000 m/s', '300,000,000 km/h', '300,000,000 m/s'],
        answer: '300,000,000 m/s',
        explanation: 'The speed of light in a vacuum is approximately 299,792,458 meters per second, often rounded to 300,000,000 m/s.'
      },
      {
        question: 'What is the chemical formula for table salt?',
        options: ['NaCl', 'H2O', 'CO2', 'C6H12O6'],
        answer: 'NaCl',
        explanation: 'Table salt is sodium chloride, with the chemical formula NaCl.'
      },
      {
        question: 'What is the largest organ in the human body?',
        options: ['Liver', 'Brain', 'Skin', 'Heart'],
        answer: 'Skin',
        explanation: 'The skin is the largest organ of the human body.'
      }
    ]
  }
];

// Function to seed the database
async function seedDatabase() {
  try {
    const batch = db.batch();
    const quizzesRef = db.collection('quizzes');
    
    // Add each quiz to the batch
    for (const quiz of sampleQuizzes) {
      const quizRef = quizzesRef.doc(quiz.id);
      batch.set(quizRef, {
        title: quiz.title,
        description: quiz.description,
        subject: quiz.subject,
        difficulty: quiz.difficulty,
        timeLimit: quiz.timeLimit,
        questions: quiz.questions
      });
      console.log(`Added quiz: ${quiz.title}`);
    }
    
    // Commit the batch
    await batch.commit();
    console.log('Successfully added all quizzes to Firestore!');
  } catch (error) {
    console.error('Error seeding database:', error);
  } finally {
    // Close the connection
    process.exit(0);
  }
}

// Run the seed function
seedDatabase();
