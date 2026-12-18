const assert = require('node:assert/strict');
const fs = require('node:fs');
const path = require('node:path');
const vm = require('node:vm');

const source = fs.readFileSync(
    path.resolve(__dirname, '../../main/resources/static/js/api-error.js'),
    'utf8'
);
const context = {window: {}};
vm.runInNewContext(source, context, {filename: 'api-error.js'});

const apiError = context.window.MyQuizApiError;
assert.ok(apiError);

assert.equal(
    apiError.message({payload: {code: 'QUESTION_NOT_FOUND', detail: 'database host=secret'}}, 'fallback'),
    'The requested question was not found.'
);
assert.equal(
    apiError.message({status: 503, message: 'connection refused at internal-host'}, 'fallback'),
    'A required service is temporarily unavailable. Please try again later.'
);
assert.equal(
    apiError.message({status: 500, payload: {detail: 'stack trace and credentials'}}, 'fallback'),
    'fallback'
);
assert.equal(
    apiError.message(new TypeError('password=secret'), 'Safe network fallback.'),
    'Safe network fallback.'
);

(async () => {
    const message = await apiError.messageFromResponse({
        status: 404,
        text: async () => JSON.stringify({code: 'AUTHOR_NOT_FOUND', detail: 'internal details'})
    }, 'fallback');
    assert.equal(message, 'The requested author was not found.');

    const invalidBodyMessage = await apiError.messageFromResponse({
        status: 503,
        text: async () => 'upstream exception: password=secret'
    }, 'fallback');
    assert.equal(
        invalidBodyMessage,
        'A required service is temporarily unavailable. Please try again later.'
    );

    console.log('api-error.test.js: all assertions passed');
})().catch(error => {
    console.error(error);
    process.exitCode = 1;
});
