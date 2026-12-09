import { apiFetch, clearSession, getDashboardPath, logout } from "./api.js";

const logoutBtn = document.getElementById("logout-btn");
if (logoutBtn) {
  logoutBtn.addEventListener("click", () => logout("logged_out"));
}

async function initStudentDashboard() {
  const token = localStorage.getItem("cq_token");
  if (!token) {
    window.location.replace("/login.html?reason=session_expired");
    return;
  }

  try {
    const user = await apiFetch("/api/auth/me");
    localStorage.setItem("cq_user", JSON.stringify(user));

    // Strict role separation: ADMIN users go to the admin dashboard
    if (user.role === "ADMIN") {
      window.location.replace(getDashboardPath(user.role));
      return;
    }

    document.getElementById("welcome-heading").textContent = `Welcome back, ${user.fullName}`;
    document.getElementById("nav-user-name").textContent = `${user.fullName} (${user.role})`;
    document.getElementById("nav-track-badge").textContent = user.preferredLanguage || "PYTHON";
    document.getElementById("tier-badge").textContent = `${user.skillTier || "BEGINNER"} TRACK`;

    document.getElementById("nav-xp").textContent = `${user.totalXp} XP • Lv ${user.currentLevel}`;
    document.getElementById("nav-streak").textContent = `${user.currentStreak} Day Streak`;
    document.getElementById("stat-xp").textContent = user.totalXp;
    document.getElementById("stat-level").textContent = user.currentLevel;
    document.getElementById("stat-streak").textContent = user.currentStreak;

    const progress = await apiFetch("/api/progress");
    const countsEl = document.getElementById("progress-counts");
    if (countsEl) {
      countsEl.textContent = `${progress.completedLessons} lesson(s) & ${progress.completedAssessments} assessment(s) completed.`;
    }
    const badgesEl = document.getElementById("badges-list");
    if (badgesEl) {
      badgesEl.innerHTML = progress.badges.length
        ? progress.badges.map((b) => `<span class="pill pill-xp" style="margin-right:0.35rem;">${b.name}</span>`).join("")
        : `<span class="muted-inline">Complete a lesson to earn your first badge!</span>`;
    }

    const jobs = await apiFetch("/api/jobs");
    const jobsList = document.getElementById("jobs-list");
    document.getElementById("jobs-count").textContent = `${jobs.length} job${jobs.length === 1 ? "" : "s"}`;

    if (jobs.length === 0) {
      jobsList.innerHTML = `<p class="muted-left">No background AI jobs queued yet.</p>`;
    } else {
      jobsList.innerHTML = jobs
        .map(
          (j) => `
          <div class="job-row">
            <span><strong>#${j.id}</strong> ${j.jobType}</span>
            <span class="pill">${j.status} (${j.progressPercent}%)</span>
          </div>`
        )
        .join("");
    }
  } catch (err) {
    clearSession();
    window.location.replace("/login.html?reason=session_expired");
  }
}

initStudentDashboard();
