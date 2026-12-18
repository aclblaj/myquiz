document.addEventListener('click', event => {
    const trigger = event.target.closest('button[data-action], a[data-action]');
    if (!trigger) return;

    const action = window[trigger.dataset.action];
    if (typeof action !== 'function') return;
    event.preventDefault();

    if (trigger.dataset.actionSelf === 'true') action(trigger);
    else if (trigger.hasAttribute('data-action-id')) action(trigger.dataset.actionId, trigger);
    else if (trigger.hasAttribute('data-action-arg')) action(trigger.dataset.actionArg, trigger);
    else action();
});

document.addEventListener('change', event => {
    if (event.target.matches('.js-reset-page-on-change')) {
        const page = event.target.form?.querySelector('[name="page"]');
        if (page) page.value = '1';
    }

    const trigger = event.target.closest('[data-action][data-action-self="true"]');
    if (!trigger) return;
    const action = window[trigger.dataset.action];
    if (typeof action === 'function') action(trigger);
});

document.addEventListener('submit', event => {
    const form = event.target;
    if (!(form instanceof HTMLFormElement)) return;

    const confirmation = event.submitter?.dataset.confirm || form.dataset.confirm;
    if (confirmation && !window.confirm(confirmation)) {
        event.preventDefault();
        return;
    }

    const action = form.dataset.submitAction;
    if (action && typeof window[action] === 'function') window[action](event);
    if (event.defaultPrevented || form.method.toLowerCase() !== 'post') return;
    if (form.dataset.submitting === 'true') {
        event.preventDefault();
        return;
    }
    form.dataset.submitting = 'true';
    form.setAttribute('aria-busy', 'true');
});

window.addEventListener('pageshow', () => {
    document.querySelectorAll('form[data-submitting]').forEach(form => {
        delete form.dataset.submitting;
        form.removeAttribute('aria-busy');
    });
});

// Native disclosure controls work without JavaScript; Escape is an enhancement.
document.addEventListener('keydown', event => {
    if (event.key !== 'Escape') return;
    const disclosure = event.target.closest('details.ui-actions-menu[open], details.ui-confirm[open]');
    if (!disclosure) return;
    disclosure.open = false;
    disclosure.querySelector('summary')?.focus();
});
