"use strict";

const TOKEN = document.querySelector('meta[name="fd-token"]').content;
const $ = (id) => document.getElementById(id);
const NAME_RE = /^[A-Za-z0-9_.-]+$/;

const STATE_LABEL = {
  PENDING: "Pendiente", RUNNING: "En curso", SUCCESS: "Listo", FAILED: "Falló", SKIPPED: "Omitido",
};

let currentJob = null;
let source = null;

// --- Tema claro / oscuro y acento (mint / purple) -----------------------------
// Si la elección coincide con la del sistema se borra, para seguir al SO en vivo (DESIGN.md § 3).
const root = document.documentElement;
const systemDark = () => matchMedia("(prefers-color-scheme: dark)").matches;
function store(key, value, fallback) {
  try { if (value === fallback) localStorage.removeItem(key); else localStorage.setItem(key, value); } catch (e) { /* sin almacenamiento */ }
}
function announce(msg) { $("theme-live").textContent = msg; }
$("theme-toggle").addEventListener("click", () => {
  const next = root.getAttribute("data-theme") === "dark" ? "light" : "dark";
  root.setAttribute("data-theme", next);
  store("theme", next, systemDark() ? "dark" : "light");
  announce(next === "dark" ? "Tema oscuro" : "Tema claro");
});
$("accent-toggle").addEventListener("click", () => {
  const next = root.getAttribute("data-accent") === "purple" ? "mint" : "purple";
  root.setAttribute("data-accent", next);
  store("accent", next, "mint");
  announce("Acento " + next);
});
matchMedia("(prefers-color-scheme: dark)").addEventListener("change", () => {
  let saved = null;
  try { saved = localStorage.getItem("theme"); } catch (e) { /* ignorar */ }
  if (saved !== "light" && saved !== "dark") root.setAttribute("data-theme", systemDark() ? "dark" : "light");
});
window.addEventListener("storage", (e) => {
  if (e.key !== "theme" && e.key !== "accent") return;
  let t = null, a = null;
  try { t = localStorage.getItem("theme"); a = localStorage.getItem("accent"); } catch (err) { /* ignorar */ }
  root.setAttribute("data-theme", t === "light" || t === "dark" ? t : (systemDark() ? "dark" : "light"));
  root.setAttribute("data-accent", a === "purple" ? "purple" : "mint");
});

// --- Navegación entre vistas -------------------------------------------------
// Menú en dos niveles: grupos (.nav-item) y, debajo, los subitems (.subnav-item) del grupo activo.
// Los de bnTag están en el HTML; los de Utilidades los agrega utilLoad() desde /api/util/tools.
const GROUP_OF = { install: "bntag", create: "bntag", release: "bntag", releases: "bntag", git: "git", util: "util" };
let currentView = "install";
let utilCurrent = "";  // herramienta activa de Utilidades (slug)

function subnavSync() {
  const group = GROUP_OF[currentView] || "bntag";
  let visible = 0;
  document.querySelectorAll("#subnav .subnav-item").forEach((it) => {
    const mine = it.dataset.group === group;
    it.hidden = !mine;
    if (mine) visible++;
    const active = mine && (it.dataset.tool ? it.dataset.tool === utilCurrent : it.dataset.view === currentView);
    it.classList.toggle("active", active);
    if (active) it.setAttribute("aria-current", "page"); else it.removeAttribute("aria-current");
  });
  $("subnav").hidden = visible === 0;  // Git no tiene subitems
}

function showView(name) {
  currentView = name;
  document.querySelectorAll("section[data-view]").forEach((s) => { s.hidden = s.dataset.view !== name; });
  document.querySelectorAll(".nav-item").forEach((b) => {
    const active = b.dataset.group === GROUP_OF[name];
    b.classList.toggle("active", active);
    if (active) b.setAttribute("aria-current", "true"); else b.removeAttribute("aria-current");
  });
  document.body.dataset.view = name;  // el CSS oculta pre-vuelo/pasos según la vista
  subnavSync();
  if (name === "git" && !gitLoaded) gitRefresh();
  if (name === "releases") relLoad();
  if (name === "util") utilLoad();
}
document.querySelectorAll(".nav-item").forEach((b) => b.addEventListener("click", () => showView(b.dataset.view)));
$("subnav").addEventListener("click", (ev) => {
  const it = ev.target.closest(".subnav-item");
  if (!it) return;
  showView(it.dataset.view);
  if (it.dataset.tool) utilTab(it.dataset.tool);
});

// --- Formulario Instalar -----------------------------------------------------
// Alcance y "Compilar" solo aplican a OSB; para SOA solo queda "Importar al servidor".
function refreshForm() {
  const target = $("target").value;
  document.querySelectorAll("#install-form [data-for]").forEach((el) => {
    el.hidden = !el.dataset.for.split(" ").includes(target);
  });
  if (target === "soa") {
    $("scopeGit").checked = true;
    $("doCompile").checked = true;
  }
  loadProjects();
  refreshCommands();
}

// Sugerencias del campo Nombre: carpetas de osb.dir / soa.dir según el Tipo.
async function loadProjects() {
  const kind = $("target").value;
  try {
    const resp = await fetch("/api/bntag/projects?kind=" + encodeURIComponent(kind));
    if (!resp.ok) return;
    const data = await resp.json();
    if ($("target").value !== kind) return;  // respuesta obsoleta: cambió el Tipo
    const list = $("nameList");
    list.innerHTML = "";
    (data.projects || []).forEach((p) => {
      const opt = document.createElement("option");
      opt.value = p;
      list.appendChild(opt);
    });
  } catch (e) { /* sin sugerencias: el campo sigue siendo texto libre */ }
}
$("name").addEventListener("focus", loadProjects);

// Sugerencias del campo "Parte de una HU": releases que aún no están finalizados.
async function loadReleaseNames() {
  try {
    const resp = await fetch("/api/releases");
    if (!resp.ok) return;
    const data = await resp.json();
    const list = $("releaseList");
    list.innerHTML = "";
    (data.releases || []).filter((r) => r.status !== "finalizado" && !r.warning).forEach((r) => {
      const opt = document.createElement("option");
      opt.value = r.name;
      if (r.description) opt.label = `${r.name} — ${r.description}`;
      list.appendChild(opt);
    });
  } catch (e) { /* sin sugerencias: el campo sigue siendo texto libre */ }
}
$("createRelease").addEventListener("focus", loadReleaseNames);

// Comando equivalente (los controles están en positivo; el comando usa los flags de consola).
function installArgs() {
  const osb = $("target").value === "osb";
  const args = [osb ? "-osb" : "-soa", $("name").value.trim() || "<nombre>"];
  if (osb && $("scopeProject").checked) args.push("--project");
  if (osb && !$("doCompile").checked) args.push("--skipCompile");
  if (!$("doImport").checked) args.push("--skipImport");
  const release = $("release").value.trim();
  if (release) args.push("--release", release);
  return args;
}
const DVM_AREA_RE = /^[A-Za-z0-9][A-Za-z0-9 _.-]{0,59}$/;
function createArgs() {
  const osb = $("createTarget").value !== "soa";
  const args = [osb ? "-osb" : "-soa", $("createName").value.trim() || "<nombre>", "--create"];
  if ($("rest").checked) args.push("--rest");
  const area = $("dvmArea").value.trim();
  if (osb && area) {
    args.push("--dvmArea", /\s/.test(area) ? `"${area}"` : area, "--dvmComplexity", $("dvmComplexity").value);
    const hu = $("createRelease").value.trim();
    if (hu) args.push("--release", hu);
  }
  return args;
}
function releaseArgs() {
  const args = ["--release", $("releaseName").value.trim() || "<nombre>"];
  const desc = $("releaseDescription").value.trim();
  args.push("--description", desc ? `"${desc}"` : '"<descripción>"');
  return args;
}
function refreshCommands() {
  $("cmdRelease").textContent = releaseArgs().join(" ");
  $("cmdInstall").textContent = installArgs().join(" ");
  $("cmdCreate").textContent = createArgs().join(" ");
}

["target"].forEach((id) => $(id).addEventListener("change", refreshForm));
function refreshCreateForm() {
  const target = $("createTarget").value;
  document.querySelectorAll("#create-form [data-for]").forEach((el) => {
    el.hidden = !el.dataset.for.split(" ").includes(target);
  });
  refreshCommands();
}
$("createTarget").addEventListener("change", refreshCreateForm);
$("dvmArea").addEventListener("input", () => { clearError("dvmArea"); refreshCommands(); });
$("dvmComplexity").addEventListener("change", refreshCommands);
["name", "createName", "createRelease", "release", "releaseName", "releaseDescription"].forEach((id) => $(id).addEventListener("input", () => { clearError(id); refreshCommands(); }));
["scopeGit", "scopeProject", "doCompile", "doImport", "rest"].forEach((id) => $(id).addEventListener("change", refreshCommands));

// Validación en línea: el error va bajo su propio campo.
function showError(inputId, errorId, text) {
  const input = $(inputId), err = $(errorId);
  input.setAttribute("aria-invalid", "true");
  err.textContent = text;
  err.hidden = false;
  input.focus();
}
function clearError(inputId) {
  const input = $(inputId);
  input.removeAttribute("aria-invalid");
  const errIds = {
    name: "nameError", createName: "createNameError", dvmArea: "dvmAreaError", createRelease: "createReleaseError",
    release: "releaseError", releaseName: "releaseNameError", releaseDescription: "releaseDescriptionError",
  };
  $(errIds[inputId]).hidden = true;
}
function nameValid(inputId, errorId) {
  const v = $(inputId).value.trim();
  if (!v) { showError(inputId, errorId, "Escribe el nombre del servicio."); return false; }
  if (!NAME_RE.test(v)) { showError(inputId, errorId, "Solo letras, números, '_', '-' y '.'."); return false; }
  return true;
}

refreshForm();
refreshCreateForm();

// --- Entorno (Pre-vuelo) -----------------------------------------------------
function setChip(key, ok) {
  const chip = document.querySelector(`.chip[data-check="${key}"]`);
  if (chip) chip.dataset.state = ok === null ? "running" : ok ? "ok" : "alarm";
}

async function loadEnv() {
  const bar = $("preflight"), state = $("preflight-state"), detail = $("preflight-detail");
  try {
    const resp = await fetch("/api/bntag/config");
    if (!resp.ok) throw new Error("HTTP " + resp.status);
    const env = await resp.json();
    const checks = {
      java: [env.java, "No se encontró 'java' en el PATH"],
      oracle_home: [env.oracle_home, "Variable de ambiente ORACLE_HOME no definida"],
      properties: [env.properties, "Falta config/application.properties en " + env.bntag_home],
      jar: [env.jar, "Falta target/installbn-1.0.0.jar (mvn package)"],
    };
    const problems = [];
    for (const [key, [ok, msg]] of Object.entries(checks)) {
      setChip(key, !!ok);
      if (!ok) problems.push(msg);
    }
    bar.classList.toggle("has-alarm", problems.length > 0);
    state.textContent = problems.length ? `${problems.length} sin resolver` : "Listo para despegar";
    detail.hidden = problems.length === 0;
    detail.innerHTML = "";
    problems.forEach((p) => { const li = document.createElement("li"); li.textContent = p; detail.appendChild(li); });
  } catch (e) {
    ["java", "oracle_home", "properties", "jar"].forEach((k) => setChip(k, null));
    bar.classList.add("has-alarm");
    state.textContent = "No se pudo consultar el entorno";
    setStatus("No se pudo consultar el entorno", "fail");
  }
}
loadEnv();

// --- Pasos y log -----------------------------------------------------------
function renderSteps(names) {
  const ol = $("steps");
  ol.innerHTML = "";
  names.forEach((n) => {
    const li = document.createElement("li");
    li.dataset.step = n;
    li.dataset.status = "PENDING";
    li.innerHTML = '<i class="lamp" aria-hidden="true"></i><span class="name"></span><span class="state"></span><span class="msg"></span>';
    li.querySelector(".name").textContent = n;
    li.querySelector(".state").textContent = STATE_LABEL.PENDING;
    ol.appendChild(li);
  });
}

function setStep(name, status, msg) {
  const li = document.querySelector(`#steps li[data-step="${CSS.escape(name)}"]`);
  if (!li) return;
  li.dataset.status = status;
  li.querySelector(".state").textContent = STATE_LABEL[status] || status;
  li.querySelector(".msg").textContent = msg || "";
}

function appendLog(line) {
  const log = $("log");
  const atBottom = log.scrollTop + log.clientHeight >= log.scrollHeight - 20;
  const div = document.createElement("div");
  if (line.startsWith("ERROR:")) div.className = "err";
  else if (line.startsWith("AVISO:")) div.className = "warn";
  else if (line.startsWith("-----")) div.className = "sep";
  div.textContent = line || " ";
  log.appendChild(div);
  if (atBottom) log.scrollTop = log.scrollHeight;
}

$("logClear").addEventListener("click", () => { $("log").innerHTML = ""; });
$("logCopy").addEventListener("click", async () => {
  const btn = $("logCopy"), label = btn.querySelector("span");
  try {
    await navigator.clipboard.writeText($("log").innerText);
    label.textContent = "Copiado";
  } catch (e) {
    label.textContent = "No se pudo copiar";
  }
  setTimeout(() => { label.textContent = "Copiar"; }, 1500);
});

function setStatus(text, cls) {
  const s = $("status");
  s.className = "status" + (cls ? " " + cls : "");
  s.textContent = "";
  if (cls) {
    const i = document.createElement("i");
    i.className = "bi " + (cls === "ok" ? "bi-check-circle-fill" : "bi-exclamation-triangle-fill");
    i.setAttribute("aria-hidden", "true");
    s.append(i, " ");
  }
  s.append(text);
}

function setRunning(running) {
  for (const [id, idle, busy] of [["run", "Instalar", "Ejecutando…"], ["runCreate", "Crear proyecto", "Ejecutando…"], ["runRelease", "Crear release", "Ejecutando…"]]) {
    $(id).disabled = running;
    $(id).querySelector("span").textContent = running ? busy : idle;
  }
  $("cancel").disabled = !running;
}

// --- Ejecución ---------------------------------------------------------------
function post(url, body) {
  return fetch(url, {
    method: "POST",
    headers: { "Content-Type": "application/json", "X-FlightDeck-Token": TOKEN },
    body: JSON.stringify(body || {}),
  });
}

$("install-form").addEventListener("submit", (ev) => {
  ev.preventDefault();
  if (!nameValid("name", "nameError")) return;
  const release = $("release").value.trim();
  if (release && !NAME_RE.test(release)) {
    showError("release", "releaseError", "Solo letras, números, '_', '-' y '.'.");
    return;
  }
  const osb = $("target").value === "osb";
  // Los controles están en positivo (Compilar/Importar); el backend espera flags "skip".
  runJob({
    target: $("target").value,
    name: $("name").value.trim(),
    project: osb && $("scopeProject").checked,
    skipCompile: osb && !$("doCompile").checked,
    skipImport: !$("doImport").checked,
    release,
  });
});

$("release-form").addEventListener("submit", (ev) => {
  ev.preventDefault();
  if (!nameValid("releaseName", "releaseNameError")) return;
  const description = $("releaseDescription").value.trim();
  if (!description) {
    showError("releaseDescription", "releaseDescriptionError", "Escribe la descripción del release.");
    return;
  }
  runJob({ target: "release", name: $("releaseName").value.trim(), description });
});

$("create-form").addEventListener("submit", (ev) => {
  ev.preventDefault();
  if (!nameValid("createName", "createNameError")) return;
  const osb = $("createTarget").value === "osb";
  const area = $("dvmArea").value.trim();
  if (osb && area && !DVM_AREA_RE.test(area)) {
    showError("dvmArea", "dvmAreaError", "Solo letras, números, espacios, '_', '-' y '.' (máx. 60).");
    return;
  }
  const hu = osb ? $("createRelease").value.trim() : "";
  if (hu && !NAME_RE.test(hu)) {
    showError("createRelease", "createReleaseError", "Solo letras, números, '_', '-' y '.'.");
    return;
  }
  if (hu && !area) {
    showError("dvmArea", "dvmAreaError", "Para agregar el OSB a una HU indica el área de aplicación (genera el XML de DVM).");
    return;
  }
  const body = { target: $("createTarget").value, name: $("createName").value.trim(), create: true, rest: $("rest").checked };
  if (osb && area) { body.dvmArea = area; body.dvmComplexity = $("dvmComplexity").value; }
  if (hu) body.release = hu;
  runJob(body);
});

async function runJob(body) {
  setRunning(true);
  setStatus("Iniciando…");
  $("log").innerHTML = "";
  let data;
  try {
    const resp = await post("/api/bntag/run", body);
    data = await resp.json();
    if (!resp.ok) throw new Error(data.error || "Error " + resp.status);
  } catch (e) {
    setStatus(e.message, "fail");
    setRunning(false);
    loadEnv();
    return;
  }
  currentJob = data.job_id;
  renderSteps(data.steps);
  setStatus("En ejecución: " + data.command);
  listen(currentJob);
}

function listen(jobId) {
  source = new EventSource(`/api/jobs/${jobId}/events`);
  source.onmessage = (m) => {
    const ev = JSON.parse(m.data);
    if (ev.type === "log") appendLog(ev.line);
    else if (ev.type === "step") setStep(ev.name, ev.status, ev.msg);
    else if (ev.type === "done") finish(ev.exit_code);
  };
  source.onerror = () => {
    // El servidor cierra el stream al terminar; si no llegó "done", es una desconexión real.
    if (source && currentJob) {
      source.close();
      source = null;
      setStatus("Conexión con FlightDeck perdida", "fail");
      setRunning(false);
    }
  };
}

function finish(exitCode) {
  if (source) { source.close(); source = null; }
  currentJob = null;
  setRunning(false);
  if (exitCode === 0) setStatus("Terminó correctamente (código 0)", "ok");
  else setStatus("Terminó con error (código " + exitCode + ")", "fail");
  loadEnv();
}

$("cancel").addEventListener("click", async () => {
  if (!currentJob) return;
  $("cancel").disabled = true;
  await post(`/api/jobs/${currentJob}/cancel`);
});

// --- Vista Releases ----------------------------------------------------------
let relData = [];
let relBusy = false;
let relWorking = "";  // release sobre el que corre una acción (para rotular su botón)
let relFilter = "all";
const relOpen = new Set();  // acordeones abiertos: sobreviven al repintado

function relEl(tag, cls, text) {
  const el = document.createElement(tag);
  if (cls) el.className = cls;
  if (text != null) el.textContent = text;
  return el;
}

function relShow(id, text) {
  const el = $(id);
  el.textContent = text || "";
  el.hidden = !text;
}
const relError = (text) => relShow("relError", text);
const relNote = (text) => relShow("relNote", text);

function relFmtDate(iso) {
  return iso ? iso.replace("T", " ").slice(0, 16) : "—";
}

function relFmtSize(n) {
  if (n < 1024) return n + " B";
  if (n < 1024 * 1024) return (n / 1024).toFixed(1) + " KB";
  return (n / 1024 / 1024).toFixed(1) + " MB";
}

function relJar(j) {
  const li = relEl("li", "rel-jar");
  li.append(relEl("span", "rel-jar-name", j.nombre));
  li.append(relEl("span", "rel-jar-meta", `${relFmtSize(j.tamano)} · ${relFmtDate(j.modificado)}`));
  const bad = j.errores > 0;
  li.append(relEl("span", "pill " + (bad ? "pill-bad" : "pill-quiet"),
    bad ? `${j.errores} error(es)` : (j.errores === 0 ? "Sin errores" : "Sin errores registrados")));
  return li;
}

const REL_STATE = {
  en_progreso: { label: "En progreso", pill: "pill-work", card: "" },
  liberado: { label: "Liberado", pill: "pill-lib", card: " is-released" },
  finalizado: { label: "Finalizado", pill: "pill-done", card: " is-done" },
};

function relDvm(d) {
  const li = relEl("li", "rel-jar");
  li.append(relEl("span", "rel-jar-name", d.nombre));
  li.append(relEl("span", "rel-jar-meta", `${relFmtSize(d.tamano)} · ${relFmtDate(d.modificado)}`));
  return li;
}

function relPackage(p) {
  const li = relEl("li", "rel-jar");
  li.append(relEl("span", "rel-jar-name", p.nombre));
  li.append(relEl("span", "rel-jar-meta", `${relFmtSize(p.tamano)} · ${relFmtDate(p.modificado)}`));
  li.append(relEl("span", "pill " + (p.backup ? "pill-quiet" : "pill-lib"), p.backup ? "Backup" : "Vigente"));
  return li;
}

function relGroup(title, ul, emptyText) {
  const group = relEl("div", "rel-group");
  group.append(relEl("h4", "rel-group-title", title));
  group.append(ul || relEl("p", "rel-empty-group", emptyText));
  return group;
}

function relUl(items, build) {
  const ul = relEl("ul", "rel-jars");
  items.forEach((it) => ul.append(build(it)));
  return ul;
}

// Acordeón nativo (<details>): su estado abierto/cerrado sobrevive al repintado (clave nombre#sección).
function relAccordion(r, key, title, countText, body) {
  const id = `${r.name}#${key}`;
  const det = relEl("details", "rel-files");
  det.open = relOpen.has(id);
  det.addEventListener("toggle", () => { if (det.open) relOpen.add(id); else relOpen.delete(id); });

  const sum = relEl("summary");
  sum.append(relEl("span", "rel-files-title", title));
  sum.append(relEl("span", "rel-files-count", countText));
  const chev = relEl("i", "bi bi-chevron-down rel-chev");
  chev.setAttribute("aria-hidden", "true");
  sum.append(chev);
  det.append(sum, body);
  return det;
}

function relFiles(r) {
  const count = (kind) => r.jars.filter((j) => j.tipo === kind).length;
  const body = relEl("div", "rel-files-body");
  ["OSB", "SOA"].forEach((kind) => {
    const jars = r.jars.filter((j) => j.tipo === kind);
    body.append(relGroup(kind, jars.length ? relUl(jars, relJar) : null, "Sin JARs"));
  });
  const dvms = r.dvms || [];
  if (dvms.length) body.append(relGroup("DVM", relUl(dvms, relDvm)));
  if (r.packages.length) body.append(relGroup("Pase de producción", relUl(r.packages, relPackage)));
  return relAccordion(r, "files", "Archivos",
    `OSB ${count("OSB")} · SOA ${count("SOA")}` + (dvms.length ? ` · DVM ${dvms.length}` : "") +
    (r.packages.length ? ` · ZIP ${r.packages.length}` : ""), body);
}

// Historial: línea de tiempo con el movimiento más reciente arriba.
const REL_EVENT = {
  instalacion: { icon: "bi-cloud-arrow-up", cls: "is-install", title: "Instalación" },
  liberacion: { icon: "bi-box-arrow-up", cls: "is-release", title: "Liberación" },
};

function relEvent(ev) {
  const meta = REL_EVENT[ev.type] || { icon: "bi-circle", cls: "", title: ev.type };
  const li = relEl("li", "rel-event " + meta.cls);

  const dot = relEl("span", "rel-dot");
  const icon = relEl("i", "bi " + meta.icon);
  icon.setAttribute("aria-hidden", "true");
  dot.append(icon);

  const body = relEl("div", "rel-event-body");
  const head = relEl("div", "rel-event-head");
  head.append(
    relEl("strong", "rel-event-title", meta.title + (ev.type === "instalacion" && ev.target ? " " + ev.target : "")),
    relEl("time", "rel-event-time", relFmtDate(ev.at)));
  body.append(head);

  const file = ev.type === "liberacion" ? ev.zip : ev.jar;
  if (file) body.append(relEl("p", "rel-event-detail", file + (ev.size != null ? ` · ${relFmtSize(ev.size)}` : "")));

  const extra = [];
  if (ev.project) extra.push(`Proyecto ${ev.project}`);
  if (ev.backup) extra.push(`Respaldó ${ev.backup}`);
  if (ev.user) extra.push(`por ${ev.user}`);
  if (extra.length) body.append(relEl("p", "rel-event-meta", extra.join(" · ")));
  if (ev.sha256) {
    const sha = relEl("p", "rel-event-meta rel-sha", `SHA-256 ${ev.sha256.slice(0, 16)}…`);
    sha.title = ev.sha256;
    body.append(sha);
  }

  li.append(dot, body);
  return li;
}

function relHistory(r) {
  const events = r.history || [];
  const body = relEl("div", "rel-files-body");
  if (events.length) {
    const ul = relEl("ul", "rel-timeline");
    events.forEach((ev) => ul.append(relEvent(ev)));
    body.append(ul);
  } else {
    body.append(relEl("p", "rel-empty-group", "Sin movimientos"));
  }
  return relAccordion(r, "history", "Historial", events.length ? `${events.length} evento(s)` : "Vacío", body);
}

function relButton(r, icon, label, onClick, cls) {
  const btn = relEl("button", "btn" + (cls ? " " + cls : ""));
  btn.type = "button";
  btn.disabled = relBusy;
  const i = relEl("i", "bi " + icon);
  i.setAttribute("aria-hidden", "true");
  btn.append(i, relEl("span", "", label));
  btn.addEventListener("click", onClick);
  return btn;
}

function relActions(r) {
  const box = relEl("div", "rel-actions");
  const working = relBusy && relWorking === r.name;
  if (r.status !== "finalizado") {
    box.append(relButton(r, "bi-box-arrow-up",
      working ? "Liberando…" : (r.status === "liberado" ? "Volver a liberar" : "Liberar"),
      () => relLiberar(r), r.status === "en_progreso" ? "btn-primary" : ""));
  }
  if (r.status === "liberado") {
    box.append(relButton(r, "bi-check2-circle", "Marcar finalizado", () => relSetStatus(r, "finalizado")));
  }
  if (r.status !== "en_progreso") {  // liberado o finalizado: el correo se manda al liberar
    box.append(relButton(r, "bi-envelope", "Copiar correo", () => relCopyMail(r)));
    box.append(relButton(r, "bi-arrow-counterclockwise", "Reabrir", () => relSetStatus(r, "en_progreso")));
  }
  return box;
}

function relCard(r) {
  const st = REL_STATE[r.status] || REL_STATE.en_progreso;
  const li = relEl("li", "rel-card" + st.card);

  const head = relEl("div", "rel-head");
  head.append(relEl("strong", "rel-name", r.name));
  head.append(relEl("span", "pill " + st.pill, st.label));
  li.append(head);

  li.append(relEl("p", "rel-desc", r.description || "Sin descripción"));
  const dates = [`Creado ${relFmtDate(r.createdAt)}`];
  if (r.status !== "en_progreso" && r.releasedAt) dates.push(`Liberado ${relFmtDate(r.releasedAt)}`);
  if (r.status === "finalizado") dates.push(`Finalizado ${relFmtDate(r.finishedAt)}`);
  li.append(relEl("p", "rel-meta", dates.join(" · ")));
  if (r.warning) li.append(relEl("p", "rel-warning", r.warning));

  li.append(relFiles(r));
  li.append(relHistory(r));
  if (!r.warning) li.append(relActions(r));
  return li;
}

function renderReleases() {
  const q = $("relSearch").value.trim().toLowerCase();
  const counts = { all: relData.length, en_progreso: 0, liberado: 0, finalizado: 0 };
  relData.forEach((r) => { counts[r.status] = (counts[r.status] || 0) + 1; });
  document.querySelectorAll("#relFilter .seg-item").forEach((b) => {
    const on = b.dataset.filter === relFilter;
    b.classList.toggle("active", on);
    b.setAttribute("aria-pressed", on ? "true" : "false");
    b.querySelector(".seg-n").textContent = counts[b.dataset.filter] || 0;
  });

  const ul = $("relList");
  ul.replaceChildren();
  const items = relData.filter((r) =>
    (relFilter === "all" || r.status === relFilter) &&
    (!q || (r.name + " " + r.description).toLowerCase().includes(q)));
  if (!items.length) {
    ul.append(relEl("li", "rel-empty", relData.length ? "Ningún release coincide." : "No hay releases."));
    return;
  }
  items.forEach((r) => ul.append(relCard(r)));
}

async function relFetch() {
  const resp = await fetch("/api/releases");
  const data = await resp.json();
  if (!resp.ok) throw new Error(data.error || "Error " + resp.status);
  relData = data.releases;
  relShow("relDir", data.dir);
}

async function relLoad() {
  relError("");
  relNote("");
  try {
    await relFetch();
  } catch (e) {
    relData = [];
    relError(e.message);
  }
  renderReleases();
}

// Ejecuta una acción sobre un release con los botones bloqueados; muestra el error o la nota.
async function relRun(r, call) {
  relBusy = true;
  relWorking = r.name;
  renderReleases();
  relError("");
  relNote("");
  try {
    relNote(await call());
  } catch (e) {
    relError(e.message);
  } finally {
    relBusy = false;
    relWorking = "";
    renderReleases();
  }
}

async function relPost(r, action, body) {
  const resp = await post(`/api/releases/${encodeURIComponent(r.name)}/${action}`, body);
  const data = await resp.json();
  if (!resp.ok) throw new Error(data.error || "Error " + resp.status);
  return data;
}

// Copia texto al portapapeles: API moderna (127.0.0.1 es contexto seguro) y respaldo con textarea.
async function copyText(text) {
  if (navigator.clipboard && window.isSecureContext) {
    await navigator.clipboard.writeText(text);
    return;
  }
  const ta = document.createElement("textarea");
  ta.value = text;
  ta.setAttribute("readonly", "");
  ta.style.cssText = "position:fixed;top:0;left:0;opacity:0";
  document.body.append(ta);
  ta.select();
  const ok = document.execCommand("copy");
  ta.remove();
  if (!ok) throw new Error("No se pudo copiar al portapapeles.");
}

// Correo de liberación: el servidor lo arma con flightDeck/body.json (se relee en cada clic).
function relCopyMail(r) {
  return relRun(r, async () => {
    const resp = await fetch(`/api/releases/${encodeURIComponent(r.name)}/mail`);
    const data = await resp.json();
    if (!resp.ok) throw new Error(data.error || "Error " + resp.status);
    await copyText(data.body);
    return `Correo de ${r.name} copiado. Asunto sugerido: ${data.subject}`;
  });
}

function relSetStatus(r, status) {
  if (status === "finalizado" && !confirm(`¿Marcar el release ${r.name} como finalizado?`)) return;
  return relRun(r, async () => {
    const data = await relPost(r, "status", { status });
    r.status = data.status;
    r.releasedAt = data.releasedAt;
    r.finishedAt = data.finishedAt;
    return `Release ${r.name}: ${status === "finalizado" ? "finalizado" : "reabierto"}.`;
  });
}

function relLiberarAvisos(r) {
  const avisos = [];
  if (!r.jars.length) avisos.push("No tiene JARs en JARs/OSB ni en JARs/SOA.");
  const bad = r.jars.filter((j) => j.errores > 0);
  if (bad.length) avisos.push("JARs con errores de validación: " + bad.map((j) => `${j.nombre} (${j.errores})`).join(", ") + ".");
  const current = r.packages.find((p) => !p.backup);
  if (current) avisos.push(`Ya existe ${current.nombre}; se conservará como backup.`);
  return avisos;
}

function relLiberar(r) {
  const avisos = relLiberarAvisos(r);
  const msg = `¿Liberar el release ${r.name}?\nSe generará Pase_Produccion_${r.name}.zip con las carpetas del release (sin control).` +
    (avisos.length ? "\n\nAvisos:\n- " + avisos.join("\n- ") : "");
  if (!confirm(msg)) return;
  return relRun(r, async () => {
    const data = await relPost(r, "liberar");
    try { await relFetch(); } catch (e) { r.status = data.status; r.releasedAt = data.releasedAt; }
    return `Release ${r.name} liberado: ${data.zip}` + (data.backup ? ` (backup del anterior: ${data.backup})` : "") + ".";
  });
}

$("relRefresh").addEventListener("click", relLoad);
$("relSearch").addEventListener("input", renderReleases);
$("relFilter").addEventListener("click", (ev) => {
  const b = ev.target.closest(".seg-item");
  if (!b) return;
  relFilter = b.dataset.filter;
  renderReleases();
});

// --- Vista Git ---------------------------------------------------------------
let gitLoaded = false;
let gitBusy = false;
let gitFiles = [];
const gitSel = new Set();
let gitBranchName = "";

const GIT_CODE = { M: "Modificado", A: "Agregado", D: "Borrado", R: "Renombrado", C: "Copiado", T: "Tipo", U: "Conflicto" };
const gitPath = () => $("gitPath").value.trim();
const isUntracked = (f) => f.x === "?" && f.y === "?";
const isStaged = (f) => !isUntracked(f) && f.x !== " " && f.x !== "!";
const selectedFiles = () => gitFiles.filter((f) => gitSel.has(f.path));

function gitError(text) {
  const el = $("gitError");
  el.textContent = text || "";
  el.hidden = !text;
}

function renderGit(data) {
  gitFiles = data.files;
  [...gitSel].forEach((p) => { if (!gitFiles.some((f) => f.path === p)) gitSel.delete(p); });
  $("gitPath").value = data.path;
  gitBranchName = data.branch;

  const b = $("gitBranch");
  const parts = [data.branch || "(sin rama)"];
  if (data.upstream) parts.push("→ " + data.upstream);
  if (data.ahead) parts.push(`↑${data.ahead} por enviar`);
  if (data.behind) parts.push(`↓${data.behind} por recibir`);
  b.textContent = parts.join("  ");
  b.hidden = false;

  $("gitCount").textContent = gitFiles.length ? `(${gitFiles.length})` : "";
  const ul = $("gitFiles");
  ul.innerHTML = "";
  if (!gitFiles.length) {
    const li = document.createElement("li");
    li.className = "git-empty";
    li.textContent = "Sin cambios.";
    ul.appendChild(li);
  }
  gitFiles.forEach((f) => {
    const li = document.createElement("li");
    const label = document.createElement("label");
    const cb = document.createElement("input");
    cb.type = "checkbox";
    cb.checked = gitSel.has(f.path);
    cb.addEventListener("change", () => {
      if (cb.checked) gitSel.add(f.path); else gitSel.delete(f.path);
      gitUpdateButtons();
    });
    const name = document.createElement("span");
    name.className = "git-name";
    name.textContent = f.orig ? `${f.orig} → ${f.path}` : f.path;
    label.append(cb, name);
    li.appendChild(label);
    const tags = [];
    if (isUntracked(f)) tags.push(["new", "Nuevo"]);
    else {
      if (isStaged(f)) tags.push(["staged", "Stage: " + (GIT_CODE[f.x] || f.x)]);
      if (f.y !== " ") tags.push(["work", GIT_CODE[f.y] || f.y]);
    }
    tags.forEach(([cls, text]) => {
      const t = document.createElement("span");
      t.className = "pill pill-" + cls;
      t.textContent = text;
      li.appendChild(t);
    });
    ul.appendChild(li);
  });
  gitUpdateButtons();
}

function gitUpdateButtons() {
  const sel = selectedFiles();
  const hasStaged = gitFiles.some(isStaged);
  $("gitAdd").disabled = gitBusy || !sel.length;
  $("gitUnstage").disabled = gitBusy || !sel.some(isStaged);
  $("gitDiscard").disabled = gitBusy || !sel.some((f) => !isUntracked(f) && f.y !== " ");
  $("gitCommit").disabled = gitBusy || !hasStaged || !$("gitMessage").value.trim();
  $("gitPush").disabled = gitBusy;
  $("gitRefresh").disabled = gitBusy;
  const all = $("gitAll");
  all.checked = gitFiles.length > 0 && sel.length === gitFiles.length;
  all.disabled = !gitFiles.length;
}

async function gitRefresh() {
  gitError("");
  try {
    const resp = await fetch("/api/git/status?path=" + encodeURIComponent(gitPath()));
    const data = await resp.json();
    if (!resp.ok) throw new Error(data.error || "Error " + resp.status);
    gitLoaded = true;
    renderGit(data);
    setStatus("Git: " + data.files.length + " archivo(s) con cambios", "ok");
  } catch (e) {
    gitError(e.message);
    setStatus(e.message, "fail");
  }
}

async function gitOp(op, body, shown) {
  gitBusy = true;
  gitUpdateButtons();
  gitError("");
  appendLog("-----");
  appendLog("$ git " + shown);
  try {
    const resp = await post("/api/git/" + op, { path: gitPath(), ...body });
    const data = await resp.json();
    if (!resp.ok) throw new Error(data.error || "Error " + resp.status);
    if (data.output) data.output.split("\n").forEach(appendLog);
    setStatus("git " + op + ": listo", "ok");
    return true;
  } catch (e) {
    appendLog("ERROR: " + e.message);
    gitError(e.message);
    setStatus("git " + op + " falló", "fail");
    return false;
  } finally {
    gitBusy = false;
    await gitRefresh();
  }
}

$("gitRefresh").addEventListener("click", gitRefresh);
$("gitPath").addEventListener("keydown", (ev) => { if (ev.key === "Enter") gitRefresh(); });
$("gitMessage").addEventListener("input", gitUpdateButtons);
$("gitAll").addEventListener("change", () => {
  gitSel.clear();
  if ($("gitAll").checked) gitFiles.forEach((f) => gitSel.add(f.path));
  document.querySelectorAll("#gitFiles input[type=checkbox]").forEach((cb) => { cb.checked = $("gitAll").checked; });
  gitUpdateButtons();
});

$("gitAdd").addEventListener("click", () => {
  const files = selectedFiles().map((f) => f.path);
  gitOp("add", { files }, `add (${files.length} archivo/s)`);
});

$("gitUnstage").addEventListener("click", () => {
  // En un renombrado también hay que sacar del stage la ruta original (el borrado).
  const files = selectedFiles().filter(isStaged).flatMap((f) => (f.orig ? [f.path, f.orig] : [f.path]));
  gitOp("restore", { files, staged: true }, `restore --staged (${files.length} ruta/s)`);
});

$("gitDiscard").addEventListener("click", async () => {
  const targets = selectedFiles().filter((f) => !isUntracked(f) && f.y !== " ");
  const msg = `Se descartarán los cambios sin stage de ${targets.length} archivo(s). Esto NO se puede deshacer.\n\n` +
    targets.slice(0, 10).map((f) => "• " + f.path).join("\n") + (targets.length > 10 ? "\n…" : "");
  if (!confirm(msg)) return;
  const files = targets.map((f) => f.path);
  await gitOp("restore", { files, staged: false }, `restore (${files.length} archivo/s)`);
});

$("gitCommit").addEventListener("click", async () => {
  if (await gitOp("commit", { message: $("gitMessage").value }, "commit")) $("gitMessage").value = "";
  gitUpdateButtons();
});

$("gitPush").addEventListener("click", () => gitOp("push", {}, "push origin dev"));


// --- Vista Utilidades --------------------------------------------------------
// El servidor declara las herramientas y devuelve fragmentos HTML ya escapados;
// aquí solo se insertan, se maneja la pestaña activa y el sondeo de tareas.
let utilLoaded = false;

async function utilLoad() {
  if (utilLoaded) return;
  const root = $("util-root");
  try {
    const resp = await fetch("/api/util/tools");
    if (!resp.ok) throw new Error("HTTP " + resp.status);
    root.innerHTML = await resp.text();
    utilLoaded = true;
    // Las pestañas del fragmento (ocultas por CSS) alimentan los subitems del menú.
    const subnav = $("subnav");
    root.querySelectorAll(".util-tab").forEach((tab) => {
      const it = document.createElement("button");
      it.type = "button";
      it.className = "subnav-item";
      it.dataset.group = "util";
      it.dataset.view = "util";
      it.dataset.tool = tab.dataset.tool;
      const icon = tab.querySelector("i");
      if (icon) {
        const i = document.createElement("i");
        i.className = icon.className;
        i.setAttribute("aria-hidden", "true");
        it.append(i, " ");
      }
      it.append(tab.textContent.trim());
      subnav.appendChild(it);
    });
    const first = root.querySelector(".util-tab");
    if (first) utilTab(first.dataset.tool);
  } catch (err) {
    root.textContent = "No se pudieron cargar las utilidades.";
  }
}

function utilTab(slug) {
  utilCurrent = slug;
  document.querySelectorAll("#util-root .util-tab").forEach((t) => {
    const on = t.dataset.tool === slug;
    t.classList.toggle("active", on);
    t.setAttribute("aria-selected", on ? "true" : "false");
  });
  document.querySelectorAll("#util-root .util-panel").forEach((p) => { p.hidden = p.dataset.tool !== slug; });
  subnavSync();
}

// Sondea /api/util/jobs/<id> mientras el fragmento traiga data-poll; `seq` descarta sondeos viejos.
function utilPoll(out, seq) {
  const el = out.querySelector("[data-poll]");
  if (!el) return;
  setTimeout(async () => {
    if (out.dataset.seq !== seq) return;
    try {
      const resp = await fetch(el.dataset.poll);
      if (out.dataset.seq !== seq) return;
      out.innerHTML = await resp.text();
    } catch (err) {
      out.textContent = "Se perdió la conexión con FlightDeck.";
      return;
    }
    utilPoll(out, seq);
  }, Number(el.dataset.ms) || 1000);
}

function utilFormData(form) {
  const body = {};
  for (const c of form.elements) {
    if (!c.name || c.type === "submit") continue;
    body[c.name] = c.type === "checkbox" ? c.checked : c.value;
  }
  return body;
}

$("util-root").addEventListener("click", (ev) => {
  const tab = ev.target.closest(".util-tab");
  if (tab) { utilTab(tab.dataset.tool); return; }
  const now = ev.target.closest(".util-ahora");
  if (!now) return;
  const input = now.parentElement.querySelector("input");
  if (now.dataset.ahora === "timestamp") {
    const unit = now.closest("form").elements.unidad;
    input.value = unit && unit.value === "ms" ? String(Date.now()) : String(Math.floor(Date.now() / 1000));
  } else {
    // Hora de Costa Rica (UTC-6 fijo, sin horario de verano), formato ISO sin zona.
    input.value = new Date(Date.now() - 6 * 3600 * 1000).toISOString().slice(0, 19).replace("T", " ");
  }
  input.focus();
});

$("util-root").addEventListener("submit", async (ev) => {
  ev.preventDefault();
  const form = ev.target;
  const accion = ev.submitter && ev.submitter.value;
  if (!accion) return;
  const out = form.parentElement.querySelector(".util-resultado");
  const seq = String(Date.now());
  out.dataset.seq = seq;
  const buttons = form.querySelectorAll("button[type=submit]");
  buttons.forEach((b) => { b.disabled = true; });
  try {
    const resp = await post(`/api/util/${encodeURIComponent(form.dataset.slug)}/${encodeURIComponent(accion)}`, utilFormData(form));
    out.innerHTML = resp.ok ? await resp.text() : "";
    if (!resp.ok) out.textContent = "Error " + resp.status + " del servidor.";
  } catch (err) {
    out.textContent = "No se pudo contactar a FlightDeck.";
  } finally {
    buttons.forEach((b) => { b.disabled = false; });
  }
  utilPoll(out, seq);
});
