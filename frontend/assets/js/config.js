// Runtime API base URL configuration (zero-build static frontend).
// Local development defaults to http://localhost:8080.
// Before deploying to Cloudflare Pages, set PROD_API_URL to your actual Render backend URL.
const PROD_API_URL = "https://codequest-gr51.onrender.com";

const host = window.location.hostname;
const isLocal = host === "localhost" || host === "127.0.0.1" || host === "";

if (!window.CODEQUEST_API_URL) {
  if (isLocal) {
    window.CODEQUEST_API_URL = "http://localhost:8080";
  } else if (PROD_API_URL) {
    window.CODEQUEST_API_URL = PROD_API_URL;
  } else {
    console.error("[CodeQuest] PROD_API_URL is not configured in assets/js/config.js for production host:", host);
  }
}
