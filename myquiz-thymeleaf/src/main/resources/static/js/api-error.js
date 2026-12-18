(function (window) {
    'use strict';

    const messages = {
        VALIDATION_FAILED: 'Please check the submitted values.',
        INVALID_ARGUMENT: 'Please check the submitted values.',
        RESOURCE_NOT_FOUND: 'The requested resource was not found.',
        QUESTION_NOT_FOUND: 'The requested question was not found.',
        QUESTION_BANK_NOT_FOUND: 'The requested question bank was not found.',
        AUTHOR_NOT_FOUND: 'The requested author was not found.',
        COURSE_NOT_FOUND: 'The requested course was not found.',
        CONFLICT: 'The request conflicts with the current state.',
        ACCESS_DENIED: 'You do not have permission to perform this operation.',
        AUTHENTICATION_REQUIRED: 'Your session has expired. Please log in again.',
        DEPENDENCY_UNAVAILABLE: 'A required service is temporarily unavailable. Please try again later.',
        INTERNAL_ERROR: 'An unexpected error occurred. Please try again later.'
    };

    function codeForStatus(status) {
        switch (Number(status)) {
            case 400: return 'VALIDATION_FAILED';
            case 401: return 'AUTHENTICATION_REQUIRED';
            case 403: return 'ACCESS_DENIED';
            case 404: return 'RESOURCE_NOT_FOUND';
            case 409: return 'CONFLICT';
            case 503: return 'DEPENDENCY_UNAVAILABLE';
            default: return Number(status) >= 500 ? 'INTERNAL_ERROR' : 'INVALID_ARGUMENT';
        }
    }

    function parsePayload(value) {
        if (!value || typeof value !== 'string') return null;
        try {
            const parsed = JSON.parse(value);
            return parsed && typeof parsed === 'object' ? parsed : null;
        } catch (ignored) {
            return null;
        }
    }

    function safeMessage(error, fallback) {
        const source = error && typeof error === 'object' ? error : {};
        const payload = source.payload || parsePayload(source.message) || parsePayload(source.responseText);
        const code = payload && typeof payload.code === 'string'
            ? payload.code
            : (source.status ? codeForStatus(source.status) : null);
        if (code === 'INTERNAL_ERROR' && fallback) return fallback;
        return messages[code] || fallback || messages.INTERNAL_ERROR;
    }

    async function messageFromResponse(response, fallback) {
        let payload = null;
        try {
            const body = await response.text();
            payload = parsePayload(body);
        } catch (ignored) {
            // The status still provides a safe fallback when the body is unreadable.
        }
        return safeMessage({status: response.status, payload: payload}, fallback);
    }

    window.MyQuizApiError = {
        message: safeMessage,
        messageFromResponse: messageFromResponse
    };
    window.apiErrorMessage = safeMessage;
}(window));
