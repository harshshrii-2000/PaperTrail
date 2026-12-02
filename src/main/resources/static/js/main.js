/* PaperTrail 3D — interactions (vanilla JS) */
(function () {
  "use strict";
  const $ = (s, c) => (c || document).querySelector(s);
  const $$ = (s, c) => Array.from((c || document).querySelectorAll(s));
  const fine = window.matchMedia("(pointer:fine)").matches;
  const reduced = window.matchMedia("(prefers-reduced-motion: reduce)").matches;

  /* ---- smooth scroll (Lenis, optional) ---- */
  let lenis = null;
  try {
    if (!reduced && typeof Lenis !== "undefined") {
      lenis = new Lenis({ duration: 1.15, smoothWheel: true });
      const raf = (t) => { lenis.raf(t); requestAnimationFrame(raf); };
      requestAnimationFrame(raf);
    }
  } catch (e) { /* graceful: native scroll */ }

  // anchor links via lenis when present
  $$('a[href^="#"]').forEach((a) => {
    a.addEventListener("click", (e) => {
      const id = a.getAttribute("href");
      if (id.length < 2) return;
      const el = $(id);
      if (!el) return;
      e.preventDefault();
      if (lenis) lenis.scrollTo(el, { offset: -70 });
      else el.scrollIntoView({ behavior: "smooth" });
    });
  });

  /* ---- preloader ---- */
  const loader = $("#loader");
  const hideLoader = () => loader && loader.classList.add("done");
  window.addEventListener("load", () => setTimeout(hideLoader, 900));
  setTimeout(hideLoader, 3500); // safety

  /* ---- nav ---- */
  const nav = $("#nav");
  const onScroll = () => nav.classList.toggle("scrolled", window.scrollY > 40);
  window.addEventListener("scroll", onScroll, { passive: true });
  onScroll();

  /* ---- reveal on scroll ---- */
  const io = new IntersectionObserver((es) => {
    es.forEach((en) => { if (en.isIntersecting) { en.target.classList.add("in"); io.unobserve(en.target); } });
  }, { threshold: 0.12, rootMargin: "0px 0px -6% 0px" });
  $$("[data-reveal]").forEach((el) => io.observe(el));

  /* ---- hero canvas drift on scroll ---- */
  const heroCanvas = $("#heroCanvas");
  const heroDrift = () => {
    if (!heroCanvas) return;
    const y = window.scrollY;
    heroCanvas.style.transform = `translateY(${y * 0.28}px)`;
    heroCanvas.style.opacity = Math.max(0, 1 - y / (window.innerHeight * 0.9));
  };
  window.addEventListener("scroll", heroDrift, { passive: true });

  /* ---- counters ---- */
  const cio = new IntersectionObserver((es) => {
    es.forEach((en) => {
      if (!en.isIntersecting) return;
      cio.unobserve(en.target);
      const el = en.target, target = +el.dataset.count, suffix = el.dataset.suffix || "";
      const t0 = performance.now(), dur = 1400;
      const tick = (t) => {
        const k = Math.min(1, (t - t0) / dur), e = 1 - Math.pow(1 - k, 3);
        el.textContent = Math.round(target * e) + suffix;
        if (k < 1) requestAnimationFrame(tick);
      };
      requestAnimationFrame(tick);
    });
  }, { threshold: 0.6 });
  $$(".num[data-count]").forEach((el) => cio.observe(el));

  /* ---- 3D tilt cards ---- */
  if (fine && !reduced) {
    $$(".tilt").forEach((card) => {
      let raf = null;
      card.addEventListener("mousemove", (e) => {
        const r = card.getBoundingClientRect();
        const x = (e.clientX - r.left) / r.width - 0.5;
        const y = (e.clientY - r.top) / r.height - 0.5;
        cancelAnimationFrame(raf);
        raf = requestAnimationFrame(() => {
          card.style.transform = `rotateY(${x * 14}deg) rotateX(${-y * 12}deg) translateZ(6px)`;
        });
      });
      card.addEventListener("mouseleave", () => {
        cancelAnimationFrame(raf);
        card.style.transform = "rotateY(0) rotateX(0)";
      });
    });
  }

  /* ---- magnetic buttons ---- */
  if (fine && !reduced) {
    $$(".magnetic").forEach((btn) => {
      btn.addEventListener("mousemove", (e) => {
        const r = btn.getBoundingClientRect();
        const x = e.clientX - r.left - r.width / 2, y = e.clientY - r.top - r.height / 2;
        btn.style.transform = `translate(${x * 0.16}px, ${y * 0.22}px)`;
      });
      btn.addEventListener("mouseleave", () => { btn.style.transform = ""; });
    });
  }

  /* ---- screenshot hook (?shot=<section-id>) — harmless in normal use ---- */
  const shot = new URLSearchParams(location.search).get("shot");
  if (shot) {
    window.addEventListener("load", () => {
      setTimeout(() => {
        const el = document.getElementById(shot);
        if (el) window.scrollTo(0, el.getBoundingClientRect().top + window.scrollY);
        hideLoader();
      }, 1400);
    });
  }

  /* ---- footer year ---- */
  const yr = $("#year");
  if (yr) yr.textContent = new Date().getFullYear();
})();
