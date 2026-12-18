document.addEventListener('DOMContentLoaded', function() {

        var mcForm = document.getElementById('question-editor-form');
        if (mcForm) {
            mcForm.addEventListener('submit', function(e) {
                const w = [
                    Number.parseFloat(document.getElementById('weightResponse1').value),
                    Number.parseFloat(document.getElementById('weightResponse2').value),
                    Number.parseFloat(document.getElementById('weightResponse3').value),
                    Number.parseFloat(document.getElementById('weightResponse4').value)
                ];
                if (w.includes(25) && !w.every(val => val === 25)) {
                    alert('If one weight is 25, all must be 25');
                    e.preventDefault();
                }
                if (w.includes(33.33333)) {
                    const sum = w.reduce((a, b) => a + b, 0);
                    if (sum !== 100 && sum >= 0) {
                        alert('If one weight is 33.33333, the sum must be 100 or less than 0');
                        e.preventDefault();
                    }
                }
                if (w.includes(50)) {
                    const sorted = w.slice().sort((a, b) => a - b);
                    const valid = JSON.stringify(sorted) === JSON.stringify([-50, -50, 50, 50]);
                    if (!valid) {
                        alert('If one weight is 50, the others must be 50, -50, -50');
                        e.preventDefault();
                    }
                }
                if (w.includes(100)) {
                    const others = w.filter(val => val !== 100);
                    if (!others.every(val => val === -100)) {
                        alert('If one weight is 100, all others must be -100');
                        e.preventDefault();
                    }
                }
            });
        }
    });
