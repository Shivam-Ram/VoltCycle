(() => {
  function updateGreeting() {
    const greeting = document.querySelector("#adminGreeting");
    if (!greeting) return;
    const hour = new Date().getHours();
    const salutation = hour >= 5 && hour < 12
      ? "Good morning"
      : hour >= 12 && hour < 17
        ? "Good afternoon"
        : hour >= 17 && hour < 21
          ? "Good evening"
          : "Good night";
    greeting.innerHTML = `${salutation}, <span class="accent">team.</span>`;
  }

  updateGreeting();
  setInterval(updateGreeting, 60000);

  const table = document.querySelector("#submission-table");
  const hubFilter = document.querySelector("#hub-filter");
  if (!table || !hubFilter) return;

  let dashboard;
  let reviewingSubmissionId;
  const previewModal = document.querySelector("#submission-preview-modal");
  const verificationModal = document.querySelector("#verification-review-modal");
  const refreshButton = document.querySelector("#queue-refresh-button");
  const refreshStatus = document.querySelector("#queue-refresh-status");
  let refreshStatusTimer;

  refreshButton?.addEventListener("click", async () => {
    refreshButton.disabled = true;
    refreshButton.classList.add("refreshing");
    refreshStatus.textContent = "";
    clearTimeout(refreshStatusTimer);
    try {
      await VoltCycle.refreshAdminDashboard();
      refreshStatus.textContent = "Queue refreshed";
      refreshStatusTimer = setTimeout(() => { refreshStatus.textContent = ""; }, 2500);
    } catch (error) {
      console.error("Could not refresh admin queue:", error);
      alert(`Could not refresh queue: ${error.message}`);
    } finally {
      refreshButton.disabled = false;
      refreshButton.classList.remove("refreshing");
    }
  });

  function renderQueue(data) {
    dashboard = data;
    const selectedHubId = hubFilter.value;
    hubFilter.innerHTML = '<option value="">All hubs</option>' +
      data.centers.map(center =>
        `<option value="${center.id}">${VoltCycle.escapeHtml(center.centerName)}</option>`
      ).join("") +
      '<option value="unassigned">Unassigned / no hub</option>';
    hubFilter.value = [...hubFilter.options].some(option => option.value === selectedHubId)
      ? selectedHubId
      : "";
    renderRows();
  }

  function renderRows() {
    if (!dashboard) return;
    const selectedHubId = hubFilter.value;
    const submissions = dashboard.submissions.filter(submission => {
      const targetCenterId = submission.targetCenterId;
      if (selectedHubId === "unassigned") {
        return targetCenterId == null || Number(targetCenterId) <= 0;
      }
      if (!selectedHubId) return true;
      return targetCenterId != null && String(targetCenterId) === selectedHubId;
    });

    table.innerHTML = submissions.map(submission => {
      const canAssign = ["SUBMITTED", "ASSIGNED"].includes(submission.status);
      const assign = canAssign
        ? `<select class="text-field" data-collector-id aria-label="Choose collector for ${VoltCycle.escapeHtml(submission.trackingCode)}"><option value="">Choose collector</option>${dashboard.collectors.map(collector =>
          `<option value="${collector.id}" ${collector.id === submission.assignedCollectorId ? "selected" : ""}>${VoltCycle.escapeHtml(collector.name)}</option>`
        ).join("")}</select><button class="mini-button" data-action="assign" data-id="${submission.id}">Assign</button>`
        : "";
      const verify = submission.status === "PENDING_VERIFICATION"
        ? `<button class="mini-button" data-action="verify" data-id="${submission.id}">Verify</button>`
        : "";
      const remove = submission.status === "RECYCLED"
        ? ""
        : `<button class="mini-button danger" data-action="delete" data-id="${submission.id}">Delete</button>`;
      const centerName = submission.targetCenterName || submission.targetCenter || "Unassigned";
      const preview = `<button type="button" class="preview-button" data-action="preview" data-id="${submission.id}" title="Preview details" aria-label="Preview details for ${VoltCycle.escapeHtml(submission.trackingCode)}">👁</button>`;

      return `<tr><td><span class="tracking-code">${VoltCycle.escapeHtml(submission.trackingCode)}</span><br><small>${VoltCycle.escapeHtml(submission.consumerName)}</small></td><td>${VoltCycle.escapeHtml(VoltCycle.prettyType(submission.batteryType))}<br><small>${VoltCycle.escapeHtml(submission.condition)}</small></td><td><span class="hazard-badge ${submission.hazardLevel.toLowerCase()}">${VoltCycle.escapeHtml(submission.hazardLevel)}</span></td><td>${VoltCycle.escapeHtml(submission.disposalMethod.replaceAll("_", " "))}<br><small>${VoltCycle.escapeHtml(submission.pickupAddress || "—")}</small></td><td>${VoltCycle.escapeHtml(centerName)}</td><td><div class="status-cell"><span class="status-badge ${submission.status.toLowerCase()}">${VoltCycle.escapeHtml(submission.status.replaceAll("_", " "))}</span>${preview}</div></td><td><div class="table-actions">${assign}${verify}${remove}</div></td></tr>`;
    }).join("") || `<tr><td colspan="7">${selectedHubId ? "No pickups match this hub." : "No submissions yet."}</td></tr>`;
  }

  function findSubmission(id) {
    return dashboard?.submissions.find(submission => String(submission.id) === String(id));
  }

  function populateMetadata(container, submission) {
    const fields = [
      ["Tracking code", submission.trackingCode],
      ["Consumer", submission.consumerName],
      ["Consumer phone", submission.consumerPhone || "—"],
      ["Battery type", VoltCycle.prettyType(submission.batteryType)],
      ["Condition", submission.condition],
      ["Hazard level", submission.hazardLevel],
      ["Estimated weight", `${submission.estimatedWeightKg} kg`],
      ["Quantity", submission.quantity],
      ["Hub / center", submission.targetCenterName || submission.targetCenter || "Unassigned"],
      ["Pickup address", submission.pickupAddress || "—"],
      ["Collector", submission.assignedCollector || "Unassigned"]
    ];
    container.replaceChildren(...fields.map(([label, value]) => {
      const group = document.createElement("div");
      const term = document.createElement("dt");
      const detail = document.createElement("dd");
      term.textContent = label;
      detail.textContent = value == null ? "—" : String(value);
      group.append(term, detail);
      return group;
    }));
  }

  function populatePhoto(container, url, label) {
    container.replaceChildren();
    if (!url) {
      container.textContent = "No photo available";
      return;
    }
    const image = document.createElement("img");
    image.src = url;
    image.alt = label;
    image.addEventListener("error", () => {
      container.textContent = "Photo could not be loaded";
    }, { once: true });
    container.append(image);
  }

  function openPreview(submission) {
    document.querySelector("#preview-title").textContent = submission.trackingCode;
    populatePhoto(document.querySelector("#preview-consumer-photo"), submission.photoUrl, "Consumer battery photo");
    populateMetadata(document.querySelector("#preview-metadata"), submission);
    previewModal.showModal();
  }

  function openVerification(submission) {
    reviewingSubmissionId = submission.id;
    document.querySelector("#verification-title").textContent = `Review ${submission.trackingCode}`;
    populatePhoto(document.querySelector("#verification-before-photo"), submission.photoUrl, "Consumer before photo");
    populatePhoto(document.querySelector("#verification-after-photo"), submission.proofPhotoUrl, "Collector proof photo");
    populateMetadata(document.querySelector("#verification-metadata"), submission);
    document.querySelector("#verification-note").value = "";
    verificationModal.showModal();
  }

  hubFilter.addEventListener("change", renderRows);
  table.addEventListener("click", async event => {
    const button = event.target.closest("[data-action]");
    if (!button) return;

    try {
      if (button.dataset.action === "assign") {
        const row = button.closest("tr");
        const collectorId = Number(row.querySelector("[data-collector-id]")?.value);
        if (!collectorId) {
          alert("Choose a collector before assigning this pickup.");
          return;
        }
        await VoltCycle.api(`/api/admin/submissions/${button.dataset.id}/assign`, {
          method: "POST",
          headers: { "Content-Type": "application/json" },
          body: JSON.stringify({ collectorId })
        });
      } else if (button.dataset.action === "preview") {
        const submission = findSubmission(button.dataset.id);
        if (submission) openPreview(submission);
        return;
      } else if (button.dataset.action === "verify") {
        const submission = findSubmission(button.dataset.id);
        if (submission) openVerification(submission);
        return;
      } else if (button.dataset.action === "delete" && confirm("Delete this submission?")) {
        await VoltCycle.api(`/api/admin/submissions/${button.dataset.id}`, { method: "DELETE" });
      } else {
        return;
      }
      await VoltCycle.refreshAdminDashboard();
    } catch (error) {
      alert(error.message);
    }
  });

  document.querySelectorAll("[data-close-preview]").forEach(button =>
    button.addEventListener("click", () => previewModal.close()));
  document.querySelectorAll("[data-close-verification]").forEach(button =>
    button.addEventListener("click", () => verificationModal.close()));
  verificationModal.addEventListener("click", async event => {
    const button = event.target.closest("[data-review-decision]");
    if (!button) return;
    const submission = findSubmission(reviewingSubmissionId);
    if (!submission) return;

    const decisionButtons = [...verificationModal.querySelectorAll("[data-review-decision]")];
    decisionButtons.forEach(item => { item.disabled = true; });
    try {
      await VoltCycle.api(`/api/admin/submissions/${submission.id}/verify`, {
        method: "POST",
        headers: { "Content-Type": "application/json" },
        body: JSON.stringify({
          approved: button.dataset.reviewDecision === "approve",
          note: document.querySelector("#verification-note").value
        })
      });
      verificationModal.close();
      await VoltCycle.refreshAdminDashboard();
    } catch (error) {
      alert(error.message);
    } finally {
      decisionButtons.forEach(item => { item.disabled = false; });
    }
  });

  VoltCycle.updateAdminQueue = renderQueue;
})();
