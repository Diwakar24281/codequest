import { apiFetch, clearSession, getDashboardPath, logout } from "./api.js";

document.getElementById("logout-btn")?.addEventListener("click", () => logout("logged_out"));

let selectedCourseId = null;

function setMsg(id, text, isError = false) {
  const el = document.getElementById(id);
  if (!el) return;
  el.textContent = text;
  el.className = `message ${isError ? "error" : "success"}`;
}

async function initAdminDashboard() {
  const token = localStorage.getItem("cq_token");
  if (!token) {
    window.location.replace("/login.html?reason=session_expired");
    return;
  }

  try {
    const user = await apiFetch("/api/auth/me");
    localStorage.setItem("cq_user", JSON.stringify(user));
    if (user.role !== "ADMIN") {
      window.location.replace(getDashboardPath(user.role));
      return;
    }

    const [summary, health] = await Promise.all([
      apiFetch("/api/admin/summary"),
      apiFetch("/api/health")
    ]);

    document.getElementById("admin-user-name").textContent = `${user.fullName} (${user.role})`;
    document.getElementById("admin-total-users").textContent = summary.totalUsers;
    document.getElementById("admin-db-status").textContent = health.database?.status || "UNKNOWN";
    document.getElementById("admin-ai-status").textContent = health.ai?.available ? "ONLINE" : "OFFLINE";

    await loadCourses();
  } catch (err) {
    if (err.status === 403) {
      window.location.replace("/app/dashboard.html");
      return;
    }
    clearSession();
    window.location.replace("/login.html?reason=session_expired");
  }
}

async function loadCourses() {
  const listEl = document.getElementById("admin-courses-list");
  const courses = await apiFetch("/api/admin/courses");
  document.getElementById("admin-course-count").textContent = `${courses.length} course(s)`;

  if (courses.length === 0) {
    listEl.innerHTML = `<p class="muted-left">No courses created yet.</p>`;
    return;
  }

  listEl.innerHTML = courses
    .map(
      (c) => `
    <div class="job-row">
      <div>
        <strong>${c.title}</strong>
        <span class="pill pill-lang">${c.language} • ${c.difficulty}</span>
        <span class="pill ${c.published ? "pill-xp" : ""}">${c.published ? "Published" : "Draft"}</span>
      </div>
      <div style="display:flex; gap:0.4rem;">
        <button class="btn btn-ghost btn-sm edit-course-btn" data-id="${c.id}">Edit</button>
        <button class="btn btn-primary btn-sm manage-course-btn" data-id="${c.id}">Manage</button>
      </div>
    </div>`
    )
    .join("");

  courses.forEach((c) => {
    listEl.querySelector(`.edit-course-btn[data-id="${c.id}"]`).addEventListener("click", () => {
      document.getElementById("course-form-title").textContent = `Edit Course #${c.id}`;
      document.getElementById("course-id").value = c.id;
      document.getElementById("course-title").value = c.title;
      document.getElementById("course-desc").value = c.description;
      document.getElementById("course-lang").value = c.language;
      document.getElementById("course-diff").value = c.difficulty;
      document.getElementById("course-published").checked = c.published;
    });
    listEl.querySelector(`.manage-course-btn[data-id="${c.id}"]`).addEventListener("click", () => {
      loadCourseStructure(c.id);
    });
  });
}

document.getElementById("course-reset-btn")?.addEventListener("click", () => {
  document.getElementById("course-form-title").textContent = "Create Course";
  document.getElementById("course-id").value = "";
  document.getElementById("course-form").reset();
  document.getElementById("course-published").checked = true;
});

document.getElementById("course-form")?.addEventListener("submit", async (e) => {
  e.preventDefault();
  const id = document.getElementById("course-id").value;
  const payload = {
    title: document.getElementById("course-title").value.trim(),
    description: document.getElementById("course-desc").value.trim(),
    language: document.getElementById("course-lang").value,
    difficulty: document.getElementById("course-diff").value,
    published: document.getElementById("course-published").checked,
    sortOrder: 0
  };
  try {
    if (id) {
      await apiFetch(`/api/admin/courses/${id}`, { method: "PUT", body: JSON.stringify(payload) });
      setMsg("course-msg", `Course #${id} updated & cache invalidated.`);
    } else {
      const created = await apiFetch("/api/admin/courses", { method: "POST", body: JSON.stringify(payload) });
      setMsg("course-msg", `Course #${created.id} created.`);
    }
    document.getElementById("course-reset-btn").click();
    await loadCourses();
    if (selectedCourseId) await loadCourseStructure(selectedCourseId);
  } catch (err) {
    setMsg("course-msg", err.message, true);
  }
});

async function loadCourseStructure(courseId) {
  selectedCourseId = courseId;
  const detail = await apiFetch(`/api/admin/courses/${courseId}`);
  const section = document.getElementById("cms-detail-section");
  section.style.display = "block";
  document.getElementById("cms-selected-course-title").textContent = `Course #${detail.id}: ${detail.title}`;

  const levelOpts = detail.levels.map((l) => `<option value="${l.id}">L${l.levelNumber}: ${l.title}</option>`).join("");
  document.getElementById("lesson-level-select").innerHTML = levelOpts;
  document.getElementById("assessment-level-select").innerHTML = levelOpts;

  const allAssessments = detail.levels.flatMap((l) => l.assessments);
  document.getElementById("question-assessment-select").innerHTML = allAssessments
    .map((a) => `<option value="${a.id}">${a.title}</option>`)
    .join("");

  const tree = document.getElementById("cms-levels-tree");
  tree.innerHTML = detail.levels
    .map(
      (l) => `
    <div class="card">
      <div class="section-header">
        <h4>Level ${l.levelNumber}: ${l.title} (+${l.xpReward} XP)</h4>
        <button class="btn btn-ghost btn-sm edit-lvl-btn" data-id="${l.id}" data-title="${l.title.replace(/"/g, "&quot;")}" data-num="${l.levelNumber}" data-xp="${l.xpReward}">Edit Level</button>
      </div>
      <div class="jobs-list">
        ${l.lessons
          .map(
            (les) => `
          <div class="job-row">
            <span>Lesson #${les.id}: ${les.title}</span>
            <button class="btn btn-ghost btn-sm edit-les-btn" data-id="${les.id}" data-lvl="${l.id}">Edit Lesson</button>
          </div>`
          )
          .join("")}
        ${l.assessments
          .map(
            (a) => `
          <div class="job-row">
            <span>Assessment #${a.id}: ${a.title} (${a.assessmentType})</span>
            <button class="btn btn-ghost btn-sm view-qs-btn" data-id="${a.id}">Manage Questions</button>
          </div>`
          )
          .join("")}
      </div>
    </div>`
    )
    .join("");

  tree.querySelectorAll(".edit-lvl-btn").forEach((btn) => {
    btn.addEventListener("click", () => {
      document.getElementById("level-form-title").textContent = `Edit Level #${btn.dataset.id}`;
      document.getElementById("level-id").value = btn.dataset.id;
      document.getElementById("level-title").value = btn.dataset.title;
      document.getElementById("level-number").value = btn.dataset.num;
      document.getElementById("level-xp").value = btn.dataset.xp;
    });
  });

  tree.querySelectorAll(".edit-les-btn").forEach((btn) => {
    btn.addEventListener("click", async () => {
      const lesson = await apiFetch(`/api/lessons/${btn.dataset.id}`);
      document.getElementById("lesson-form-title").textContent = `Edit Lesson #${lesson.id}`;
      document.getElementById("lesson-id").value = lesson.id;
      document.getElementById("lesson-level-select").value = btn.dataset.lvl;
      document.getElementById("lesson-title").value = lesson.title;
      document.getElementById("lesson-markdown").value = lesson.markdownContent || "";
    });
  });

  tree.querySelectorAll(".view-qs-btn").forEach((btn) => {
    btn.addEventListener("click", async () => {
      document.getElementById("question-assessment-select").value = btn.dataset.id;
      const qs = await apiFetch(`/api/admin/assessments/${btn.dataset.id}/questions`);
      if (qs.length > 0) {
        const q = qs[0];
        document.getElementById("question-form-title").textContent = `Edit Question #${q.id} (${qs.length} total)`;
        document.getElementById("question-id").value = q.id;
        document.getElementById("question-prompt").value = q.prompt;
        document.getElementById("question-options").value = q.optionsJson;
        document.getElementById("question-correct").value = q.correctAnswer;
        document.getElementById("question-explanation").value = q.explanation;
      } else {
        setMsg("question-msg", "No questions yet for this assessment. Add one above.");
      }
    });
  });

  section.scrollIntoView({ behavior: "smooth" });
}

document.getElementById("level-reset-btn")?.addEventListener("click", () => {
  document.getElementById("level-form-title").textContent = "Add Level";
  document.getElementById("level-id").value = "";
  document.getElementById("level-form").reset();
});

document.getElementById("level-form")?.addEventListener("submit", async (e) => {
  e.preventDefault();
  const id = document.getElementById("level-id").value;
  const payload = {
    title: document.getElementById("level-title").value.trim(),
    levelNumber: parseInt(document.getElementById("level-number").value, 10),
    xpReward: parseInt(document.getElementById("level-xp").value, 10)
  };
  try {
    if (id) {
      await apiFetch(`/api/admin/levels/${id}`, { method: "PUT", body: JSON.stringify(payload) });
      setMsg("level-msg", `Level #${id} updated.`);
    } else {
      await apiFetch(`/api/admin/courses/${selectedCourseId}/levels`, { method: "POST", body: JSON.stringify(payload) });
      setMsg("level-msg", "Level created.");
    }
    document.getElementById("level-reset-btn").click();
    await loadCourseStructure(selectedCourseId);
  } catch (err) {
    setMsg("level-msg", err.message, true);
  }
});

document.getElementById("lesson-reset-btn")?.addEventListener("click", () => {
  document.getElementById("lesson-form-title").textContent = "Add Lesson to Selected Level";
  document.getElementById("lesson-id").value = "";
  document.getElementById("lesson-form").reset();
});

document.getElementById("lesson-form")?.addEventListener("submit", async (e) => {
  e.preventDefault();
  const id = document.getElementById("lesson-id").value;
  const levelId = document.getElementById("lesson-level-select").value;
  const payload = {
    title: document.getElementById("lesson-title").value.trim(),
    markdownContent: document.getElementById("lesson-markdown").value,
    durationSeconds: 180,
    sortOrder: 1
  };
  try {
    if (id) {
      await apiFetch(`/api/admin/lessons/${id}`, { method: "PUT", body: JSON.stringify(payload) });
      setMsg("lesson-msg", `Lesson #${id} updated.`);
    } else {
      await apiFetch(`/api/admin/levels/${levelId}/lessons`, { method: "POST", body: JSON.stringify(payload) });
      setMsg("lesson-msg", "Lesson created.");
    }
    document.getElementById("lesson-reset-btn").click();
    await loadCourseStructure(selectedCourseId);
  } catch (err) {
    setMsg("lesson-msg", err.message, true);
  }
});

document.getElementById("assessment-form")?.addEventListener("submit", async (e) => {
  e.preventDefault();
  const levelId = document.getElementById("assessment-level-select").value;
  const payload = {
    title: document.getElementById("assessment-title").value.trim(),
    assessmentType: document.getElementById("assessment-type").value,
    passingScore: parseInt(document.getElementById("assessment-pass").value, 10),
    xpReward: parseInt(document.getElementById("assessment-xp").value, 10)
  };
  try {
    await apiFetch(`/api/admin/levels/${levelId}/assessments`, { method: "POST", body: JSON.stringify(payload) });
    setMsg("assessment-msg", "Assessment created.");
    document.getElementById("assessment-form").reset();
    await loadCourseStructure(selectedCourseId);
  } catch (err) {
    setMsg("assessment-msg", err.message, true);
  }
});

document.getElementById("question-reset-btn")?.addEventListener("click", () => {
  document.getElementById("question-form-title").textContent = "Add Question to Assessment";
  document.getElementById("question-id").value = "";
  document.getElementById("question-form").reset();
});

document.getElementById("question-form")?.addEventListener("submit", async (e) => {
  e.preventDefault();
  const id = document.getElementById("question-id").value;
  const assessmentId = document.getElementById("question-assessment-select").value;
  const payload = {
    questionType: "MCQ",
    prompt: document.getElementById("question-prompt").value.trim(),
    optionsJson: document.getElementById("question-options").value.trim(),
    correctAnswer: document.getElementById("question-correct").value.trim(),
    explanation: document.getElementById("question-explanation").value.trim()
  };
  try {
    if (id) {
      await apiFetch(`/api/admin/questions/${id}`, { method: "PUT", body: JSON.stringify(payload) });
      setMsg("question-msg", `Question #${id} updated.`);
    } else {
      await apiFetch(`/api/admin/assessments/${assessmentId}/questions`, { method: "POST", body: JSON.stringify(payload) });
      setMsg("question-msg", "Question added.");
    }
    document.getElementById("question-reset-btn").click();
    await loadCourseStructure(selectedCourseId);
  } catch (err) {
    setMsg("question-msg", err.message, true);
  }
});

initAdminDashboard();
