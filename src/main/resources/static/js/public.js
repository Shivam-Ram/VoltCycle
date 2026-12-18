(() => {
  let latestSubmittedBooking;
  const celebration = document.querySelector("#submission-celebration");
  const celebrationCode = document.querySelector("#celebration-tracking-code");

  document.addEventListener("voltcycle:submission-created", event => {
    latestSubmittedBooking = event.detail;
    if (celebration && latestSubmittedBooking?.trackingCode) {
      celebrationCode.textContent = latestSubmittedBooking.trackingCode;
      celebration.classList.remove("hidden", "celebration-visible");
      void celebration.offsetWidth;
      celebration.classList.add("celebration-visible");
    }

    if (typeof confetti === "function") {
      const animationEnd = Date.now() + 2500;
      const colors = ["#C6FF34", "#7F5AED", "#FFFFFF"];
      const shower = () => {
        const remaining = animationEnd - Date.now();
        if (remaining <= 0) return;
        confetti({
          particleCount: Math.ceil(14 * remaining / 2500),
          angle: 90,
          spread: 55,
          startVelocity: 12,
          gravity: 0.8,
          ticks: 110,
          origin: { x: Math.random(), y: 0 },
          colors,
          zIndex: 1000
        });
        requestAnimationFrame(shower);
      };
      shower();
    }
  });

  document.querySelector("#track-now-button")?.addEventListener("click", () => {
    if (!latestSubmittedBooking?.trackingCode) return;
    document.querySelector("#tracking-code").value = latestSubmittedBooking.trackingCode;
    document.querySelector('.section-switcher [data-section="track"]')?.click();
    requestAnimationFrame(() => document.querySelector("#track-form")?.requestSubmit());
  });

  const photoInput = document.querySelector("#scan-photo");
  if (!photoInput) return;

  const scanPreview = document.querySelector("#scan-preview");
  const previewImage = document.querySelector("#scan-preview-image");
  const scanProgress = document.querySelector("#scan-progress");
  const scanResult = document.querySelector("#scan-result");
  const submissionPhoto = document.querySelector('#submission-form [name="photo"]');
  let previewUrl;
  let scanSequence = 0;
  let latestAssessment;

  photoInput.addEventListener("change", async () => {
    const photo = photoInput.files?.[0];
    if (!photo) return;

    const sequence = ++scanSequence;
    if (previewUrl) URL.revokeObjectURL(previewUrl);
    previewUrl = URL.createObjectURL(photo);
    previewImage.src = previewUrl;
    scanPreview.classList.remove("hidden");
    scanProgress.classList.remove("hidden");
    scanProgress.classList.add("is-scanning");
    scanProgress.innerHTML = '<span class="scan-spinner" aria-hidden="true"></span><strong>Scanning battery...</strong>';
    scanResult.classList.add("hidden");

    if (submissionPhoto) {
      const transfer = new DataTransfer();
      transfer.items.add(photo);
      submissionPhoto.files = transfer.files;
    }

    try {
      const data = new FormData();
      data.append("photo", photo);
      data.append("deviceHint", document.querySelector("#device-hint").value);
      data.append("condition", document.querySelector("#battery-condition").value);
      const assessment = await window.VoltCycle.api("/api/public/categorize", {
        method: "POST",
        body: data
      });
      if (sequence !== scanSequence) return;
      latestAssessment = assessment;

      scanProgress.classList.remove("is-scanning");
      scanProgress.innerHTML = '<span class="scan-check" aria-hidden="true">✓</span><strong>Scan complete</strong>';
      scanResult.innerHTML = `
        <div class="scan-result-heading">
          <span class="tag">${window.VoltCycle.escapeHtml(assessment.hazardLevel)} HAZARD</span>
          <strong>${window.VoltCycle.escapeHtml(window.VoltCycle.prettyType(assessment.batteryType))}</strong>
          <span>${window.VoltCycle.escapeHtml(assessment.condition)}</span>
        </div>
        <p><strong>Safe handling</strong>${window.VoltCycle.escapeHtml(assessment.safeHandlingAdvice)}</p>
        <p><strong>Estimated material recovery</strong>${window.VoltCycle.escapeHtml(assessment.estimatedRecoverySummary)}</p>
        <button id="scan-next" class="button button-dark full-width" type="button">Next →</button>`;
      scanResult.classList.remove("hidden");
      document.dispatchEvent(new CustomEvent("voltcycle:assessment", { detail: assessment }));
    } catch (error) {
      if (sequence !== scanSequence) return;
      scanProgress.classList.remove("is-scanning");
      scanProgress.innerHTML = '<span class="scan-error" aria-hidden="true">!</span><strong>Scan unavailable</strong>';
      scanResult.textContent = error.message || "Could not scan this image. Please try another photo.";
      scanResult.classList.remove("hidden");
    }
  });

  scanResult.addEventListener("click", event => {
    if (!event.target.closest("#scan-next") || !latestAssessment) return;
    document.dispatchEvent(new CustomEvent("voltcycle:assessment", { detail: latestAssessment }));
    document.querySelector('.section-switcher [data-section="schedule"]')?.click();
    requestAnimationFrame(() => {
      document.querySelector("#schedule")?.scrollIntoView({ behavior: "smooth", block: "start" });
    });
  });
})();

(() => {
  const form = document.querySelector("#track-form");
  if (!form) return;

  const codeInput = document.querySelector("#tracking-code");
  const result = document.querySelector("#tracking-result");
  const message = document.querySelector("#track-message");
  const qrFile = document.querySelector("#tracking-qr-file");
  const toastContainer = document.querySelector("#toast-container");
  let walletRequestSequence = 0;

  function setMessage(text, success = false) {
    message.textContent = text;
    message.classList.toggle("success-message", success);
  }

  function showToast(text) {
    if (!toastContainer) return;
    const toast = document.createElement("div");
    toast.className = "toast";
    toast.textContent = text;
    toastContainer.append(toast);
    setTimeout(() => {
      toast.classList.add("toast-leaving");
      setTimeout(() => toast.remove(), 220);
    }, 2200);
  }

  function trackingCard(item) {
    const reassigned = item.status === "REASSIGNED";
    const statuses = ["SUBMITTED", "ASSIGNED", ...(reassigned ? ["REASSIGNED"] : []), "PENDING_VERIFICATION", "RECYCLED"];
    const progressByStatus = {
      SUBMITTED: 0,
      ASSIGNED: 1,
      PICKED_UP: 1,
      REASSIGNED: 2,
      PENDING_VERIFICATION: reassigned ? 3 : 2,
      RECYCLED: reassigned ? 4 : 3
    };
    const currentStep = progressByStatus[item.status] ?? 0;
    const steps = statuses.map((status, index) => {
      const isCurrent = status === item.status;
      const pulse = isCurrent && ["SUBMITTED", "RECYCLED"].includes(status) ? "status-pulse" : "";
      return `<span class="status-step ${index <= currentStep ? "done" : ""} ${isCurrent ? "current" : ""} ${pulse}">${status.replaceAll("_", " ")}</span>`;
    }).join("");
    const recycled = item.status === "RECYCLED";
    const points = recycled ? Number(item.pointsEarned) || 50 : 0;
    return `<div class="tracking-results-grid">
      <article class="tracking-card">
        <header class="tracking-card-header"><span class="tag">DIGITAL RECYCLING PASSPORT</span><div class="tracking-card-actions"><span class="points-pill ${recycled ? "earned" : ""}">✦ ${recycled ? `+${points} pts` : "Pending pts"}</span><button class="copy-code-button" type="button" data-copy-tracking="${escapeHtml(item.trackingCode)}">Copy T.Code</button></div></header>
        <h3 class="tracking-code">${escapeHtml(item.trackingCode)}</h3>
        <p class="tracking-summary">${escapeHtml(prettyType(item.batteryType))} · ${escapeHtml(item.condition)} · ${item.quantity} unit(s) · ${Number(item.estimatedWeightKg).toFixed(2)} kg estimated</p>
        <div class="status-line">${steps}</div>
        <p class="tracking-detail"><strong>Current status:</strong> ${escapeHtml(item.status.replaceAll("_", " "))}</p>
        ${item.targetCenter ? `<p class="tracking-detail"><strong>Collection facility:</strong> ${escapeHtml(item.targetCenter)}</p>` : ""}
        <p class="tracking-detail"><strong>Safe handling:</strong> ${escapeHtml(item.safeHandlingAdvice)}</p>
      </article>
      <article class="qr-pass-card"><h3>QR Pass</h3><p>Scan to look up this collection.</p><div id="tracking-qr" class="tracking-qr" aria-label="Tracking code QR code"></div><button class="button button-outline" type="button" data-download-qr>Download QR (↓)</button></article>
      <section class="wallet-card">
        <div class="wallet-heading"><div><p class="eyebrow">ECO-REWARDS</p><h3>Your Eco-Wallet</h3><p>Rewards are linked privately to your phone number — no account needed.</p></div><span class="level-pill" id="wallet-level">Starter</span></div>
        <form class="wallet-lookup" id="wallet-lookup-form"><label class="field-label" for="wallet-phone">Phone number<input id="wallet-phone" class="text-field" type="tel" autocomplete="tel" placeholder="Enter your phone number"></label><button class="button button-outline" type="submit">Check wallet</button></form>
        <div id="wallet-details"><p class="wallet-message">Enter a phone number to check your Eco-Points.</p></div>
      </section>
    </div>`;
  }

  function renderWallet(wallet) {
    const points = Number(wallet.totalPoints) || 0;
    const high = wallet.level === "High";
    const medium = wallet.level === "Medium";
    const startTarget = medium ? 100 : 0;
    const range = wallet.nextTarget == null ? 1 : wallet.nextTarget - startTarget;
    const progress = high ? 100 : Math.max(0, Math.min(100, ((points - startTarget) / range) * 100));
    const progressText = high ? "Top tier reached" : `${points} / ${wallet.nextTarget} points to next level`;
    const coupon = wallet.couponCode
      ? `<div class="coupon-card"><div><span class="eyebrow">UNLOCKED COUPON</span><strong>${wallet.discountPercent}% OFF</strong><code>${escapeHtml(wallet.couponCode)}</code></div><button class="copy-coupon-button" type="button" data-copy-coupon="${escapeHtml(wallet.couponCode)}">Copy Coupon</button></div>`
      : `<div class="coupon-locked">${medium
        ? `${Math.max(0, 250 - points)} points remaining to unlock 20% OFF.`
        : `${Math.max(0, 100 - points)} points to unlock 10% OFF · ${Math.max(0, 250 - points)} points to unlock 20% OFF.`}</div>`;
    document.querySelector("#wallet-level").textContent = wallet.level;
    document.querySelector("#wallet-details").innerHTML = `
      <div class="wallet-summary"><div class="wallet-metric"><strong>${points}</strong><span>Total Eco-Points</span></div><div class="wallet-metric"><strong>${Number(wallet.batteriesRecycled) || 0}</strong><span>Batteries recycled</span></div></div>
      <div class="wallet-progress-head"><span>Progress to next level</span><span>${progressText}</span></div><div class="wallet-progress" role="progressbar" aria-label="Eco-Points level progress" aria-valuemin="0" aria-valuemax="100" aria-valuenow="${Math.round(progress)}"><span style="width:${progress}%"></span></div>
      ${coupon}`;
  }

  async function loadWallet(phone) {
    const requestSequence = ++walletRequestSequence;
    const details = document.querySelector("#wallet-details");
    const enteredPhone = phone.trim();
    if (!enteredPhone) {
      details.innerHTML = '<p class="wallet-message">Enter a phone number to check your Eco-Points.</p>';
      document.querySelector("#wallet-level").textContent = "Starter";
      return;
    }
    details.innerHTML = '<p class="wallet-message">Loading your Eco-Wallet…</p>';
    try {
      const wallet = await window.VoltCycle.api(`/api/rewards/${encodeURIComponent(enteredPhone)}`);
      if (requestSequence !== walletRequestSequence) return;
      renderWallet(wallet);
    } catch (error) {
      if (requestSequence !== walletRequestSequence) return;
      details.innerHTML = `<p class="wallet-message">${escapeHtml(error.message || "Could not load your Eco-Wallet.")}</p>`;
    }
  }

  function showTrackingResult(item) {
    result.innerHTML = trackingCard(item);
    setMessage("");
    document.querySelector("#wallet-phone").value = item.consumerPhone || "";
    const qrTarget = document.querySelector("#tracking-qr");
    if (window.QRCode) {
      new window.QRCode(qrTarget, {
        text: item.trackingCode,
        width: 160,
        height: 160,
        colorDark: "#102a1d",
        colorLight: "#ffffff",
        correctLevel: window.QRCode.CorrectLevel.M
      });
    } else {
      qrTarget.textContent = "QR code unavailable";
    }
    loadWallet(item.consumerPhone || "");
  }

  window.VoltCycle.showTrackingResult = showTrackingResult;

  form.addEventListener("submit", async event => {
    event.preventDefault();
    const code = codeInput.value.trim().toUpperCase();
    result.replaceChildren();
    setMessage("Looking up your submission…");
    try {
      const submission = await window.VoltCycle.api(`/api/public/submissions/${encodeURIComponent(code)}`);
      showTrackingResult(submission);
    } catch (error) {
      result.innerHTML = `<p class="empty-state">${escapeHtml(error.message === "Request failed (404)" ? "We couldn't find that code. Check it and try again." : error.message)}</p>`;
      setMessage("");
    }
  });

  document.querySelector("#paste-tracking-code").addEventListener("click", async () => {
    try {
      const clipboardText = await navigator.clipboard.readText();
      const code = clipboardText.match(/BAT-\d{6}/i)?.[0];
      if (!code) {
        setMessage("No BAT tracking code was found in the clipboard.");
        return;
      }
      codeInput.value = code.toUpperCase();
      setMessage("Tracking code pasted.", true);
    } catch (error) {
      setMessage(`Could not read the clipboard: ${error.message}`);
    }
  });

  document.querySelector("#upload-tracking-qr").addEventListener("click", () => qrFile.click());
  qrFile.addEventListener("change", async () => {
    const file = qrFile.files?.[0];
    if (!file) return;
    if (!window.jsQR) {
      setMessage("QR scanning is unavailable. Please enter the tracking code.");
      qrFile.value = "";
      return;
    }
    try {
      const decoded = await decodeQrImage(file);
      const code = decoded?.match(/BAT-\d{6}/i)?.[0];
      if (!code) {
        setMessage("No VoltCycle tracking code was found in that QR image.");
        return;
      }
      codeInput.value = code.toUpperCase();
      setMessage("QR code scanned. Loading your collection…", true);
      form.requestSubmit();
    } catch (error) {
      setMessage(error.message || "Could not read this QR image.");
    } finally {
      qrFile.value = "";
    }
  });

  result.addEventListener("submit", async event => {
    if (event.target.id !== "wallet-lookup-form") return;
    event.preventDefault();
    await loadWallet(document.querySelector("#wallet-phone").value);
  });

  result.addEventListener("click", async event => {
    const copyButton = event.target.closest("[data-copy-tracking], [data-copy-coupon]");
    if (copyButton) {
      const text = copyButton.dataset.copyTracking || copyButton.dataset.copyCoupon;
      try {
        await copyToClipboard(text);
        showToast(copyButton.dataset.copyCoupon ? "Coupon Copied!" : "Copied!");
      } catch (error) {
        setMessage(`Could not copy to clipboard: ${error.message}`);
      }
      return;
    }

    if (event.target.closest("[data-download-qr]")) {
      const qr = document.querySelector("#tracking-qr");
      const image = qr.querySelector("img");
      const canvas = qr.querySelector("canvas");
      const imageUrl = image?.getAttribute("src") || (canvas ? canvas.toDataURL("image/png") : "");
      if (!imageUrl) {
        setMessage("QR image is not ready to download.");
        return;
      }
      const link = document.createElement("a");
      link.href = imageUrl;
      link.download = `VoltCycle-${codeInput.value.trim().toUpperCase()}.png`;
      link.click();
      showToast("QR Downloaded!");
    }
  });

  function decodeQrImage(file) {
    return new Promise((resolve, reject) => {
      const image = new Image();
      const url = URL.createObjectURL(file);
      image.onload = () => {
        const scale = Math.min(1, 1800 / Math.max(image.naturalWidth, image.naturalHeight));
        const canvas = document.createElement("canvas");
        canvas.width = Math.max(1, Math.round(image.naturalWidth * scale));
        canvas.height = Math.max(1, Math.round(image.naturalHeight * scale));
        const context = canvas.getContext("2d", { willReadFrequently: true });
        if (!context) {
          URL.revokeObjectURL(url);
          reject(new Error("Could not read the selected image."));
          return;
        }
        try {
          context.drawImage(image, 0, 0, canvas.width, canvas.height);
          const pixels = context.getImageData(0, 0, canvas.width, canvas.height);
          const decoded = window.jsQR(pixels.data, pixels.width, pixels.height);
          URL.revokeObjectURL(url);
          resolve(decoded?.data || "");
        } catch (error) {
          URL.revokeObjectURL(url);
          reject(error);
        }
      };
      image.onerror = () => {
        URL.revokeObjectURL(url);
        reject(new Error("Could not load the selected image."));
      };
      image.src = url;
    });
  }

  async function copyToClipboard(text) {
    if (navigator.clipboard?.writeText) {
      await navigator.clipboard.writeText(text);
      return;
    }
    const temporaryInput = document.createElement("textarea");
    temporaryInput.value = text;
    temporaryInput.style.position = "fixed";
    temporaryInput.style.opacity = "0";
    document.body.append(temporaryInput);
    temporaryInput.select();
    const copied = document.execCommand("copy");
    temporaryInput.remove();
    if (!copied) throw new Error("Clipboard access is unavailable.");
  }
})();
