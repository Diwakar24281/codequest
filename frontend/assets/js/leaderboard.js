import { apiFetch, logout } from "./api.js";

document.getElementById("logout-btn")?.addEventListener("click", () => logout("logged_out"));

async function loadLeaderboard() {
  const listEl = document.getElementById("leaderboard-list");
  try {
    const entries = await apiFetch("/api/leaderboard");
    if (entries.length === 0) {
      listEl.innerHTML = `<p class="muted-left">No learners ranked yet.</p>`;
      return;
    }
    listEl.innerHTML = entries
      .map(
        (e) => `
      <div class="job-row">
        <span><strong>#${e.rank}</strong> ${e.fullName} <span class="pill pill-lang">${e.preferredLanguage}</span></span>
        <span class="pill pill-xp">${e.totalXp} XP • Lv ${e.currentLevel} • 🔥 ${e.currentStreak}d</span>
      </div>`
      )
      .join("");
  } catch (err) {
    listEl.innerHTML = `<p class="message error">${err.message}</p>`;
  }
}

loadLeaderboard();
