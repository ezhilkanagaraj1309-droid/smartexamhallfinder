/* ==========================================================================
   Smart Exam Seat Finder - Admin Dashboard Controller
   ========================================================================== */

(function () {
  const { request, escapeHtml, formatTimestamp, statusBadgeClass, showToast } = window.SeatFinderAPI;

  const totalRecordsEl = document.getElementById("stat-total-records");
  const totalFilesEl = document.getElementById("stat-total-files");
  const importedRecordsEl = document.getElementById("stat-imported-records");
  const failedRecordsEl = document.getElementById("stat-failed-records");
  const totalExamsEl = document.getElementById("stat-total-exams");

  const chartByHall = document.getElementById("chart-by-hall");
  const chartByBlock = document.getElementById("chart-by-block");
  const chartByExam = document.getElementById("chart-by-exam");

  const recentTbody = document.getElementById("recent-uploads-tbody");
  const alertBox = document.getElementById("dashboard-alert");
  const alertText = document.getElementById("dashboard-alert-text");
  const refreshBtn = document.getElementById("refresh-stats-btn");

  function renderBarChart(container, items, barClass) {
    if (!container) return;
    if (!Array.isArray(items) || items.length === 0) {
      container.innerHTML = `<div class="chart-empty">No seating data uploaded yet.</div>`;
      return;
    }
    const maxCount = Math.max(...items.map((it) => Number(it.count || 0)), 1);
    container.innerHTML = items.map((it) => {
      const count = Number(it.count || 0);
      const pct = Math.max(4, Math.round((count / maxCount) * 100));
      return `
        <div class="chart-row">
          <div class="chart-row-meta">
            <span class="chart-label" title="${escapeHtml(it.label)}">${escapeHtml(it.label)}</span>
            <span class="chart-count">${count.toLocaleString("en-IN")}</span>
          </div>
          <div class="chart-track">
            <div class="chart-bar ${barClass}" style="width:${pct}%"></div>
          </div>
        </div>
      `;
    }).join("");
  }

  async function loadDashboard() {
    alertBox.classList.add("hidden");
    try {
      const stats = await request("/admin/dashboard/statistics", { method: "GET" });
      if (totalRecordsEl) totalRecordsEl.textContent = Number(stats.totalRecords || 0).toLocaleString("en-IN");
      if (totalFilesEl) totalFilesEl.textContent = Number(stats.totalUploadedFiles || 0).toLocaleString("en-IN");
      if (importedRecordsEl) importedRecordsEl.textContent = Number(stats.totalImportedRecords || 0).toLocaleString("en-IN");
      if (failedRecordsEl) failedRecordsEl.textContent = Number(stats.totalFailedRecords || 0).toLocaleString("en-IN");
      if (totalExamsEl) totalExamsEl.textContent = Number(stats.totalExaminations || 0).toLocaleString("en-IN");

      renderBarChart(chartByHall, stats.recordsByHall, "");
      renderBarChart(chartByBlock, stats.recordsByBlock, "chart-bar-teal");
      renderBarChart(chartByExam, stats.recordsByExam, "chart-bar-navy");

      const uploads = Array.isArray(stats.recentUploads) ? stats.recentUploads : [];
      if (uploads.length === 0) {
        recentTbody.innerHTML = `
          <tr>
            <td colspan="8" class="table-empty">
              No PDF files have been uploaded yet. Click <strong>Upload Student Examination Data</strong> to get started.
            </td>
          </tr>
        `;
        return;
      }

      recentTbody.innerHTML = uploads.map((u) => `
        <tr>
          <td><strong>${escapeHtml(u.originalFileName)}</strong></td>
          <td>${escapeHtml(u.uploadedBy || "—")}</td>
          <td>${escapeHtml(formatTimestamp(u.uploadTimestamp))}</td>
          <td>${Number(u.totalExtractedRecords || 0)}</td>
          <td>${Number((u.successfulRecords || 0) + (u.updatedRecords || 0))}</td>
          <td>${Number(u.duplicateRecords || 0)}</td>
          <td>${Number(u.failedRecords || 0)}</td>
          <td><span class="badge ${statusBadgeClass(u.status)}">${escapeHtml(String(u.status || "").replace(/_/g, " "))}</span></td>
        </tr>
      `).join("");
    } catch (err) {
      if (err.status !== 401) {
        alertText.textContent = err.message || "Unable to load dashboard statistics. Please verify MongoDB is running.";
        alertBox.classList.remove("hidden");
      }
    }
  }

  if (refreshBtn) {
    refreshBtn.addEventListener("click", async () => {
      refreshBtn.disabled = true;
      await loadDashboard();
      showToast("Dashboard statistics refreshed.", "success", 2500);
      refreshBtn.disabled = false;
    });
  }

  window.AdminAuth.requireAdminSession()
    .then(loadDashboard)
    .catch(() => {
      // Redirect handled by api.js
    });
})();
