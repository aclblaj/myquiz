(function () {
    const tokenField = document.querySelector('#csrf-token-form input[name="_csrf"]');
    if (!tokenField) return;

    const token = tokenField.value;
    const unsafeMethods = new Set(['POST', 'PUT', 'PATCH', 'DELETE']);
    const originalFetch = window.fetch.bind(window);

    window.submitCsrfPost = function (url) {
        const form = document.createElement('form');
        form.method = 'post';
        form.action = url;
        const field = document.createElement('input');
        field.type = 'hidden';
        field.name = '_csrf';
        field.value = token;
        form.appendChild(field);
        document.body.appendChild(form);
        form.submit();
    };

    window.fetch = function (resource, options) {
        const requestOptions = options || {};
        const method = (requestOptions.method || (resource instanceof Request ? resource.method : 'GET')).toUpperCase();
        const target = new URL(resource instanceof Request ? resource.url : resource, window.location.href);
        if (unsafeMethods.has(method) && target.origin === window.location.origin) {
            const headers = new Headers(requestOptions.headers || (resource instanceof Request ? resource.headers : undefined));
            headers.set('X-CSRF-TOKEN', token);
            return originalFetch(resource, Object.assign({}, requestOptions, { headers }));
        }
        return originalFetch(resource, requestOptions);
    };
})();
