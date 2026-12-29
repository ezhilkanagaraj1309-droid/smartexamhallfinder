/* ==========================================================================
   Smart Exam Seat Finder - PDF-Only Upload, Extraction, Preview & Import
   ========================================================================== */

(function () {
  const { request, escapeHtml, formatFileSize, formatTimestamp, statusBadgeClass, showToast } = window.SeatFinderAPI;

  const FIELD_LABELS = [
    { key: "studentName", label: "Student Name *" },
    { key: "registerNo", label: "Register Number *" },
    { key: "examName", label: "Examination Name *" },
    { key: "subjectName", label: "Subject Name *" },
    { key: "subjectCode", label: "Subject Code *" },
    { key: "examDate", label: "Examination Date *" },
    { key: "examDay", label: "Day" },
    { key: "session", label: "Session (FN / AN)" },
    { key: "startTime", label: "Start Time" },
    { key: "endTime", label: "End Time" },
    { key: "timeRange", label: "Combined Timing" },
    { key: "hallNumber", label: "Hall Number *" },
    { key: "floor", label: "Floor" },
    { key: "block", label: "Block" },
    { key: "seatNumber", label: "Seat Number *" }
  ];

  const ocrBanner = document.getElementById("ocr-status-banner");
  const uploadAlert = document.getElementById("upload-alert");
  const pendingPanel = document.getElementById("pending-batches-panel");
  const pendingTbody = document.getElementById("pending-batches-tbody");
  const multiBarPanel = document.getElementById("multi-batch-bar-panel");
  const multiBarButtons = document.getElementById("multi-batch-buttons");

  const dropzone = document.getElementById("dropzone");
  const fileInput = document.getElementById("file-input");
  const browseBtn = document.getElementById("browse-files-btn");
  const selectedBar = document.getElementById("selected-file-bar");
  const selectedNameEl = document.getElementById("selected-file-name");
  const selectedSizeEl = document.getElementById("selected-file-size");
  const clearFileBtn = document.getElementById("clear-file-btn");
  const uploadPreviewBtn = document.getElementById("upload-preview-btn");
  const extractionProgress = document.getElementById("extraction-progress");
  const extractionProgressText = document.getElementById("extraction-progress-text");

  const mappingPanel = document.getElementById("mapping-panel");
  const mappingSubtitle = document.getElementById("mapping-subtitle");
  const mappingUncertaintyAlert = document.getElementById("mapping-uncertainty-alert");
  const mappingGrid = document.getElementById("mapping-grid");
  const applyMappingBtn = document.getElementById("apply-mapping-btn");

  const previewPanel = document.getElementById("preview-panel");
  const previewSubtitle = document.getElementById("preview-subtitle");
  const previewWarnings = document.getElementById("preview-warnings");
  const previewStatsBar = document.getElementById("preview-stats-bar");
  const rawTextDetails = document.getElementById("raw-text-details");
  const rawTextBox = document.getElementById("raw-text-box");
  const previewTbody = document.getElementById("preview-tbody");
  const previewPagination = document.getElementById("preview-pagination");
  const headerSelectPageCb = document.getElementById("header-select-page-cb");

  const bulkDuplicateSelect = document.getElementById("bulk-duplicate-action");
  const revalidateBtn = document.getElementById("revalidate-btn");
  const removeInvalidBtn = document.getElementById("remove-invalid-btn");
  const includedCountText = document.getElementById("included-count-text");
  const importProgress = document.getElementById("import-progress");
  const importProgressText = document.getElementById("import-progress-text");
  const cancelImportBtn = document.getElementById("cancel-import-btn");
  const confirmImportBtn = document.getElementById("confirm-import-btn");

  const selectAllBtn = document.getElementById("select-all-btn");
  const deselectAllBtn = document.getElementById("deselect-all-btn");
  const selectValidBtn = document.getElementById("select-valid-btn");
  const selectWarningsBtn = document.getElementById("select-warnings-btn");
  const selectInvalidBtn = document.getElementById("select-invalid-btn");
  const selectDuplicatesBtn = document.getElementById("select-duplicates-btn");
  const selectFilteredBtn = document.getElementById("select-filtered-btn");
  const resetPreviewFiltersBtn = document.getElementById("reset-preview-filters-btn");

  const previewSearchInput = document.getElementById("preview-search-input");
  const previewStatusFilter = document.getElementById("preview-status-filter");
  const previewHallFilter = document.getElementById("preview-hall-filter");
  const previewBlockFilter = document.getElementById("preview-block-filter");
  const previewSortSelect = document.getElementById("preview-sort-select");

  const resultPanel = document.getElementById("import-result-panel");
  const resultMessage = document.getElementById("import-result-message");
  const resultStatus = document.getElementById("import-result-status");
  const resultStats = document.getElementById("import-result-stats");
  const resultErrors = document.getElementById("import-result-errors");
  const uploadAnotherBtn = document.getElementById("upload-another-btn");

  // Confirmation modal
  const confirmModal = document.getElementById("confirm-import-modal");
  const confirmModalClose = document.getElementById("confirm-modal-close");
  const confirmModalCancel = document.getElementById("confirm-modal-cancel");
  const confirmModalProceed = document.getElementById("confirm-modal-proceed");
  const confirmSummaryStats = document.getElementById("confirm-summary-stats");

  // Edit single row modal
  const rowEditModal = document.getElementById("row-edit-modal");
  const rowEditForm = document.getElementById("row-edit-form");
  const rowEditClose = document.getElementById("row-edit-close");
  const rowEditCancel = document.getElementById("row-edit-cancel");

  let selectedFiles = [];
  let extractedBatches = [];
  let currentPreview = null;
  let editableRows = [];
  let maxUploadBytes = 50 * 1024 * 1024;
  let currentPage = 0;
  let pageSize = 50;

  function showAlert(message, type = "error") {
    uploadAlert.className = `alert alert-${type}`;
    uploadAlert.textContent = message;
    uploadAlert.classList.remove("hidden");
  }

  function hideAlert() {
    uploadAlert.classList.add("hidden");
    uploadAlert.textContent = "";
  }

  function setSelectedFiles(fileList) {
    hideAlert();
    const files = Array.from(fileList || []);
    if (files.length === 0) {
      selectedFiles = [];
      selectedBar.classList.add("hidden");
      fileInput.value = "";
      return;
    }

    const valid = [];
    for (const file of files) {
      const ext = file.name.includes(".") ? file.name.split(".").pop().toLowerCase() : "";
      if (ext !== "pdf") {
        showAlert(`Unsupported file '${file.name}'. Only PDF (.pdf) files are accepted. Scanned images embedded inside a PDF are processed automatically using OCR.`);
        return;
      }
      if (file.size === 0) {
        showAlert(`Selected PDF '${file.name}' is empty.`);
        return;
      }
      if (file.size > maxUploadBytes) {
        showAlert(`PDF '${file.name}' exceeds the maximum allowed size of ${formatFileSize(maxUploadBytes)}.`);
        return;
      }
      valid.push(file);
    }

    selectedFiles = valid;
    const totalBytes = valid.reduce((sum, f) => sum + f.size, 0);
    selectedNameEl.textContent = valid.length === 1 ? valid[0].name : `${valid.length} PDF files selected`;
    selectedSizeEl.textContent = `${formatFileSize(totalBytes)} • PDF`;
    selectedBar.classList.remove("hidden");
  }

  async function loadCapabilitiesAndPending() {
    try {
      const cfg = await request("/admin/upload/capabilities", { method: "GET" });
      if (cfg && cfg.maxUploadSizeBytes) {
        maxUploadBytes = cfg.maxUploadSizeBytes;
      }
      if (cfg && cfg.ocrAvailable === false) {
        ocrBanner.className = "alert alert-warning";
        ocrBanner.innerHTML = `<span><strong>OCR Note:</strong> Tesseract OCR engine (<code>eng.traineddata</code>) is not installed on this server. Selectable text-based PDFs extract cleanly. To extract scanned images embedded inside PDFs, install Tesseract OCR and set <code>TESSDATA_PREFIX</code>.</span>`;
        ocrBanner.classList.remove("hidden");
      }
    } catch (_) {}

    try {
      const pending = await request("/admin/upload/pending", { method: "GET" });
      if (Array.isArray(pending) && pending.length > 0) {
        pendingTbody.innerHTML = pending.map((b) => `
          <tr>
            <td><strong>${escapeHtml(b.originalFileName)}</strong></td>
            <td>${Number(b.pageCount || 1)}</td>
            <td>${Number(b.totalExtractedRecords || 0)}</td>
            <td>${Number(b.validRecords || 0)}</td>
            <td>${Number(b.invalidRecords || 0)}</td>
            <td>${escapeHtml(formatTimestamp(b.uploadTimestamp))}</td>
            <td><button type="button" class="btn btn-primary btn-sm resume-batch-btn" data-id="${escapeHtml(b.id)}">Resume Review</button></td>
          </tr>
        `).join("");
        pendingTbody.querySelectorAll(".resume-batch-btn").forEach((btn) => {
          btn.addEventListener("click", () => resumeBatch(btn.dataset.id));
        });
        pendingPanel.classList.remove("hidden");
      } else {
        pendingPanel.classList.add("hidden");
      }
    } catch (_) {}
  }

  async function resumeBatch(uploadId) {
    hideAlert();
    extractionProgressText.textContent = "Loading saved extraction preview...";
    extractionProgress.classList.remove("hidden");
    try {
      const preview = await request(`/admin/upload/${encodeURIComponent(uploadId)}/preview`, { method: "GET" });
      renderPreview(preview);
      showToast(`Resumed preview for ${preview.originalFileName}.`, "info");
    } catch (err) {
      showAlert(err.message || "Unable to resume extracted preview.");
    } finally {
      extractionProgress.classList.add("hidden");
    }
  }

  function renderMultiBatchBar() {
    if (extractedBatches.length <= 1) {
      multiBarPanel.classList.add("hidden");
      return;
    }
    multiBarButtons.innerHTML = extractedBatches.map((b, i) => `
      <button type="button" class="btn btn-sm ${currentPreview && currentPreview.uploadId === b.uploadId ? "btn-teal" : "btn-secondary"} batch-switch-btn" data-idx="${i}">
        ${escapeHtml(b.originalFileName)} (${b.totalRows})
      </button>
    `).join("");
    multiBarButtons.querySelectorAll(".batch-switch-btn").forEach((btn) => {
      btn.addEventListener("click", () => {
        const chosen = extractedBatches[Number(btn.dataset.idx)];
        if (chosen) renderPreview(chosen);
      });
    });
    multiBarPanel.classList.remove("hidden");
  }

  function renderMappingPanel(preview) {
    const headers = preview.detectedHeaders || [];
    const mapping = preview.columnMapping || {};

    if (preview.mappingUncertain && Array.isArray(preview.missingCoreFields) && preview.missingCoreFields.length > 0) {
      mappingPanel.classList.add("panel-uncertain");
      mappingSubtitle.textContent = "Some fields could not be auto-mapped. Please verify column mapping or edit cells manually.";
      mappingUncertaintyAlert.innerHTML = `<span><strong>Uncertain Column Mapping:</strong> Could not automatically detect <strong>${escapeHtml(preview.missingCoreFields.join(", "))}</strong>.</span>`;
      mappingUncertaintyAlert.classList.remove("hidden");
    } else {
      mappingPanel.classList.remove("panel-uncertain");
      mappingSubtitle.textContent = "Verify automatic column recognition or manually map source columns to the 14 examination record fields.";
      mappingUncertaintyAlert.classList.add("hidden");
    }

    mappingGrid.innerHTML = FIELD_LABELS.map((field) => {
      const selectedIdx = mapping[field.key] !== undefined ? Number(mapping[field.key]) : -1;
      const optionsHtml = `<option value="-1">-- Not Mapped --</option>` + headers
        .map((h, idx) => `<option value="${idx}" ${idx === selectedIdx ? "selected" : ""}>${escapeHtml(h)} (Col ${idx + 1})</option>`)
        .join("");
      return `
        <div class="form-group">
          <label class="form-label" for="map-${field.key}">${escapeHtml(field.label)}</label>
          <select id="map-${field.key}" data-field="${field.key}" class="form-control" style="padding:0.42rem 0.65rem;font-size:0.84rem;">
            ${optionsHtml}
          </select>
        </div>
      `;
    }).join("");

    mappingPanel.classList.remove("hidden");
  }

  function populateFilterDropdowns() {
    const fill = (el, values, label) => {
      const prev = el.value;
      const sorted = Array.from(values).sort((a, b) => a.localeCompare(b));
      el.innerHTML = `<option value="">${label}</option>` +
        sorted.map((v) => `<option value="${escapeHtml(v)}">${escapeHtml(v)}</option>`).join("");
      if (values.has(prev)) el.value = prev;
    };
    const halls = new Set();
    const blocks = new Set();
    editableRows.forEach((r) => {
      if (r.hallNumber && r.hallNumber.trim()) halls.add(r.hallNumber.trim());
      if (r.block && r.block.trim()) blocks.add(r.block.trim());
    });
    fill(previewHallFilter, halls, "All Halls");
    fill(previewBlockFilter, blocks, "All Blocks");
  }

  function getFilteredSortedIndices() {
    const q = previewSearchInput.value.trim().toLowerCase();
    const statusFilter = previewStatusFilter.value;
    const hallFilter = previewHallFilter.value;
    const blockFilter = previewBlockFilter.value;
    const sortBy = previewSortSelect.value || "rowNumber";

    const indices = [];
    for (let i = 0; i < editableRows.length; i++) {
      const r = editableRows[i];
      if (statusFilter === "VALID" && r.status !== "VALID") continue;
      if (statusFilter === "WARNING" && r.status !== "WARNING") continue;
      if (statusFilter === "INVALID" && r.status !== "INVALID") continue;
      if (statusFilter === "DUPLICATE" && r.status !== "DUPLICATE_IN_DB" && r.status !== "DUPLICATE_IN_FILE") continue;
      if (statusFilter === "SELECTED" && !r.included) continue;
      if (statusFilter === "UNSELECTED" && r.included) continue;
      if (hallFilter && (r.hallNumber || "").trim() !== hallFilter) continue;
      if (blockFilter && (r.block || "").trim() !== blockFilter) continue;
      if (q) {
        const hay = `${r.studentName || ""} ${r.registerNo || ""} ${r.examName || ""} ${r.subjectName || ""} ${r.subjectCode || ""} ${r.hallNumber || ""} ${r.block || ""} ${r.seatNumber || ""}`.toLowerCase();
        if (!hay.includes(q)) continue;
      }
      indices.push(i);
    }

    indices.sort((a, b) => {
      const ra = editableRows[a];
      const rb = editableRows[b];
      if (sortBy === "rowNumber") return (ra.rowNumber || 0) - (rb.rowNumber || 0);
      return String(ra[sortBy] || "").localeCompare(String(rb[sortBy] || ""));
    });
    return indices;
  }

  function renderPreview(preview) {
    currentPreview = preview;
    editableRows = (preview.rows || []).map((r) => Object.assign({}, r));
    currentPage = 0;

    renderMultiBatchBar();
    renderMappingPanel(preview);
    populateFilterDropdowns();

    previewSubtitle.textContent = `${preview.originalFileName} (${formatFileSize(preview.fileSizeBytes)}, ${preview.pageCount || 1} page(s)) — ${editableRows.length} extracted record(s).`;

    const warnings = preview.warnings || [];
    if (warnings.length > 0) {
      previewWarnings.innerHTML = warnings
        .map((w) => `<div class="alert alert-warning" style="padding:0.65rem 0.9rem;font-size:0.85rem;"><span>${escapeHtml(w)}</span></div>`)
        .join("");
      previewWarnings.classList.remove("hidden");
    } else {
      previewWarnings.classList.add("hidden");
    }

    if (preview.rawExtractedText) {
      rawTextBox.textContent = preview.rawExtractedText;
      rawTextDetails.classList.remove("hidden");
    } else {
      rawTextDetails.classList.add("hidden");
    }

    renderPreviewTable();
    previewPanel.classList.remove("hidden");
    resultPanel.classList.add("hidden");
    previewPanel.scrollIntoView({ behavior: "smooth", block: "start" });
  }

  function getStats() {
    let valid = 0, warning = 0, invalid = 0, dup = 0, selected = 0, selectedValid = 0;
    editableRows.forEach((r) => {
      if (r.included) {
        selected++;
        if (r.status === "VALID" || r.status === "WARNING") selectedValid++;
      }
      if (r.status === "VALID") valid++;
      else if (r.status === "WARNING") warning++;
      else if (r.status === "INVALID") invalid++;
      else if (r.status === "DUPLICATE_IN_DB" || r.status === "DUPLICATE_IN_FILE") dup++;
    });
    return { total: editableRows.length, valid, warning, invalid, dup, selected, selectedValid };
  }

  function updateSummaryCounts() {
    const s = getStats();
    previewStatsBar.innerHTML = `
      <span class="preview-chip">Total Extracted: ${s.total}</span>
      <span class="preview-chip valid">Valid: ${s.valid}</span>
      <span class="preview-chip warning">Warnings: ${s.warning}</span>
      <span class="preview-chip duplicate">Duplicates: ${s.dup}</span>
      <span class="preview-chip invalid">Invalid: ${s.invalid}</span>
      <span class="preview-chip selected">Selected for Import: ${s.selected}</span>
      ${currentPreview && currentPreview.ocrUsed && currentPreview.averageOcrConfidence != null
        ? `<span class="preview-chip warning">OCR Confidence: ${escapeHtml(currentPreview.averageOcrConfidence)}%</span>`
        : ""}
    `;
    includedCountText.textContent = `${s.selected} of ${s.total} record(s) selected for import across all pages.`;
    confirmImportBtn.disabled = s.selected === 0;
  }

  function renderPreviewTable() {
    const filtered = getFilteredSortedIndices();
    const totalFiltered = filtered.length;
    const effectiveSize = Math.max(1, pageSize);
    const totalPages = Math.max(1, Math.ceil(totalFiltered / effectiveSize));
    if (currentPage >= totalPages) currentPage = totalPages - 1;
    if (currentPage < 0) currentPage = 0;

    const start = currentPage * effectiveSize;
    const end = Math.min(start + effectiveSize, totalFiltered);
    const pageIndices = filtered.slice(start, end);

    if (pageIndices.length === 0) {
      previewTbody.innerHTML = `<tr><td colspan="17" class="table-empty">${
        editableRows.length === 0 ? "No extracted rows remain." : "No rows match your current search or filter."
      }</td></tr>`;
      headerSelectPageCb.checked = false;
      previewPagination.innerHTML = `<span>Showing 0 entries</span>`;
      updateSummaryCounts();
      return;
    }

    headerSelectPageCb.checked = pageIndices.every((idx) => editableRows[idx].included);

    previewTbody.innerHTML = pageIndices.map((idx) => {
      const r = editableRows[idx];
      const rowClass = r.status === "INVALID" ? "row-invalid"
        : (r.status === "DUPLICATE_IN_DB" || r.status === "DUPLICATE_IN_FILE") ? "row-duplicate"
          : r.status === "WARNING" ? "row-warning" : "";
      const missCls = (val) => (!val || !String(val).trim()) ? "cell-ocr-low" : "";

      const messagesHtml = Array.isArray(r.messages) && r.messages.length > 0
        ? `<div class="row-messages">${r.messages.map((m) => escapeHtml(m)).join("<br>")}</div>` : "";
      const dupSelector = r.status === "DUPLICATE_IN_DB"
        ? `<select class="cell-input dup-action-select" data-idx="${idx}" style="margin-top:0.3rem;min-width:120px;">
            <option value="SKIP" ${r.duplicateAction === "SKIP" ? "selected" : ""}>Skip Existing</option>
            <option value="UPDATE" ${r.duplicateAction === "UPDATE" ? "selected" : ""}>Replace Existing</option>
          </select>` : "";

      return `
        <tr class="${rowClass}">
          <td><input type="checkbox" class="row-include-cb" data-idx="${idx}" ${r.included ? "checked" : ""} aria-label="Select row ${r.rowNumber}"></td>
          <td><input class="cell-input cell-input-wide row-field ${missCls(r.studentName)}" data-idx="${idx}" data-field="studentName" value="${escapeHtml(r.studentName || "")}" placeholder="Required"></td>
          <td><input class="cell-input row-field ${missCls(r.registerNo)}" data-idx="${idx}" data-field="registerNo" value="${escapeHtml(r.registerNo || "")}" placeholder="Required"></td>
          <td><input class="cell-input cell-input-wide row-field ${missCls(r.examName)}" data-idx="${idx}" data-field="examName" value="${escapeHtml(r.examName || "")}" placeholder="Required"></td>
          <td><input class="cell-input cell-input-wide row-field ${missCls(r.subjectName)}" data-idx="${idx}" data-field="subjectName" value="${escapeHtml(r.subjectName || "")}" placeholder="Required"></td>
          <td><input class="cell-input row-field ${missCls(r.subjectCode)}" data-idx="${idx}" data-field="subjectCode" value="${escapeHtml(r.subjectCode || "")}" placeholder="Required"></td>
          <td><input class="cell-input row-field ${missCls(r.examDate)}" data-idx="${idx}" data-field="examDate" value="${escapeHtml(r.examDate || "")}" placeholder="YYYY-MM-DD"></td>
          <td>${escapeHtml(r.examDay || "—")}</td>
          <td>
            <select class="cell-input row-field" data-idx="${idx}" data-field="session" style="min-width:74px;">
              <option value="" ${!r.session ? "selected" : ""}>—</option>
              <option value="FN" ${r.session === "FN" ? "selected" : ""}>FN</option>
              <option value="AN" ${r.session === "AN" ? "selected" : ""}>AN</option>
            </select>
          </td>
          <td><input class="cell-input row-field" data-idx="${idx}" data-field="startTime" value="${escapeHtml(r.startTime || "")}" placeholder="10:00 AM"></td>
          <td><input class="cell-input row-field" data-idx="${idx}" data-field="endTime" value="${escapeHtml(r.endTime || "")}" placeholder="01:00 PM"></td>
          <td><input class="cell-input row-field ${missCls(r.hallNumber)}" data-idx="${idx}" data-field="hallNumber" value="${escapeHtml(r.hallNumber || "")}" placeholder="Required"></td>
          <td><input class="cell-input row-field" data-idx="${idx}" data-field="floor" value="${escapeHtml(r.floor || "")}"></td>
          <td><input class="cell-input row-field" data-idx="${idx}" data-field="block" value="${escapeHtml(r.block || "")}"></td>
          <td><input class="cell-input row-field ${missCls(r.seatNumber)}" data-idx="${idx}" data-field="seatNumber" value="${escapeHtml(r.seatNumber || "")}" placeholder="Required"></td>
          <td>
            <span class="badge ${statusBadgeClass(r.status)}">${escapeHtml(String(r.status).replace(/_/g, " "))}</span>
            ${messagesHtml}${dupSelector}
          </td>
          <td>
            <div class="action-group">
              <button type="button" class="btn btn-secondary btn-sm row-edit-btn" data-idx="${idx}">Edit</button>
              <button type="button" class="btn btn-danger-outline btn-sm row-remove-btn" data-idx="${idx}">Remove</button>
            </div>
          </td>
        </tr>
      `;
    }).join("");

    previewTbody.querySelectorAll(".row-include-cb").forEach((cb) => {
      cb.addEventListener("change", () => {
        editableRows[Number(cb.dataset.idx)].included = cb.checked;
        headerSelectPageCb.checked = pageIndices.every((i) => editableRows[i].included);
        updateSummaryCounts();
      });
    });
    previewTbody.querySelectorAll(".row-field").forEach((el) => {
      const evt = el.tagName === "SELECT" ? "change" : "input";
      el.addEventListener(evt, () => {
        editableRows[Number(el.dataset.idx)][el.dataset.field] = el.value;
      });
    });
    previewTbody.querySelectorAll(".dup-action-select").forEach((sel) => {
      sel.addEventListener("change", () => {
        editableRows[Number(sel.dataset.idx)].duplicateAction = sel.value;
      });
    });
    previewTbody.querySelectorAll(".row-edit-btn").forEach((btn) => {
      btn.addEventListener("click", () => openRowEditModal(Number(btn.dataset.idx)));
    });
    previewTbody.querySelectorAll(".row-remove-btn").forEach((btn) => {
      btn.addEventListener("click", () => {
        editableRows.splice(Number(btn.dataset.idx), 1);
        populateFilterDropdowns();
        renderPreviewTable();
      });
    });

    previewPagination.innerHTML = `
      <span>Showing <strong>${start + 1}–${end}</strong> of <strong>${totalFiltered}</strong> matching record(s) (Total extracted: ${editableRows.length})</span>
      <div class="pagination-controls">
        <select id="preview-page-size" class="form-control" style="width:auto;padding:0.28rem 0.55rem;font-size:0.82rem;">
          <option value="25" ${pageSize === 25 ? "selected" : ""}>25</option>
          <option value="50" ${pageSize === 50 ? "selected" : ""}>50</option>
          <option value="100" ${pageSize === 100 ? "selected" : ""}>100</option>
          <option value="99999" ${pageSize >= 99999 ? "selected" : ""}>All</option>
        </select>
        <button type="button" id="preview-prev-page" class="btn btn-secondary btn-sm" ${currentPage <= 0 ? "disabled" : ""}>Prev</button>
        <span style="font-size:0.84rem;font-weight:600;">Page ${currentPage + 1} / ${totalPages}</span>
        <button type="button" id="preview-next-page" class="btn btn-secondary btn-sm" ${currentPage >= totalPages - 1 ? "disabled" : ""}>Next</button>
      </div>
    `;
    document.getElementById("preview-page-size").addEventListener("change", (e) => { pageSize = Number(e.target.value); currentPage = 0; renderPreviewTable(); });
    document.getElementById("preview-prev-page").addEventListener("click", () => { currentPage--; renderPreviewTable(); });
    document.getElementById("preview-next-page").addEventListener("click", () => { currentPage++; renderPreviewTable(); });

    updateSummaryCounts();
  }

  function openRowEditModal(idx) {
    const r = editableRows[idx];
    if (!r) return;
    document.getElementById("re-idx").value = String(idx);
    document.getElementById("re-studentName").value = r.studentName || "";
    document.getElementById("re-registerNo").value = r.registerNo || "";
    document.getElementById("re-examName").value = r.examName || "";
    document.getElementById("re-subjectName").value = r.subjectName || "";
    document.getElementById("re-subjectCode").value = r.subjectCode || "";
    document.getElementById("re-examDate").value = r.examDate || "";
    document.getElementById("re-session").value = r.session || "";
    document.getElementById("re-startTime").value = r.startTime || "";
    document.getElementById("re-endTime").value = r.endTime || "";
    document.getElementById("re-hallNumber").value = r.hallNumber || "";
    document.getElementById("re-floor").value = r.floor || "";
    document.getElementById("re-block").value = r.block || "";
    document.getElementById("re-seatNumber").value = r.seatNumber || "";
    rowEditModal.classList.remove("hidden");
  }

  rowEditClose.addEventListener("click", () => rowEditModal.classList.add("hidden"));
  rowEditCancel.addEventListener("click", () => rowEditModal.classList.add("hidden"));
  rowEditForm.addEventListener("submit", async (e) => {
    e.preventDefault();
    const idx = Number(document.getElementById("re-idx").value);
    const r = editableRows[idx];
    if (!r) return;
    r.studentName = document.getElementById("re-studentName").value;
    r.registerNo = document.getElementById("re-registerNo").value;
    r.examName = document.getElementById("re-examName").value;
    r.subjectName = document.getElementById("re-subjectName").value;
    r.subjectCode = document.getElementById("re-subjectCode").value;
    r.examDate = document.getElementById("re-examDate").value;
    r.session = document.getElementById("re-session").value;
    r.startTime = document.getElementById("re-startTime").value;
    r.endTime = document.getElementById("re-endTime").value;
    r.hallNumber = document.getElementById("re-hallNumber").value;
    r.floor = document.getElementById("re-floor").value;
    r.block = document.getElementById("re-block").value;
    r.seatNumber = document.getElementById("re-seatNumber").value;
    rowEditModal.classList.add("hidden");
    await runRevalidate();
  });

  async function runRevalidate() {
    if (editableRows.length === 0) return;
    revalidateBtn.disabled = true;
    const orig = revalidateBtn.textContent;
    revalidateBtn.textContent = "Validating...";
    try {
      const validated = await request("/admin/upload/revalidate", {
        method: "POST",
        body: { rows: editableRows }
      });
      editableRows = (validated.rows || []).map((r) => Object.assign({}, r));
      populateFilterDropdowns();
      renderPreviewTable();
      showToast(
        `Validated ${validated.totalRows} record(s): ${validated.validRows} valid, ${validated.warningRows} warnings, ${validated.duplicateRows} duplicates, ${validated.invalidRows} invalid.`,
        validated.invalidRows === 0 ? "success" : "warning", 4000
      );
    } catch (err) {
      showAlert(err.message || "Unable to validate rows.");
    } finally {
      revalidateBtn.disabled = false;
      revalidateBtn.textContent = orig;
    }
  }

  revalidateBtn.addEventListener("click", runRevalidate);

  // Header checkbox toggles active page
  headerSelectPageCb.addEventListener("change", () => {
    const filtered = getFilteredSortedIndices();
    const start = currentPage * Math.max(1, pageSize);
    const pageIndices = filtered.slice(start, Math.min(start + Math.max(1, pageSize), filtered.length));
    pageIndices.forEach((idx) => { editableRows[idx].included = headerSelectPageCb.checked; });
    renderPreviewTable();
  });

  // Bulk select buttons
  selectAllBtn.addEventListener("click", () => { editableRows.forEach((r) => { r.included = true; }); renderPreviewTable(); });
  deselectAllBtn.addEventListener("click", () => { editableRows.forEach((r) => { r.included = false; }); renderPreviewTable(); });
  selectValidBtn.addEventListener("click", () => { editableRows.forEach((r) => { r.included = r.status === "VALID"; }); renderPreviewTable(); });
  selectWarningsBtn.addEventListener("click", () => { editableRows.forEach((r) => { r.included = r.status === "WARNING"; }); renderPreviewTable(); });
  selectInvalidBtn.addEventListener("click", () => { editableRows.forEach((r) => { r.included = r.status === "INVALID"; }); renderPreviewTable(); });
  selectDuplicatesBtn.addEventListener("click", () => { editableRows.forEach((r) => { r.included = r.status === "DUPLICATE_IN_DB" || r.status === "DUPLICATE_IN_FILE"; }); renderPreviewTable(); });
  selectFilteredBtn.addEventListener("click", () => {
    const idxList = getFilteredSortedIndices();
    idxList.forEach((i) => { editableRows[i].included = true; });
    renderPreviewTable();
    showToast(`Selected ${idxList.length} matching record(s).`, "success", 2000);
  });

  [previewSearchInput, previewStatusFilter, previewHallFilter, previewBlockFilter, previewSortSelect].forEach((el) => {
    el.addEventListener(el.tagName === "INPUT" ? "input" : "change", () => { currentPage = 0; renderPreviewTable(); });
  });
  resetPreviewFiltersBtn.addEventListener("click", () => {
    previewSearchInput.value = "";
    previewStatusFilter.value = "";
    previewHallFilter.value = "";
    previewBlockFilter.value = "";
    previewSortSelect.value = "rowNumber";
    currentPage = 0;
    renderPreviewTable();
  });

  // Dropzone
  browseBtn.addEventListener("click", (e) => { e.stopPropagation(); fileInput.click(); });
  dropzone.addEventListener("click", () => fileInput.click());
  dropzone.addEventListener("keydown", (e) => { if (e.key === "Enter" || e.key === " ") { e.preventDefault(); fileInput.click(); } });
  fileInput.addEventListener("change", () => setSelectedFiles(fileInput.files));
  ["dragenter", "dragover"].forEach((evt) => dropzone.addEventListener(evt, (e) => { e.preventDefault(); dropzone.classList.add("drag-over"); }));
  ["dragleave", "drop"].forEach((evt) => dropzone.addEventListener(evt, (e) => { e.preventDefault(); dropzone.classList.remove("drag-over"); }));
  dropzone.addEventListener("drop", (e) => setSelectedFiles(e.dataTransfer && e.dataTransfer.files));
  clearFileBtn.addEventListener("click", () => setSelectedFiles([]));

  // Upload PDF(s)
  const defaultUploadHtml = uploadPreviewBtn.innerHTML;
  uploadPreviewBtn.addEventListener("click", async () => {
    if (selectedFiles.length === 0) return;
    hideAlert();
    uploadPreviewBtn.disabled = true;
    uploadPreviewBtn.innerHTML = `<span class="spinner" aria-hidden="true"></span><span>Extracting PDF...</span>`;
    extractionProgressText.textContent = `Uploading & extracting all pages from ${selectedFiles.length} PDF file(s)...`;
    extractionProgress.classList.remove("hidden");

    try {
      let previews = [];
      if (selectedFiles.length === 1) {
        const fd = new FormData();
        fd.append("file", selectedFiles[0]);
        previews = [await request("/admin/upload/preview", { method: "POST", body: fd })];
      } else {
        const fd = new FormData();
        selectedFiles.forEach((f) => fd.append("files", f));
        previews = await request("/admin/upload/pdf", { method: "POST", body: fd });
      }
      extractedBatches = previews;
      renderPreview(previews[0]);
      setSelectedFiles([]);
      showToast(`Extracted ${previews.reduce((s, p) => s + p.totalRows, 0)} total record(s) from ${previews.length} PDF(s).`, "success");
      loadCapabilitiesAndPending();
    } catch (err) {
      showAlert(err.message || "PDF extraction failed.");
    } finally {
      extractionProgress.classList.add("hidden");
      uploadPreviewBtn.disabled = false;
      uploadPreviewBtn.innerHTML = defaultUploadHtml;
    }
  });

  // Apply Column Mapping
  applyMappingBtn.addEventListener("click", async () => {
    if (!currentPreview) return;
    hideAlert();
    const mapping = {};
    mappingGrid.querySelectorAll("select[data-field]").forEach((sel) => {
      const val = Number(sel.value);
      if (val >= 0) mapping[sel.dataset.field] = val;
    });
    applyMappingBtn.disabled = true;
    try {
      const updated = await request("/admin/upload/remap", {
        method: "POST",
        body: { previewToken: currentPreview.previewToken, columnMapping: mapping }
      });
      renderPreview(updated);
      showToast("Column mapping applied and all rows re-validated.", "success", 2500);
    } catch (err) {
      showAlert(err.message || "Unable to re-map columns.");
    } finally {
      applyMappingBtn.disabled = false;
    }
  });

  bulkDuplicateSelect.addEventListener("change", () => {
    editableRows.forEach((r) => {
      if (r.status === "DUPLICATE_IN_DB") r.duplicateAction = bulkDuplicateSelect.value;
    });
    renderPreviewTable();
  });

  removeInvalidBtn.addEventListener("click", () => {
    const before = editableRows.length;
    editableRows = editableRows.filter((r) => r.status !== "INVALID");
    populateFilterDropdowns();
    renderPreviewTable();
    showToast(`Removed ${before - editableRows.length} invalid row(s).`, "info", 2500);
  });

  cancelImportBtn.addEventListener("click", async () => {
    if (currentPreview && currentPreview.previewToken) {
      try {
        await request("/admin/upload/cancel", {
          method: "POST",
          body: { previewToken: currentPreview.previewToken, recordHistory: true }
        });
      } catch (_) {}
    }
    currentPreview = null;
    editableRows = [];
    mappingPanel.classList.add("hidden");
    previewPanel.classList.add("hidden");
    multiBarPanel.classList.add("hidden");
    loadCapabilitiesAndPending();
    showToast("Upload cancelled. No records imported.", "info");
  });

  // Confirmation summary modal before MongoDB write
  confirmImportBtn.addEventListener("click", () => {
    if (!currentPreview || editableRows.length === 0) return;
    const s = getStats();
    confirmSummaryStats.innerHTML = `
      <span class="preview-chip">Total Extracted: ${s.total}</span>
      <span class="preview-chip valid">Valid Records: ${s.valid}</span>
      <span class="preview-chip invalid">Invalid Records: ${s.invalid}</span>
      <span class="preview-chip duplicate">Duplicate Records: ${s.dup}</span>
      <span class="preview-chip selected">Selected Records: ${s.selected}</span>
      <span class="preview-chip valid">Records to Be Imported: ${s.selectedValid}</span>
    `;
    confirmModal.classList.remove("hidden");
  });

  confirmModalClose.addEventListener("click", () => confirmModal.classList.add("hidden"));
  confirmModalCancel.addEventListener("click", () => confirmModal.classList.add("hidden"));

  confirmModalProceed.addEventListener("click", async () => {
    confirmModal.classList.add("hidden");
    if (!currentPreview || editableRows.length === 0) return;
    hideAlert();
    const selectedCount = editableRows.filter((r) => r.included).length;
    confirmImportBtn.disabled = true;
    importProgressText.textContent = `Validating and saving ${selectedCount} selected record(s) to MongoDB...`;
    importProgress.classList.remove("hidden");

    try {
      const result = await request("/admin/upload/confirm", {
        method: "POST",
        body: {
          previewToken: currentPreview.previewToken,
          originalFileName: currentPreview.originalFileName,
          fileType: "PDF",
          fileSizeBytes: currentPreview.fileSizeBytes,
          defaultDuplicateStrategy: bulkDuplicateSelect.value,
          rows: editableRows
        }
      });

      mappingPanel.classList.add("hidden");
      previewPanel.classList.add("hidden");
      extractedBatches = extractedBatches.filter((b) => b.uploadId !== currentPreview.uploadId);
      currentPreview = null;
      editableRows = [];
      renderMultiBatchBar();

      resultMessage.textContent = result.message || "Import finished.";
      resultStatus.textContent = String(result.status || "").replace(/_/g, " ");
      resultStatus.className = `badge ${statusBadgeClass(result.status)}`;
      resultStats.innerHTML = `
        <span class="preview-chip valid">Successfully Imported: ${Number(result.inserted || 0) + Number(result.updated || 0)}</span>
        <span class="preview-chip invalid">Failed: ${result.failed}</span>
        <span class="preview-chip duplicate">Skipped Duplicates: ${result.duplicates}</span>
      `;

      if (result.errors && result.errors.length > 0) {
        resultErrors.innerHTML = `
          <div class="alert alert-warning" style="flex-direction:column;gap:0.4rem;">
            <strong>Import Notes / Errors (${result.errors.length}):</strong>
            <ul style="margin:0;padding-left:1.2rem;font-size:0.84rem;">
              ${result.errors.map((e) => `<li>${escapeHtml(e)}</li>`).join("")}
            </ul>
          </div>
        `;
        resultErrors.classList.remove("hidden");
      } else {
        resultErrors.classList.add("hidden");
      }

      resultPanel.classList.remove("hidden");
      resultPanel.scrollIntoView({ behavior: "smooth", block: "start" });
      loadCapabilitiesAndPending();
      showToast("Import confirmed and saved to MongoDB.", "success");
    } catch (err) {
      showAlert(err.message || "Import failed.");
      confirmImportBtn.disabled = false;
    } finally {
      importProgress.classList.add("hidden");
    }
  });

  uploadAnotherBtn.addEventListener("click", () => {
    resultPanel.classList.add("hidden");
    hideAlert();
    window.scrollTo({ top: 0, behavior: "smooth" });
  });

  window.AdminAuth.requireAdminSession()
    .then(() => {
      loadCapabilitiesAndPending();
      const params = new URLSearchParams(window.location.search);
      if (params.get("resume")) {
        resumeBatch(params.get("resume"));
      }
    })
    .catch(() => {});
})();
