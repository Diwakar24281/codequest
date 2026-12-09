const API_BASE_URL = window.CODEQUEST_API_URL || "http://localhost:8080";

export function clearSession() {
  localStorage.removeItem("cq_token");
  localStorage.removeItem("cq_user");
}

export function getDashboardPath(role) {
  return role === "ADMIN" ? "/admin/dashboard.html" : "/app/dashboard.html";
}

export function logout(reason = "logged_out") {
  clearSession();
  window.location.href = `/login.html?reason=${encodeURIComponent(reason)}`;
}

export async function apiFetch(path, options = {}) {
  const token = localStorage.getItem("cq_token");
  const isPublicAuth = path === "/api/auth/login" || path === "/api/auth/register";

  const headers = {
    "Content-Type": "application/json",
    ...(options.headers || {})
  };
  if (token && !isPublicAuth) {
    headers["Authorization"] = `Bearer ${token}`;
  }

  const response = await fetch(`${API_BASE_URL}${path}`, {
    ...options,
    headers
  });

  const data = await response.json().catch(() => ({}));

  if (response.status === 401 && !isPublicAuth) {
    clearSession();
    if (!window.location.pathname.endsWith("/login.html") && !window.location.pathname.endsWith("/register.html")) {
      window.location.href = "/login.html?reason=session_expired";
    }
    throw new Error(data.message || "Session expired. Please sign in again.");
  }

  if (!response.ok) {
    const fieldMsg = data.fieldErrors
      ? Object.values(data.fieldErrors).join(", ")
      : null;
    const err = new Error(fieldMsg || data.message || `Request failed (${response.status})`);
    err.status = response.status;
    throw err;
  }

  return data;
}
