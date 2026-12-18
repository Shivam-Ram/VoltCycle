(() => {
  if (document.body.dataset.page !== "collector") return;

  const $ = (selector, root = document) => root.querySelector(selector);

  $("[data-refresh]")?.addEventListener("click", loadPickups);
  $("#pickup-list")?.addEventListener("click", async event => {
    const button = event.target.closest("[data-start]");
    if (!button) return;
    try {
      await VoltCycle.api(`/api/collector/pickups/${button.dataset.start}/start`, { method: "POST" });
      await loadPickups();
    } catch (error) {
      alert(error.message);
    }
  });
  $("#pickup-list")?.addEventListener("click", async event => {
    const button = event.target.closest("[data-complete]");
    if (!button) return;
    const input = $(`[data-proof="${button.dataset.complete}"]`);
    if (!input.files?.[0]) {
      alert("Take or select a proof photo before completing this pickup.");
      input.focus();
      return;
    }
    const data = new FormData();
    data.append("proofPhoto", input.files[0]);
    try {
      await VoltCycle.api(`/api/collector/pickups/${button.dataset.complete}/complete`, { method: "POST", body: data });
      await loadPickups();
    } catch (error) {
      alert(error.message);
    }
  });

  async function loadPickups() {
    try {
      const data = await VoltCycle.api("/api/collector/pickups");
      $("#active-count").textContent = data.activePickups.length;
      $("#verify-count").textContent = data.pendingVerification.length;
      $("#history-count").textContent = data.history.length;
      renderPickups(data.activePickups, $("#pickup-list"));
      renderPickups(data.pendingVerification, $("#verification-list"), "Awaiting admin verification");
      renderPickups(data.history, $("#history-list"), "Recycled");
    } catch (error) {
      if (error.message.includes("401") || error.message.includes("403")) location.replace("/login.html");
      else console.error("Could not load collector route:", error);
    }
  }

  function renderPickups(items, target, fixedStatus) {
    if (!target) return;
    target.innerHTML = items.map(item => {
      const actions = item.status === "ASSIGNED"
        ? `<button class="button button-dark" data-start="${item.id}">Start Pickup <span>↗</span></button>`
        : item.status === "REASSIGNED"
          ? `<button class="button button-dark" data-start="${item.id}">Restart Pickup <span>↗</span></button>`
          : item.status === "PICKED_UP"
            ? `<label class="field-label">Proof photo <input class="text-field file-field" type="file" accept="image/*" capture="environment" data-proof="${item.id}" required></label><button class="button button-dark" data-complete="${item.id}">Complete pickup <span>↗</span></button>`
            : "";
      const reviewNote = item.reviewNote
        ? `<aside class="reassignment-note"><strong>Reassigned — update needed</strong><p>${VoltCycle.escapeHtml(item.reviewNote)}</p></aside>`
        : "";
      return `<article class="pickup-card"><div><h3>${VoltCycle.escapeHtml(item.trackingCode)} · ${VoltCycle.escapeHtml(VoltCycle.prettyType(item.batteryType))}</h3><p>${VoltCycle.escapeHtml(item.consumerName)} · ${item.quantity} unit(s) · ${item.estimatedWeightKg} kg</p><p>${VoltCycle.escapeHtml(item.pickupAddress || item.targetCenter || "Drop-off collection")} ${item.preferredDate ? `· ${VoltCycle.escapeHtml(item.preferredDate)}` : ""}</p><div class="pickup-meta"><span class="hazard-badge ${item.hazardLevel.toLowerCase()}">${VoltCycle.escapeHtml(item.hazardLevel)} HAZARD</span><span class="status-badge ${item.status.toLowerCase()}">${VoltCycle.escapeHtml(fixedStatus || item.status.replaceAll("_", " "))}</span></div>${reviewNote}<p>${VoltCycle.escapeHtml(item.safeHandlingAdvice)}</p>${item.proofPhotoUrl ? `<img class="proof-thumb" src="${VoltCycle.escapeHtml(item.proofPhotoUrl)}" alt="Pickup proof">` : ""}</div><div class="pickup-actions">${actions}</div></article>`;
    }).join("") || '<div class="empty-state">Nothing here right now. Thanks for keeping the route moving.</div>';
  }

  loadPickups();
})();
