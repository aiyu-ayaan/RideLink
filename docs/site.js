/* RideLink site motion: GSAP + ScrollTrigger. Without GSAP (CDN blocked) the page stays static and readable. */
(() => {
  if (!window.gsap || !window.ScrollTrigger) return;
  gsap.registerPlugin(ScrollTrigger);
  document.documentElement.classList.add("has-gsap");

  // ---- Screenshot story ----
  const shots = gsap.utils.toArray(".story-shot");
  const steps = gsap.utils.toArray(".story-step");
  const dots = gsap.utils.toArray(".story-dots li");
  const HOLD = 0.6; // timeline seconds each screen rests before the next slides in

  const index = gsap.utils.toArray(".story-index button");

  function mark(i) {
    index.forEach((b, k) => b.setAttribute("aria-current", k === i ? "step" : "false"));
    [steps, dots, shots].forEach((list) => list.forEach((el, k) => el.classList.toggle("is-active", k === i)));
  }

  const mm = gsap.matchMedia();
  mm.add(
    { motion: "(prefers-reduced-motion: no-preference)", still: "(prefers-reduced-motion: reduce)" },
    (ctx) => {
      const { motion } = ctx.conditions;

      if (!motion) {
        // Reduced motion: a plain list; the step in the middle of the viewport picks the screen, no movement.
        gsap.set(shots, { autoAlpha: (i) => (i === 0 ? 1 : 0) });
        steps.forEach((step, i) =>
          ScrollTrigger.create({
            trigger: step,
            start: "top 55%",
            end: "bottom 55%",
            onToggle: (self) => {
              if (!self.isActive) return;
              gsap.set(shots, { autoAlpha: (k) => (k === i ? 1 : 0) });
              mark(i);
            }
          })
        );
        return;
      }

      // Motion: the section pins and each scroll stop snaps to one screen, so nothing flies past.
      const root = document.documentElement;
      root.classList.add("story-pinned");
      mark(0);
      gsap.set(shots, { autoAlpha: (i) => (i === 0 ? 1 : 0) });
      gsap.set(steps, { autoAlpha: (i) => (i === 0 ? 1 : 0) });
      const story = gsap.timeline({
        defaults: { duration: 1, ease: "power2.inOut" },
        scrollTrigger: {
          trigger: ".story-grid",
          start: "top top",
          end: () => "+=" + steps.length * window.innerHeight,
          pin: true,
          scrub: 0.6,
          snap: { snapTo: "labelsDirectional", duration: { min: 0.3, max: 0.8 }, delay: 0.05, ease: "power1.inOut" },
          invalidateOnRefresh: true,
          onUpdate: () => {
            // The screen whose label is nearest the playhead.
            const t = story.time();
            const near = steps.map((_, i) => Math.abs(story.labels["s" + i] - t));
            mark(near.indexOf(Math.min(...near)));
          }
        }
      });
      steps.forEach((step, i) => {
        story.addLabel("s" + i).to({}, { duration: HOLD });
        if (i === steps.length - 1) return;
        story
          .to(shots[i], { autoAlpha: 0, yPercent: -8, scale: 0.94 })
          .fromTo(shots[i + 1], { autoAlpha: 0, yPercent: 10, scale: 1.06 }, { autoAlpha: 1, yPercent: 0, scale: 1, ease: "back.out(1.2)" }, "<")
          .to(step, { autoAlpha: 0, y: -50 }, "<")
          .fromTo(steps[i + 1], { autoAlpha: 0, y: 50 }, { autoAlpha: 1, y: 0 }, "<0.2")
          .fromTo(".story-glow", { scale: 0.85 }, { scale: 1, ease: "sine.inOut" }, "<");
      });
      // The index jumps straight to a screen.
      index.forEach((button, i) =>
        button.addEventListener("click", () => {
          const st = story.scrollTrigger;
          const at = story.labels["s" + i] / story.duration();
          window.scrollTo({ top: st.start + at * (st.end - st.start) + 2, behavior: "smooth" });
        })
      );
      story.fromTo(".story-frame", { rotationY: -12, rotationX: 4 }, { rotationY: 12, rotationX: -4, ease: "none", duration: story.duration() }, 0);

      // ---- Hero intro ----
      gsap
        .timeline({ defaults: { ease: "power3.out", duration: 0.8 } })
        .from(".hero-badge", { y: 20, autoAlpha: 0 })
        .from(".hero-title", { y: 40, autoAlpha: 0 }, "-=0.55")
        .from(".hero-subtitle, .hero-actions, .hero-meta", { y: 24, autoAlpha: 0, stagger: 0.1 }, "-=0.55")
        .from(".hero-backdrop", { y: 80, rotation: 6, autoAlpha: 0, duration: 1.1, ease: "back.out(1.3)" }, "-=0.9")
        .from(".hero-cookie-accent", { scale: 0, rotation: -180, ease: "back.out(2)" }, "-=0.4");

      // Hero phone drifts up and tilts as the page leaves the hero.
      gsap.to(".hero-phone-frame", {
        yPercent: -8,
        rotation: -3,
        ease: "none",
        scrollTrigger: { trigger: ".hero", start: "top top", end: "bottom top", scrub: 0.6 }
      });

      // ---- Section reveals ----
      gsap.utils.toArray(".section-header, .display-band .tft, .table-card, .cta-card, .dev-card").forEach((el) => {
        gsap.from(el, { y: 50, autoAlpha: 0, duration: 0.9, ease: "power3.out", scrollTrigger: { trigger: el, start: "top 85%", once: true } });
      });
      gsap.set(".feature-card, .stat-card", { y: 40, autoAlpha: 0 });
      ScrollTrigger.batch(".feature-card, .stat-card", {
        start: "top 88%",
        once: true,
        onEnter: (batch) => gsap.to(batch, { y: 0, autoAlpha: 1, stagger: 0.08, duration: 0.7, ease: "back.out(1.4)" })
      });

      gsap.from(".story-phone", {
        scale: 0.8,
        autoAlpha: 0,
        duration: 1,
        ease: "back.out(1.5)",
        scrollTrigger: { trigger: ".story-grid", start: "top 75%", once: true }
      });

      // ---- Roadmap: the road draws itself, the rider follows, each stop pops in ----
      const line = document.querySelector(".timeline-line");
      const road = { trigger: ".timeline", start: "top 65%", end: "bottom 65%", scrub: 0.5 };
      gsap.fromTo(".timeline-fill", { scaleY: 0 }, { scaleY: 1, ease: "none", scrollTrigger: road });
      gsap.fromTo(
        ".timeline-rider",
        { y: 0 },
        { y: () => line.offsetHeight, ease: "none", scrollTrigger: { ...road, invalidateOnRefresh: true } }
      );
      const wide = window.matchMedia("(min-width: 900px)").matches;
      gsap.utils.toArray(".mile").forEach((mile, i) => {
        const side = wide && i % 2 === 0 ? -1 : 1;
        gsap
          .timeline({
            scrollTrigger: {
              trigger: mile,
              start: "top 65%",
              toggleActions: "play none none reverse",
              onEnter: () => mile.classList.add("is-reached"),
              onLeaveBack: () => mile.classList.remove("is-reached")
            }
          })
          .from(mile.querySelector(".mile-node"), { scale: 0, duration: 0.5, ease: "back.out(3)" })
          .from(mile.querySelector(".mile-card"), { x: 60 * side, autoAlpha: 0, duration: 0.7, ease: "power3.out" }, "-=0.3");
      });

      return () => root.classList.remove("story-pinned");
    }
  );

  // What's new, the roadmap lists, fonts and images arrive after the triggers are measured; re-measure when the page grows.
  let height = 0;
  let pending = null;
  new ResizeObserver(() => {
    const now = document.querySelector("main").offsetHeight;
    if (Math.abs(now - height) < 2) return;
    height = now;
    clearTimeout(pending);
    pending = setTimeout(() => ScrollTrigger.refresh(), 150);
  }).observe(document.querySelector("main"));
})();
