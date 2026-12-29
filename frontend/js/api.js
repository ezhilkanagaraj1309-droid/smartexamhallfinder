/* ==========================================================================
   Smart Exam Seat Finder - Shared API & UI Utilities
   ========================================================================== */

(function () {
  const API_BASE = "/api";

  function getCookie(name) {
    const prefix = `${name}=`;
    const parts = document.cookie ? document.cookie.split(";") : [];
    for (const part of parts) {
      const trimmed = part.trim();
      if (trimmed.startsWith(prefix)) {
        return decodeURIComponent(trimmed.substring(prefix.length));
      }
    }
    return null;
  }

  async function ensureCsrfToken() {
    let token = getCookie("XSRF-TOKEN");
    if (token) {
      return token;
    }
    try {
      const res = await fetch(`${API_BASE}/auth/csrf`, {
        method: "GET",
        credentials: "same-origin",
        headers: { Accept: "application/json" }
      });
      if (res.ok) {
        const data = await res.json();
        return getCookie("XSRF-TOKEN") || data.token || null;
      }
    } catch (_) {
      // Let calling request handle connectivity error
    }
    return null;
  }

  async function request(path, options = {}) {
    const method = (options.method || "GET").toUpperCase();
    const isUnsafe = !["GET", "HEAD", "OPTIONS", "TRACE"].includes(method);
    const headers = Object.assign({ Accept: "application/json" }, options.headers || {});

    if (options.body && !(options.body instanceof FormData) && !headers["Content-Type"]) {
      headers["Content-Type"] = "application/json";
    }

    if (isUnsafe && !path.startsWith("/student/")) {
      const csrf = await ensureCsrfToken();
      if (csrf) {
        headers["X-XSRF-TOKEN"] = csrf;
      }
    }

    const fetchOptions = {
      method,
      headers,
      credentials: "same-origin"
    };

    if (options.body !== undefined) {
      fetchOptions.body = options.body instanceof FormData
        ? options.body
        : (typeof options.body === "string" ? options.body : JSON.stringify(options.body));
    }

    const response = await fetch(`${API_BASE}${path}`, fetchOptions);
    const contentType = response.headers.get("content-type") || "";
    const isJson = contentType.includes("application/json");
    const payload = isJson ? await response.json().catch(() => null) : null;

    if (!response.ok) {
      const error = new Error(
        (payload && payload.message) || `Request failed with status ${response.status}.`
      );
      error.status = response.status;
      error.code = payload && payload.code ? payload.code : "HTTP_ERROR";
      error.details = payload && Array.isArray(payload.details) ? payload.details : [];
      if (response.status === 401 && options.redirectOnUnauthorized !== false) {
        window.location.href = "/admin/login?unauthorized=true";
      }
      throw error;
    }

    return payload;
  }

  function escapeHtml(value) {
    if (value === null || value === undefined) {
      return "";
    }
    return String(value)
      .replace(/&/g, "&amp;")
      .replace(/</g, "&lt;")
      .replace(/>/g, "&gt;")
      .replace(/"/g, "&quot;")
      .replace(/'/g, "&#39;");
  }

  function formatFileSize(bytes) {
    const n = Number(bytes) || 0;
    if (n < 1024) return `${n} B`;
    if (n < 1024 * 1024) return `${(n / 1024).toFixed(1)} KB`;
    return `${(n / (1024 * 1024)).toFixed(2)} MB`;
  }

  function formatDateDisplay(isoDate) {
    if (!isoDate) return "";
    const parts = String(isoDate).split("-");
    if (parts.length !== 3) return isoDate;
    const date = new Date(Number(parts[0]), Number(parts[1]) - 1, Number(parts[2]));
    if (Number.isNaN(date.getTime())) return isoDate;
    return date.toLocaleDateString("en-IN", {
      day: "2-digit",
      month: "short",
      year: "numeric"
    });
  }

  function formatTimestamp(isoInstant) {
    if (!isoInstant) return "—";
    const date = new Date(isoInstant);
    if (Number.isNaN(date.getTime())) return String(isoInstant);
    return date.toLocaleString("en-IN", {
      day: "2-digit",
      month: "short",
      year: "numeric",
      hour: "2-digit",
      minute: "2-digit"
    });
  }

  function statusBadgeClass(status) {
    const s = String(status || "").toUpperCase();
    if (["COMPLETED", "VALID", "EXTRACTED"].includes(s)) return "badge-success";
    if (["PARTIAL", "COMPLETED_WITH_ERRORS", "WARNING", "DUPLICATE_IN_DB", "UPLOADED", "PROCESSING"].includes(s)) return "badge-warning";
    if (["FAILED", "INVALID", "DELETED"].includes(s)) return "badge-error";
    if (["DUPLICATE_IN_FILE"].includes(s)) return "badge-info";
    return "badge-neutral";
  }

  function showToast(message, type = "info", durationMs = 4000) {
    let container = document.getElementById("toast-container");
    if (!container) {
      container = document.createElement("div");
      container.id = "toast-container";
      container.className = "toast-container";
      document.body.appendChild(container);
    }
    const toast = document.createElement("div");
    toast.className = `toast toast-${type}`;
    toast.textContent = message;
    container.appendChild(toast);
    setTimeout(() => {
      toast.style.opacity = "0";
      toast.style.transition = "opacity 0.25s ease";
      setTimeout(() => toast.remove(), 260);
    }, durationMs);
  }

  window.SeatFinderAPI = {
    API_BASE,
    request,
    ensureCsrfToken,
    escapeHtml,
    formatFileSize,
    formatDateDisplay,
    formatTimestamp,
    statusBadgeClass,
    showToast
  };
})();
