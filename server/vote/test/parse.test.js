import assert from 'node:assert/strict';
import test from 'node:test';
import {parseVote} from '../src/index.js';

const good = {id: '3f2b8c1e-5d4a-4c6b-9e8f-0a1b2c3d4e5f', choice: 'yes', model: 'Pixel 7 Pro', android: '17', app: '2.4.1'};

test('accepts what the app sends, and only those fields', () => {
  assert.deepEqual(parseVote({...good, phone: '0771234567'}), good);
  assert.equal(parseVote({...good, android: '18 Beta'}).android, '18 Beta');
});

test('never stores an unexpected model name', () => {
  assert.equal(parseVote({...good, model: '<script>'}).model, 'Other');
  assert.equal(parseVote({...good, model: 'SM-S938B'}).model, 'Other');
});

test('refuses anything else', () => {
  for (const bad of [null, [], {}, {...good, id: 'x'}, {...good, choice: 'maybe'}, {...good, android: '17; DROP'}, {...good, app: 'x'}, {...good, model: 7}]) {
    assert.equal(parseVote(bad), null);
  }
});
