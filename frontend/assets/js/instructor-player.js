import { apiFetch } from "./api.js";

function escapeHtml(str) {
  return String(str ?? "")
    .replace(/&/g, "&amp;")
    .replace(/</g, "&lt;")
    .replace(/>/g, "&gt;")
    .replace(/"/g, "&quot;")
    .replace(/'/g, "&#39;");
}

export function mountInstructorPlayer(containerEl, lessonId) {
  if (!containerEl || !lessonId) return;

  let steps = [];
  let currentIdx = 0;
  let isPlaying = false;
  let voiceEnabled = "speechSynthesis" in window;
  let rate = 1.0;
  let stepTimer = null;

  containerEl.innerHTML = `
    <div class="instructor-stage">
      <div class="instructor-header">
        <div>
          <span class="badge">AI VISUAL INSTRUCTOR</span>
          <h3 id="inst-step-title" style="margin-top:0.35rem;">Loading timeline...</h3>
        </div>
        <div class="instructor-controls">
          <button id="inst-prev-btn" class="btn btn-ghost btn-sm" type="button">Prev</button>
          <button id="inst-play-btn" class="btn btn-primary btn-sm" type="button">Play</button>
          <button id="inst-next-btn" class="btn btn-ghost btn-sm" type="button">Next</button>
          <select id="inst-speed-select" class="pg-select" aria-label="Narration speed">
            <option value="0.85">0.85x</option>
            <option value="1" selected>1.0x</option>
            <option value="1.2">1.2x</option>
          </select>
          <button id="inst-voice-btn" class="btn btn-ghost btn-sm" type="button">${voiceEnabled ? "Voice: On" : "Voice: N/A"}</button>
          <button id="inst-ai-btn" class="btn btn-ghost btn-sm" type="button">Enhance with AI</button>
        </div>
      </div>

      <div class="instructor-body">
        <div class="instructor-avatar-card">
          <div id="inst-avatar" class="inst-avatar cue-explain" aria-hidden="true">
            <svg viewBox="0 0 120 120" width="110" height="110">
              <circle cx="60" cy="60" r="54" fill="#0f172a" stroke="#38bdf8" stroke-width="3" />
              <circle cx="60" cy="54" r="28" fill="#1e293b" stroke="#64748b" stroke-width="2" />
              <circle class="inst-eye" cx="49" cy="48" r="4" fill="#38bdf8" />
              <circle class="inst-eye" cx="71" cy="48" r="4" fill="#38bdf8" />
              <ellipse class="inst-mouth" cx="60" cy="65" rx="9" ry="3.5" fill="#38bdf8" />
              <path d="M32 98 C38 82, 82 82, 88 98" fill="#334155" />
            </svg>
          </div>
          <span id="inst-cue-badge" class="badge">EXPLAIN</span>
          <div id="inst-step-dots" class="inst-step-dots"></div>
        </div>

        <div class="instructor-visual-pane">
          <div id="inst-visual-canvas" class="inst-visual-canvas"></div>
          <p id="inst-caption" class="inst-caption"></p>
        </div>
      </div>
      <p id="inst-status-msg" class="muted-inline" style="margin-top:0.5rem;"></p>
    </div>
  `;

  const stepTitleEl = containerEl.querySelector("#inst-step-title");
  const avatarEl = containerEl.querySelector("#inst-avatar");
  const cueBadgeEl = containerEl.querySelector("#inst-cue-badge");
  const dotsEl = containerEl.querySelector("#inst-step-dots");
  const canvasEl = containerEl.querySelector("#inst-visual-canvas");
  const captionEl = containerEl.querySelector("#inst-caption");
  const statusEl = containerEl.querySelector("#inst-status-msg");
  const playBtn = containerEl.querySelector("#inst-play-btn");
  const prevBtn = containerEl.querySelector("#inst-prev-btn");
  const nextBtn = containerEl.querySelector("#inst-next-btn");
  const speedSelect = containerEl.querySelector("#inst-speed-select");
  const voiceBtn = containerEl.querySelector("#inst-voice-btn");
  const aiBtn = containerEl.querySelector("#inst-ai-btn");

  function stopPlayback() {
    isPlaying = false;
    playBtn.textContent = "Play";
    avatarEl.classList.remove("speaking");
    if (stepTimer) {
      clearTimeout(stepTimer);
      stepTimer = null;
    }
    if ("speechSynthesis" in window) {
      window.speechSynthesis.cancel();
    }
  }

  function renderVisual(step) {
    const payload = step.visualPayload || {};
    const type = step.visualType || "CONCEPT_CARD";

    if (type === "CODE_WALKTHROUGH") {
      const lines = Array.isArray(payload.codeLines) ? payload.codeLines : [];
      const active = Number(payload.activeLine ?? 0);
      canvasEl.innerHTML = `<div class="inst-code-walkthrough">${lines.map((line, i) => `
        <div class="inst-code-line ${i === active ? "active" : ""}">
          <span class="inst-ln">${i + 1}</span>
          <code>${escapeHtml(line)}</code>
        </div>
      `).join("")}</div>`;
      return;
    }

    if (type === "FLOWCHART") {
      const nodes = Array.isArray(payload.nodes) ? payload.nodes : [];
      canvasEl.innerHTML = `<div class="inst-flowchart">${nodes.map((n, i) => `
        <div class="inst-flow-node">${escapeHtml(n)}</div>
        ${i < nodes.length - 1 ? `<span class="inst-flow-arrow">&rarr;</span>` : ""}
      `).join("")}</div>`;
      return;
    }

    const bullets = Array.isArray(payload.bullets) ? payload.bullets : [step.title];
    canvasEl.innerHTML = `<ul class="inst-concept-list">${bullets.map((b) => `<li>${escapeHtml(b)}</li>`).join("")}</ul>`;
  }

  function renderStep(idx) {
    if (!steps.length) return;
    currentIdx = Math.max(0, Math.min(idx, steps.length - 1));
    const step = steps[currentIdx];
    stepTitleEl.textContent = `${currentIdx + 1}/${steps.length} — ${step.title}`;
    captionEl.textContent = step.narration || "";

    const cue = (step.avatarCue || "EXPLAIN").toUpperCase();
    cueBadgeEl.textContent = cue;
    avatarEl.className = `inst-avatar cue-${cue.toLowerCase()}${isPlaying ? " speaking" : ""}`;

    dotsEl.innerHTML = steps.map((_, i) => `
      <button type="button" class="inst-dot ${i === currentIdx ? "active" : ""}" data-idx="${i}" aria-label="Step ${i + 1}"></button>
    `).join("");
    dotsEl.querySelectorAll(".inst-dot").forEach((d) => {
      d.addEventListener("click", () => {
        stopPlayback();
        renderStep(Number(d.dataset.idx));
      });
    });

    renderVisual(step);
  }

  function advanceOrFinish() {
    if (!isPlaying) return;
    if (currentIdx + 1 < steps.length) {
      renderStep(currentIdx + 1);
      speakCurrentStep();
    } else {
      stopPlayback();
    }
  }

  function speakCurrentStep() {
    if (!isPlaying || !steps.length) return;
    const step = steps[currentIdx];
    avatarEl.classList.add("speaking");

    if (voiceEnabled && "speechSynthesis" in window && step.narration) {
      window.speechSynthesis.cancel();
      const utter = new SpeechSynthesisUtterance(step.narration);
      utter.rate = rate;
      utter.onend = () => advanceOrFinish();
      utter.onerror = () => {
        stepTimer = setTimeout(advanceOrFinish, Math.round((step.durationMs || 5000) / rate));
      };
      window.speechSynthesis.speak(utter);
    } else {
      stepTimer = setTimeout(advanceOrFinish, Math.round((step.durationMs || 5000) / rate));
    }
  }

  playBtn.addEventListener("click", () => {
    if (isPlaying) {
      stopPlayback();
    } else {
      isPlaying = true;
      playBtn.textContent = "Pause";
      renderStep(currentIdx);
      speakCurrentStep();
    }
  });

  prevBtn.addEventListener("click", () => {
    stopPlayback();
    renderStep(currentIdx - 1);
  });

  nextBtn.addEventListener("click", () => {
    stopPlayback();
    renderStep(currentIdx + 1);
  });

  speedSelect.addEventListener("change", () => {
    rate = Number(speedSelect.value) || 1.0;
  });

  voiceBtn.addEventListener("click", () => {
    if (!("speechSynthesis" in window)) return;
    voiceEnabled = !voiceEnabled;
    voiceBtn.textContent = voiceEnabled ? "Voice: On" : "Voice: Off";
    if (!voiceEnabled) window.speechSynthesis.cancel();
  });

  aiBtn.addEventListener("click", async () => {
    stopPlayback();
    aiBtn.disabled = true;
    statusEl.textContent = "Generating AI instructor timeline...";
    try {
      const data = await apiFetch(`/api/instructor/lessons/${lessonId}/generate`, { method: "POST" });
      steps = data.steps || [];
      statusEl.textContent = "AI-enhanced timeline ready.";
      renderStep(0);
    } catch (err) {
      statusEl.textContent = err.message;
    } finally {
      aiBtn.disabled = false;
    }
  });

  apiFetch(`/api/instructor/lessons/${lessonId}/timeline`)
    .then((data) => {
      steps = data.steps || [];
      statusEl.textContent = data.aiGenerated ? "AI-authored timeline loaded." : "Interactive lesson timeline ready.";
      renderStep(0);
    })
    .catch((err) => {
      statusEl.textContent = err.message;
    });
}
