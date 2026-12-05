/* RideLink site: the live display loop in the hero and the "What's new" section. */
(() => {
  // ---- Hero: the scooter display following a short route ----
  const ARROWS = {
    right: "M16 42V22a6 6 0 0 1 6-6h14M30 9l7 7-7 7",
    left: "M32 42V22a6 6 0 0 0-6-6H12M18 9l-7 7 7 7",
    straight: "M24 42V8M15 17l9-9 9 9",
    roundabout: "M24 44V34a8 8 0 1 1 8-8h8M34 20l6 6-6 6",
    slight: "M18 42V28l14-14M23 12h10v10"
  };
  const ROUTE = [
    { arrow: "right", metres: 400, street: "MG Road" },
    { arrow: "roundabout", metres: 260, street: "Exit 2, Residency Road" },
    { arrow: "slight", metres: 180, street: "Brigade Road" },
    { arrow: "left", metres: 320, street: "Church Street" },
    { arrow: "straight", metres: 600, street: "Continue on Museum Road" }
  ];
  const TOTAL = ROUTE.reduce((sum, step) => sum + step.metres, 0);
  const TICK_MS = 600;
  const FAST_FORWARD = 1.6; // a turn every 15-30 s instead of every minute

  const cluster = document.querySelector(".tft");
  const field = (name) => cluster && cluster.querySelector(`[data-cluster="${name}"]`);
  const el = {
    clock: field("clock"),
    arrow: field("arrow"),
    distance: field("distance"),
    street: field("street"),
    speed: field("speed"),
    left: field("left")
  };

  let stepIndex = 0;
  let metres = ROUTE[0].metres;
  let done = 0;
  let timer = null;
  let onScreen = true;

  function clock() {
    const now = new Date();
    el.clock.textContent = `${now.getHours()}:${String(now.getMinutes()).padStart(2, "0")}`;
  }

  function showStep() {
    const step = ROUTE[stepIndex];
    el.arrow.setAttribute("d", ARROWS[step.arrow]);
    el.street.textContent = step.street;
    cluster.classList.remove("is-turning");
    void cluster.offsetWidth; // restart the arrow animation
    cluster.classList.add("is-turning");
  }

  function render() {
    // Rounded like Maps: 10 m steps.
    el.distance.textContent = String(Math.max(0, Math.round(metres / 10) * 10));
    el.left.textContent = ((TOTAL - done) / 1000).toFixed(1);
  }

  function tick() {
    const speed = 38 + Math.round(Math.random() * 8);
    el.speed.textContent = String(speed);
    const moved = (speed / 3.6) * (TICK_MS / 1000) * FAST_FORWARD;
    metres -= moved;
    done += moved;
    if (metres <= 0) {
      stepIndex = (stepIndex + 1) % ROUTE.length;
      if (stepIndex === 0) done = 0;
      metres = ROUTE[stepIndex].metres;
      showStep();
    }
    render();
  }

  function sync() {
    const run = onScreen && !document.hidden;
    if (run && !timer) timer = setInterval(tick, TICK_MS);
    if (!run && timer) {
      clearInterval(timer);
      timer = null;
    }
  }

  if (cluster && el.arrow) {
    clock();
    setInterval(clock, 30000);
    render();
    const still = window.matchMedia && window.matchMedia("(prefers-reduced-motion: reduce)").matches;
    if (!still) {
      if ("IntersectionObserver" in window) {
        new IntersectionObserver(([entry]) => {
          onScreen = entry.isIntersecting;
          sync();
        }).observe(cluster);
      }
      document.addEventListener("visibilitychange", sync);
      sync();
    }
  }

  // ---- Developer: live GitHub profile, like the app's About screen ----
  fetch("https://api.github.com/users/aiyu-ayaan")
    .then((r) => (r.ok ? r.json() : null))
    .then((user) => {
      if (!user) return;
      const pick = (name) => document.querySelector(`[data-dev="${name}"]`);
      if (user.name) pick("name").textContent = user.name;
      if (user.bio) pick("bio").textContent = user.bio;
      const meta = [user.location, `${user.followers} followers`, `${user.public_repos} repos`].filter(Boolean);
      pick("meta").textContent = meta.join(", ");
      pick("meta").hidden = false;
    })
    .catch(() => {});

  // ---- Roadmap and help wanted: open issues, live from GitHub ----
  const tidy = (title) => title.replace(/^\[(tracking|feat)\]\s*/i, "");
  fetch("https://api.github.com/repos/aiyu-ayaan/RideLink/issues?state=open&per_page=100")
    .then((r) => (r.ok ? r.json() : null))
    .then((issues) => {
      if (!Array.isArray(issues)) return;
      const has = (issue, label) => issue.labels.some((l) => l.name === label);
      const real = issues.filter((i) => !i.pull_request);

      const road = document.querySelector('[data-road="tracking"]');
      for (const issue of real.filter((i) => has(i, "tracking"))) {
        const sub = issue.sub_issues_summary || { total: 0, completed: 0 };
        const a = document.createElement("a");
        a.href = issue.html_url;
        a.target = "_blank";
        a.rel = "noopener noreferrer";
        const title = document.createElement("span");
        title.className = "road-title";
        title.textContent = tidy(issue.title);
        if (sub.total) {
          const count = document.createElement("small");
          count.textContent = `${sub.completed} of ${sub.total} done`;
          title.appendChild(count);
        }
        a.appendChild(title);
        if (sub.total) {
          const bar = document.createElement("span");
          bar.className = "road-bar";
          bar.setAttribute("role", "progressbar");
          bar.setAttribute("aria-valuenow", String(Math.round((sub.completed / sub.total) * 100)));
          bar.setAttribute("aria-label", tidy(issue.title));
          const fill = document.createElement("span");
          fill.style.width = `${(sub.completed / sub.total) * 100}%`;
          bar.appendChild(fill);
          a.appendChild(bar);
        }
        const li = document.createElement("li");
        li.appendChild(a);
        road.appendChild(li);
      }

      const help = document.querySelector('[data-road="hardware"]');
      for (const issue of real.filter((i) => has(i, "needs-hardware") && !has(i, "tracking"))) {
        const a = document.createElement("a");
        a.href = issue.html_url;
        a.target = "_blank";
        a.rel = "noopener noreferrer";
        const num = document.createElement("b");
        num.textContent = `#${issue.number}`;
        const text = document.createElement("span");
        text.textContent = tidy(issue.title);
        a.append(num, text);
        const li = document.createElement("li");
        li.appendChild(a);
        help.appendChild(li);
      }
    })
    .catch(() => {});

  // ---- What's new: the latest release's notes, read from GitHub by app.js ----
  const news = document.getElementById("whats-new");
  const plain = (text) =>
    text
      .replace(/\[([^\]]+)\]\([^)]+\)/g, "$1")
      .replace(/[*_`]/g, "")
      .replace(/ -> /g, " → ")
      .trim();

  /** Keeps the "### Heading" groups and their "* item" lines; skips the rest. */
  function groups(body) {
    const out = [];
    for (const line of body.split(/\r?\n/)) {
      const heading = line.match(/^#{2,4}\s+(.+)/);
      const item = line.match(/^\s*[*-]\s+(.+)/);
      if (heading) out.push({ title: plain(heading[1]), items: [] });
      else if (item && out.length) out[out.length - 1].items.push(plain(item[1]));
    }
    return out.filter((g) => g.items.length);
  }

  document.addEventListener("ridelink:release", ({ detail: release }) => {
    if (!news || !release.body) return;
    const list = groups(release.body);
    if (!list.length) return;
    const pick = (name) => news.querySelector(`[data-news="${name}"]`);

    pick("version").textContent = release.tag_name.replace(/^v/, "");
    const date = new Date(release.published_at);
    pick("date").textContent = `Released ${date.toLocaleDateString(undefined, { day: "numeric", month: "long", year: "numeric" })}`;
    pick("release").href = release.html_url;
    const discussion = release.body.match(/https:\/\/github\.com\/[^\s)]+\/discussions\/\d+/);
    if (discussion) pick("discussion").href = discussion[0];

    const body = pick("body");
    body.replaceChildren();
    for (const group of list) {
      const h = document.createElement("h3");
      h.textContent = group.title;
      const ul = document.createElement("ul");
      for (const text of group.items) {
        const li = document.createElement("li");
        li.textContent = text;
        ul.appendChild(li);
      }
      body.append(h, ul);
    }
    news.hidden = false;
  });
})();
