(() => {
    const form = document.getElementById('duplicateForm');
    if (!form) return;
    const course = document.getElementById('courseSelect');
    const bank = document.getElementById('questionBankSelect');
    const author = document.getElementById('authorSelect');
    const refresh = document.getElementById('refreshCriteria');
    const status = document.getElementById('filterOptionsStatus');
    const error = document.getElementById('filterOptionsError');
    const actionButtons = form.querySelectorAll('button[name="action"]:not([value="loadCascade"])');
    let pending;
    let loading = false;
    let failed = false;

    function updateScope() {
        const courseText = course.selectedOptions[0]?.text || '';
        const bankText = bank.selectedOptions[0]?.text || '';
        const authorText = author.selectedOptions[0]?.text || '';
        document.getElementById('scopeSummary').textContent = loading ? 'Loading available choices…' : failed ? 'Choices could not be loaded. Update them before starting an action.' : !course.value ? 'Choose a course to define the scope.' : author.value ? `Author: ${authorText} · Question bank: ${bankText} · Course: ${courseText}` : bank.value ? `Question bank: ${bankText} · Course: ${courseText}` : `Full course: ${courseText}`;
        actionButtons.forEach(button => { button.disabled = !course.value || loading || failed; });
    }

    function replaceOptions(select, items, placeholder, value = '') {
        select.replaceChildren(new Option(placeholder, ''));
        items.forEach(item => select.add(new Option(item.name || `#${item.id}`, item.id)));
        select.value = [...select.options].some(option => option.value === value) ? value : '';
    }

    async function loadChoices() {
        pending?.abort();
        const request = new AbortController();
        pending = request;
        const courseId = course.value;
        const bankId = bank.value;
        failed = false;
        error.hidden = true;
        bank.disabled = true;
        author.disabled = true;
        loading = !!courseId;
        status.hidden = !loading;
        status.textContent = 'Loading question banks and authors…';
        updateScope();
        if (!courseId) {
            replaceOptions(bank, [], '-- All question banks --');
            replaceOptions(author, [], '-- All authors --');
            refresh.hidden = true;
            return;
        }
        const query = new URLSearchParams({courseId});
        if (bankId) query.set('questionBankId', bankId);
        try {
            const response = await fetch(`${form.dataset.optionsUrl}?${query}`, {headers: {Accept: 'application/json'}, signal: request.signal});
            if (!response.ok) throw new Error('Choices unavailable');
            const options = await response.json();
            if (!Array.isArray(options.questionBanks) || !Array.isArray(options.authors)) throw new Error('Incomplete choices');
            if (pending !== request) return;
            replaceOptions(bank, options.questionBanks, '-- All question banks --', bankId);
            replaceOptions(author, options.authors, '-- All authors --');
            bank.disabled = false;
            author.disabled = !bank.value;
            refresh.hidden = true;
        } catch (failure) {
            if (failure.name === 'AbortError' || pending !== request) return;
            failed = true;
            error.hidden = false;
            error.textContent = 'Could not load choices. Your scope has not been submitted. Use “Update available choices” to retry on the server.';
            refresh.hidden = false;
        } finally {
            if (pending === request) {
                loading = false;
                status.hidden = true;
                updateScope();
            }
        }
    }

    course.addEventListener('change', () => { bank.value = ''; author.value = ''; loadChoices(); });
    bank.addEventListener('change', () => { author.value = ''; loadChoices(); });
    author.addEventListener('change', updateScope);
    form.addEventListener('submit', event => {
        if (event.submitter?.value !== 'loadCascade' && (loading || failed)) event.preventDefault();
    });
    refresh.hidden = true;
    updateScope();
})();
