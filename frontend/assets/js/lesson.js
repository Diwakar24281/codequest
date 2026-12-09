import { apiFetch, logout } from "./api.js";
import { mountInstructorPlayer } from "./instructor-player.js";

document.getElementById("logout-btn")?.addEventListener("click", () => logout("logged_out"));

const params = new URLSearchParams(window.location.search);
const lessonId = params.get("lessonId");
const assessmentId = params.get("assessmentId");

function escapeHtml(str) {
  return String(str ?? "")
    .replace(/&/g, "&amp;")
    .replace(/</g, "&lt;")
    .replace(/>/g, "&gt;")
    .replace(/"/g, "&quot;")
    .replace(/'/g, "&#39;");
}

function parseOptions(raw) {
  if (!raw) return [];
  try {
    const parsed = JSON.parse(raw);
    return Array.isArray(parsed) ? parsed : [];
  } catch (err) {
    console.error("Failed to parse question optionsJson:", err, raw);
    return [];
  }
}

async function init() {
  if (lessonId) {
    const view = document.getElementById("lesson-view");
    view.style.display = "block";
    try {
      const lesson = await apiFetch(`/api/lessons/${lessonId}`);
      document.getElementById("lesson-title").textContent = lesson.title;
      document.getElementById("lesson-content").textContent = lesson.markdownContent || "";
      mountInstructorPlayer(document.getElementById("instructor-container"), lessonId);
      const askTutorBtn = document.getElementById("ask-tutor-lesson-btn");
      if (askTutorBtn) {
        askTutorBtn.href = `/app/tutor.html?lessonId=${encodeURIComponent(lessonId)}&lessonTitle=${encodeURIComponent(lesson.title || "")}`;
      }

      document.getElementById("complete-lesson-btn").addEventListener("click", async () => {
        const statusEl = document.getElementById("lesson-status");
        try {
          const res = await apiFetch(`/api/lessons/${lessonId}/complete`, { method: "POST" });
          statusEl.className = "message success";
          statusEl.textContent = res.newlyCompleted
            ? `Lesson completed! +${res.xpAwarded} XP (Total: ${res.totalXp} XP, Level ${res.currentLevel})`
            : `Already completed! Total: ${res.totalXp} XP`;
        } catch (err) {
          statusEl.className = "message error";
          statusEl.textContent = err.message;
        }
      });
    } catch (err) {
      document.getElementById("lesson-status").className = "message error";
      document.getElementById("lesson-status").textContent = err.message;
    }
  } else if (assessmentId) {
    const view = document.getElementById("quiz-view");
    view.style.display = "block";
    const statusEl = document.getElementById("quiz-status");

    try {
      const quiz = await apiFetch(`/api/assessments/${assessmentId}`);
      document.getElementById("quiz-title").textContent = `${quiz.title} (Pass: ${quiz.passingScore}%)`;

      const form = document.getElementById("quiz-form");
      if (!quiz.questions || quiz.questions.length === 0) {
        form.innerHTML = `<p class="muted-left">No questions available for this assessment.</p>`;
        return;
      }

      form.innerHTML =
        quiz.questions
          .map((q, idx) => {
            const opts = parseOptions(q.optionsJson);
            return `
          <div class="field" style="margin-top:1rem;">
            <label><strong>Q${idx + 1}.</strong> ${escapeHtml(q.prompt)}</label>
            ${
              opts.length > 0
                ? opts
                    .map(
                      (opt) => `
              <label style="display:flex; gap:0.5rem; align-items:center; margin-top:0.35rem; color:#f8fafc;">
                <input type="radio" name="q_${q.id}" value="${escapeHtml(opt)}" required style="width:auto;" />
                <span>${escapeHtml(opt)}</span>
              </label>`
                    )
                    .join("")
                : `<input type="text" name="q_${q.id}" required placeholder="Type your answer..." />`
            }
          </div>`;
          })
          .join("") +
        `<button type="submit" class="btn btn-primary" style="margin-top:1rem;">Submit Quiz</button>`;

      form.addEventListener("submit", async (e) => {
        e.preventDefault();
        const answers = {};
        quiz.questions.forEach((q) => {
          const checked = form.querySelector(`input[name="q_${q.id}"]:checked`);
          const textInput = form.querySelector(`input[type="text"][name="q_${q.id}"]`);
          if (checked) {
            answers[q.id] = checked.value;
          } else if (textInput) {
            answers[q.id] = textInput.value.trim();
          }
        });

        try {
          const res = await apiFetch(`/api/assessments/${assessmentId}/submit`, {
            method: "POST",
            body: JSON.stringify({ answers })
          });
          statusEl.className = `message ${res.passed ? "success" : "error"}`;
          if (res.passed && res.xpAwarded > 0) {
            statusEl.textContent = `Score: ${res.scorePercent}% — PASSED (+${res.xpAwarded} XP • Total: ${res.totalXp} XP)`;
          } else if (res.passed) {
            statusEl.textContent = `Score: ${res.scorePercent}% — PASSED (Already completed earlier — 0 duplicate XP • Total: ${res.totalXp} XP)`;
          } else {
            statusEl.textContent = `Score: ${res.scorePercent}% — Try Again (+0 XP)`;
          }
        } catch (err) {
          statusEl.className = "message error";
          statusEl.textContent = err.message;
        }
      });
    } catch (err) {
      statusEl.className = "message error";
      statusEl.textContent = err.message;
    }
  }
}

init();
