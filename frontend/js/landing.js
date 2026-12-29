/* ==========================================================================
   Smart Exam Seat Finder - Landing Page Typing Animation
   ========================================================================== */

(function () {
  const target = document.getElementById("typing-text");
  const cursor = document.getElementById("typing-cursor");
  if (!target) {
    return;
  }

  const fullText = "SMART EXAM SEAT FINDER";
  const prefersReduced = window.matchMedia && window.matchMedia("(prefers-reduced-motion: reduce)").matches;

  if (prefersReduced) {
    target.textContent = fullText;
    if (cursor) cursor.classList.add("done");
    return;
  }

  target.textContent = "";
  let index = 0;

  function typeNext() {
    if (index < fullText.length) {
      target.textContent += fullText.charAt(index);
      index++;
      const ch = fullText.charAt(index - 1);
      const delay = ch === " " ? 95 : 62;
      setTimeout(typeNext, delay);
    } else if (cursor) {
      setTimeout(() => cursor.classList.add("done"), 1400);
    }
  }

  setTimeout(typeNext, 220);
})();
