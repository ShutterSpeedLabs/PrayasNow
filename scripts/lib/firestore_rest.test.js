const test = require('node:test');
const assert = require('node:assert/strict');

const { encodeValue } = require('./firestore_rest');

/**
 * The wire encoding is the contract between this script and Firestore. A number stored as a
 * double when it was meant to be an integer is the kind of mistake that only shows up later,
 * as a range query that silently misses rows.
 */
test('integers stay integers', () => {
  assert.deepEqual(encodeValue(107), { integerValue: '107' });
});

test('integers are strings on the wire, because the API has no 64-bit JSON number', () => {
  const large = Number.MAX_SAFE_INTEGER;
  assert.deepEqual(encodeValue(large), { integerValue: String(large) });
});

test('non-integers become doubles', () => {
  assert.deepEqual(encodeValue(1.5), { doubleValue: 1.5 });
});

test('strings, booleans and null map to their own value kinds', () => {
  assert.deepEqual(encodeValue('SSC'), { stringValue: 'SSC' });
  assert.deepEqual(encodeValue(true), { booleanValue: true });
  assert.deepEqual(encodeValue(false), { booleanValue: false });
  assert.deepEqual(encodeValue(null), { nullValue: null });
  assert.deepEqual(encodeValue(undefined), { nullValue: null });
});

test('arrays encode element by element, preserving order', () => {
  assert.deepEqual(encodeValue(['A', 'B']), {
    arrayValue: { values: [{ stringValue: 'A' }, { stringValue: 'B' }] },
  });
});

test('an empty array is an empty arrayValue, not an omitted field', () => {
  assert.deepEqual(encodeValue([]), { arrayValue: { values: [] } });
});

test('nested objects encode recursively', () => {
  assert.deepEqual(encodeValue({ year: 2026, source: 'SSC' }), {
    mapValue: {
      fields: {
        year: { integerValue: '2026' },
        source: { stringValue: 'SSC' },
      },
    },
  });
});

test('an empty object is a valid empty map', () => {
  // `reference` defaults to {} on every question, so this is the common case, not an edge one.
  // Firestore echoes it back as `{"mapValue":{}}`, but on write the empty `fields` must be there.
  assert.deepEqual(encodeValue({}), { mapValue: { fields: {} } });
});

test('a field name containing a dot is rejected, because Firestore would read it as a path', () => {
  assert.throws(() => encodeValue({ 'a.b': 1 }), /contains a dot/);
});

test('a non-finite number is rejected rather than stored as null', () => {
  assert.throws(() => encodeValue(Number.NaN), /unsupported number/);
  assert.throws(() => encodeValue(Number.POSITIVE_INFINITY), /unsupported number/);
});

test('an unsupported type is rejected rather than silently dropped', () => {
  assert.throws(() => encodeValue(() => {}), /unsupported value type/);
});