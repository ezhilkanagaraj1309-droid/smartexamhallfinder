/* ==========================================================================
   Smart Exam Seat Finder - Student Seat Search Portal
   ========================================================================== */

(function () {
  const { request, escapeHtml, formatDateDisplay } = window.SeatFinderAPI;

  const NOT_FOUND_MESSAGE =
    "No examination seating record found for this register number. Please check your register number or contact your examination office.";

  const MOTIVATIONAL_MESSAGES = [
    "Believe in yourself. Your hard work will bring success!",
    "Stay calm, stay focused, and give your best.",
    "Every examination is an opportunity to show what you have learned.",
    "Your preparation is your strength. Trust yourself!",
    "Focus on your goal and give your best effort."
  ];

  // --- Rotating Motivational Messages ---
  const motivationTextEl = document.getElementById("motivation-rotating-text");
  const motivationDotsEl = document.getElementById("motivation-dots");

  if (motivationTextEl) {
    let msgIdx = 0;
    if (motivationDotsEl) {
      motivationDotsEl.innerHTML = MOTIVATIONAL_MESSAGES
        .map((_, idx) => `<span class="motivation-dot ${idx === 0 ? "active" : ""}"></span>`)
        .join("");
    }

    const prefersReduced = window.matchMedia && window.matchMedia("(prefers-reduced-motion: reduce)").matches;
    if (!prefersReduced) {
      setInterval(() => {
        motivationTextEl.classList.add("fade-out");
        setTimeout(() => {
          msgIdx = (msgIdx + 1) % MOTIVATIONAL_MESSAGES.length;
          motivationTextEl.textContent = MOTIVATIONAL_MESSAGES[msgIdx];
          if (motivationDotsEl) {
            motivationDotsEl.querySelectorAll(".motivation-dot").forEach((dot, i) => {
              dot.classList.toggle("active", i === msgIdx);
            });
          }
          motivationTextEl.classList.remove("fade-out");
        }, 380);
      }, 4500);
    }
  }

  // --- Search Form ---
  const form = document.getElementById("seat-search-form");
  const input = document.getElementById("register-no-input");
  const submitBtn = document.getElementById("find-seat-btn");
  const resultsSection = document.getElementById("results-section");

  if (!form || !input || !submitBtn || !resultsSection) {
    return;
  }

  let isSearching = false;
  let lastQueriedValue = null;
  let lastCompletedAt = 0;

  const DEFAULT_BTN_HTML = submitBtn.innerHTML;

  function setLoading(loading) {
    isSearching = loading;
    submitBtn.disabled = loading;
    if (loading) {
      submitBtn.innerHTML = `<span class="spinner" aria-hidden="true"></span><span>Searching...</span>`;
      resultsSection.classList.remove("hidden");
      resultsSection.innerHTML = `
        <div class="loading-card">
          <span class="spinner spinner-dark" aria-hidden="true"></span>
          <p>Searching examination seating details...</p>
        </div>
      `;
    } else {
      submitBtn.innerHTML = DEFAULT_BTN_HTML;
    }
  }

  function renderFeedback(type, title, message) {
    const iconSvg = type === "error"
      ? `<svg width="28" height="28" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2"><circle cx="12" cy="12" r="10"></circle><line x1="12" y1="8" x2="12" y2="12"></line><line x1="12" y1="16" x2="12.01" y2="16"></line></svg>`
      : type === "warning"
        ? `<svg width="28" height="28" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2"><path d="M10.29 3.86L1.82 18a2 2 0 0 0 1.71 3h16.94a2 2 0 0 0 1.71-3L13.71 3.86a2 2 0 0 0-3.42 0z"></path><line x1="12" y1="9" x2="12" y2="13"></line><line x1="12" y1="17" x2="12.01" y2="17"></line></svg>`
        : `<svg width="28" height="28" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2"><circle cx="12" cy="12" r="10"></circle><line x1="12" y1="16" x2="12" y2="12"></line><line x1="12" y1="8" x2="12.01" y2="8"></line></svg>`;

    resultsSection.classList.remove("hidden");
    resultsSection.innerHTML = `
      <div class="feedback-card" role="status">
        <div class="feedback-icon feedback-icon-${escapeHtml(type)}">${iconSvg}</div>
        <h3>${escapeHtml(title)}</h3>
        <p>${escapeHtml(message)}</p>
      </div>
    `;
  }

  function displayValue(raw) {
    const cleaned = raw === null || raw === undefined ? "" : String(raw).trim();
    if (!cleaned) {
      return `<span class="not-available-text">Not Available</span>`;
    }
    return escapeHtml(cleaned);
  }

  function detailItem(label, valueHtml, iconPath) {
    return `
      <div class="detail-item">
        <div class="detail-icon" aria-hidden="true">
          <svg width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round">${iconPath}</svg>
        </div>
        <div>
          <div class="detail-label">${escapeHtml(label)}</div>
          <div class="detail-value">${valueHtml}</div>
        </div>
      </div>
    `;
  }

  function renderSessionHtml(session) {
    const cleaned = session === null || session === undefined ? "" : String(session).trim();
    if (!cleaned) {
      return `<span class="not-available-text">Not Available</span>`;
    }
    return `<span class="session-pill">${escapeHtml(cleaned)}</span>`;
  }

  function renderExamCards(data) {
    const exams = Array.isArray(data.exams) ? data.exams : [];
    const heading = exams.length === 1
      ? "Examination Seating Allocation"
      : `${exams.length} Examination Seating Allocations Found`;

    const cardsHtml = exams.map((exam) => {
      const displayDate = exam.examDate ? formatDateDisplay(exam.examDate) : null;
      const seatText = (exam.seatNumber && String(exam.seatNumber).trim()) ? String(exam.seatNumber).trim() : "Not Available";

      return `
        <article class="exam-card">
          <div class="exam-card-header">
            <div class="exam-title-group">
              <span class="exam-label">Examination Seating Allocation</span>
              <h3 class="exam-name">${escapeHtml(exam.examName || exam.subjectName || "Examination")}</h3>
            </div>
            <span class="exam-reg-pill">Reg. No: ${escapeHtml(exam.registerNo)}</span>
          </div>

          <!-- Section A: Student Details -->
          <div class="exam-card-section">
            <div class="section-heading-row">
              <span class="section-badge">A</span>
              <h4 class="section-title">Student Details</h4>
            </div>
            <div class="details-grid" style="padding:0;">
              ${detailItem("Student Name", displayValue(exam.studentName), `<path d="M20 21v-2a4 4 0 0 0-4-4H8a4 4 0 0 0-4 4v2"></path><circle cx="12" cy="7" r="4"></circle>`)}
              ${detailItem("Register Number", displayValue(exam.registerNo), `<rect x="3" y="4" width="18" height="16" rx="2"></rect><line x1="7" y1="9" x2="17" y2="9"></line><line x1="7" y1="13" x2="13" y2="13"></line>`)}
            </div>
          </div>

          <!-- Section B: Examination Details -->
          <div class="exam-card-section">
            <div class="section-heading-row">
              <span class="section-badge">B</span>
              <h4 class="section-title">Examination Details</h4>
            </div>
            <div class="details-grid" style="padding:0;">
              ${detailItem("Examination Name", displayValue(exam.examName), `<path d="M4 19.5A2.5 2.5 0 0 1 6.5 17H20"></path><path d="M6.5 2H20v20H6.5A2.5 2.5 0 0 1 4 19.5v-15A2.5 2.5 0 0 1 6.5 2z"></path>`)}
              ${detailItem("Subject Name", displayValue(exam.subjectName), `<path d="M2 3h6a4 4 0 0 1 4 4v14a3 3 0 0 0-3-3H2z"></path><path d="M22 3h-6a4 4 0 0 0-4 4v14a3 3 0 0 1 3-3h7z"></path>`)}
              ${detailItem("Subject Code", displayValue(exam.subjectCode), `<polyline points="16 18 22 12 16 6"></polyline><polyline points="8 6 2 12 8 18"></polyline>`)}
              ${detailItem("Examination Date", displayValue(displayDate), `<rect x="3" y="4" width="18" height="18" rx="2" ry="2"></rect><line x1="16" y1="2" x2="16" y2="6"></line><line x1="8" y1="2" x2="8" y2="6"></line><line x1="3" y1="10" x2="21" y2="10"></line>`)}
              ${detailItem("Day of Examination", displayValue(exam.examDay), `<circle cx="12" cy="12" r="10"></circle><path d="M8 14s1.5 2 4 2 4-2 4-2"></path>`)}
              ${detailItem("Examination Session", renderSessionHtml(exam.session), `<circle cx="12" cy="12" r="5"></circle><line x1="12" y1="1" x2="12" y2="3"></line><line x1="12" y1="21" x2="12" y2="23"></line>`)}
              ${detailItem("Start Time", displayValue(exam.startTime), `<circle cx="12" cy="12" r="10"></circle><polyline points="12 6 12 12 16 14"></polyline>`)}
              ${detailItem("End Time", displayValue(exam.endTime), `<circle cx="12" cy="12" r="10"></circle><polyline points="12 6 12 12 8 14"></polyline>`)}
            </div>
          </div>

          <!-- Section C: Examination Hall and Seating Details -->
          <div class="exam-card-section" style="background:var(--royal-50);">
            <div class="section-heading-row">
              <span class="section-badge" style="background:var(--teal-600);">C</span>
              <h4 class="section-title">Examination Hall &amp; Seating Details</h4>
            </div>
            <div class="venue-layout">
              <div class="seat-hero-box">
                <div class="seat-hero-label">Allocated Seat Number</div>
                <div class="seat-hero-number">${escapeHtml(seatText)}</div>
              </div>
              <div class="details-grid" style="padding:0;align-content:center;">
                ${detailItem("Examination Hall Number", displayValue(exam.hallNumber), `<path d="M3 9l9-7 9 7v11a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2z"></path><polyline points="9 22 9 12 15 12 15 22"></polyline>`)}
                ${detailItem("Floor Number / Name", displayValue(exam.floor), `<polygon points="12 2 2 7 12 12 22 7 12 2"></polygon><polyline points="2 17 12 22 22 17"></polyline><polyline points="2 12 12 17 22 12"></polyline>`)}
                ${detailItem("Block Name / Number", displayValue(exam.block), `<rect x="4" y="2" width="16" height="20" rx="2" ry="2"></rect><path d="M9 22v-4h6v4"></path><path d="M8 6h.01M16 6h.01M8 10h.01M16 10h.01M8 14h.01M16 14h.01"></path>`)}
                ${exam.rowNumber ? detailItem("Row Number", displayValue(exam.rowNumber), `<line x1="8" y1="6" x2="21" y2="6"></line><line x1="8" y1="12" x2="21" y2="12"></line><line x1="8" y1="18" x2="21" y2="18"></line>`) : ""}
              </div>
            </div>
          </div>

          <div class="exam-card-footer">
            <button type="button" class="btn btn-primary btn-sm print-seat-btn">
              <svg width="15" height="15" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2"><polyline points="6 9 6 2 18 2 18 9"></polyline><path d="M6 18H4a2 2 0 0 1-2-2v-5a2 2 0 0 1 2-2h16a2 2 0 0 1 2 2v5a2 2 0 0 1-2 2h-2"></path><rect x="6" y="14" width="12" height="8"></rect></svg>
              Print Examination Details
            </button>
            <button type="button" class="btn btn-teal btn-sm save-pdf-btn">
              <svg width="15" height="15" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2"><path d="M21 15v4a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2v-4"></path><polyline points="7 10 12 15 17 10"></polyline><line x1="12" y1="15" x2="12" y2="3"></line></svg>
              Save as PDF
            </button>
            <button type="button" class="btn btn-secondary btn-sm search-another-btn">
              Search Another Register Number
            </button>
          </div>
        </article>
      `;
    }).join("");

    resultsSection.classList.remove("hidden");
    resultsSection.innerHTML = `
      <div class="results-header">
        <h2>${escapeHtml(heading)}</h2>
        <span class="reg-chip">Reg. No: ${escapeHtml(data.registerNo)}</span>
      </div>
      <div class="exam-cards-list">${cardsHtml}</div>
    `;

    resultsSection.querySelectorAll(".print-seat-btn, .save-pdf-btn").forEach((btn) => {
      btn.addEventListener("click", () => window.print());
    });
    resultsSection.querySelectorAll(".search-another-btn").forEach((btn) => {
      btn.addEventListener("click", () => {
        resultsSection.classList.add("hidden");
        resultsSection.innerHTML = "";
        input.value = "";
        lastQueriedValue = null;
        input.focus();
        window.scrollTo({ top: 0, behavior: "smooth" });
      });
    });
  }

  form.addEventListener("submit", async (event) => {
    event.preventDefault();
    if (isSearching) return;

    const normalized = input.value.trim().replace(/\s+/g, "").toUpperCase();
    input.value = normalized;

    if (!normalized) {
      renderFeedback("warning", "Register Number Required", "Please enter your Register Number.");
      input.focus();
      return;
    }

    if (!/^[A-Z0-9][A-Z0-9\-/_.#]{0,39}$/.test(normalized)) {
      renderFeedback(
        "warning",
        "Invalid Format",
        "Please enter a valid Register Number using letters, numbers, hyphens, or slashes."
      );
      input.focus();
      return;
    }

    const now = Date.now();
    if (normalized === lastQueriedValue && now - lastCompletedAt < 2500) {
      return;
    }

    setLoading(true);
    try {
      const data = await request(`/student/seat/${encodeURIComponent(normalized)}`, {
        method: "GET",
        redirectOnUnauthorized: false
      });

      lastQueriedValue = normalized;
      lastCompletedAt = Date.now();

      if (!data.dataAvailable) {
        renderFeedback(
          "info",
          "Seating Information Unavailable",
          data.message || "Examination seating information has not yet been uploaded by the administrator. Please check again later."
        );
      } else if (!data.exams || data.exams.length === 0) {
        renderFeedback(
          "warning",
          "Seat Details Not Found",
          NOT_FOUND_MESSAGE
        );
      } else {
        renderExamCards(data);
        resultsSection.scrollIntoView({ behavior: "smooth", block: "nearest" });
      }
    } catch (err) {
      if (err.status === 400) {
        renderFeedback("warning", "Invalid Input", err.message);
      } else if (err.status === 429) {
        renderFeedback("warning", "Too Many Requests", err.message);
      } else {
        renderFeedback(
          "error",
          "Service Temporarily Unavailable",
          "Unable to retrieve examination details right now. Please try again later."
        );
      }
    } finally {
      setLoading(false);
    }
  });
})();
