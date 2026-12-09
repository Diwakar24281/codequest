import { apiFetch, logout } from "./api.js";

const logoutBtn = document.getElementById("logout-btn");
if (logoutBtn) {
  logoutBtn.addEventListener("click", () => logout("logged_out"));
}

const navUserName = document.getElementById("nav-user-name");
const conversationListEl = document.getElementById("conversation-list");
const newChatBtn = document.getElementById("new-chat-btn");
const chatTitleEl = document.getElementById("tutor-chat-title");
const contextBadgesEl = document.getElementById("tutor-context-badges");
const aiHealthBadgeEl = document.getElementById("ai-health-badge");
const aiOfflineBannerEl = document.getElementById("ai-offline-banner");
const messagesEl = document.getElementById("tutor-messages");
const tutorForm = document.getElementById("tutor-form");
const codeContextDetails = document.getElementById("code-context-details");
const codeContextInput = document.getElementById("code-context-input");
const messageInput = document.getElementById("tutor-message-input");
const sendBtn = document.getElementById("send-btn");
const tutorErrorEl = document.getElementById("tutor-error");

const params = new URLSearchParams(window.location.search);
let activeConversationId = params.get("conversationId") ? Number(params.get("conversationId")) : null;
let pendingLessonId = params.get("lessonId") ? Number(params.get("lessonId")) : null;
let pendingLessonTitle = params.get("lessonTitle") || null;

function escapeHtml(str) {
  return String(str ?? "")
    .replace(/&/g, "&amp;")
    .replace(/</g, "&lt;")
    .replace(/>/g, "&gt;")
    .replace(/"/g, "&quot;")
    .replace(/'/g, "&#39;");
}

function formatMessageText(text) {
  const safe = escapeHtml(text || "");
  return safe.replace(/```([\s\S]*?)```/g, (_, code) => `<pre class="tutor-code-block"><code>${code.trim()}</code></pre>`);
}

function showError(msg) {
  if (!msg) {
    tutorErrorEl.style.display = "none";
    tutorErrorEl.textContent = "";
    return;
  }
  tutorErrorEl.style.display = "block";
  tutorErrorEl.textContent = msg;
}

function renderContextBadges(lessonId, lessonTitle) {
  const badges = [];
  if (lessonId) {
    const label = lessonTitle ? `Lesson: ${escapeHtml(lessonTitle)}` : `Lesson #${lessonId}`;
    badges.push(`<span class="badge">${label}</span>`);
  }
  contextBadgesEl.innerHTML = badges.join(" ");
}

function renderMessages(messages) {
  if (!messages || messages.length === 0) {
    messagesEl.innerHTML = `
      <div class="tutor-empty">
        Ask any programming question, attach code or error output below, and follow up naturally — your conversation stays contextual.
      </div>`;
    return;
  }

  messagesEl.innerHTML = messages.map((m) => {
    const isUser = m.sender === "USER";
    const roleLabel = isUser ? "You" : "AI Tutor";
    const codeHtml = m.codeContext
      ? `<details class="tutor-attached-code"><summary>Attached Code / Context</summary><pre class="tutor-code-block"><code>${escapeHtml(m.codeContext)}</code></pre></details>`
      : "";
    return `
      <div class="tutor-msg ${isUser ? "tutor-msg-user" : "tutor-msg-assistant"}">
        <div class="tutor-msg-meta">${roleLabel}</div>
        <div class="tutor-msg-body">${formatMessageText(m.messageText)}</div>
        ${codeHtml}
      </div>
    `;
  }).join("");
  messagesEl.scrollTop = messagesEl.scrollHeight;
}

function renderConversationList(conversations) {
  if (!conversations || conversations.length === 0) {
    conversationListEl.innerHTML = `<p class="muted-inline">No conversations yet.</p>`;
    return;
  }

  conversationListEl.innerHTML = conversations.map((c) => {
    const activeClass = c.id === activeConversationId ? "active" : "";
    return `
      <div class="tutor-conv-item ${activeClass}" data-id="${c.id}">
        <button type="button" class="tutor-conv-open" data-id="${c.id}">${escapeHtml(c.title)}</button>
        <button type="button" class="tutor-conv-del" data-del-id="${c.id}" title="Delete conversation" aria-label="Delete conversation">&times;</button>
      </div>
    `;
  }).join("");

  conversationListEl.querySelectorAll(".tutor-conv-open").forEach((btn) => {
    btn.addEventListener("click", () => loadConversation(Number(btn.dataset.id)));
  });

  conversationListEl.querySelectorAll(".tutor-conv-del").forEach((btn) => {
    btn.addEventListener("click", async (e) => {
      e.stopPropagation();
      const id = Number(btn.dataset.delId);
      try {
        await apiFetch(`/api/tutor/conversations/${id}`, { method: "DELETE" });
        if (activeConversationId === id) {
          startNewChat(false);
        }
        await refreshConversations();
      } catch (err) {
        showError(err.message);
      }
    });
  });
}

async function checkAiHealth() {
  try {
    const health = await apiFetch("/api/health/ai");
    if (health.healthy) {
      aiHealthBadgeEl.textContent = `${health.provider} (${health.model || "ready"}) Online`;
      aiHealthBadgeEl.className = "badge badge-success";
      aiOfflineBannerEl.style.display = "none";
    } else {
      aiHealthBadgeEl.textContent = `${health.provider || "AI"} Offline`;
      aiHealthBadgeEl.className = "badge badge-warn";
      aiOfflineBannerEl.style.display = "block";
      aiOfflineBannerEl.textContent = health.message || "AI Tutor is currently offline. Start Ollama locally to chat.";
    }
  } catch {
    aiHealthBadgeEl.textContent = "AI Status Unknown";
    aiHealthBadgeEl.className = "badge badge-warn";
  }
}

async function refreshConversations() {
  const list = await apiFetch("/api/tutor/conversations");
  renderConversationList(list);
}

async function loadConversation(id) {
  showError(null);
  try {
    const detail = await apiFetch(`/api/tutor/conversations/${id}`);
    activeConversationId = detail.id;
    pendingLessonId = detail.lessonId || null;
    pendingLessonTitle = detail.lessonTitle || null;
    chatTitleEl.textContent = detail.title;
    renderContextBadges(detail.lessonId, detail.lessonTitle);
    renderMessages(detail.messages);
    await refreshConversations();
  } catch (err) {
    showError(err.message);
  }
}

function startNewChat(clearContext = true) {
  activeConversationId = null;
  if (clearContext) {
    pendingLessonId = null;
    pendingLessonTitle = null;
    codeContextInput.value = "";
    codeContextDetails.open = false;
  }
  chatTitleEl.textContent = "New AI Tutor Session";
  renderContextBadges(pendingLessonId, pendingLessonTitle);
  renderMessages([]);
  showError(null);
  refreshConversations().catch(() => {});
}

newChatBtn.addEventListener("click", () => startNewChat(true));

tutorForm.addEventListener("submit", async (e) => {
  e.preventDefault();
  showError(null);
  const text = messageInput.value.trim();
  if (!text) return;

  const codeContext = codeContextInput.value.trim() || null;
  sendBtn.disabled = true;
  sendBtn.textContent = "Thinking...";

  try {
    if (activeConversationId == null) {
      const detail = await apiFetch("/api/tutor/conversations", {
        method: "POST",
        body: JSON.stringify({
          lessonId: pendingLessonId,
          message: text,
          codeContext
        })
      });
      activeConversationId = detail.id;
      chatTitleEl.textContent = detail.title;
      renderContextBadges(detail.lessonId, detail.lessonTitle);
      renderMessages(detail.messages);
      await refreshConversations();
    } else {
      await apiFetch(`/api/tutor/conversations/${activeConversationId}/messages`, {
        method: "POST",
        body: JSON.stringify({
          message: text,
          codeContext
        })
      });
      await loadConversation(activeConversationId);
    }
    messageInput.value = "";
    codeContextInput.value = "";
    codeContextDetails.open = false;
  } catch (err) {
    showError(err.message);
  } finally {
    sendBtn.disabled = false;
    sendBtn.textContent = "Send";
  }
});

async function init() {
  try {
    const me = await apiFetch("/api/auth/me");
    navUserName.textContent = `${me.fullName} (${me.role})`;
  } catch {
    return;
  }

  // Pre-fill code context if launched from Playground
  const stagedCode = sessionStorage.getItem("cq_tutor_code_context");
  if (stagedCode) {
    codeContextInput.value = stagedCode;
    codeContextDetails.open = true;
    sessionStorage.removeItem("cq_tutor_code_context");
  }

  renderContextBadges(pendingLessonId, pendingLessonTitle);
  await Promise.all([checkAiHealth(), refreshConversations()]);

  if (activeConversationId) {
    await loadConversation(activeConversationId);
  }
}

init();
