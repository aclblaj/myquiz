(() => {
    const form = document.getElementById('question-editor-form');
    if (!form) return;
    const prefix = form.dataset.idPrefix || '';
    const sampleButton = form.querySelector('[data-editor-sample]');
    const feedback = document.getElementById('editor-feedback');
    const bank = form.querySelector('[data-editor-bank]');

    bank?.addEventListener('change', () => {
        const option = bank.selectedOptions[0];
        if (!option?.value) return;
        form.querySelector('[data-editor-course]').value = option.dataset.course || '';
        form.querySelector('[data-editor-bank-name]').value = option.dataset.questionBankName || '';
    });

    if (!sampleButton) return;
    sampleButton.hidden = false;
    sampleButton.addEventListener('click', async () => {
        if (!window.confirm('Replace the current fields with a sample question? This does not save your changes.')) return;
        sampleButton.disabled = true;
        feedback.hidden = false;
        feedback.textContent = 'Loading sample…';
        try {
            const response = await fetch(form.dataset.sampleUrl, {headers: {Accept: 'application/json'}});
            if (!response.ok) throw new Error('Sample could not be loaded');
            const sample = await response.json();
            if (!sample || typeof sample.text !== 'string') throw new Error('Incomplete sample');
            const values = {
                title: sample.title, text: sample.text, chapter: sample.chapter,
                authorName: sample.author?.name || sample.authorName,
                course: sample.course, questionBankName: sample.questionBankName,
                answerReferenceText: sample.answerReferenceText
            };
            if (form.dataset.questionEditor === 'MULTICHOICE') {
                for (let i = 1; i <= 4; i++) {
                    values[`response${i}`] = sample[`response${i}`];
                    values[`weightResponse${i}`] = sample[`weightResponse${i}`] ?? 0;
                }
            } else {
                values.response = sample.response1;
            }
            for (const [name, value] of Object.entries(values)) {
                const id = ['weightResponse1', 'weightResponse2', 'weightResponse3', 'weightResponse4'].includes(name) ? name : prefix + name;
                const control = document.getElementById(id);
                if (control) control.value = value ?? '';
            }
            if (bank) bank.value = [...bank.options].some(option => option.value === String(sample.questionBankId)) ? String(sample.questionBankId) : '';
            feedback.textContent = 'Sample loaded. Review all fields before saving.';
        } catch {
            feedback.textContent = 'Could not load a sample. Your current fields have been kept. Try again later.';
        } finally {
            sampleButton.disabled = false;
        }
    });
})();
