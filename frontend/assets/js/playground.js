import { apiFetch, clearSession, logout } from "./api.js";

const TEMPLATES = {
  PYTHON: `# Write your Python 3 code here
name = input().strip() if False else "CodeQuest"
print(f"Hello from {name}!")
`,
  JAVA: `public class Main {
    public static void main(String[] args) {
        System.out.println("Hello from CodeQuest Java 17!");
    }
}
`
};

const languageSelect = document.getElementById("language-select");
const resetTemplateBtn = document.getElementById("reset-template-btn");
const runCodeBtn = document.getElementById("run-code-btn");
const editorHint = document.getElementById("editor-hint");
const codeTextarea = document.getElementById("code-editor");

const tabStdinBtn = document.getElementById("tab-stdin-btn");
const tabTestsBtn = document.getElementById("tab-tests-btn");
const panelStdin = document.getElementById("panel-stdin");
const panelTests = document.getElementById("panel-tests");
const stdinInput = document.getElementById("stdin-input");
const expectedOutputInput = document.getElementById("expected-output-input");
const addTestCaseBtn = document.getElementById("add-test-case-btn");
const testCasesList = document.getElementById("test-cases-list");
const testCaseCountEl = document.getElementById("test-case-count");

const statusBadge = document.getElementById("status-badge");
const execTimeEl = document.getElementById("exec-time");
const passedBadge = document.getElementById("passed-badge");
const errorBanner = document.getElementById("error-banner");
const compileErrorBox = document.getElementById("compile-error-box");
const compileErrorPre = document.getElementById("compile-error-pre");
const stdoutPre = document.getElementById("stdout-pre");
const stderrBox = document.getElementById("stderr-box");
const stderrPre = document.getElementById("stderr-pre");
const testResultsBox = document.getElementById("test-results-box");
const testResultsList = document.getElementById("test-results-list");

const toggleHistoryBtn = document.getElementById("toggle-history-btn");
const closeHistoryBtn = document.getElementById("close-history-btn");
const historyDrawer = document.getElementById("history-drawer");
const historyList = document.getElementById("history-list");

let editor = null;
let testCases = [];

const logoutBtn = document.getElementById("logout-btn");
if (logoutBtn) {
  logoutBtn.addEventListener("click", () => logout("logged_out"));
}

function getEditorValue() {
  return editor ? editor.getValue() : codeTextarea.value;
}

function setEditorValue(code) {
  if (editor) {
    editor.setValue(code);
  } else {
    codeTextarea.value = code;
  }
}

function setEditorLanguage(lang) {
  const mode = lang === "JAVA" ? "text/x-java" : "python";
  if (editor) {
    editor.setOption("mode", mode);
  }
  editorHint.textContent =
    lang === "JAVA"
      ? "Java 17 (public class Main, isolated container)"
      : "Python 3 (isolated container)";
}

function initEditor(initialLang) {
  if (window.CodeMirror) {
    editor = window.CodeMirror.fromTextArea(codeTextarea, {
      mode: initialLang === "JAVA" ? "text/x-java" : "python",
      theme: "dracula",
      lineNumbers: true,
      indentUnit: 4,
      tabSize: 4,
      indentWithTabs: false,
      extraKeys: {
        "Ctrl-Enter": () => handleRunCode(),
        "Cmd-Enter": () => handleRunCode()
      }
    });
  } else {
    codeTextarea.addEventListener("keydown", (e) => {
      if ((e.ctrlKey || e.metaKey) && e.key === "Enter") {
        e.preventDefault();
        handleRunCode();
      }
    });
  }
  setEditorLanguage(initialLang);
  setEditorValue(TEMPLATES[initialLang] || TEMPLATES.PYTHON);
}

function renderTestCases() {
  testCaseCountEl.textContent = String(testCases.length);
  testCasesList.innerHTML = "";
  if (testCases.length === 0) {
    const empty = document.createElement("p");
    empty.className = "muted-left";
    empty.textContent = "No custom test cases added yet.";
    testCasesList.appendChild(empty);
    return;
  }

  testCases.forEach((tc, idx) => {
    const row = document.createElement("div");
    row.className = "pg-test-case-card";

    const header = document.createElement("div");
    header.className = "section-header";
    const title = document.createElement("strong");
    title.textContent = `Test Case #${idx + 1}`;
    const removeBtn = document.createElement("button");
    removeBtn.type = "button";
    removeBtn.className = "btn btn-ghost btn-sm";
    removeBtn.textContent = "Remove";
    removeBtn.addEventListener("click", () => {
      testCases.splice(idx, 1);
      renderTestCases();
    });
    header.append(title, removeBtn);

    const inLabel = document.createElement("label");
    inLabel.className = "pg-label";
    inLabel.textContent = "stdin";
    const inArea = document.createElement("textarea");
    inArea.className = "pg-textarea";
    inArea.rows = 2;
    inArea.value = tc.stdin;
    inArea.addEventListener("input", () => {
      tc.stdin = inArea.value;
    });

    const expLabel = document.createElement("label");
    expLabel.className = "pg-label";
    expLabel.textContent = "Expected Output";
    const expArea = document.createElement("textarea");
    expArea.className = "pg-textarea";
    expArea.rows = 2;
    expArea.value = tc.expectedOutput;
    expArea.addEventListener("input", () => {
      tc.expectedOutput = expArea.value;
    });

    row.append(header, inLabel, inArea, expLabel, expArea);
    testCasesList.appendChild(row);
  });
}

function applyStatusBadge(status) {
  statusBadge.textContent = status;
  statusBadge.className = "pill";
  if (status === "SUCCESS") statusBadge.classList.add("pg-status-success");
  else if (status === "COMPILE_ERROR" || status === "RUNTIME_ERROR") statusBadge.classList.add("pg-status-error");
  else if (status === "TIMEOUT" || status === "SANDBOX_UNAVAILABLE") statusBadge.classList.add("pg-status-warn");
}

function renderResult(res) {
  errorBanner.classList.add("hidden");
  applyStatusBadge(res.status);
  execTimeEl.textContent = res.executionMs != null ? `${res.executionMs} ms` : "—";

  if (typeof res.passed === "boolean" && (res.testResults?.length || expectedOutputInput.value.trim() || res.status === "LEGACY")) {
    passedBadge.classList.remove("hidden");
    passedBadge.textContent = res.passed ? "PASSED" : "FAILED";
    passedBadge.className = `pill ${res.passed ? "pg-status-success" : "pg-status-error"}`;
  } else {
    passedBadge.classList.add("hidden");
  }

  if (res.compileError) {
    compileErrorBox.classList.remove("hidden");
    compileErrorPre.textContent = res.compileError;
  } else {
    compileErrorBox.classList.add("hidden");
  }

  stdoutPre.textContent = res.stdout ? res.stdout : "(no stdout)";

  if (res.stderr && !res.compileError) {
    stderrBox.classList.remove("hidden");
    stderrPre.textContent = res.stderr;
  } else {
    stderrBox.classList.add("hidden");
  }

  testResultsList.innerHTML = "";
  if (Array.isArray(res.testResults) && res.testResults.length > 0) {
    testResultsBox.classList.remove("hidden");
    res.testResults.forEach((tc) => {
      const card = document.createElement("div");
      card.className = `pg-tc-result ${tc.passed ? "pg-tc-pass" : "pg-tc-fail"}`;

      const head = document.createElement("div");
      head.className = "section-header";
      const label = document.createElement("strong");
      label.textContent = `Case #${tc.index} — ${tc.passed ? "PASS" : "FAIL"} (${tc.status}, ${tc.executionMs} ms)`;
      head.appendChild(label);

      const diff = document.createElement("div");
      diff.className = "pg-diff";
      const expPre = document.createElement("pre");
      expPre.className = "pg-pre";
      expPre.textContent = `Expected:\n${tc.expectedOutput ?? ""}`;
      const actPre = document.createElement("pre");
      actPre.className = "pg-pre";
      actPre.textContent = `Actual:\n${tc.actualOutput ?? ""}`;
      diff.append(expPre, actPre);

      card.append(head, diff);
      if (tc.stderr) {
        const errPre = document.createElement("pre");
        errPre.className = "pg-pre pg-pre-error";
        errPre.textContent = `stderr:\n${tc.stderr}`;
        card.appendChild(errPre);
      }
      testResultsList.appendChild(card);
    });
  } else {
    testResultsBox.classList.add("hidden");
  }
}

async function handleRunCode() {
  const sourceCode = getEditorValue();
  if (!sourceCode.trim()) {
    errorBanner.textContent = "Please enter some code before running.";
    errorBanner.classList.remove("hidden");
    return;
  }

  runCodeBtn.disabled = true;
  runCodeBtn.textContent = "Running...";
  errorBanner.classList.add("hidden");
  applyStatusBadge("RUNNING");
  execTimeEl.textContent = "...";

  const payload = {
    language: languageSelect.value,
    sourceCode,
    stdin: stdinInput.value || "",
    expectedOutput: expectedOutputInput.value ? expectedOutputInput.value : null,
    testCases: testCases.length > 0 ? testCases : null
  };

  try {
    const res = await apiFetch("/api/playground/run", {
      method: "POST",
      body: JSON.stringify(payload)
    });
    renderResult(res);
    if (!historyDrawer.classList.contains("hidden")) {
      loadHistory();
    }
  } catch (err) {
    applyStatusBadge(err.status === 503 ? "SANDBOX_UNAVAILABLE" : "ERROR");
    execTimeEl.textContent = "—";
    errorBanner.textContent = err.message || "Execution failed.";
    errorBanner.classList.remove("hidden");
  } finally {
    runCodeBtn.disabled = false;
    runCodeBtn.textContent = "Run Code";
  }
}

async function loadHistory() {
  historyList.innerHTML = "";
  try {
    const items = await apiFetch("/api/playground/submissions");
    if (!items.length) {
      const p = document.createElement("p");
      p.className = "muted-left";
      p.textContent = "No submissions yet.";
      historyList.appendChild(p);
      return;
    }
    items.forEach((item) => {
      const btn = document.createElement("button");
      btn.type = "button";
      btn.className = "pg-history-item";
      const top = document.createElement("div");
      top.className = "section-header";
      const title = document.createElement("strong");
      title.textContent = `#${item.id} • ${item.language}`;
      const badge = document.createElement("span");
      badge.className = "pill";
      badge.textContent = item.status;
      top.append(title, badge);

      const meta = document.createElement("div");
      meta.className = "muted-left";
      meta.textContent = `${item.executionMs ?? 0} ms • ${new Date(item.createdAt).toLocaleString()}`;

      btn.append(top, meta);
      btn.addEventListener("click", () => loadSubmissionDetail(item.id));
      historyList.appendChild(btn);
    });
  } catch (err) {
    const p = document.createElement("p");
    p.className = "muted-left";
    p.textContent = err.message;
    historyList.appendChild(p);
  }
}

async function loadSubmissionDetail(id) {
  try {
    const detail = await apiFetch(`/api/playground/submissions/${id}`);
    languageSelect.value = detail.language;
    setEditorLanguage(detail.language);
    setEditorValue(detail.sourceCode || "");
    stdinInput.value = detail.stdinInput || "";
    expectedOutputInput.value = detail.expectedOutput || "";
    renderResult({
      submissionId: detail.id,
      status: detail.status,
      stdout: detail.stdout,
      stderr: detail.stderr,
      compileError: detail.status === "COMPILE_ERROR" ? detail.stderr : null,
      executionMs: detail.executionMs,
      passed: detail.passed,
      testResults: detail.testResults || []
    });
    historyDrawer.classList.add("hidden");
  } catch (err) {
    errorBanner.textContent = err.message;
    errorBanner.classList.remove("hidden");
  }
}

tabStdinBtn.addEventListener("click", () => {
  tabStdinBtn.classList.add("active");
  tabTestsBtn.classList.remove("active");
  panelStdin.classList.remove("hidden");
  panelTests.classList.add("hidden");
});

tabTestsBtn.addEventListener("click", () => {
  tabTestsBtn.classList.add("active");
  tabStdinBtn.classList.remove("active");
  panelTests.classList.remove("hidden");
  panelStdin.classList.add("hidden");
});

addTestCaseBtn.addEventListener("click", () => {
  if (testCases.length >= 10) return;
  testCases.push({ stdin: "", expectedOutput: "" });
  renderTestCases();
});

languageSelect.addEventListener("change", () => {
  const lang = languageSelect.value;
  setEditorLanguage(lang);
  const current = getEditorValue().trim();
  if (current === TEMPLATES.PYTHON.trim() || current === TEMPLATES.JAVA.trim() || !current) {
    setEditorValue(TEMPLATES[lang]);
  }
});

resetTemplateBtn.addEventListener("click", () => {
  setEditorValue(TEMPLATES[languageSelect.value]);
});

runCodeBtn.addEventListener("click", handleRunCode);

toggleHistoryBtn.addEventListener("click", () => {
  historyDrawer.classList.toggle("hidden");
  if (!historyDrawer.classList.contains("hidden")) {
    loadHistory();
  }
});

closeHistoryBtn.addEventListener("click", () => {
  historyDrawer.classList.add("hidden");
});

const askTutorBtn = document.getElementById("ask-tutor-btn");
if (askTutorBtn) {
  askTutorBtn.addEventListener("click", () => {
    const parts = [`Language: ${languageSelect.value}`, "", getEditorValue()];
    const compileErr = compileErrorPre?.textContent?.trim();
    const stderr = stderrPre?.textContent?.trim();
    const stdout = stdoutPre?.textContent?.trim();
    if (compileErr) parts.push("", "Compile Error:", compileErr);
    if (stderr) parts.push("", "Stderr:", stderr);
    if (stdout && stdout !== "Run your code to see output here.") parts.push("", "Stdout:", stdout);
    sessionStorage.setItem("cq_tutor_code_context", parts.join("\n"));
    window.location.href = "/app/tutor.html";
  });
}

async function initPlayground() {
  const token = localStorage.getItem("cq_token");
  if (!token) {
    window.location.replace("/login.html?reason=session_expired");
    return;
  }

  try {
    const user = await apiFetch("/api/auth/me");
    localStorage.setItem("cq_user", JSON.stringify(user));
    document.getElementById("nav-user-name").textContent = `${user.fullName} (${user.role})`;
    const defaultLang = user.preferredLanguage === "JAVA" ? "JAVA" : "PYTHON";
    languageSelect.value = defaultLang;
    initEditor(defaultLang);
    renderTestCases();
  } catch {
    clearSession();
    window.location.replace("/login.html?reason=session_expired");
  }
}

initPlayground();
