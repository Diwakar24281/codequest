import { apiFetch, clearSession, logout } from "./api.js";

const API_BASE_URL = window.CODEQUEST_API_URL || "http://localhost:8080";

document.getElementById("logout-btn")?.addEventListener("click", () => logout("logged_out"));

const navUserName = document.getElementById("nav-user-name");
const srcTabText = document.getElementById("src-tab-text");
const srcTabUpload = document.getElementById("src-tab-upload");
const srcTabUrl = document.getElementById("src-tab-url");
const textForm = document.getElementById("text-source-form");
const uploadForm = document.getElementById("upload-source-form");
const urlForm = document.getElementById("url-source-form");
const sourceStatusMsg = document.getElementById("source-status-msg");
const sourcesListEl = document.getElementById("sources-list");

const studioEmptyEl = document.getElementById("studio-empty");
const studioWorkspaceEl = document.getElementById("studio-workspace");
const activeSourceTitleEl = document.getElementById("active-source-title");
const activeSourceMetaEl = document.getElementById("active-source-meta");
const studioAiBadgeEl = document.getElementById("studio-ai-badge");
const generateBtn = document.getElementById("generate-btn");

const jobProgressBox = document.getElementById("job-progress-box");
const jobStatusText = document.getElementById("job-status-text");
const jobPercentText = document.getElementById("job-percent-text");
const jobProgressFill = document.getElementById("job-progress-fill");

const materialsTabsEl = document.getElementById("materials-tabs");
const materialViewerEl = document.getElementById("material-viewer");
const referencesListEl = document.getElementById("references-list");
const askTutorMaterialBtn = document.getElementById("ask-tutor-material-btn");

let activeSourceId = null;
let activeMaterialId = null;
let pollTimer = null;

function escapeHtml(str) {
  return String(str ?? "")
    .replace(/&/g, "&amp;")
    .replace(/</g, "&lt;")
    .replace(/>/g, "&gt;")
    .replace(/"/g, "&quot;")
    .replace(/'/g, "&#39;");
}

function showSourceMsg(msg, isError = false) {
  if (!msg) {
    sourceStatusMsg.style.display = "none";
    return;
  }
  sourceStatusMsg.style.display = "block";
  sourceStatusMsg.className = isError ? "message error" : "message success";
  sourceStatusMsg.textContent = msg;
}

function switchSourceTab(mode) {
  [srcTabText, srcTabUpload, srcTabUrl].forEach((b) => b.classList.remove("active"));
  [textForm, uploadForm, urlForm].forEach((f) => f.classList.add("hidden"));
  if (mode === "text") {
    srcTabText.classList.add("active");
    textForm.classList.remove("hidden");
  } else if (mode === "upload") {
    srcTabUpload.classList.add("active");
    uploadForm.classList.remove("hidden");
  } else {
    srcTabUrl.classList.add("active");
    urlForm.classList.remove("hidden");
  }
}

srcTabText.addEventListener("click", () => switchSourceTab("text"));
srcTabUpload.addEventListener("click", () => switchSourceTab("upload"));
srcTabUrl.addEventListener("click", () => switchSourceTab("url"));

async function refreshSources() {
  const list = await apiFetch("/api/studio/sources");
  if (!list || list.length === 0) {
    sourcesListEl.innerHTML = `<p class="muted-inline">No saved sources yet.</p>`;
    return;
  }
  sourcesListEl.innerHTML = list.map((s) => `
    <div class="tutor-conv-item ${s.id === activeSourceId ? "active" : ""}">
      <button type="button" class="tutor-conv-open" data-src-id="${s.id}">
        <span class="badge">${escapeHtml(s.sourceType)}</span> ${escapeHtml(s.title)}
      </button>
      <button type="button" class="tutor-conv-del" data-del-src="${s.id}" title="Delete source">&times;</button>
    </div>
  `).join("");

  sourcesListEl.querySelectorAll("[data-src-id]").forEach((btn) => {
    btn.addEventListener("click", () => loadSource(Number(btn.dataset.srcId)));
  });
  sourcesListEl.querySelectorAll("[data-del-src]").forEach((btn) => {
    btn.addEventListener("click", async (e) => {
      e.stopPropagation();
      const id = Number(btn.dataset.delSrc);
      await apiFetch(`/api/studio/sources/${id}`, { method: "DELETE" });
      if (activeSourceId === id) {
        activeSourceId = null;
        activeMaterialId = null;
        studioWorkspaceEl.classList.add("hidden");
        studioEmptyEl.classList.remove("hidden");
      }
      await refreshSources();
    });
  });
}

async function loadSource(sourceId) {
  const detail = await apiFetch(`/api/studio/sources/${sourceId}`);
  activeSourceId = detail.id;
  studioEmptyEl.classList.add("hidden");
  studioWorkspaceEl.classList.remove("hidden");
  activeSourceTitleEl.textContent = detail.title;
  activeSourceMetaEl.textContent = `${detail.sourceType}${detail.originalUrlOrPath ? " • " + detail.originalUrlOrPath : ""}`;

  renderMaterialTabs(detail.materials || []);
  await refreshSources();

  if (detail.materials && detail.materials.length > 0) {
    await loadMaterial(detail.materials[0].id);
  } else {
    activeMaterialId = null;
    askTutorMaterialBtn.classList.add("hidden");
    materialViewerEl.innerHTML = `<p class="muted-inline">Select material types above and click Generate Selected.</p>`;
    referencesListEl.innerHTML = `<p class="muted-inline">No references yet.</p>`;
  }
}

function renderMaterialTabs(materials) {
  if (!materials.length) {
    materialsTabsEl.innerHTML = "";
    return;
  }
  materialsTabsEl.innerHTML = materials.map((m) => `
    <button type="button" class="pg-tab ${m.id === activeMaterialId ? "active" : ""}" data-mat-id="${m.id}">
      ${escapeHtml(m.materialType)}
    </button>
  `).join("");
  materialsTabsEl.querySelectorAll("[data-mat-id]").forEach((btn) => {
    btn.addEventListener("click", () => loadMaterial(Number(btn.dataset.matId)));
  });
}

function tryParseJson(raw) {
  try {
    return JSON.parse(raw);
  } catch {
    return { rawText: raw };
  }
}

async function loadMaterial(materialId) {
  const mat = await apiFetch(`/api/studio/materials/${materialId}`);
  activeMaterialId = mat.id;
  materialsTabsEl.querySelectorAll("[data-mat-id]").forEach((btn) => {
    btn.classList.toggle("active", Number(btn.dataset.matId) === materialId);
  });

  askTutorMaterialBtn.classList.remove("hidden");
  askTutorMaterialBtn.onclick = () => {
    window.location.href = `/app/tutor.html?materialId=${encodeURIComponent(mat.id)}`;
  };

  const data = tryParseJson(mat.contentJson);
  renderMaterialBody(mat.materialType, data);
  renderReferences(mat.references || []);
}

function renderMaterialBody(type, data) {
  if (data.rawText && !data.summary && !data.questions && !data.cards && !data.mermaid && !data.description) {
    materialViewerEl.innerHTML = `<pre class="tutor-code-block">${escapeHtml(data.rawText)}</pre>`;
    return;
  }

  if (type === "NOTES") {
    const points = (data.keyPoints || []).map((p) => `<li>${escapeHtml(p)}</li>`).join("");
    materialViewerEl.innerHTML = `
      <h4>Summary</h4>
      <p>${escapeHtml(data.summary || "")}</p>
      ${points ? `<h4>Key Points</h4><ul class="studio-list">${points}</ul>` : ""}
    `;
    return;
  }

  if (type === "VISUAL_DIAGRAM") {
    materialViewerEl.innerHTML = `
      <p>${escapeHtml(data.caption || "Visual Diagram")}</p>
      <pre class="tutor-code-block"><code>${escapeHtml(data.mermaid || "")}</code></pre>
    `;
    return;
  }

  if (type === "QUIZ") {
    const qs = data.questions || [];
    materialViewerEl.innerHTML = qs.map((q, qi) => `
      <div class="studio-quiz-card" data-qi="${qi}" data-ans="${Number(q.correctIndex ?? 0)}">
        <p><strong>Q${qi + 1}.</strong> ${escapeHtml(q.prompt || "")}</p>
        <div class="studio-quiz-opts">
          ${(q.options || []).map((opt, oi) => `
            <button type="button" class="btn btn-ghost btn-sm studio-opt-btn" data-oi="${oi}">${escapeHtml(opt)}</button>
          `).join("")}
        </div>
        <p class="studio-quiz-feedback muted-inline"></p>
      </div>
    `).join("") || `<p class="muted-inline">No quiz questions generated.</p>`;

    materialViewerEl.querySelectorAll(".studio-opt-btn").forEach((btn) => {
      btn.addEventListener("click", () => {
        const card = btn.closest(".studio-quiz-card");
        const correct = Number(card.dataset.ans);
        const chosen = Number(btn.dataset.oi);
        const fb = card.querySelector(".studio-quiz-feedback");
        const q = qs[Number(card.dataset.qi)];
        if (chosen === correct) {
          fb.className = "studio-quiz-feedback message success";
          fb.textContent = `Correct! ${q.explanation || ""}`;
        } else {
          fb.className = "studio-quiz-feedback message error";
          fb.textContent = `Not quite. ${q.explanation || ""}`;
        }
      });
    });
    return;
  }

  if (type === "FLASHCARDS") {
    const cards = data.cards || [];
    materialViewerEl.innerHTML = `<div class="studio-cards-grid">${cards.map((c) => `
      <button type="button" class="studio-flashcard" data-front="${escapeHtml(c.front || "")}" data-back="${escapeHtml(c.back || "")}" data-side="front">
        <span class="badge">FRONT (Click to flip)</span>
        <div class="studio-fc-text">${escapeHtml(c.front || "")}</div>
      </button>
    `).join("")}</div>`;

    materialViewerEl.querySelectorAll(".studio-flashcard").forEach((card) => {
      card.addEventListener("click", () => {
        const isFront = card.dataset.side === "front";
        card.dataset.side = isFront ? "back" : "front";
        card.querySelector(".badge").textContent = isFront ? "BACK (Click to flip)" : "FRONT (Click to flip)";
        card.querySelector(".studio-fc-text").textContent = isFront ? card.dataset.back : card.dataset.front;
      });
    });
    return;
  }

  if (type === "CHALLENGE") {
    const hints = (data.hints || []).map((h) => `<li>${escapeHtml(h)}</li>`).join("");
    materialViewerEl.innerHTML = `
      <h4>${escapeHtml(data.title || "Coding Challenge")}</h4>
      <p>${escapeHtml(data.description || "")}</p>
      ${data.starterCode ? `<pre class="tutor-code-block"><code>${escapeHtml(data.starterCode)}</code></pre>` : ""}
      ${hints ? `<details><summary>Hints</summary><ul class="studio-list">${hints}</ul></details>` : ""}
      <a class="btn btn-primary btn-sm" style="margin-top:0.75rem; display:inline-block;" href="/app/playground.html">Try in Playground</a>
    `;
  }
}

function renderReferences(refs) {
  if (!refs.length) {
    referencesListEl.innerHTML = `<p class="muted-inline">No source references recorded.</p>`;
    return;
  }
  referencesListEl.innerHTML = refs.map((r) => `
    <div class="studio-ref-card">
      <div class="studio-ref-head">
        <span class="badge">${escapeHtml(r.sectionLabel)}</span>
        <span class="muted-inline">${escapeHtml(r.citationSpan)}</span>
      </div>
      <p class="studio-ref-excerpt">${escapeHtml(r.excerptText)}</p>
    </div>
  `).join("");
}

textForm.addEventListener("submit", async (e) => {
  e.preventDefault();
  showSourceMsg(null);
  try {
    const src = await apiFetch("/api/studio/sources/text", {
      method: "POST",
      body: JSON.stringify({
        title: document.getElementById("text-title").value.trim(),
        content: document.getElementById("text-content").value.trim()
      })
    });
    textForm.reset();
    showSourceMsg("Text source saved.");
    await loadSource(src.id);
  } catch (err) {
    showSourceMsg(err.message, true);
  }
});

uploadForm.addEventListener("submit", async (e) => {
  e.preventDefault();
  showSourceMsg(null);
  const fileInput = document.getElementById("upload-file");
  const file = fileInput.files?.[0];
  if (!file) return;

  const formData = new FormData();
  const titleVal = document.getElementById("upload-title").value.trim();
  if (titleVal) formData.append("title", titleVal);
  formData.append("file", file);

  try {
    const token = localStorage.getItem("cq_token");
    const res = await fetch(`${API_BASE_URL}/api/studio/sources/upload`, {
      method: "POST",
      headers: token ? { Authorization: `Bearer ${token}` } : {},
      body: formData
    });
    const data = await res.json().catch(() => ({}));
    if (res.status === 401) {
      clearSession();
      window.location.href = "/login.html?reason=session_expired";
      return;
    }
    if (!res.ok) throw new Error(data.message || "Upload failed");
    uploadForm.reset();
    showSourceMsg("File uploaded and extracted.");
    await loadSource(data.id);
  } catch (err) {
    showSourceMsg(err.message, true);
  }
});

urlForm.addEventListener("submit", async (e) => {
  e.preventDefault();
  showSourceMsg(null);
  try {
    const src = await apiFetch("/api/studio/sources/url", {
      method: "POST",
      body: JSON.stringify({
        title: document.getElementById("url-title").value.trim() || null,
        url: document.getElementById("url-input").value.trim()
      })
    });
    urlForm.reset();
    showSourceMsg("URL fetched and extracted.");
    await loadSource(src.id);
  } catch (err) {
    showSourceMsg(err.message, true);
  }
});

generateBtn.addEventListener("click", async () => {
  if (!activeSourceId) return;
  const selected = Array.from(document.querySelectorAll('input[name="matType"]:checked')).map((c) => c.value);
  if (!selected.length) {
    showSourceMsg("Select at least one material type to generate.", true);
    return;
  }

  generateBtn.disabled = true;
  jobProgressBox.classList.remove("hidden");
  jobStatusText.textContent = "Enqueuing job...";
  jobPercentText.textContent = "0%";
  jobProgressFill.style.width = "0%";

  try {
    const job = await apiFetch(`/api/studio/sources/${activeSourceId}/generate`, {
      method: "POST",
      body: JSON.stringify({ materialTypes: selected })
    });
    pollJob(job.id);
  } catch (err) {
    generateBtn.disabled = false;
    jobStatusText.textContent = `Error: ${err.message}`;
  }
});

function pollJob(jobId) {
  if (pollTimer) clearInterval(pollTimer);
  pollTimer = setInterval(async () => {
    try {
      const job = await apiFetch(`/api/jobs/${jobId}`);
      jobStatusText.textContent = `${job.status}${job.errorMessage ? ": " + job.errorMessage : ""}`;
      jobPercentText.textContent = `${job.progressPercent}%`;
      jobProgressFill.style.width = `${job.progressPercent}%`;

      if (job.status === "COMPLETED" || job.status === "FAILED") {
        clearInterval(pollTimer);
        pollTimer = null;
        generateBtn.disabled = false;
        if (job.status === "COMPLETED" && activeSourceId) {
          await loadSource(activeSourceId);
        }
      }
    } catch {
      clearInterval(pollTimer);
      pollTimer = null;
      generateBtn.disabled = false;
    }
  }, 800);
}

async function checkAiHealth() {
  try {
    const health = await apiFetch("/api/health/ai");
    studioAiBadgeEl.textContent = health.healthy
      ? `${health.provider} (${health.model || "ready"}) Online`
      : `${health.provider || "AI"} Offline`;
    studioAiBadgeEl.className = health.healthy ? "badge badge-success" : "badge badge-warn";
  } catch {
    studioAiBadgeEl.textContent = "AI Status Unknown";
  }
}

async function init() {
  try {
    const me = await apiFetch("/api/auth/me");
    navUserName.textContent = `${me.fullName} (${me.role})`;
  } catch {
    return;
  }
  await Promise.all([checkAiHealth(), refreshSources()]);
}

init();
