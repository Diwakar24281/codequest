import { apiFetch, logout } from "./api.js";

document.getElementById("logout-btn")?.addEventListener("click", () => logout("logged_out"));

const grid = document.getElementById("courses-grid");
const langSelect = document.getElementById("filter-lang");
const diffSelect = document.getElementById("filter-diff");
const detailSection = document.getElementById("course-detail-section");

async function loadCourses() {
  const params = new URLSearchParams();
  if (langSelect.value) params.set("language", langSelect.value);
  if (diffSelect.value) params.set("difficulty", diffSelect.value);
  const qs = params.toString() ? `?${params.toString()}` : "";

  try {
    const courses = await apiFetch(`/api/courses${qs}`);
    if (courses.length === 0) {
      grid.innerHTML = `<p class="muted-left">No published courses match your filters.</p>`;
      return;
    }
    grid.innerHTML = courses
      .map(
        (c) => `
      <div class="card">
        <span class="pill pill-lang">${c.language} • ${c.difficulty}</span>
        <h3 style="margin-top:0.5rem;">${c.title}</h3>
        <p class="muted-left">${c.description}</p>
        <button class="btn btn-primary btn-sm view-course-btn" data-id="${c.id}" style="margin-top:0.75rem;">
          Open Course
        </button>
      </div>`
      )
      .join("");

    document.querySelectorAll(".view-course-btn").forEach((btn) => {
      btn.addEventListener("click", () => loadCourseDetail(btn.dataset.id));
    });
  } catch (err) {
    grid.innerHTML = `<p class="message error">${err.message}</p>`;
  }
}

async function loadCourseDetail(courseId) {
  const course = await apiFetch(`/api/courses/${courseId}`);
  detailSection.style.display = "block";
  document.getElementById("detail-title").textContent = course.title;
  document.getElementById("detail-desc").textContent = course.description;
  const levelsEl = document.getElementById("detail-levels");

  levelsEl.innerHTML = course.levels
    .map(
      (lvl) => `
    <div class="card">
      <h4>${lvl.title} <span class="pill pill-xp">+${lvl.xpReward} XP</span></h4>
      <div class="jobs-list" style="margin-top:0.75rem;">
        ${lvl.lessons
          .map(
            (l) => `
          <div class="job-row">
            <span>Lesson: ${l.title}</span>
            <a class="btn btn-primary btn-sm" href="/app/lesson.html?lessonId=${l.id}">Start Lesson</a>
          </div>`
          )
          .join("")}
        ${lvl.assessments
          .map(
            (a) => `
          <div class="job-row">
            <span>Quiz: ${a.title} (+${a.xpReward} XP)</span>
            <a class="btn btn-ghost btn-sm" href="/app/lesson.html?assessmentId=${a.id}">Take Quiz</a>
          </div>`
          )
          .join("")}
      </div>
    </div>`
    )
    .join("");
  detailSection.scrollIntoView({ behavior: "smooth" });
}

langSelect.addEventListener("change", loadCourses);
diffSelect.addEventListener("change", loadCourses);
loadCourses();
