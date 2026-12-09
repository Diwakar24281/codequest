import { apiFetch, clearSession, getDashboardPath } from "./api.js";

const loginForm = document.getElementById("login-form");
const registerForm = document.getElementById("register-form");
const msgEl = document.getElementById("auth-message");

function setMessage(text, isError = false) {
  if (!msgEl) return;
  msgEl.textContent = text;
  msgEl.className = `message ${isError ? "error" : "success"}`;
}

// Show friendly banner if redirected due to expired session or logout
const params = new URLSearchParams(window.location.search);
const reason = params.get("reason");
if (reason === "session_expired") {
  setMessage("Your session has expired. Please sign in again.", true);
} else if (reason === "logged_out") {
  setMessage("You have been signed out.", false);
}

// If user already has a valid token, verify it and redirect to their dashboard
async function redirectIfAlreadyAuthenticated() {
  const token = localStorage.getItem("cq_token");
  if (!token) return;
  try {
    const user = await apiFetch("/api/auth/me");
    localStorage.setItem("cq_user", JSON.stringify(user));
    window.location.replace(getDashboardPath(user.role));
  } catch {
    clearSession();
  }
}

redirectIfAlreadyAuthenticated();

if (loginForm) {
  loginForm.addEventListener("submit", async (e) => {
    e.preventDefault();
    const submitBtn = loginForm.querySelector('button[type="submit"]');
    if (submitBtn) submitBtn.disabled = true;
    try {
      const payload = {
        email: document.getElementById("email").value.trim(),
        password: document.getElementById("password").value
      };
      const res = await apiFetch("/api/auth/login", {
        method: "POST",
        body: JSON.stringify(payload)
      });
      localStorage.setItem("cq_token", res.token);
      localStorage.setItem("cq_user", JSON.stringify(res.user));
      setMessage(`Signed in as ${res.user.fullName} (${res.user.role}). Redirecting...`);
      window.location.replace(getDashboardPath(res.user.role));
    } catch (err) {
      setMessage(err.message, true);
      if (submitBtn) submitBtn.disabled = false;
    }
  });
}

if (registerForm) {
  registerForm.addEventListener("submit", async (e) => {
    e.preventDefault();
    const submitBtn = registerForm.querySelector('button[type="submit"]');
    if (submitBtn) submitBtn.disabled = true;
    try {
      const payload = {
        fullName: document.getElementById("fullName").value.trim(),
        email: document.getElementById("email").value.trim(),
        password: document.getElementById("password").value,
        preferredLanguage: document.getElementById("preferredLanguage").value
      };
      const res = await apiFetch("/api/auth/register", {
        method: "POST",
        body: JSON.stringify(payload)
      });
      localStorage.setItem("cq_token", res.token);
      localStorage.setItem("cq_user", JSON.stringify(res.user));
      setMessage(`Account created! Welcome, ${res.user.fullName}. Redirecting...`);
      window.location.replace(getDashboardPath(res.user.role));
    } catch (err) {
      setMessage(err.message, true);
      if (submitBtn) submitBtn.disabled = false;
    }
  });
}
