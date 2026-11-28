// OpenAI Codex assisted with the optional plain-text lesson importer.
const picker = document.querySelector("#import");
if (picker) {
    picker.addEventListener("change", async () => {
        const file = picker.files[0];
        if (!file) return;
        const note = document.querySelector("#import-note");
        if (!file.name.toLowerCase().endsWith(".txt") || file.size > 120000) {
            note.textContent = "Choose a small .txt file (up to 30,000 characters).";
            return;
        }
        try {
            const text = await file.text();
            if (text.length > 30000) {
                note.textContent = "Shorten the lesson to 30,000 characters.";
                return;
            }
            document.querySelector("#body").value = text;
            note.textContent = "Imported. Review the text, then save the lesson.";
        } catch {
            note.textContent = "Could not read this file. Paste the lesson text below.";
        }
    });
    picker.disabled = false;
}
