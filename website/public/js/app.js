/**
 * PrayasNow website frontend (SPA, vanilla JS + Firebase Auth)
 * Calls the Node.js + PostgreSQL API at window.__API_BASE__
 */

const API = window.__API_BASE__ || '';
const { auth, signInWithEmailAndPassword, createUserWithEmailAndPassword, signInWithPopup, GoogleAuthProvider, signOut, onAuthStateChanged, sendPasswordResetEmail, sendEmailVerification } = window.prayasnowAuth;

let currentUser = null; // { uid, email, displayName, photoURL, isAdmin, alias, ... }
let isLoading = true;

// ================= router =================
const routes = {
  '': renderHome,
  'home': renderHome,
  'exam': renderExamDetail,
  'test': renderTestDetail,
  'player': renderPlayer,
  'result': renderResult,
  'history': renderHistory,
  'bookmarks': renderBookmarks,
  'profile': renderProfile,
  'login': renderLogin,
  'admin': renderAdmin,
};

function getRoute() {
  const hash = location.hash.replace(/^#\/?/, '');
  const parts = hash.split('/');
  return { name: parts[0] || 'home', args: parts.slice(1) };
}

function navigate(name, ...args) {
  location.hash = [name, ...args].filter(Boolean).join('/');
}

function router() {
  const { name, args } = getRoute();
  const handler = routes[name] || renderHome;
  renderPage(() => handler(...args));
}

function renderPage(render) {
  const root = document.getElementById('appRoot');
  root.innerHTML = '<div style="text-align:center;padding:48px 0;"><div class="spinner"></div> <span>Loading...</span></div>';
  setTimeout(render, 0);
}

function setActiveNav(id) {
  document.querySelectorAll('#navLinks a').forEach(a => {
    a.classList.toggle('btn-primary', a.dataset.nav === id);
    a.classList.toggle('btn-outline', a.dataset.nav !== id);
  });
}

// ================= auth helpers =================
async function getIdToken() {
  const user = auth.currentUser;
  if (!user) return null;
  return user.getIdToken();
}

async function apiRequest(path, { method = 'GET', body, authRequired = true } = {}) {
  const headers = { 'Content-Type': 'application/json' };
  if (authRequired) {
    const token = await getIdToken();
    if (token) headers.Authorization = 'Bearer ' + token;
    else if (authRequired) throw new Error('Not signed in');
  }
  const res = await fetch(API + path, { method, headers, body: body ? JSON.stringify(body) : undefined });
  if (!res.ok) {
    const err = await res.json().catch(() => ({}));
    throw new Error(err.error || `Request failed (${res.status})`);
  }
  if (res.status === 204) return null;
  return res.json();
}

async function ensureUserRecord() {
  const u = auth.currentUser;
  if (!u) return null;
  // Register in the database only after the email address is verified.
  if (!u.emailVerified) {
    currentUser = null;
    updateAuthUI();
    return null;
  }
  try {
    // /api/auth/verify upserts the local user record from the Firebase token.
    const data = await apiRequest('/api/auth/verify', { method: 'POST', authRequired: true });
    currentUser = data.user;
    updateAuthUI();
    return currentUser;
  } catch (e) {
    currentUser = { uid: u.uid, email: u.email, displayName: u.displayName, photoURL: u.photoURL, isAdmin: false, alias: 'Prayas-' + u.uid.slice(0,6) };
    updateAuthUI();
    return currentUser;
  }
}

/**
 * Sends the verification email. Prefers the site's own mailbox (support@ via the API);
 * falls back to Firebase's noreply@ email when the server has no SMTP configured.
 */
async function sendVerificationEmail(user) {
  try {
    await apiRequest('/api/auth/send-verification', { method: 'POST', authRequired: true });
  } catch (_) {
    await sendEmailVerification(user).catch(() => {});
  }
}

function updateAuthUI() {
  const placeholder = document.getElementById('authPlaceholder');
  if (!placeholder) return;
  if (currentUser) {
    const name = currentUser.displayName || currentUser.email || 'User';
    placeholder.innerHTML = `
      <div class="dropdown" id="userDropdown">
        <div class="btn btn-outline user-menu" onclick="toggleUserMenu()" id="userBtn">
          <div class="avatar">${(currentUser.displayName || currentUser.email || 'U').charAt(0).toUpperCase()}</div>
          <span style="margin-left:6px;font-size:0.9rem;font-weight:600">${name}</span>
          <svg width="12" height="12" fill="none" stroke="currentColor" stroke-width="2" viewBox="0 0 24 24"><path d="M19 9l-7 7-7-7"/></svg>
        </div>
        <div class="dropdown-menu" id="userMenu">
          <div class="dropdown-item" onclick="navigate('profile')">Profile</div>
          <div class="dropdown-item" onclick="navigate('bookmarks')">Bookmarks</div>
          <div class="dropdown-item" onclick="navigate('history')">History</div>
          ${currentUser.isAdmin ? '<div class="dropdown-item" onclick="navigate(\'admin\')">Admin Panel</div>' : ''}
          <div class="dropdown-item danger" onclick="handleSignOut()">Sign out</div>
        </div>
      </div>
    `;
  } else {
    placeholder.innerHTML = '<a href="#" class="btn btn-primary" onclick="renderLogin(); return false;">Sign in</a>';
  }
}

window.toggleUserMenu = function() {
  document.getElementById('userDropdown').classList.toggle('open');
};
window.handleSignOut = async function() {
  try { await signOut(auth); } catch (_) {}
  currentUser = null;
  updateAuthUI();
  navigate('home');
};

function requireAuth() {
  if (!auth.currentUser) { navigate('login'); return false; }
  return true;
}

// ================= pages =================

function renderLogin() {
  const root = document.getElementById('appRoot');
  setActiveNav('');
  root.innerHTML = `
    <div class="auth-page">
      <div class="auth-card card">
        <div style="text-align:center;margin-bottom:24px">
          <div class="logo" style="font-size:1.5rem"></div>
          <h2 style="margin-top:12px">Welcome to PrayasNow</h2>
          <p style="color:var(--muted);font-size:0.9rem">Sign in to take tests, track progress, and download question banks.</p>
        </div>
        <div class="form-group" id="loginMode" style="display:none">
          <label>Full name</label>
          <input type="text" id="signupName" placeholder="Your name" />
        </div>
        <div class="form-group">
          <label>Email</label>
          <input type="email" id="loginEmail" placeholder="you@example.com" />
        </div>
        <div class="form-group">
          <label>Password</label>
          <input type="password" id="loginPassword" placeholder="••••••••" />
        </div>
        <div class="error" id="loginError"></div>
        <div class="success-msg" id="loginSuccess"></div>
        <button class="btn btn-primary" id="loginBtn" style="width:100%" onclick="handleAuthSubmit()">Sign in</button>
        <p style="margin-top:12px;text-align:center;font-size:0.9rem;color:var(--muted)">
          Don't have an account? <b onclick="toggleSignup()" style="color:var(--primary);cursor:pointer">Create account</b>
        </p>
        <p style="margin-top:8px;text-align:center">
          <b onclick="sendReset()" style="color:var(--primary);cursor:pointer;font-size:0.9rem">Forgot password?</b>
        </p>
        <hr style="margin:16px 0;border:none;border-top:1px solid var(--border)" />
        <button class="btn btn-outline" id="googleBtn" style="width:100%" onclick="handleGoogleSignIn()">Continue with Google</button>
        <p class="admin-link" style="margin-top:12px">Already have access? <a href="#" onclick="renderLogin();return false">Sign in</a></p>
      </div>
    </div>
  `;
  window.toggleSignup = function() {
    const m = document.getElementById('loginMode');
    const b = document.querySelector('b[onclick="toggleSignup()"]');
    const btn = document.getElementById('loginBtn');
    if (m.style.display === 'none') {
      m.style.display = 'block';
      btn.textContent = 'Create account';
      b.textContent = 'Already have an account? Sign in';
    } else {
      m.style.display = 'none';
      btn.textContent = 'Sign in';
      b.textContent = "Don't have an account? Create account";
    }
  };
  window.handleAuthSubmit = async function() {
    const email = document.getElementById('loginEmail').value.trim();
    const password = document.getElementById('loginPassword').value;
    const name = document.getElementById('signupName') ? document.getElementById('signupName').value.trim() : '';
    const errorEl = document.getElementById('loginError');
    const successEl = document.getElementById('loginSuccess');
    const btn = document.getElementById('loginBtn');
    errorEl.style.display = 'none'; successEl.style.display = 'none';
    if (!email || !password) { errorEl.textContent = 'Please enter email and password'; errorEl.style.display = 'block'; return; }
    if (!/^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(email)) { errorEl.textContent = 'Please enter a valid email address'; errorEl.style.display = 'block'; return; }
    btn.disabled = true; btn.textContent = 'Working...';
    try {
      const mode = document.getElementById('loginMode').style.display !== 'none' ? 'signup' : 'login';
      if (mode === 'signup') {
        if (!name) { errorEl.textContent = 'Please enter your name'; errorEl.style.display = 'block'; btn.disabled = false; btn.textContent = 'Create account'; return; }
        if (password.length < 6) { errorEl.textContent = 'Password must be at least 6 characters'; errorEl.style.display = 'block'; btn.disabled = false; btn.textContent = 'Create account'; return; }
        const cred = await createUserWithEmailAndPassword(auth, email, password);
        await cred.user.updateProfile({ displayName: name });
        await sendVerificationEmail(cred.user);
        await signOut(auth);
        currentUser = null;
        updateAuthUI();
        alert('Account created. Check your inbox and verify your email, then sign in.');
        navigate('login');
        return;
      }
      const cred = await signInWithEmailAndPassword(auth, email, password);
      if (!cred.user.emailVerified) {
        await sendVerificationEmail(cred.user);
        await signOut(auth);
        alert('Please verify your email first. Check your inbox for the verification link.');
        navigate('login');
        return;
      }
      await ensureUserRecord();
      navigate('home');
    } catch (e) {
      errorEl.textContent = e.message; errorEl.style.display = 'block';
      btn.disabled = false; btn.textContent = btn.textContent.replace('Working...', document.getElementById('loginMode').style.display !== 'none' ? 'Create account' : 'Sign in');
    }
  };
  window.handleGoogleSignIn = async function() {
    const btn = document.getElementById('googleBtn');
    btn.disabled = true; btn.textContent = 'Working...';
    try {
      const provider = new GoogleAuthProvider();
      await signInWithPopup(auth, provider);
      await ensureUserRecord();
      navigate('home');
    } catch (e) {
      document.getElementById('loginError').textContent = e.message;
      document.getElementById('loginError').style.display = 'block';
      btn.disabled = false; btn.textContent = 'Continue with Google';
    }
  };
  window.sendReset = async function() {
    const email = prompt('Enter your email to reset password:');
    if (!email) return;
    try {
      await sendPasswordResetEmail(auth, email);
      document.getElementById('loginSuccess').textContent = 'Reset email sent.';
      document.getElementById('loginSuccess').style.display = 'block';
    } catch (e) { document.getElementById('loginError').textContent = e.message; document.getElementById('loginError').style.display = 'block'; }
  };
}

async function renderHome() {
  const root = document.getElementById('appRoot');
  setActiveNav('home');
  if (!auth.currentUser) {
    root.innerHTML = `
      <div class="page">
        <div class="card" style="max-width:600px;margin:0 auto;text-align:center">
          <div class="logo" style="font-size:2rem;margin-bottom:16px"></div>
          <h1>PrayasNow</h1>
          <p style="color:var(--muted);margin-bottom:24px">Sign in to browse exams, take tests, and track your progress.</p>
          <button class="btn btn-primary" onclick="renderLogin();return false;">Sign in</button>
        </div>
      </div>
    `;
    return;
  }
  try {
    const { exams } = await apiRequest('/api/exams', { authRequired: false });
    const examsHtml = exams.map(e => `
      <div class="exam-card" onclick="navigate('exam', '${e.id}')">
        <div class="exam-card-body">
          <span class="badge">${e.category}</span>
          <div class="exam-title">${e.name}</div>
          <div class="exam-sub">${e.groupName || ''} • ${e.description || ''}</div>
        </div>
      </div>
    `).join('');
    root.innerHTML = `
      <div class="page">
        <div class="card-header"><div class="card-title">Exams</div></div>
        <div class="grid">${examsHtml || '<div class="empty">No exams available yet.</div>'}</div>
        <p style="text-align:center;color:var(--muted);margin-top:16px">
          Sign in with Firebase to track your attempts, bookmarks, and downloads across all devices.
        </p>
      </div>
    `;
  } catch (e) {
    root.innerHTML = `<div class="page"><div class="card"><div class="error">Failed to load exams: ${e.message}</div></div></div>`;
  }
}

async function renderExamDetail(examId) {
  const root = document.getElementById('appRoot');
  setActiveNav('exams');
  try {
    const { exam } = await apiRequest(`/api/exams/${examId}`, { authRequired: false });
    const { tests } = await apiRequest(`/api/exams/${examId}/tests`, { authRequired: false });
    const testsHtml = tests.map(t => `
      <div class="test-card" onclick="navigate('test', '${t.id}')">
        <div class="test-card-body">
          <div class="flex" style="justify-content:space-between;align-items:flex-start;margin-bottom:6px">
            <div class="badge ${t.isPublished ? 'published' : ''}">${t.type}</div>
            ${t.durationMinutes > 0 ? `<span class="badge">${t.durationMinutes} min</span>` : ''}
          </div>
          <div class="test-title">${t.title}</div>
          <div class="test-meta">${t.description || ''}</div>
          <div class="test-meta">${t.questionCount || 0} questions • ${t.maxMarks || 0} marks</div>
          ${!t.isPublished ? '<div style="color:var(--danger);font-size:0.85rem;margin-top:8px">Not published yet</div>' : ''}
        </div>
      </div>
    `).join('');
    root.innerHTML = `
      <div class="page">
        <div class="card-header">
          <div class="card-title">${exam.name}</div>
          <a href="#" onclick="navigate('home');return false;" class="btn btn-outline">← Back to exams</a>
        </div>
        <p style="color:var(--muted);margin-bottom:16px">${exam.description || ''}</p>
        <div class="grid">${testsHtml || '<div class="empty">No tests available yet.</div>'}</div>
      </div>
    `;
  } catch (e) {
    root.innerHTML = `<div class="page"><div class="card"><div class="error">Failed to load exam: ${e.message}</div></div></div>`;
  }
}

async function renderTestDetail(testId) {
  const root = document.getElementById('appRoot');
  setActiveNav('exams');
  try {
    const { test } = await apiRequest(`/api/tests/${testId}`, { authRequired: false });
    const canTake = auth.currentUser !== null;
    root.innerHTML = `
      <div class="page">
        <div class="card-header">
          <div class="card-title">${test.title}</div>
          <a href="#" onclick="navigate('exam', '${test.examId}');return false;" class="btn btn-outline">← Back</a>
        </div>
        <p style="color:var(--muted);margin-bottom:16px">${test.description || ''}</p>
        <div class="test-meta"><strong>${test.questionCount || 0}</strong> questions • <strong>${test.maxMarks || 0}</strong> marks • ${test.durationMinutes > 0 ? test.durationMinutes + ' min' : 'Untimed'} • ${test.type}</div>
        ${canTake
          ? `<button class="btn btn-primary" onclick="navigate('player', '${testId}')">Start Test</button>
             <button class="btn btn-outline" onclick="navigate('player', '${testId}', 'PRACTICE')">Practice Mode</button>`
          : `<div class="empty">Please sign in to take this test.</div><button class="btn btn-primary" onclick="renderLogin();return false;">Sign in</button>`
        }
      </div>
    `;
  } catch (e) {
    root.innerHTML = `<div class="page"><div class="card"><div class="error">Failed to load test: ${e.message}</div></div></div>`;
  }
}

async function renderPlayer(testId, mode = 'EXAM') {
  if (!requireAuth()) return;
  const root = document.getElementById('appRoot');
  setActiveNav('exams');
  root.innerHTML = `
    <div class="page player">
      <div class="card">
        <div class="card-header">
          <div class="card-title">Test #${testId}</div>
          <div class="flex" style="gap:8px">
            <button class="btn btn-outline" onclick="navigate('test', '${testId}')">Back</button>
            <span class="timer" id="timer">--:--</span>
          </div>
        </div>
        <div class="progress"><div class="progress-bar" id="progressBar"></div></div>
        <div class="palette" id="palette"></div>
        <div id="questionContainer" style="min-height:300px"></div>
        <div class="nav-controls">
          <button class="btn btn-outline" id="prevBtn" onclick="prevQuestion()">← Previous</button>
          <button class="btn btn-primary" id="nextBtn" onclick="nextQuestion()">Next →</button>
          <button class="btn btn-danger" id="submitBtn" onclick="confirmSubmit()">Submit Test</button>
        </div>
      </div>
    </div>
  `;

  // Load session or questions
  let questions = [];
  let currentIndex = 0;
  let answers = {}; // questionId -> selectedIndex
  let marked = new Set();
  let startTime = Date.now();
  let timerInterval = null;
  let testDuration = 0;

  try {
    // Try to resume session
    const sess = await apiRequest(`/api/user/sessions/${testId}`);
    const { questions: qlist } = await apiRequest(`/api/tests/${testId}/questions`);
    questions = qlist;
    if (sess.session) {
      try {
        const payload = JSON.parse(sess.session.payload_json || '{}');
        answers = payload.answers || {};
        marked = new Set(payload.marked || []);
        currentIndex = payload.currentIndex || 0;
      } catch (_) {}
    }

    renderQuestion();
    startTimer();
  } catch (e) {
    root.innerHTML = `<div class="page"><div class="card"><div class="error">Failed to load test: ${e.message}</div></div></div>`;
  }

  function startTimer() {
    const test = null; // we don't have duration here easily; fetch again
    // For simplicity: no hard timer; track elapsed
    timerInterval = setInterval(() => {
      const elapsed = Math.floor((Date.now() - startTime) / 1000);
      const m = Math.floor(elapsed / 60).toString().padStart(2, '0');
      const s = (elapsed % 60).toString().padStart(2, '0');
      document.getElementById('timer').textContent = `${m}:${s}`;
    }, 1000);
  }

  function renderQuestion() {
    const q = questions[currentIndex];
    const isAnswered = answers[q.id] !== undefined;
    const palette = document.getElementById('palette');
    palette.innerHTML = questions.map((_, i) => {
      const answered = answers[questions[i].id] !== undefined;
      const isMarked = marked.has(questions[i].id);
      const isCurrent = i === currentIndex;
      return `<button class="palette-btn ${isCurrent ? 'current' : ''} ${answered ? 'answered' : ''} ${isMarked ? 'marked' : ''}" onclick="jumpTo(${i})">${i + 1}</button>`;
    }).join('');
    document.getElementById('progressBar').style.width = ((currentIndex + 1) / questions.length * 100) + '%';
    document.getElementById('prevBtn').disabled = currentIndex === 0;
    document.getElementById('nextBtn').disabled = currentIndex === questions.length - 1;
    document.getElementById('submitBtn').textContent = 'Submit Test';

    const opts = Array.isArray(q.options) ? q.options : JSON.parse(q.options || '[]');
    const optionsHtml = opts.map((opt, i) => `
      <label class="option ${answers[q.id] === i ? 'selected' : ''}" onclick="selectOption(${i})">
        <input type="radio" name="q" value="${i}" ${answers[q.id] === i ? 'checked' : ''} />
        <span>${opt}</span>
      </label>
    `).join('');
    document.getElementById('questionContainer').innerHTML = `
      <div class="question-card">
        <div class="q-text">${currentIndex + 1}. ${q.text}</div>
        <div class="options">${optionsHtml}</div>
        ${q.explanation && mode === 'PRACTICE' ? `<div style="margin-top:12px;padding:12px;background:#f0fdf4;border:1px solid #bbf7d0;border-radius:8px;font-size:0.9rem;color:#166534"><strong>Explanation:</strong> ${q.explanation}</div>` : ''}
        <div style="margin-top:12px;display:flex;gap:8px">
          <button class="btn btn-outline" style="flex:1" onclick="toggleMark('${q.id}')">${marked.has(q.id) ? 'Unmark' : 'Mark for review'}</button>
        </div>
      </div>
    `;
  }

  window.selectOption = function(i) {
    answers[questions[currentIndex].id] = i;
    renderQuestion();
    saveSession();
  };
  window.prevQuestion = function() { if (currentIndex > 0) { currentIndex--; renderQuestion(); } };
  window.nextQuestion = function() { if (currentIndex < questions.length - 1) { currentIndex++; renderQuestion(); } };
  window.jumpTo = function(i) { currentIndex = i; renderQuestion(); };
  window.toggleMark = function(qid) {
    if (marked.has(qid)) marked.delete(qid); else marked.add(qid);
    renderQuestion();
    saveSession();
  };
  window.confirmSubmit = function() {
    if (!confirm('Submit your test? You cannot change answers after submission.')) return;
    submitTest();
  };

  async function saveSession() {
    try {
      await apiRequest('/api/user/sessions', {
        method: 'POST', authRequired: true,
        body: { testId, examId: '', mode, state: 'IN_PROGRESS', payload: { answers, marked: Array.from(marked), currentIndex } }
      });
    } catch (_) {}
  }

  async function submitTest() {
    clearInterval(timerInterval);
    // Score client-side (matches Android practice-first grading)
    let score = 0, correct = 0, total = questions.length;
    for (const q of questions) {
      const sel = answers[q.id];
      if (sel !== undefined) {
        if (sel === q.correctOptionIndex) { correct++; score += q.points; }
        else { score -= Math.max(0, q.points * 0); } // no negative marking on website for simplicity
      }
    }
    const maxScore = questions.reduce((a, q) => a + (q.points || 1), 0);
    try {
      const result = await apiRequest('/api/user/attempts', {
        method: 'POST', authRequired: true,
        body: { testId, examId: '', mode, scoreHundredths: score * 100, maxScoreHundredths: maxScore * 100, correctCount: correct, totalQuestions: total, payload: { answers, questions } }
      });
      await apiRequest(`/api/user/sessions/${testId}`, { method: 'DELETE', authRequired: true });
      navigate('result', result.attempt.id);
    } catch (e) {
      alert('Submit failed: ' + e.message);
    }
  }
}

async function renderResult(attemptId) {
  if (!requireAuth()) return;
  const root = document.getElementById('appRoot');
  setActiveNav('history');
  try {
    const { attempt } = await apiRequest(`/api/user/attempts/${attemptId}`);
    const pct = attempt.maxScoreHundredths > 0 ? Math.round((attempt.scoreHundredths / attempt.maxScoreHundredths) * 100) : 0;
    root.innerHTML = `
      <div class="page">
        <div class="result-card card">
          <div class="score-ring" style="--pct:${pct}%" data-pct="${pct}%"></div>
          <div style="font-size:1.5rem;font-weight:800">${attempt.scoreHundredths > 0 ? attempt.scoreHundredths / 100 : 0} / ${attempt.maxScoreHundredths / 100}</div>
          <div style="color:var(--muted);margin-bottom:24px">${attempt.correctCount} / ${attempt.totalQuestions} correct</div>
          <div class="stats-row">
            <div class="stat"><div class="stat-value">${attempt.scoreHundredths > 0 ? attempt.scoreHundredths / 100 : 0}</div><div class="stat-label">Score</div></div>
            <div class="stat"><div class="stat-value">${attempt.correctCount}</div><div class="stat-label">Correct</div></div>
            <div class="stat"><div class="stat-value">${attempt.totalQuestions - attempt.correctCount}</div><div class="stat-label">Wrong / Unattempted</div></div>
          </div>
          <div class="flex mt-8 mb-8">
            <button class="btn btn-primary" onclick="navigate('history')">View History</button>
            <button class="btn btn-outline" onclick="navigate('home')">Browse Tests</button>
          </div>
        </div>
      </div>
    `;
  } catch (e) {
    root.innerHTML = `<div class="page"><div class="card"><div class="error">Failed to load result: ${e.message}</div></div></div>`;
  }
}

async function renderHistory() {
  if (!requireAuth()) return;
  const root = document.getElementById('appRoot');
  setActiveNav('history');
  try {
    const { attempts } = await apiRequest('/api/user/attempts');
    const rows = attempts.map(a => `
      <tr>
        <td>${new Date(a.submittedAt).toLocaleDateString()}</td>
        <td>${a.testId}</td>
        <td>${a.scoreHundredths > 0 ? (a.scoreHundredths/100).toFixed(2) : 0} / ${(a.maxScoreHundredths/100).toFixed(2)}</td>
        <td>${a.correctCount} / ${a.totalQuestions}</td>
        <td><a href="#" onclick="navigate('result', '${a.id}');return false;">View</a></td>
      </tr>
    `).join('');
    root.innerHTML = `
      <div class="page">
        <div class="card-header"><div class="card-title">Attempt History</div></div>
        <table>
          <thead><tr><th>Date</th><th>Test</th><th>Score</th><th>Correct</th><th></th></tr></thead>
          <tbody>${rows || '<tr><td colspan="5" class="empty">No attempts yet.</td></tr>'}</tbody>
        </table>
      </div>
    `;
  } catch (e) {
    root.innerHTML = `<div class="page"><div class="card"><div class="error">Failed to load history: ${e.message}</div></div></div>`;
  }
}

async function renderBookmarks() {
  if (!requireAuth()) return;
  const root = document.getElementById('appRoot');
  setActiveNav('bookmarks');
  try {
    const { bookmarks } = await apiRequest('/api/user/bookmarks');
    const items = bookmarks.map(b => `
      <div class="card" style="padding:12px">
        <div class="flex" style="justify-content:space-between;align-items:center">
          <div>
            <div class="test-title" style="font-size:0.95rem">${b.text || 'Bookmarked question'}</div>
            <div class="test-meta">Test: ${b.testId}</div>
          </div>
          <button class="btn btn-danger" style="padding:6px 12px;font-size:0.85rem" onclick="removeBookmark('${b.questionId}')">Remove</button>
        </div>
      </div>
    `).join('');
    root.innerHTML = `
      <div class="page">
        <div class="card-header"><div class="card-title">Bookmarks</div></div>
        ${items || '<div class="empty">No bookmarks yet.</div>'}
      </div>
    `;
    window.removeBookmark = async function(qid) {
      if (!confirm('Remove this bookmark?')) return;
      await apiRequest(`/api/user/bookmarks/${qid}`, { method: 'DELETE', authRequired: true });
      renderBookmarks();
    };
  } catch (e) {
    root.innerHTML = `<div class="page"><div class="card"><div class="error">Failed to load bookmarks: ${e.message}</div></div></div>`;
  }
}

async function renderProfile() {
  if (!requireAuth()) return;
  const root = document.getElementById('appRoot');
  setActiveNav('profile');
  try {
    const { user } = await apiRequest('/api/auth/me');
    root.innerHTML = `
      <div class="page">
        <div class="card-header"><div class="card-title">Profile</div></div>
        <div class="card">
          <div class="flex" style="align-items:center;gap:16px;margin-bottom:24px">
            <div class="avatar">${(user.displayName || user.email || 'U').charAt(0).toUpperCase()}</div>
            <div>
              <div style="font-weight:700">${user.displayName || user.email}</div>
              <div style="color:var(--muted);font-size:0.9rem">${user.email}</div>
              ${user.isAdmin ? '<div style="color:var(--success);font-size:0.85rem;margin-top:4px">Admin</div>' : ''}
            </div>
          </div>
          <div class="form-group">
            <label>Display name</label>
            <input type="text" id="profileName" value="${user.displayName || ''}" />
          </div>
          <div class="form-group">
            <label>Alias (public handle)</label>
            <input type="text" id="profileAlias" value="${user.alias || ''}" />
          </div>
          <button class="btn btn-primary" onclick="updateProfile()">Save changes</button>
        </div>
      </div>
    `;
    window.updateProfile = async function() {
      const name = document.getElementById('profileName').value.trim();
      const alias = document.getElementById('profileAlias').value.trim();
      try {
        await apiRequest('/api/auth/profile', { method: 'PATCH', authRequired: true, body: { display_name: name || null, alias: alias || null } });
        alert('Profile updated.');
        renderProfile();
      } catch (e) { alert('Update failed: ' + e.message); }
    };
  } catch (e) {
    root.innerHTML = `<div class="page"><div class="card"><div class="error">Failed to load profile: ${e.message}</div></div></div>`;
  }
}

// Admin panel (simplified)
async function renderAdmin() {
  if (!requireAuth()) return;
  if (!currentUser || !currentUser.isAdmin) {
    document.getElementById('appRoot').innerHTML = `<div class="page"><div class="card"><div class="error">Admin access required.</div></div></div>`;
    return;
  }
  const root = document.getElementById('appRoot');
  setActiveNav('admin');
  try {
    const { exams } = await apiRequest('/api/admin/exams');
    const items = exams.map(e => `
      <div class="card" style="padding:12px">
        <div class="flex" style="justify-content:space-between;align-items:center">
          <div>
            <div class="test-title">${e.name}</div>
            <div class="test-meta">${e.id} • ${e.category}</div>
          </div>
          <div class="flex" style="gap:8px">
            <button class="btn btn-outline" onclick="editExam('${e.id}')" style="padding:6px 12px;font-size:0.85rem">Edit</button>
            <button class="btn btn-danger" onclick="deleteExam('${e.id}')" style="padding:6px 12px;font-size:0.85rem">Delete</button>
          </div>
        </div>
      </div>
    `).join('');
    root.innerHTML = `
      <div class="page">
        <div class="card-header">
          <div class="card-title">Admin Panel</div>
          <button class="btn btn-primary" onclick="showAddExam()">+ Add Exam</button>
        </div>
        <div id="adminExamForm" style="display:none;margin-bottom:24px" class="card">
          <div class="form-group"><label>Exam ID</label><input type="text" id="newExamId" placeholder="e.g. cbse-class-6"></div>
          <div class="form-group"><label>Name</label><input type="text" id="newExamName" placeholder="e.g. CBSE Class 6"></div>
          <div class="form-group"><label>Category</label><input type="text" id="newExamCat" value="SCHOOL"></div>
          <button class="btn btn-primary" onclick="addExam()">Create</button>
          <button class="btn btn-outline" onclick="hideAddExam()" style="margin-left:8px">Cancel</button>
        </div>
        ${items}
      </div>
    `;
    window.showAddExam = function(){ document.getElementById('adminExamForm').style.display = 'block'; };
    window.hideAddExam = function(){ document.getElementById('adminExamForm').style.display = 'none'; };
    window.addExam = async function() {
      const id = document.getElementById('newExamId').value.trim();
      const name = document.getElementById('newExamName').value.trim();
      const cat = document.getElementById('newExamCat').value.trim();
      if (!id || !name) return alert('ID and name required');
      await apiRequest('/api/admin/exams', { method: 'POST', authRequired: true, body: { id, name, shortName: name, description: '', category: cat, isActive: true } });
      hideAddExam(); renderAdmin();
    };
    window.editExam = async function(id) {
      const name = prompt('New exam name:');
      if (!name) return;
      await apiRequest('/api/admin/exams', { method: 'POST', authRequired: true, body: { id, name, shortName: name, description: '', category: 'SCHOOL', isActive: true } });
      renderAdmin();
    };
    window.deleteExam = async function(id) {
      if (!confirm('Delete this exam?')) return;
      await apiRequest('/api/admin/exams/' + id, { method: 'DELETE', authRequired: true });
      renderAdmin();
    };
  } catch (e) {
    root.innerHTML = `<div class="page"><div class="card"><div class="error">Admin load failed: ${e.message}</div></div></div>`;
  }
}

// ================= init =================
onAuthStateChanged(auth, async (u) => {
  isLoading = false;
  if (u) {
    await ensureUserRecord();
  } else {
    currentUser = null;
    updateAuthUI();
  }
  router();
});

window.addEventListener('hashchange', router);

// Expose navigate globally for inline handlers
window.navigate = navigate;
