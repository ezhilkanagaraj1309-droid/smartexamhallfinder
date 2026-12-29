/* ==========================================================================
   Smart Exam Seat Finder - View Uploaded Records Controller
   ========================================================================== */

(function () {
  const { request, escapeHtml, formatDateDisplay, formatTimestamp, showToast } = window.SeatFinderAPI;

  const batchBanner = document.getElementById("batch-filter-banner");
  const batchText = document.getElementById("batch-filter-text");

  const filterForm = document.getElementById("records-filter-form");
  const filterNameInput = document.getElementById("filter-student-name");
  const filterRegInput = document.getElementById("filter-register-no");
  const filterExamSelect = document.getElementById("filter-exam-name");
  const filterSubjectInput = document.getElementById("filter-subject");
  const filterDateInput = document.getElementById("filter-exam-date");
  const filterHallSelect = document.getElementById("filter-hall");
  const filterBlockSelect = document.getElementById("filter-block");
  const resetFiltersBtn = document.getElementById("reset-filters-btn");
  const refreshRecordsBtn = document.getElementById("refresh-records-btn");

  const recordsTotalLabel = document.getElementById("records-total-label");
  const recordsTbody = document.getElementById("records-tbody");
  const recordsPagination = document.getElementById("records-pagination");

  // Modals
  const viewModal = document.getElementById("view-modal");
  const viewModalBody = document.getElementById("view-modal-body");
  const viewModalClose = document.getElementById("view-modal-close");
  const viewModalOk = document.getElementById("view-modal-ok");

  const editModal = document.getElementById("edit-modal");
  const editModalClose = document.getElementById("edit-modal-close");
  const editCancelBtn = document.getElementById("edit-cancel-btn");
  const editForm = document.getElementById("edit-record-form");
  const editError = document.getElementById("edit-modal-error");
  const editSaveBtn = document.getElementById("edit-save-btn");

  const deleteModal = document.getElementById("delete-modal");
  const deleteModalClose = document.getElementById("delete-modal-close");
  const deleteCancelBtn = document.getElementById("delete-cancel-btn");
  const deleteConfirmBtn = document.getElementById("delete-confirm-btn");
  const deleteModalText = document.getElementById("delete-modal-text");

  let recordsPage = 0;
  const recordsSize = 20;
  let activeBatchId = new URLSearchParams(window.location.search).get("batchId") || "";
  let currentRecordsMap = new Map();
  let pendingDeleteId = null;

  function showBatchBanner() {
    if (activeBatchId) {
      batchText.textContent = `Showing records imported from upload batch: ${activeBatchId}`;
      batchBanner.classList.remove("hidden");
    } else {
      batchBanner.classList.add("hidden");
    }
  }

  async function loadFilterOptions() {
    try {
      const filters = await request("/admin/exams/filters", { method: "GET" });
      const fill = (el, values, placeholder) => {
        const prev = el.value;
        el.innerHTML = `<option value="">${placeholder}</option>` +
          (values || []).map((v) => `<option value="${escapeHtml(v)}">${escapeHtml(v)}</option>`).join("");
        el.value = prev;
      };
      fill(filterExamSelect, filters.examNames, "All Examinations");
      fill(filterHallSelect, filters.halls, "All Halls");
      fill(filterBlockSelect, filters.blocks, "All Blocks");
    } catch (_) {}
  }

  function renderPagination(pageData) {
    const total = pageData.totalElements || 0;
    const totalPages = pageData.totalPages || 0;
    const current = pageData.page || 0;
    if (total === 0) {
      recordsPagination.innerHTML = `<span>Showing 0 entries</span>`;
      return;
    }
    const start = current * pageData.size + 1;
    const end = Math.min((current + 1) * pageData.size, total);
    recordsPagination.innerHTML = `
      <span>Showing <strong>${start}–${end}</strong> of <strong>${total}</strong> record(s) (Page ${current + 1} of ${totalPages})</span>
      <div class="pagination-controls">
        <button type="button" class="btn btn-secondary btn-sm page-prev-btn" ${pageData.first ? "disabled" : ""}>Previous</button>
        <button type="button" class="btn btn-secondary btn-sm page-next-btn" ${pageData.last ? "disabled" : ""}>Next</button>
      </div>
    `;
    const prev = recordsPagination.querySelector(".page-prev-btn");
    const next = recordsPagination.querySelector(".page-next-btn");
    if (prev) prev.addEventListener("click", () => loadRecords(current - 1));
    if (next) next.addEventListener("click", () => loadRecords(current + 1));
  }

  async function loadRecords(page = 0) {
    recordsPage = Math.max(0, page);
    const params = new URLSearchParams({ page: String(recordsPage), size: String(recordsSize) });
    if (filterNameInput.value.trim()) params.set("studentName", filterNameInput.value.trim());
    if (filterRegInput.value.trim()) params.set("registerNo", filterRegInput.value.trim());
    if (filterExamSelect.value) params.set("examName", filterExamSelect.value);
    if (filterSubjectInput.value.trim()) params.set("subject", filterSubjectInput.value.trim());
    if (filterDateInput.value) params.set("examDate", filterDateInput.value);
    if (filterHallSelect.value) params.set("hallNumber", filterHallSelect.value);
    if (filterBlockSelect.value) params.set("block", filterBlockSelect.value);
    if (activeBatchId) params.set("uploadBatchId", activeBatchId);

    try {
      const data = await request(`/admin/exams?${params.toString()}`, { method: "GET" });
      currentRecordsMap = new Map();
      const rows = data.content || [];
      recordsTotalLabel.textContent = `${data.totalElements} record(s) found.`;

      if (rows.length === 0) {
        recordsTbody.innerHTML = `<tr><td colspan="15" class="table-empty">No examination records match your criteria. Upload a PDF to import seating records.</td></tr>`;
        renderPagination(data);
        return;
      }

      recordsTbody.innerHTML = rows.map((r) => {
        currentRecordsMap.set(r.id, r);
        return `
          <tr>
            <td><strong>${escapeHtml(r.studentName || "—")}</strong></td>
            <td><strong>${escapeHtml(r.registerNo)}</strong></td>
            <td>${escapeHtml(r.examName || "—")}</td>
            <td>${escapeHtml(r.subjectName || "—")}</td>
            <td>${escapeHtml(r.subjectCode || "—")}</td>
            <td>${escapeHtml(formatDateDisplay(r.examDate))}</td>
            <td>${escapeHtml(r.examDay || "—")}</td>
            <td>${r.session ? `<span class="badge badge-info">${escapeHtml(r.session)}</span>` : "—"}</td>
            <td>${escapeHtml(r.startTime || "—")}</td>
            <td>${escapeHtml(r.endTime || "—")}</td>
            <td><strong>${escapeHtml(r.hallNumber || "—")}</strong></td>
            <td>${escapeHtml(r.floor || "—")}</td>
            <td>${escapeHtml(r.block || "—")}</td>
            <td><strong>${escapeHtml(r.seatNumber || "—")}</strong></td>
            <td>
              <div class="action-group">
                <button type="button" class="btn btn-ghost btn-sm view-record-btn" data-id="${escapeHtml(r.id)}">View</button>
                <button type="button" class="btn btn-secondary btn-sm edit-record-btn" data-id="${escapeHtml(r.id)}">Edit</button>
                <button type="button" class="btn btn-danger-outline btn-sm delete-record-btn" data-id="${escapeHtml(r.id)}">Delete</button>
              </div>
            </td>
          </tr>
        `;
      }).join("");

      recordsTbody.querySelectorAll(".view-record-btn").forEach((b) => b.addEventListener("click", () => openViewModal(b.dataset.id)));
      recordsTbody.querySelectorAll(".edit-record-btn").forEach((b) => b.addEventListener("click", () => openEditModal(b.dataset.id)));
      recordsTbody.querySelectorAll(".delete-record-btn").forEach((b) => b.addEventListener("click", () => openDeleteModal(b.dataset.id)));

      renderPagination(data);
    } catch (err) {
      if (err.status !== 401) {
        recordsTbody.innerHTML = `<tr><td colspan="15" class="table-empty">${escapeHtml(err.message)}</td></tr>`;
      }
    }
  }

  function openViewModal(id) {
    const r = currentRecordsMap.get(id);
    if (!r) return;
    const item = (label, val) => `<div><div class="detail-label">${escapeHtml(label)}</div><div class="detail-value">${escapeHtml(val || "Not Available")}</div></div>`;
    viewModalBody.innerHTML = `
      <div class="edit-form-grid">
        ${item("Student Name", r.studentName)}
        ${item("Register Number", r.registerNo)}
        ${item("Examination Name", r.examName)}
        ${item("Subject Name", r.subjectName)}
        ${item("Subject Code", r.subjectCode)}
        ${item("Examination Date", formatDateDisplay(r.examDate))}
        ${item("Day", r.examDay)}
        ${item("Session", r.session)}
        ${item("Start Time", r.startTime)}
        ${item("End Time", r.endTime)}
        ${item("Hall Number", r.hallNumber)}
        ${item("Floor", r.floor)}
        ${item("Block", r.block)}
        ${item("Seat Number", r.seatNumber)}
        ${item("Upload Batch ID", r.uploadBatchId)}
        ${item("Last Updated", formatTimestamp(r.updatedAt))}
      </div>
    `;
    viewModal.classList.remove("hidden");
  }

  function openEditModal(id) {
    const r = currentRecordsMap.get(id);
    if (!r) return;
    editError.classList.add("hidden");
    document.getElementById("edit-id").value = r.id;
    document.getElementById("edit-student-name").value = r.studentName || "";
    document.getElementById("edit-register-no").value = r.registerNo || "";
    document.getElementById("edit-exam-name").value = r.examName || "";
    document.getElementById("edit-subject-name").value = r.subjectName || "";
    document.getElementById("edit-subject-code").value = r.subjectCode || "";
    document.getElementById("edit-exam-date").value = r.examDate || "";
    document.getElementById("edit-session").value = r.session || "";
    document.getElementById("edit-start-time").value = r.startTime || "";
    document.getElementById("edit-end-time").value = r.endTime || "";
    document.getElementById("edit-hall").value = r.hallNumber || "";
    document.getElementById("edit-floor").value = r.floor || "";
    document.getElementById("edit-block").value = r.block || "";
    document.getElementById("edit-seat").value = r.seatNumber || "";
    editModal.classList.remove("hidden");
  }

  function openDeleteModal(id) {
    const r = currentRecordsMap.get(id);
    if (!r) return;
    pendingDeleteId = id;
    deleteModalText.textContent = `Permanently delete the seating record for ${r.studentName || "Unknown"} (${r.registerNo}) — ${r.examName} / ${r.subjectCode || ""} on ${formatDateDisplay(r.examDate)} (Hall ${r.hallNumber}, Seat ${r.seatNumber})? This will immediately remove it from Student Seat Finder and be recorded in the audit log.`;
    deleteModal.classList.remove("hidden");
  }

  // Events
  viewModalClose.addEventListener("click", () => viewModal.classList.add("hidden"));
  viewModalOk.addEventListener("click", () => viewModal.classList.add("hidden"));
  editModalClose.addEventListener("click", () => editModal.classList.add("hidden"));
  editCancelBtn.addEventListener("click", () => editModal.classList.add("hidden"));
  deleteModalClose.addEventListener("click", () => deleteModal.classList.add("hidden"));
  deleteCancelBtn.addEventListener("click", () => deleteModal.classList.add("hidden"));

  filterForm.addEventListener("submit", (e) => { e.preventDefault(); loadRecords(0); });
  resetFiltersBtn.addEventListener("click", () => {
    filterNameInput.value = "";
    filterRegInput.value = "";
    filterExamSelect.value = "";
    filterSubjectInput.value = "";
    filterDateInput.value = "";
    filterHallSelect.value = "";
    filterBlockSelect.value = "";
    loadRecords(0);
  });
  refreshRecordsBtn.addEventListener("click", () => { loadFilterOptions(); loadRecords(recordsPage); showToast("Records refreshed.", "info", 2000); });

  editForm.addEventListener("submit", async (e) => {
    e.preventDefault();
    editError.classList.add("hidden");
    const id = document.getElementById("edit-id").value;
    editSaveBtn.disabled = true;
    try {
      await request(`/admin/exams/${encodeURIComponent(id)}`, {
        method: "PUT",
        body: {
          studentName: document.getElementById("edit-student-name").value.trim(),
          registerNo: document.getElementById("edit-register-no").value.trim(),
          examName: document.getElementById("edit-exam-name").value.trim(),
          subjectName: document.getElementById("edit-subject-name").value.trim(),
          subjectCode: document.getElementById("edit-subject-code").value.trim(),
          examDate: document.getElementById("edit-exam-date").value.trim(),
          session: document.getElementById("edit-session").value || null,
          startTime: document.getElementById("edit-start-time").value.trim() || null,
          endTime: document.getElementById("edit-end-time").value.trim() || null,
          hallNumber: document.getElementById("edit-hall").value.trim(),
          floor: document.getElementById("edit-floor").value.trim() || null,
          block: document.getElementById("edit-block").value.trim() || null,
          seatNumber: document.getElementById("edit-seat").value.trim()
        }
      });
      editModal.classList.add("hidden");
      showToast("Record updated in MongoDB.", "success");
      loadFilterOptions();
      loadRecords(recordsPage);
    } catch (err) {
      editError.textContent = err.message || "Unable to update record.";
      editError.classList.remove("hidden");
    } finally {
      editSaveBtn.disabled = false;
    }
  });

  deleteConfirmBtn.addEventListener("click", async () => {
    if (!pendingDeleteId) return;
    deleteConfirmBtn.disabled = true;
    try {
      await request(`/admin/exams/${encodeURIComponent(pendingDeleteId)}`, { method: "DELETE" });
      deleteModal.classList.add("hidden");
      pendingDeleteId = null;
      showToast("Record permanently deleted from MongoDB.", "success");
      loadFilterOptions();
      loadRecords(recordsPage);
    } catch (err) {
      showToast(err.message || "Unable to delete record.", "error");
    } finally {
      deleteConfirmBtn.disabled = false;
    }
  });

  window.AdminAuth.requireAdminSession()
    .then(() => {
      showBatchBanner();
      loadFilterOptions();
      loadRecords(0);
    })
    .catch(() => {});
})();
