const $ = (selector, root = document) => root.querySelector(selector);
const $$ = (selector, root = document) => [...root.querySelectorAll(selector)];
let csrfToken = "";
let publicCenters = [];
let facilityMap;
let adminMap;
let categoryChart;
let impactChart;
let latestPublicAssessment;

async function getCsrf() {
  const response = await fetch("/api/auth/csrf", { credentials: "same-origin" });
  const body = await response.json();
  csrfToken = body.token;
  return csrfToken;
}

async function api(url, options = {}) {
  const headers = new Headers(options.headers || {});
  if (options.method && !["GET", "HEAD"].includes(options.method.toUpperCase())) {
    headers.set("X-XSRF-TOKEN", csrfToken || await getCsrf());
  }
  const response = await fetch(url, { credentials: "same-origin", ...options, headers });
  const contentType = response.headers.get("content-type") || "";
  const body = contentType.includes("application/json") ? await response.json() : null;
  if (!response.ok) throw new Error(body?.error || body?.message || `Request failed (${response.status})`);
  return body;
}

function showMessage(element, message, success = false) {
  if (!element) return;
  element.textContent = message;
  element.classList.toggle("success-message", success);
}

function setSection(name) {
  const section = document.getElementById(name);
  if (!section) return;
  $$(".content-section").forEach(item => item.classList.toggle("active", item === section));
  $$("[data-section]").forEach(button => button.classList.toggle("active", button.dataset.section === name));
  document.body.classList.remove("drawer-open");
  $(".menu-button")?.setAttribute("aria-expanded", "false");
  if (name === "facilities" && facilityMap) setTimeout(() => facilityMap.invalidateSize(), 100);
  if (name === "facilities" && adminMap) setTimeout(() => adminMap.invalidateSize(), 100);
  history.replaceState(null, "", `#${name}`);
}

function initDrawer() {
  $(".menu-button")?.addEventListener("click", () => {
    document.body.classList.add("drawer-open");
    $(".menu-button").setAttribute("aria-expanded", "true");
  });
  $(".drawer-close")?.addEventListener("click", () => document.body.classList.remove("drawer-open"));
  $(".drawer-scrim")?.addEventListener("click", () => document.body.classList.remove("drawer-open"));
  $$("[data-section]").forEach(button => button.addEventListener("click", () => setSection(button.dataset.section)));
  $$("[data-jump]").forEach(link => link.addEventListener("click", event => {
    event.preventDefault();
    setSection(link.dataset.jump);
    window.scrollTo({ top: 0, behavior: "smooth" });
  }));
  $$(".theme-toggle").forEach(button => {
    const setThemeLabel = () => {
      const label = button.querySelector("span");
      if (label) label.textContent = document.body.classList.contains("dark") ? "Light mode" : "Dark mode";
    };
    button.addEventListener("click", () => {
      document.body.classList.toggle("dark");
      localStorage.setItem("voltcycle-theme", document.body.classList.contains("dark") ? "dark" : "light");
      setThemeLabel();
    });
    setThemeLabel();
  });
  if (localStorage.getItem("voltcycle-theme") === "dark") document.body.classList.add("dark");
  $$("[data-signout]").forEach(button => button.addEventListener("click", async () => {
    try {
      await api("/api/auth/logout", { method: "POST" });
      location.href = "/";
    } catch (error) {
      showMessage($(".drawer-user"), error.message);
    }
  }));
}

async function initIdentity() {
  try {
    const me = await api("/api/auth/me");
    const auth = $("[data-auth-link]");
    const signout = $("[data-signout]");
    const user = $(".drawer-user");
    const dashboardLink = $("[data-dashboard-link]");
    if (me.authenticated) {
      if (auth) auth.classList.add("hidden");
      if (signout) signout.classList.remove("hidden");
      if (user) user.textContent = `${me.name} · ${me.role.replace("ROLE_", "")}`;
      if (dashboardLink && ["ROLE_ADMIN", "ROLE_COLLECTOR"].includes(me.role)) {
        dashboardLink.href = me.role === "ROLE_ADMIN" ? "/admin.html" : "/collector.html";
        dashboardLink.classList.remove("hidden");
      }
      if (me.role === "ROLE_ADMIN" && document.body.dataset.page === "collector") {
        location.replace("/admin.html");
      } else if (me.role === "ROLE_COLLECTOR" && document.body.dataset.page === "admin") {
        location.replace("/collector.html");
      }
    } else if (document.body.dataset.page === "admin" || document.body.dataset.page === "collector") {
      location.replace("/login.html");
    }
    return me;
  } catch (error) {
    console.error("Could not check the current session:", error);
    return { authenticated: false };
  }
}

function initLogin() {
  const form = $("#login-form");
  if (!form) return;
  form.addEventListener("submit", async event => {
    event.preventDefault();
    const data = Object.fromEntries(new FormData(form));
    const message = $(".form-message", form);
    try {
      await getCsrf();
      const me = await api("/api/auth/login", {
        method: "POST",
        headers: { "Content-Type": "application/json" },
        body: JSON.stringify(data)
      });
      location.href = me.role === "ROLE_ADMIN" ? "/admin.html" : "/collector.html";
    } catch (error) {
      showMessage(message, error.message);
    }
  });
}

function initPublic() {
  const submissionForm = $("#submission-form");
  if (!submissionForm) return;
  let scannedUnitWeight = 0;
  document.addEventListener("voltcycle:assessment", event => {
    const assessment = event.detail;
    latestPublicAssessment = assessment;
    const type = $('[name="batteryType"]', submissionForm);
    const condition = $('[name="condition"]', submissionForm);
    const weight = $("#estimated-weight");
    const centerFilter = $("#center-filter");
    const centerSelect = $("#submission-center");
    if (type) type.value = assessment.batteryType;
    if (condition) condition.value = assessment.condition;
    scannedUnitWeight = Number(assessment.estimatedWeightKg) || 0;
    if (weight) weight.value = (scannedUnitWeight * (Number($('[name="quantity"]', submissionForm)?.value) || 1)).toFixed(2);
    if (centerFilter) {
      centerFilter.value = assessment.batteryType === "UNKNOWN" ? "" : assessment.batteryType;
      centerFilter.dispatchEvent(new Event("change"));
    }
    if (centerSelect) {
      const recommended = publicCenters.find(center =>
        center.acceptedTypes.split(",").includes(assessment.batteryType));
      centerSelect.value = recommended ? String(recommended.id) : "";
    }
  });
  $('[name="quantity"]', submissionForm)?.addEventListener("input", event => {
    const weight = $("#estimated-weight");
    if (weight && scannedUnitWeight) {
      weight.value = (scannedUnitWeight * (Number(event.target.value) || 1)).toFixed(2);
    }
  });
  const disposalSelect = $('[name="disposalMethod"]', submissionForm);
  const addressField = $('[name="pickupAddress"]', submissionForm);
  disposalSelect?.addEventListener("change", () => {
    addressField.required = disposalSelect.value === "PICKUP_SCHEDULED";
  });
  if (disposalSelect && addressField) addressField.required = disposalSelect.value === "PICKUP_SCHEDULED";
  $("#submission-form")?.addEventListener("submit", async event => {
    event.preventDefault();
    const form = event.currentTarget;
    const quantity = $('[name="quantity"]', form);
    if (quantity && !quantity.value.trim()) quantity.value = "1";
    const message = $(".form-message", form);
    showMessage(message, "Submitting your collection request…");
    try {
      const created = await api("/api/public/submissions", { method: "POST", body: new FormData(form) });
      document.dispatchEvent(new Event("voltcycle:submission-created"));
      showMessage(message, `Request received. Your tracking code is ${created.trackingCode}.`, true);
      form.reset();
      $("#tracking-code").value = created.trackingCode;
      setSection("track");
      window.VoltCycle.showTrackingResult?.(created);
    } catch (error) {
      showMessage(message, error.message);
    }
  });
  $("#center-filter")?.addEventListener("change", renderPublicCenters);
  loadPublicCenters();
  const fromUrl = new URLSearchParams(location.search).get("centerId");
  if (fromUrl) setTimeout(() => {
    const select = $("#submission-center");
    if (select) select.value = fromUrl;
    setSection("schedule");
  }, 400);
}

async function loadPublicCenters() {
  try {
    publicCenters = await api("/api/public/centers");
    renderPublicCenters();
    if (latestPublicAssessment) {
      const centerSelect = $("#submission-center");
      const recommended = publicCenters.find(center =>
        center.acceptedTypes.split(",").includes(latestPublicAssessment.batteryType));
      if (centerSelect && recommended) centerSelect.value = String(recommended.id);
    }
  } catch (error) {
    const list = $("#center-list");
    if (list) list.innerHTML = `<p class="empty-state">${escapeHtml(error.message)}</p>`;
  }
}

function renderPublicCenters() {
  const filter = $("#center-filter")?.value;
  const centers = publicCenters.filter(center => !filter || center.acceptedTypes.split(",").includes(filter));
  const list = $("#center-list");
  if (!list) return;
  list.innerHTML = centers.map(center => `<article class="center-card" data-center="${center.id}"><h3>${escapeHtml(center.centerName)}</h3><p>${escapeHtml(center.address)}, ${escapeHtml(center.city)}</p><small>${escapeHtml(center.acceptedTypes.replaceAll(",", " · "))} · AUTHORIZED</small></article>`).join("") || '<p class="empty-state">No matching facilities found.</p>';
  list.querySelectorAll(".center-card").forEach(card => card.addEventListener("click", () => {
    list.querySelectorAll(".center-card").forEach(item => item.classList.toggle("selected", item === card));
    const center = centers.find(item => item.id === Number(card.dataset.center));
    if (center && facilityMap) facilityMap.setView([center.latitude, center.longitude], 14);
    const select = $("#submission-center");
    if (select && center) select.value = center.id;
  }));
  const select = $("#submission-center");
  if (select) {
    const value = select.value;
    select.innerHTML = '<option value="">Recommend a nearby center</option>' + publicCenters.map(c => `<option value="${c.id}">${escapeHtml(c.centerName)} · ${escapeHtml(c.city)}</option>`).join("");
    select.value = value;
  }
  renderFacilityMap(centers);
}

function renderFacilityMap(centers) {
  const mapElement = $("#facility-map");
  if (!mapElement || !window.L) return;
  if (!facilityMap) {
    facilityMap = L.map(mapElement).setView([19.16, 72.99], 10);
    L.tileLayer("https://{s}.tile.openstreetmap.org/{z}/{x}/{y}.png", {
      maxZoom: 19, attribution: "&copy; OpenStreetMap contributors"
    }).addTo(facilityMap);
  }
  if (facilityMap._centerMarkers) facilityMap._centerMarkers.forEach(marker => marker.remove());
  facilityMap._centerMarkers = centers.map(center => L.marker([center.latitude, center.longitude]).addTo(facilityMap)
    .bindPopup(`<strong>${escapeHtml(center.centerName)}</strong><br>${escapeHtml(center.city)}<br>${escapeHtml(center.authorizedLicenseCode)}`));
  if (centers.length === 1) facilityMap.setView([centers[0].latitude, centers[0].longitude], 13);
}

function prettyType(type) {
  return ({ LI_ION: "Lithium-ion", LEAD_ACID: "Lead-acid", NIMH: "Nickel-metal hydride", ALKALINE: "Alkaline", BUTTON_CELL: "Button cell", UNKNOWN: "Unidentified battery" })[type] || type;
}

function escapeHtml(value) {
  return String(value ?? "").replace(/[&<>"']/g, char => ({ "&": "&amp;", "<": "&lt;", ">": "&gt;", '"': "&quot;", "'": "&#39;" })[char]);
}

window.VoltCycle = { api, escapeHtml, prettyType, refreshAdminDashboard: loadAdmin, updateAdminQueue: null };

function initAdmin() {
  if (document.body.dataset.page !== "admin") return;
  $("#collector-form")?.addEventListener("submit", async event => {
    event.preventDefault();
    const form = event.currentTarget;
    try {
      await api("/api/admin/collectors", {
        method: "POST", headers: { "Content-Type": "application/json" },
        body: JSON.stringify(Object.fromEntries(new FormData(form)))
      });
      showMessage($(".form-message", form), "Collection agent created.", true);
      form.reset();
      await loadAdmin();
    } catch (error) { showMessage($(".form-message", form), error.message); }
  });
  $("#collector-list")?.addEventListener("click", async event => {
    const button = event.target.closest("[data-remove-collector]");
    if (!button || !confirm("Remove this collector? Their assigned submissions will return to the queue.")) return;
    try {
      await api(`/api/admin/collectors/${button.dataset.removeCollector}`, { method: "DELETE" });
      await loadAdmin();
    } catch (error) { alert(error.message); }
  });
  $("#generate-qr")?.addEventListener("click", () => {
    const center = publicCenters.find(item => item.id === Number($("#qr-center").value));
    if (!center || !window.QRCode) return;
    $("#qr-code").innerHTML = "";
    $("#qr-center-name").textContent = center.centerName;
    new QRCode($("#qr-code"), { text: `${location.origin}/index.html?centerId=${center.id}#schedule`, width: 140, height: 140, colorDark: "#173a28", colorLight: "#ffffff" });
  });
  loadAdmin().catch(error => {
    console.error("Could not load admin dashboard:", error);
    if (error.message.includes("401") || error.message.includes("403")) location.replace("/login.html");
    else alert(`Could not load admin dashboard: ${error.message}`);
  });
}

async function loadAdmin() {
  const data = await api("/api/admin/dashboard");
  publicCenters = data.centers;
  $("#kpi-pickups").textContent = data.activePickups;
  $("#kpi-hazards").textContent = data.criticalHazards;
  $("#kpi-recycled").textContent = Number(data.totalKgRecycled).toFixed(2);
  $("#kpi-centers").textContent = data.centers.length;
  $("#impact-total").textContent = `${Number(data.totalKgRecycled).toFixed(2)} kg`;
  window.VoltCycle.updateAdminQueue?.(data);
  renderAdminMap(data.centers, data.submissions);
  renderCharts(data.categoryDistribution, data.materialsRecoveredKg, data.submissions);
  renderCenterCards(data.centers);
  renderCollectors(data.collectors);
  const select = $("#qr-center");
  if (select) select.innerHTML = data.centers.map(c => `<option value="${c.id}">${escapeHtml(c.centerName)}</option>`).join("");
  $("#admin-time").textContent = new Date().toLocaleString();
}

function renderAdminMap(centers, submissions) {
  if (!$("#admin-map") || !window.L) return;
  if (!adminMap) {
    adminMap = L.map("admin-map").setView([19.16, 72.99], 10);
    L.tileLayer("https://{s}.tile.openstreetmap.org/{z}/{x}/{y}.png", { maxZoom: 19, attribution: "&copy; OpenStreetMap contributors" }).addTo(adminMap);
  }
  if (adminMap._markers) adminMap._markers.forEach(marker => marker.remove());
  adminMap._markers = centers.map(center => L.marker([center.latitude, center.longitude]).addTo(adminMap)
    .bindPopup(`<strong>${escapeHtml(center.centerName)}</strong><br>Authorized · ${escapeHtml(center.authorizedLicenseCode)}`));
  const incidents = submissions.filter(item => item.status !== "RECYCLED" && ["CRITICAL", "HIGH"].includes(item.hazardLevel));
  const incidentList = $("#incident-list");
  if (incidentList) incidentList.innerHTML = incidents.map(item => `<div class="incident-item"><strong><span class="hazard-badge ${item.hazardLevel.toLowerCase()}">${escapeHtml(item.hazardLevel)}</span> ${escapeHtml(item.trackingCode)}</strong><span>${escapeHtml(item.batteryType)} · ${escapeHtml(item.consumerName)} · ${escapeHtml(item.status.replaceAll("_", " "))}</span></div>`).join("") || '<div class="empty-state">No high-priority incidents. Nice work.</div>';
}

function renderCenterCards(centers) {
  const target = $("#admin-center-list");
  if (target) target.innerHTML = centers.map(c => `<div class="facility-mini"><strong>${escapeHtml(c.centerName)}</strong><span>${escapeHtml(c.city)} · ${escapeHtml(c.authorizedLicenseCode)}</span></div>`).join("");
}

function renderCharts(categories, materials, submissions) {
  if (window.Chart && $("#category-chart")) {
    categoryChart?.destroy();
    categoryChart = new Chart($("#category-chart"), {
      type: "doughnut",
      data: { labels: Object.keys(categories), datasets: [{ data: Object.values(categories), backgroundColor: ["#83b678", "#3c7052", "#bddc8b", "#e7bb67", "#7694ae", "#c5cec1"], borderWidth: 0 }] },
      options: { maintainAspectRatio: false, plugins: { legend: { position: "bottom", labels: { color: getComputedStyle(document.body).getPropertyValue("--muted"), usePointStyle: true, padding: 18 } } }, cutout: "67%" }
    });
  }
  if (window.Chart && $("#impact-chart")) {
    impactChart?.destroy();
    impactChart = new Chart($("#impact-chart"), {
      type: "bar",
      data: { labels: Object.keys(materials), datasets: [{ label: "Recovered kg", data: Object.values(materials), backgroundColor: "#83b678", borderRadius: 5 }] },
      options: { maintainAspectRatio: false, plugins: { legend: { display: false } }, scales: { x: { ticks: { color: "#758078" }, grid: { display: false } }, y: { beginAtZero: true, ticks: { color: "#758078" }, grid: { color: "#dfe6de" } } } }
    });
  }
  const counts = Object.fromEntries(["SUBMITTED", "ASSIGNED", "PICKED_UP", "PENDING_VERIFICATION", "RECYCLED"].map(status => [status, submissions.filter(item => item.status === status).length]));
  const max = Math.max(1, ...Object.values(counts));
  const breakdown = $("#status-breakdown");
  if (breakdown) breakdown.innerHTML = Object.entries(counts).map(([status, count]) => `<div class="status-row"><span>${status.replaceAll("_", " ")}</span><div class="status-track"><i style="width:${count / max * 100}%"></i></div><b>${count}</b></div>`).join("");
}

function renderCollectors(collectors) {
  const target = $("#collector-list");
  if (target) target.innerHTML = collectors.map(user => `<div class="collector-row"><span class="avatar">${escapeHtml(user.name.slice(0, 1).toUpperCase())}</span><div><strong>${escapeHtml(user.name)}</strong><small>${escapeHtml(user.email)}</small></div><button class="mini-button danger" data-remove-collector="${user.id}">Remove</button></div>`).join("") || '<p class="empty-state">No active agents yet.</p>';
}

async function boot() {
  initDrawer();
  initLogin();
  if (location.hash) {
    const name = location.hash.slice(1);
    if (document.getElementById(name)) setSection(name);
  }
  try { await getCsrf(); } catch (error) { console.error("Could not initialize request protection:", error); }
  const identity = await initIdentity();
  if (!identity.authenticated || !document.body.dataset.page) initPublic();
  initAdmin();
}

boot();
