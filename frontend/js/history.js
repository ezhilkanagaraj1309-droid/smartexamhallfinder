/* ==========================================================================
   Smart Exam Seat Finder - History Module Controller
   ========================================================================== */

(function () {
  const { request, escapeHtml, formatTimestamp, formatFileSize, statusBadgeClass, showToast } = window.SeatFinderAPI;

  const historyTbody = document.getElementById("history-tbody");
  const historyPagination = document.getElementById("history-pagination");
  const refreshBtn = document.getElementById("refresh-history-btn");

  const detailModal = document.getElementById("history-detail-modal");
  const detailBody = document.getElementById("history-detail-body");
  const detailClose = document.getElementById("history-detail-close");
  const detailOk = document.getElementById("history-detail-ok");

  const deleteModal = document.getElementById("history-delete-modal");
  const deleteFilenameEl = document.getElementById("history-delete-filename");
  const deleteClose = document.getElementById("history-delete-close");
  const deleteCancel = document.getElementById("history-delete-cancel");
  const deleteOnlyBtn = document.getElementById("history-delete-only-btn");
  const deleteAllBtn = document.getElementById("history-delete-all-btn");

  let currentPage = 0;
  const pageSize = 10;
  let pendingDeleteBatch = null;

  async function loadHistory(page = 0) {
    currentPage = Math.max(0, page);
    try {
      const data = await request(`/admin/upload/history?page=${currentPage}&size=${pageSize}`, { method: "GET" });
      const rows = data.content || [];

      if (rows.length === 0) {
        historyTbody.innerHTML = `<tr><td colspan="13" class="table-empty">No PDF upload history found yet.</td></tr>`;
        historyPagination.innerHTML = `<span>Showing 0 entries</span>`;
        return;
      }

      historyTbody.innerHTML = rows.map((h) => {
        const importedTotal = Number(h.successfulRecords || 0) + Number(h.updatedRecords || 0);
        const resumeBtn = h.status === "UPLOADED"
          ? `<a href="/admin/upload?resume=${encodeURIComponent(h.id)}" class="btn btn-teal btn-sm">Resume</a>`
          : "";
        const pdfBtns = h.hasStoredFile
          ? `<a href="/api/admin/upload/${encodeURIComponent(h.id)}/pdf" target="_blank" rel="noopener" class="btn btn-ghost btn-sm">PDF</a>
             <a href="/api/admin/upload/${encodeURIComponent(h.id)}/pdf?download=true" class="btn btn-ghost btn-sm">Download</a>`
          : "";

        return `
          <tr>
            <td><strong>${escapeHtml(h.originalFileName)}</strong><div class="form-hint">${formatFileSize(h.fileSizeBytes)}${h.pageCount ? ` • ${h.pageCount} page(s)` : ""}</div></td>
            <td><span class="badge badge-neutral">${escapeHtml(h.fileType || "PDF")}</span></td>
            <td>${escapeHtml(formatTimestamp(h.uploadTimestamp))}</td>
            <td>${escapeHtml(h.uploadedBy || "—")}</td>
            <td><span class="badge ${statusBadgeClass(h.extractionStatus)}">${escapeHtml(String(h.extractionStatus || "—").replace(/_/g, " "))}</span></td>
            <td>${Number(h.totalExtractedRecords || 0)}</td>
            <td>${Number(h.validRecords || 0)}</td>
            <td>${Number(h.invalidRecords || 0)}</td>
            <td><strong>${importedTotal}</strong></td>
            <td>${Number(h.failedRecords || 0)}</td>
            <td>${Number(h.duplicateRecords || 0)}</td>
            <td><span class="badge ${statusBadgeClass(h.status)}">${escapeHtml(String(h.status || "").replace(/_/g, " "))}</span></td>
            <td>
              <div class="action-group" style="flex-wrap:wrap;">
                <button type="button" class="btn btn-secondary btn-sm detail-btn" data-id="${escapeHtml(h.id)}">Details</button>
                <a href="/admin/records?batchId=${encodeURIComponent(h.id)}" class="btn btn-primary btn-sm">Records</a>
                ${resumeBtn}
                ${pdfBtns}
                <button type="button" class="btn btn-danger-outline btn-sm delete-btn" data-id="${escapeHtml(h.id)}" data-name="${escapeHtml(h.originalFileName)}">Delete</button>
              </div>
            </td>
          </tr>
        `;
      }).join("");

      historyTbody.querySelectorAll(".detail-btn").forEach((b) => b.addEventListener("click", () => openDetails(b.dataset.id)));
      historyTbody.querySelectorAll(".delete-btn").forEach((b) => b.addEventListener("click", () => openDeleteModal(b.dataset.id, b.dataset.name)));

      const total = data.totalElements || 0;
      const totalPages = data.totalPages || 0;
      const start = currentPage * data.size + 1;
      const end = Math.min((currentPage + 1) * data.size, total);
      historyPagination.innerHTML = `
        <span>Showing <strong>${start}–${end}</strong> of <strong>${total}</strong> batch(es) (Page ${currentPage + 1} of ${totalPages})</span>
        <div class="pagination-controls">
          <button type="button" id="hist-prev" class="btn btn-secondary btn-sm" ${data.first ? "disabled" : ""}>Previous</button>
          <button type="button" id="hist-next" class="btn btn-secondary btn-sm" ${data.last ? "disabled" : ""}>Next</button>
        </div>
      `;
      document.getElementById("hist-prev").addEventListener("click", () => loadHistory(currentPage - 1));
      document.getElementById("hist-next").addEventListener("click", () => loadHistory(currentPage + 1));
    } catch (err) {
      if (err.status !== 401) {
        historyTbody.innerHTML = `<tr><td colspan="13" class="table-empty">${escapeHtml(err.message)}</td></tr>`;
      }
    }
  }

  async function openDetails(uploadId) {
    try {
      const h = await request(`/admin/upload/${encodeURIComponent(uploadId)}`, { method: "GET" });
      const errorsHtml = h.errors && h.errors.length > 0
        ? `<div style="margin-top:1rem;"><strong>Warnings / Errors (${h.errors.length}):</strong><ul style="margin:0.4rem 0 0;padding-left:1.2rem;font-size:0.84rem;color:var(--text-secondary);">${h.errors.map((e) => `<li>${escapeHtml(e)}</li>`).join("")}</ul></div>`
        : "";
      const auditHtml = h.auditLogs && h.auditLogs.length > 0
        ? `<div style="margin-top:1rem;"><strong>Audit Log:</strong><pre class="raw-text-box" style="margin-top:0.4rem;">${escapeHtml(h.auditLogs.join("\n"))}</pre></div>`
        : "";

      detailBody.innerHTML = `
        <div class="edit-form-grid" style="margin-bottom:1rem;">
          <div><div class="detail-label">Original PDF</div><div class="detail-value">${escapeHtml(h.originalFileName)}</div></div>
          <div><div class="detail-label">Batch Status</div><div><span class="badge ${statusBadgeClass(h.status)}">${escapeHtml(String(h.status || "").replace(/_/g, " "))}</span></div></div>
          <div><div class="detail-label">Uploaded By</div><div class="detail-value">${escapeHtml(h.uploadedBy || "—")}</div></div>
          <div><div class="detail-label">Timestamp</div><div class="detail-value">${escapeHtml(formatTimestamp(h.uploadTimestamp))}</div></div>
          <div><div class="detail-label">File Size / Pages</div><div class="detail-value">${formatFileSize(h.fileSizeBytes)} / ${h.pageCount || 1} page(s)</div></div>
          <div><div class="detail-label">Batch ID</div><div class="detail-value" style="font-size:0.78rem;word-break:break-all;">${escapeHtml(h.id)}</div></div>
        </div>
        <div class="preview-stats-bar">
          <span class="preview-chip">Extracted: ${h.totalExtractedRecords}</span>
          <span class="preview-chip valid">Valid: ${h.validRecords || 0}</span>
          <span class="preview-chip invalid">Invalid: ${h.invalidRecords || 0}</span>
          <span class="preview-chip valid">Imported: ${Number(h.successfulRecords || 0) + Number(h.updatedRecords || 0)}</span>
          <span class="preview-chip duplicate">Duplicates: ${h.duplicateRecords}</span>
          <span class="preview-chip invalid">Failed: ${h.failedRecords}</span>
        </div>
        ${h.notes ? `<p style="font-size:0.9rem;color:var(--text-secondary);">${escapeHtml(h.notes)}</p>` : ""}
        ${errorsHtml}
        ${auditHtml}
      `;
      detailModal.classList.remove("hidden");
    } catch (err) {
      showToast(err.message || "Unable to load history details.", "error");
    }
  }

  function openDeleteModal(id, name) {
    pendingDeleteBatch = { id, name };
    deleteFilenameEl.textContent = `Selected PDF batch: ${name}`;
    deleteModal.classList.remove("hidden");
  }

  async function executeDelete(deleteRecords) {
    if (!pendingDeleteBatch) return;
    deleteOnlyBtn.disabled = true;
    deleteAllBtn.disabled = true;
    try {
      const res = await request(
        `/admin/upload/${encodeURIComponent(pendingDeleteBatch.id)}?deleteRecords=${deleteRecords}`,
        { method: "DELETE" }
      );
      deleteModal.classList.add("hidden");
      pendingDeleteBatch = null;
      showToast(res.message || "Deleted successfully.", "success", 4000);
      loadHistory(currentPage);
    } catch (err) {
      showToast(err.message || "Deletion failed.", "error");
    } finally {
      deleteOnlyBtn.disabled = false;
      deleteAllBtn.disabled = false;
    }
  }

  refreshBtn.addEventListener("click", () => { loadHistory(currentPage); showToast("History refreshed.", "info", 2000); });
  detailClose.addEventListener("click", () => detailModal.classList.add("hidden"));
  detailOk.addEventListener("click", () => detailModal.classList.add("hidden"));
  deleteClose.addEventListener("click", () => deleteModal.classList.add("hidden"));
  deleteCancel.addEventListener("click", () => deleteModal.classList.add("hidden"));
  deleteOnlyBtn.addEventListener("click", () => executeDelete(false));
  deleteAllBtn.addEventListener("click", () => executeDelete(true));

  window.AdminAuth.requireAdminSession()
    .then(() => loadHistory(0))
    .catch(() => {});
})();
