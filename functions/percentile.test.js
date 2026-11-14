const assert = require("node:assert");
const test = require("node:test");
const { computePercentile } = require("./index.js");

// The percentile is the one piece of ranking arithmetic, so it is tested directly rather
// than through the Firestore emulator. The rules that matter: an empty field cannot divide
// by zero, the top score is the 100th percentile, and the floor is 0.

test("a field of one with nobody better is the 100th percentile", () => {
  assert.strictEqual(computePercentile(0, 1), 100);
});

test("the top score beats the whole field", () => {
  assert.strictEqual(computePercentile(0, 100), 100);
});

test("the bottom score is the 0th percentile", () => {
  assert.strictEqual(computePercentile(99, 100), 1);
  assert.strictEqual(computePercentile(100, 100), 0);
});

test("a score in the middle is the share it beat", () => {
  // 40 of 100 scored strictly higher, so this beat 60 of them.
  assert.strictEqual(computePercentile(40, 100), 60);
});

test("percentile is clamped when more entries are better than the field", () => {
  // Can only happen if a stale count overshoots; a negative percentile would be nonsense.
  assert.strictEqual(computePercentile(150, 100), 0);
});

test("an empty field does not divide by zero", () => {
  assert.strictEqual(computePercentile(0, 0), 0);
});

test("percentile is rounded to two decimal places", () => {
  // 1 of 3 better -> 66.666...%, stored as 66.67.
  assert.strictEqual(computePercentile(1, 3), 66.67);
});