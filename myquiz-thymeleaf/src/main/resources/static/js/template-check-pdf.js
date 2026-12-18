let availableModels = [];
let isOllamaConnected = false;

// Check Ollama status on page load
window.addEventListener('DOMContentLoaded', function() {
    checkOllamaStatus();
});

async function checkOllamaStatus() {
    const statusDiv = document.getElementById('ollama-status');
    const statusText = document.getElementById('status-text');
    const modelSelection = document.getElementById('model-selection');
    const modelSelect = document.getElementById('llm-model');

    statusDiv.className = 'status-indicator checking';
    statusText.textContent = 'Checking Ollama connection...';

    try {
        const response = await fetch('/check-pdf/ollama-status');
        const data = await response.json();
        const statusMessage = apiErrorMessage({status: response.status, payload: data},
            'The Ollama service is temporarily unavailable. Please try again later.');

        if (data.status === 'online') {
            statusDiv.className = 'status-indicator online';
            statusText.textContent = '🟢 ' + data.message;
            isOllamaConnected = true;

            // Populate model dropdown
            if (data.models && data.models.length > 0) {
                availableModels = data.models;
                modelSelect.replaceChildren();
                data.models.forEach(model => {
                    const option = document.createElement('option');
                    option.value = model;
                    option.textContent = model;
                    modelSelect.appendChild(option);
                });
                modelSelection.classList.remove('is-hidden');
            }
        } else {
            statusDiv.className = 'status-indicator offline';
            statusText.textContent = '🔴 ' + statusMessage;
            isOllamaConnected = false;
            modelSelection.classList.add('is-hidden');
        }
    } catch (error) {
        console.error('Error checking Ollama status:', error);
        statusDiv.className = 'status-indicator offline';
        statusText.textContent = '🔴 ' + apiErrorMessage(error,
            'The Ollama service is temporarily unavailable. Please try again later.');
        isOllamaConnected = false;
        modelSelection.classList.add('is-hidden');
    }
}

async function submitQuestion(event) {
    event.preventDefault();

    if (!isOllamaConnected) {
        showMessage('Ollama is not connected. Please check the connection.', 'error');
        return;
    }

    const fileInput = document.getElementById('pdf-file');
    const questionInput = document.getElementById('question');
    const modelSelect = document.getElementById('llm-model');
    const submitBtn = document.getElementById('submit-btn');

    if (!fileInput.files || fileInput.files.length === 0) {
        showMessage('Please select a PDF file', 'error');
        return;
    }

    const file = fileInput.files[0];
    const question = questionInput.value.trim();

    if (!question) {
        showMessage('Please enter a question', 'error');
        return;
    }

    // Disable submit button
    submitBtn.disabled = true;
    submitBtn.textContent = '⏳ Processing...';

    try {
        const formData = new FormData();
        formData.append('file', file);
        formData.append('question', question);
        if (modelSelect.value) {
            formData.append('model', modelSelect.value);
        }

        const response = await fetch('/check-pdf/ask', {
            method: 'POST',
            body: formData
        });

        const result = await response.json();

        if (response.ok && result.success) {
            displayResponse(result);
            showMessage('Question answered successfully!', 'success');
        } else {
            showMessage('Error: ' + apiErrorMessage(
                {status: response.status, payload: result},
                'Could not process the PDF question. Please try again.'), 'error');
        }
    } catch (error) {
        console.error('Error submitting question:', error);
        showMessage('Failed to submit question: ' + apiErrorMessage(error, 'Could not submit question. Please try again.'), 'error');
    } finally {
        submitBtn.disabled = false;
        submitBtn.textContent = '❓ Ask Question';
    }
}

function displayResponse(result) {
    const responseSection = document.getElementById('response-section');
    const responseContent = document.getElementById('response-content');
    const responseMeta = document.getElementById('response-meta');

    responseContent.textContent = result.answer;

    const metadata = [
        ['📄 File: ', result.fileName],
        ['🤖 Model: ', result.model],
        ['📏 PDF Length: ', `${result.pdfLength} characters`]
    ];
    responseMeta.replaceChildren(...metadata.map(([label, value]) => {
        const item = document.createElement('span');
        const strong = document.createElement('strong');
        item.append(document.createTextNode(label), strong);
        strong.textContent = value ?? '';
        return item;
    }));

    responseSection.classList.remove('is-hidden');
    responseSection.scrollIntoView({ behavior: 'smooth', block: 'nearest' });
    responseSection.focus({ preventScroll: true });
}

function clearForm() {
    document.getElementById('pdf-question-form').reset();
    document.getElementById('response-section').classList.add('is-hidden');
    document.getElementById('message-container').replaceChildren();
}

function showMessage(text, type) {
    const container = document.getElementById('message-container');
    const message = document.createElement('div');
    message.className = `message ${type}`;
    message.setAttribute('role', type === 'error' ? 'alert' : 'status');
    message.setAttribute('aria-live', type === 'error' ? 'assertive' : 'polite');
    message.textContent = text;
    container.appendChild(message);

    // Auto-remove after 5 seconds
    setTimeout(() => {
        message.remove();
    }, 5000);
}
