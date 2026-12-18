let isOllamaConnected = false;

// Sample questions for testing
const samples = {
    1: {
        title: "Capitala Frantei",
        text: "Care este capitala Frantei?",
        response1: "Paris",
        response2: "London",
        response3: "Berlin",
        response4: "Madrid",
        weight1: "100",
        weight2: "0",
        weight3: "0",
        weight4: "0",
        language: "ro",
        chapter: "Geografie",
        author: "Test Author",
        course: "Geografia Europei",
        questionBankName: "Capitale",
        type: "MULTICHOICE"
    },
    2: {
        title: "Programming Languages",
        text: "Which programming language is primarily used for web development?",
        response1: "JavaScript",
        response2: "Assembly",
        response3: "COBOL",
        response4: "Fortran",
        weight1: "100",
        weight2: "0",
        weight3: "0",
        weight4: "0",
        language: "en",
        chapter: "Web Development",
        author: "Test Author",
        course: "Computer Science",
        questionBankName: "Programming Basics",
        type: "MULTICHOICE"
    },
    3: {
        title: "Capitala Frantei cu erori",
        text: "Care este capitala tarii Franta si cati locuitori are aceasta oras?",
        response1: "Paris - aproximativ 2 milioane",
        response2: "London - aproximativ 9 milioane",
        response3: "Berlin - aproximativ 4 milioane",
        response4: "Madrid - aproximativ 3 milioane",
        weight1: "100",
        weight2: "0",
        weight3: "0",
        weight4: "0",
        language: "ro",
        chapter: "Geografie",
        author: "Test Author",
        course: "Geografia Europei",
        questionBankName: "Capitale",
        type: "MULTICHOICE"
    },
    4: {
        title: "Java este un limbaj de programare",
        text: "Java este un limbaj de programare orientat pe obiecte.",
        response1: "Adevarat",
        response2: "Fals",
        weight1: "100",
        weight2: "0",
        language: "ro",
        chapter: "Programare",
        author: "Test Author",
        course: "Informatica",
        questionBankName: "Limbaje de Programare",
        type: "TRUEFALSE"
    }
};

// Load sample questions
function loadSample(sampleId) {
    const sample = samples[sampleId];
    if (sample) {
        // Set question type
        const questionType = sample.type || 'MULTICHOICE';
        document.getElementById('question-type').value = questionType;

        // Populate original panel from sample
        document.getElementById('question-id').value = '';
        document.getElementById('original-title').value = sample.title || '';
        document.getElementById('original-text').value = sample.text || '';
        document.getElementById('original-answer-reference').value = sample.answerReferenceText || '';
        document.getElementById('original-chapter').value = sample.chapter || '';
        document.getElementById('original-author').value = sample.author || '';
        document.getElementById('original-course').value = sample.course || '';
        document.getElementById('original-questionBankName').value = sample.questionBankName || '';
        document.getElementById('original-language').value = sample.language || 'ro';

        document.getElementById('original-response1').value = sample.response1 || '';
        document.getElementById('original-response2').value = sample.response2 || '';
        document.getElementById('original-weight1').value = sample.weight1 || '100';
        document.getElementById('original-weight2').value = sample.weight2 || '0';

        // Only set response3 and response4 for MULTICHOICE
        if (questionType === 'MULTICHOICE') {
            document.getElementById('original-response3').value = sample.response3 || '';
            document.getElementById('original-response4').value = sample.response4 || '';
            document.getElementById('original-weight3').value = sample.weight3 || '0';
            document.getElementById('original-weight4').value = sample.weight4 || '0';
        }

        // Adjust UI based on question type
        adjustUIForQuestionType();

        showMessage('Sample question loaded!', 'success');
    }
}

// Helper function to build QuestionCorrectionDto from original panel
function buildQuestionCorrectionDto() {
    const questionType = document.getElementById('question-type').value || 'MULTICHOICE';

    const originalQuestion = {
        id: document.getElementById('question-id').value || null,
        title: document.getElementById('original-title').value,
        text: document.getElementById('original-text').value,
        answerReferenceText: document.getElementById('original-answer-reference').value,
        chapter: document.getElementById('original-chapter').value,
        authorName: document.getElementById('original-author').value,
        course: document.getElementById('original-course').value,
        questionBankName: document.getElementById('original-questionBankName').value,
        response1: document.getElementById('original-response1').value,
        response2: document.getElementById('original-response2').value,
        weightResponse1: parseFloat(document.getElementById('original-weight1').value),
        weightResponse2: parseFloat(document.getElementById('original-weight2').value),
        type: questionType
    };

    // Only include response3 and response4 for MULTICHOICE questions
    if (questionType === 'MULTICHOICE') {
        originalQuestion.response3 = document.getElementById('original-response3').value;
        originalQuestion.response4 = document.getElementById('original-response4').value;
        originalQuestion.weightResponse3 = parseFloat(document.getElementById('original-weight3').value);
        originalQuestion.weightResponse4 = parseFloat(document.getElementById('original-weight4').value);
    }

    return {
        originalQuestion: originalQuestion,
        language: document.getElementById('original-language').value
    };
}

// Helper function to populate corrected panel from modifiedQuestion
function populateCorrectedFromDto(modifiedQuestion) {
    const questionType = document.getElementById('question-type').value || 'MULTICHOICE';

    document.getElementById('corrected-title').value = modifiedQuestion.title || '';
    document.getElementById('corrected-text').value = modifiedQuestion.text || '';
    document.getElementById('corrected-answer-reference').value = modifiedQuestion.answerReferenceText || '';
    document.getElementById('corrected-chapter').value = modifiedQuestion.chapter || '';
    document.getElementById('corrected-author').value = modifiedQuestion.authorName || '';
    document.getElementById('corrected-course').value = modifiedQuestion.course || '';
    document.getElementById('corrected-questionBankName').value = modifiedQuestion.questionBankName || '';
    document.getElementById('corrected-response1').value = modifiedQuestion.response1 || '';
    document.getElementById('corrected-response2').value = modifiedQuestion.response2 || '';
    document.getElementById('corrected-weight1').value = modifiedQuestion.weightResponse1 || '100';
    document.getElementById('corrected-weight2').value = modifiedQuestion.weightResponse2 || '0';

    // Only populate response3 and response4 for MULTICHOICE questions
    if (questionType === 'MULTICHOICE') {
        document.getElementById('corrected-response3').value = modifiedQuestion.response3 || '';
        document.getElementById('corrected-response4').value = modifiedQuestion.response4 || '';
        document.getElementById('corrected-weight3').value = modifiedQuestion.weightResponse3 || '0';
        document.getElementById('corrected-weight4').value = modifiedQuestion.weightResponse4 || '0';
    }
}

// Copy original to corrected panel
function copyToCorrected() {
    const questionType = document.getElementById('question-type').value || 'MULTICHOICE';

    document.getElementById('corrected-title').value = document.getElementById('original-title').value;
    document.getElementById('corrected-text').value = document.getElementById('original-text').value;
    document.getElementById('corrected-answer-reference').value = document.getElementById('original-answer-reference').value;
    document.getElementById('corrected-chapter').value = document.getElementById('original-chapter').value;
    document.getElementById('corrected-author').value = document.getElementById('original-author').value;
    document.getElementById('corrected-course').value = document.getElementById('original-course').value;
    document.getElementById('corrected-questionBankName').value = document.getElementById('original-questionBankName').value;
    document.getElementById('corrected-language').value = document.getElementById('original-language').value;

    document.getElementById('corrected-response1').value = document.getElementById('original-response1').value;
    document.getElementById('corrected-response2').value = document.getElementById('original-response2').value;
    document.getElementById('corrected-weight1').value = document.getElementById('original-weight1').value;
    document.getElementById('corrected-weight2').value = document.getElementById('original-weight2').value;

    // Only copy response3 and response4 for MULTICHOICE questions
    if (questionType === 'MULTICHOICE') {
        document.getElementById('corrected-response3').value = document.getElementById('original-response3').value;
        document.getElementById('corrected-response4').value = document.getElementById('original-response4').value;
        document.getElementById('corrected-weight3').value = document.getElementById('original-weight3').value;
        document.getElementById('corrected-weight4').value = document.getElementById('original-weight4').value;
    }

    showMessage('Copied to corrected panel', 'success');
}

// Get selected AI model
function getSelectedModel() {
    return document.getElementById('ai-model-select').value;
}

// Save improved question
async function saveImprovedQuestion() {
    const questionId = document.getElementById('question-id').value;

    if (!questionId) {
        showMessage('No question ID found. Please load a question first.', 'error');
        return;
    }

    const questionType = document.getElementById('question-type').value || 'MULTICHOICE';

    // Build the modified question from the corrected panel
    const modifiedQuestion = {
        id: questionId,
        title: document.getElementById('corrected-title').value,
        text: document.getElementById('corrected-text').value,
        answerReferenceText: document.getElementById('corrected-answer-reference').value,
        chapter: document.getElementById('corrected-chapter').value,
        authorName: document.getElementById('corrected-author').value,
        course: document.getElementById('corrected-course').value,
        questionBankName: document.getElementById('corrected-questionBankName').value,
        response1: document.getElementById('corrected-response1').value,
        response2: document.getElementById('corrected-response2').value,
        weightResponse1: parseFloat(document.getElementById('corrected-weight1').value),
        weightResponse2: parseFloat(document.getElementById('corrected-weight2').value),
        type: questionType
    };

    // Only include response3 and response4 for MULTICHOICE questions
    if (questionType === 'MULTICHOICE') {
        modifiedQuestion.response3 = document.getElementById('corrected-response3').value;
        modifiedQuestion.response4 = document.getElementById('corrected-response4').value;
        modifiedQuestion.weightResponse3 = parseFloat(document.getElementById('corrected-weight3').value);
        modifiedQuestion.weightResponse4 = parseFloat(document.getElementById('corrected-weight4').value);
    }

    if (!modifiedQuestion.title || !modifiedQuestion.text) {
        showMessage('Please fill in at least title and text', 'error');
        return;
    }

    // Build QuestionCorrectionDto with original and modified questions
    const correctionDto = {
        originalQuestion: buildQuestionCorrectionDto().originalQuestion,
        modifiedQuestion: modifiedQuestion,
        language: document.getElementById('original-language').value,
        modelUsed: getSelectedModel()
    };

    setButtonLoading('save-btn', true);

    try {
        const url = `/questions/${questionId}/correction/save`;

        const response = await fetch(url, {
            method: 'POST',
            headers: {
                'Content-Type': 'application/json'
            },
            body: JSON.stringify(correctionDto)
        });

        if (!response.ok) {
            throw {status: response.status};
        }

        const savedQuestion = await response.json();

        showMessage(`Question updated successfully! ID: ${savedQuestion.id}`, 'success');

        // Update the original panel with the saved data to reflect changes
        document.getElementById('original-title').value = savedQuestion.title || '';
        document.getElementById('original-text').value = savedQuestion.text || '';
        document.getElementById('original-answer-reference').value = savedQuestion.answerReferenceText || '';
        document.getElementById('original-chapter').value = savedQuestion.chapter || '';
        document.getElementById('original-author').value = savedQuestion.authorName || '';
        document.getElementById('original-course').value = savedQuestion.course || '';
        document.getElementById('original-questionBankName').value = savedQuestion.questionBankName || '';
        document.getElementById('original-response1').value = savedQuestion.response1 || '';
        document.getElementById('original-response2').value = savedQuestion.response2 || '';
        document.getElementById('original-weight1').value = savedQuestion.weightResponse1 || '100';
        document.getElementById('original-weight2').value = savedQuestion.weightResponse2 || '0';

        if (questionType === 'MULTICHOICE') {
            document.getElementById('original-response3').value = savedQuestion.response3 || '';
            document.getElementById('original-response4').value = savedQuestion.response4 || '';
            document.getElementById('original-weight3').value = savedQuestion.weightResponse3 || '0';
            document.getElementById('original-weight4').value = savedQuestion.weightResponse4 || '0';
        }

        addResult(
            '💾 Question Saved',
            `<div class="saved-content">
                <strong>Question ID:</strong> ${savedQuestion.id}<br>
                <strong>Title:</strong> ${savedQuestion.title}<br>
                <strong>Status:</strong> Successfully updated with improved data
            </div>`,
            'success'
        );

    } catch (error) {
        console.error('Error saving question:', error);
        showMessage('Error saving question: ' + apiErrorMessage(error, 'Could not save question. Please try again.'), 'error');
    } finally {
        setButtonLoading('save-btn', false);
    }
}

// Check Ollama health status
async function checkOllamaHealth() {
    try {
        const response = await fetch('/api/ollama/health');
        const result = await response.json();

        isOllamaConnected = result.ollama_connected;
        const statusElement = document.getElementById('status-text');

        if (isOllamaConnected) {
        statusElement.textContent = '🟢 Ollama Connected - Ready to process';
            document.getElementById('ollama-status').className = 'status-indicator connected';
        } else {
        statusElement.textContent = '🔴 Ollama Disconnected - AI features unavailable';
            document.getElementById('ollama-status').className = 'status-indicator disconnected';
        }

        // Enable/disable AI buttons based on connection
        const aiButtons = ['grammar-btn', 'improve-btn', 'alternatives-btn', 'explain-btn'];
        aiButtons.forEach(btnId => {
            document.getElementById(btnId).disabled = !isOllamaConnected;
        });

    } catch (error) {
        console.error('Error checking Ollama health:', error);
        document.getElementById('status-text').textContent = '✖️ Error checking Ollama status';
        document.getElementById('ollama-status').className = 'status-indicator error';
        isOllamaConnected = false;
    }
}

// Dynamically populate the model dropdown with installed models from Ollama
async function populateModelDropdown() {
    const select = document.getElementById('ai-model-select');
    select.replaceChildren(new Option('Loading...', ''));
    try {
        const resp = await fetch('/api/ollama/models');
        if (!resp.ok) throw new Error('Failed to fetch models');
        const data = await resp.json();
        select.replaceChildren();
        if (data.models && data.models.length > 0) {
            data.models.forEach(modelName => {
                select.add(new Option(modelName, modelName));
            });
        } else {
            select.replaceChildren(new Option('No models found', ''));
        }
    } catch (e) {
        select.replaceChildren(new Option('Error loading models', ''));
    }
}

// Show loading state for button
function setButtonLoading(buttonId, isLoading) {
    const button = document.getElementById(buttonId);
    if (isLoading) {
        button.disabled = true;
        button.dataset.originalText = button.textContent;
        button.textContent = '⏳ Processing...';
    } else {
        button.disabled = !isOllamaConnected;
        button.textContent = button.dataset.originalText || button.textContent.replace('⏳ Processing...', '');
    }
}

// Show message to user
function showMessage(message, type = 'info') {
    const messageDiv = document.createElement('div');
    messageDiv.className = `message ${type}`;
    messageDiv.setAttribute('role', type === 'error' ? 'alert' : 'status');
    messageDiv.setAttribute('aria-live', type === 'error' ? 'assertive' : 'polite');
    messageDiv.textContent = message;

    // Insert at top of results container
    const resultsContainer = document.getElementById('results-container');
    resultsContainer.insertBefore(messageDiv, resultsContainer.firstChild);

    // Auto-remove after 5 seconds
    setTimeout(() => {
        if (messageDiv.parentNode) {
            messageDiv.parentNode.removeChild(messageDiv);
        }
    }, 5000);
}

// Add result to results container
function addResult(title, content, type = 'info') {
    const resultDiv = document.createElement('div');
    resultDiv.className = `result-item ${type}`;

    const header = document.createElement('div');
    header.className = 'result-header';
    const heading = document.createElement('h4');
    heading.textContent = title;
    const copyButton = document.createElement('button');
    copyButton.type = 'button';
    copyButton.className = 'copy-btn';
    copyButton.textContent = '📋 Copy';
    copyButton.addEventListener('click', () => copyToClipboard(copyButton));
    header.append(heading, copyButton);

    const resultContent = document.createElement('div');
    resultContent.className = 'result-content';
    resultContent.textContent = content;
    resultDiv.append(header, resultContent);

    const resultsContainer = document.getElementById('results-container');
    const placeholder = resultsContainer.querySelector('.result-placeholder');
    if (placeholder) {
        placeholder.remove();
    }

    resultsContainer.appendChild(resultDiv);
}

// Copy result content to clipboard
function copyToClipboard(button) {
    const content = button.parentElement.nextElementSibling.innerText;
    navigator.clipboard.writeText(content).then(() => {
        const originalText = button.textContent;
        button.textContent = '✅ Copied!';
        setTimeout(() => {
            button.textContent = originalText;
        }, 2000);
    }).catch(err => {
        console.error('Failed to copy: ', err);
        showMessage('Failed to copy to clipboard', 'error');
    });
}

// Get current question id from hidden field
function getCurrentQuestionId() {
    return document.getElementById('question-id').value;
}

// Correct grammar
async function correctGrammar() {
    if (!isOllamaConnected) {
        showMessage('Ollama is not connected', 'error');
        return;
    }

    const title = document.getElementById('original-title').value;
    const text = document.getElementById('original-text').value;

    if (!title && !text) {
        showMessage('Please enter at least a title or question text', 'error');
        return;
    }

    setButtonLoading('grammar-btn', true);

    try {
        const correctionDto = buildQuestionCorrectionDto();
        correctionDto.modelUsed = getSelectedModel();
        const questionId = getCurrentQuestionId();
        const url = questionId ? `/questions/${questionId}/correction/grammar` : '/questions/0/correction/grammar';

        const response = await fetch(url, {
            method: 'POST',
            headers: {'Content-Type': 'application/json'},
            body: JSON.stringify(correctionDto)
        });

        if (!response.ok) {
            throw {status: response.status};
        }

        const result = await response.json();

        // Populate corrected panel with modifiedQuestion
        populateCorrectedFromDto(result.modifiedQuestion);

        showMessage('Grammar correction completed! Check the corrected panel.', 'success');
        addResult('✏️ Grammar Correction',
                  `Grammar and spelling corrected using ${result.modelUsed || 'AI'}.\n${result.correctionNotes || ''}`,
                  'success');

    } catch (error) {
        console.error('Error correcting grammar:', error);
        showMessage('Error correcting grammar: ' + apiErrorMessage(error, 'The correction request could not be completed.'), 'error');
        addResult('✖️ Grammar Correction Failed', apiErrorMessage(error, 'The correction request could not be completed.'), 'error');
    } finally {
        setButtonLoading('grammar-btn', false);
    }
}

// Improve question
async function improveQuestion() {
    if (!isOllamaConnected) {
        showMessage('Ollama is not connected', 'error');
        return;
    }

    const title = document.getElementById('original-title').value;
    const text = document.getElementById('original-text').value;

    if (!title || !text) {
        showMessage('Please enter both title and question text', 'error');
        return;
    }

    setButtonLoading('improve-btn', true);

    try {
        const correctionDto = buildQuestionCorrectionDto();
        correctionDto.modelUsed = getSelectedModel();
        const questionId = getCurrentQuestionId();
        const url = questionId ? `/questions/${questionId}/correction/improve` : '/questions/0/correction/improve';

        const response = await fetch(url, {
            method: 'POST',
            headers: {'Content-Type': 'application/json'},
            body: JSON.stringify(correctionDto)
        });

        if (!response.ok) {
            throw {status: response.status};
        }

        const result = await response.json();

        populateCorrectedFromDto(result.modifiedQuestion);

        showMessage('Question improved! Check the corrected panel.', 'success');
        addResult('🚀 Improved Question',
                  `Question improved using ${result.modelUsed || 'AI'}.\n${result.correctionNotes || ''}`,
                  'success');

    } catch (error) {
        console.error('Error improving question:', error);
        showMessage('Error improving question: ' + apiErrorMessage(error, 'The correction request could not be completed.'), 'error');
        addResult('✖️ Question Improvement Failed', apiErrorMessage(error, 'The correction request could not be completed.'), 'error');
    } finally {
        setButtonLoading('improve-btn', false);
    }
}

// Generate alternative answers
async function generateAlternatives() {
    if (!isOllamaConnected) {
        showMessage('Ollama is not connected', 'error');
        return;
    }

    const title = document.getElementById('original-title').value;
    const text = document.getElementById('original-text').value;

    if (!title || !text) {
        showMessage('Please enter title and question text', 'error');
        return;
    }

    setButtonLoading('alternatives-btn', true);

    try {
        const correctionDto = buildQuestionCorrectionDto();
        correctionDto.modelUsed = getSelectedModel();
        const questionId = getCurrentQuestionId();
        const url = questionId ? `/questions/${questionId}/correction/alternatives` : '/questions/0/correction/alternatives';

        const response = await fetch(url, {
            method: 'POST',
            headers: {'Content-Type': 'application/json'},
            body: JSON.stringify(correctionDto)
        });

        if (!response.ok) {
            throw {status: response.status};
        }

        const result = await response.json();
        addResult('🎯 Alternative Answers', result.alternatives || '', 'info');
        showMessage('Alternative answers generated!', 'success');

    } catch (error) {
        console.error('Error generating alternatives:', error);
        showMessage('Error generating alternatives: ' + apiErrorMessage(error, 'The correction request could not be completed.'), 'error');
        addResult('✖️ Generate Alternatives Failed', apiErrorMessage(error, 'The correction request could not be completed.'), 'error');
    } finally {
        setButtonLoading('alternatives-btn', false);
    }
}

// Explain correct answer
async function explainAnswer() {
    if (!isOllamaConnected) {
        showMessage('Ollama is not connected', 'error');
        return;
    }

    const title = document.getElementById('original-title').value;
    const text = document.getElementById('original-text').value;

    if (!title || !text) {
        showMessage('Please enter title and question text', 'error');
        return;
    }

    setButtonLoading('explain-btn', true);

    try {
        const correctionDto = buildQuestionCorrectionDto();
        correctionDto.modelUsed = getSelectedModel();
        const questionId = getCurrentQuestionId();
        const url = questionId ? `/questions/${questionId}/correction/explanation` : '/questions/0/correction/explanation';

        const response = await fetch(url, {
            method: 'POST',
            headers: {'Content-Type': 'application/json'},
            body: JSON.stringify(correctionDto)
        });

        if (!response.ok) throw {status: response.status};

        const result = await response.json();
        addResult('💡 Answer Explanation',
                  result.explanation || '',
                  'warning');
        showMessage('Answer explanation generated!', 'success');

    } catch (error) {
        console.error('Error generating explanation:', error);
        showMessage('Error generating explanation: ' + apiErrorMessage(error, 'The correction request could not be completed.'), 'error');
    } finally {
        setButtonLoading('explain-btn', false);
    }
}

// Clear all inputs and results
function clearAll() {
    // Clear original panel
    document.getElementById('question-id').value = '';
    document.getElementById('original-title').value = '';
    document.getElementById('original-text').value = '';
    document.getElementById('original-answer-reference').value = '';
    document.getElementById('original-chapter').value = '';
    document.getElementById('original-author').value = '';
    document.getElementById('original-course').value = '';
    document.getElementById('original-questionBankName').value = '';
    document.getElementById('original-response1').value = '';
    document.getElementById('original-response2').value = '';
    document.getElementById('original-response3').value = '';
    document.getElementById('original-response4').value = '';
    document.getElementById('original-language').value = 'ro';

    // Clear corrected panel
    document.getElementById('corrected-title').value = '';
    document.getElementById('corrected-text').value = '';
    document.getElementById('corrected-answer-reference').value = '';
    document.getElementById('corrected-chapter').value = '';
    document.getElementById('corrected-author').value = '';
    document.getElementById('corrected-course').value = '';
    document.getElementById('corrected-questionBankName').value = '';
    document.getElementById('corrected-response1').value = '';
    document.getElementById('corrected-response2').value = '';
    document.getElementById('corrected-response3').value = '';
    document.getElementById('corrected-response4').value = '';
    document.getElementById('corrected-language').value = 'ro';

    const resultsContainer = document.getElementById('results-container');
    const placeholder = document.createElement('div');
    placeholder.className = 'result-placeholder';
    placeholder.textContent = 'Results will appear here after processing...';
    resultsContainer.replaceChildren(placeholder);

    showMessage('All fields cleared', 'info');
}

// Adjust UI based on question type
function adjustUIForQuestionType() {
    const questionType = document.getElementById('question-type').value;
    const isTrueFalse = questionType === 'TRUEFALSE';

    // Hide/show response 3 and 4 fields
    const response3And4Fields = document.querySelectorAll('[data-response-num="3"], [data-response-num="4"]');
    response3And4Fields.forEach(field => {
        if (isTrueFalse) {
            field.classList.add('is-hidden');
        } else {
            field.classList.remove('is-hidden');
        }
    });

    log.info('UI adjusted for question type: ' + questionType);
}

// Initialize on page load
document.addEventListener('DOMContentLoaded', function() {
    populateModelDropdown();
    checkOllamaHealth();
    adjustUIForQuestionType();

    // Auto-check Ollama status every 30 seconds
    setInterval(checkOllamaHealth, 30000);
});
