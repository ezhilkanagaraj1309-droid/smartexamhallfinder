/* ==========================================================================
   Smart Exam Seat Finder - Authentication & Admin Shell Helper
   ========================================================================== */

(function () {
  const { request, ensureCsrfToken } = window.SeatFinderAPI;

  const loginForm = document.getElementById("admin-login-form");

  // --- Admin Login Page ---
  if (loginForm) {
    const emailInput = document.getElementById("login-email");
    const passwordInput = document.getElementById("login-password");
    const toggleBtn = document.getElementById("toggle-password-btn");
    const eyeIcon = document.getElementById("eye-icon");
    const submitBtn = document.getElementById("login-submit-btn");
    const alertBox = document.getElementById("login-alert");
    const alertText = document.getElementById("login-alert-text");

    const showAlert = (msg) => {
      alertText.textContent = msg;
      alertBox.classList.remove("hidden");
    };

    const hideAlert = () => {
      alertBox.classList.add("hidden");
      alertText.textContent = "";
    };

    // Prime CSRF cookie on page load
    ensureCsrfToken();

    // Check if redirected from a protected page
    const params = new URLSearchParams(window.location.search);
    if (params.get("unauthorized") === "true") {
      showAlert("Access denied. Please log in as an administrator.");
    }

    // If already authenticated, redirect to dashboard
    request("/admin/me", { method: "GET", redirectOnUnauthorized: false })
      .then(() => {
        window.location.href = "/admin/dashboard";
      })
      .catch(() => {
        // Expected when not logged in
      });

    if (toggleBtn && passwordInput && eyeIcon) {
      toggleBtn.addEventListener("click", () => {
        const isPassword = passwordInput.type === "password";
        passwordInput.type = isPassword ? "text" : "password";
        toggleBtn.setAttribute("aria-pressed", String(isPassword));
        toggleBtn.setAttribute("aria-label", isPassword ? "Hide password" : "Show password");
        eyeIcon.innerHTML = isPassword
          ? `<path d="M17.94 17.94A10.07 10.07 0 0 1 12 20c-7 0-11-8-11-8a18.45 18.45 0 0 1 5.06-5.94M9.9 4.24A9.12 9.12 0 0 1 12 4c7 0 11 8 11 8a18.5 18.5 0 0 1-2.16 3.19m-6.72-1.07a3 3 0 1 1-4.24-4.24"></path><line x1="1" y1="1" x2="23" y2="23"></line>`
          : `<path d="M1 12s4-8 11-8 11 8 11 8-4 8-11 8-11-8-11-8z"></path><circle cx="12" cy="12" r="3"></circle>`;
      });
    }

    const defaultBtnHtml = submitBtn.innerHTML;

    loginForm.addEventListener("submit", async (event) => {
      event.preventDefault();
      hideAlert();

      const email = emailInput.value.trim();
      const password = passwordInput.value;

      if (!email) {
        showAlert("Please enter your administrator email address.");
        emailInput.focus();
        return;
      }
      if (!password) {
        showAlert("Please enter your password.");
        passwordInput.focus();
        return;
      }

      submitBtn.disabled = true;
      submitBtn.innerHTML = `<span class="spinner" aria-hidden="true"></span><span>Signing In...</span>`;

      try {
        await request("/admin/login", {
          method: "POST",
          body: { email, password },
          redirectOnUnauthorized: false
        });
        window.location.href = "/admin/dashboard";
      } catch (err) {
        if (err.status === 401) {
          showAlert("Invalid email or password.");
        } else if (err.status === 429) {
          showAlert(err.message);
        } else {
          showAlert(err.message || "Unable to sign in right now. Please try again.");
        }
        submitBtn.disabled = false;
        submitBtn.innerHTML = defaultBtnHtml;
      }
    });
  }

  // --- Shared Admin Shell Utilities ---
  function initAdminShell() {
    const mobileBtn = document.getElementById("mobile-menu-btn");
    const sidebar = document.getElementById("sidebar");
    const backdrop = document.getElementById("sidebar-backdrop");
    const logoutBtn = document.getElementById("logout-btn");

    if (mobileBtn && sidebar && backdrop) {
      const close = () => {
        sidebar.classList.remove("open");
        backdrop.classList.remove("open");
      };
      mobileBtn.addEventListener("click", () => {
        sidebar.classList.toggle("open");
        backdrop.classList.toggle("open");
      });
      backdrop.addEventListener("click", close);
    }

    if (logoutBtn) {
      logoutBtn.addEventListener("click", async () => {
        logoutBtn.disabled = true;
        try {
          await request("/admin/logout", { method: "POST", redirectOnUnauthorized: false });
        } catch (_) {
          // Proceed to login even if session already expired
        }
        window.location.href = "/admin/login";
      });
    }
  }

  async function requireAdminSession() {
    initAdminShell();
    const profile = await request("/admin/me", { method: "GET", redirectOnUnauthorized: true });
    const emailEl = document.getElementById("admin-email-display");
    const avatarEl = document.getElementById("admin-avatar");
    if (emailEl && profile && profile.email) {
      emailEl.textContent = profile.email;
    }
    if (avatarEl && profile && profile.email) {
      avatarEl.textContent = profile.email.charAt(0).toUpperCase();
    }
    return profile;
  }

  window.AdminAuth = {
    requireAdminSession,
    initAdminShell
  };
})();
