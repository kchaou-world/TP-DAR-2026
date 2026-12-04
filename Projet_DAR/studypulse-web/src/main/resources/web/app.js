(() => {
  const state = { spaces: [], pulses: [], circles: [], filter: "all", search: "" };
  const peerId = sessionStorage.getItem("studypulse-peer") || crypto.randomUUID();
  sessionStorage.setItem("studypulse-peer", peerId);
  let displayName = sessionStorage.getItem("studypulse-name") || "Étudiant·e";
  let toastTimer;

  const $ = (selector) => document.querySelector(selector);
  const escapeHtml = (value) => String(value ?? "").replace(/[&<>"']/g, (char) => ({
    "&": "&amp;", "<": "&lt;", ">": "&gt;", '"': "&quot;", "'": "&#39;"
  })[char]);
  const localDate = (date) => new Intl.DateTimeFormat("fr-FR", { day: "2-digit", month: "short" }).format(date).replace(".", "");
  const hourMinute = (value) => new Intl.DateTimeFormat("fr-FR", { hour: "2-digit", minute: "2-digit" }).format(new Date(value));
  const initials = (name) => (name.trim().split(/\s+/).map((part) => part[0]).join("").slice(0, 2) || "É").toLocaleUpperCase("fr");

  function setProfile(name) {
    displayName = name.trim() || "Étudiant·e";
    sessionStorage.setItem("studypulse-name", displayName);
    $("#profile-name").textContent = displayName;
    $("#avatar-initial").textContent = initials(displayName);
  }

  function toast(message, isError = false) {
    const element = $("#toast");
    element.textContent = message;
    element.classList.toggle("error", isError);
    element.classList.add("visible");
    clearTimeout(toastTimer);
    toastTimer = setTimeout(() => element.classList.remove("visible"), 3600);
  }

  async function api(path, options = {}) {
    const response = await fetch(path, options);
    const payload = await response.json().catch(() => ({}));
    if (!response.ok) throw new Error(payload.error || `Erreur ${response.status}`);
    return payload;
  }

  async function refresh() {
    try {
      const payload = await api("/api/bootstrap", { cache: "no-store" });
      state.spaces = payload.spaces || [];
      state.pulses = payload.pulses || [];
      state.circles = payload.circles || [];
      render();
      setConnection(true);
    } catch (error) {
      setConnection(false);
      $("#space-grid").innerHTML = `<div class="empty-state">Impossible de joindre le coordinateur. Vérifiez qu’il est démarré, puis actualisez la page.</div>`;
      $("#circle-list").innerHTML = "";
      console.error(error);
    }
  }

  function setConnection(online) {
    const badge = $(".connection");
    badge.classList.toggle("offline", !online);
    $("#connection-label").textContent = online ? "Synchronisé" : "Hors ligne";
  }

  function pulseFor(spaceId) { return state.pulses.find((pulse) => pulse.spaceId === spaceId); }

  function render() {
    const reports = state.pulses.reduce((sum, pulse) => sum + pulse.recentReports, 0);
    $("#metric-spaces").textContent = String(state.spaces.length).padStart(2, "0");
    $("#metric-reports").textContent = String(reports).padStart(2, "0");
    $("#metric-circles").textContent = String(state.circles.length).padStart(2, "0");
    $("#space-nav-count").textContent = String(state.spaces.length).padStart(2, "0");
    $("#circle-nav-count").textContent = String(state.circles.length).padStart(2, "0");
    $("#spaces-results").textContent = `${visibleSpaces().length.toString().padStart(2, "0")} espaces`;
    renderSpaces();
    renderCircles();
    refreshSelects();
  }

  function visibleSpaces() {
    const query = state.search.trim().toLocaleLowerCase("fr");
    return state.spaces.filter((space) => {
      const pulse = pulseFor(space.id);
      const haystack = [space.name, space.building, space.floor, space.description, ...space.tags].join(" ").toLocaleLowerCase("fr");
      if (query && !haystack.includes(query)) return false;
      if (state.filter === "quiet") return (pulse?.recentReports > 0 && pulse.noiseLevel === "QUIET") || space.tags.some((tag) => tag.toLocaleLowerCase("fr").includes("silencieux"));
      if (state.filter === "group") return space.tags.some((tag) => ["équipe", "discussion", "tableau", "projecteur"].some((word) => tag.toLocaleLowerCase("fr").includes(word)));
      return true;
    });
  }

  function renderSpaces() {
    const spaces = visibleSpaces();
    if (!spaces.length) {
      $("#space-grid").innerHTML = `<div class="empty-state">Aucun espace ne correspond à cette recherche.</div>`;
      return;
    }
    $("#space-grid").innerHTML = spaces.map((space, index) => {
      const pulse = pulseFor(space.id);
      const hasSignal = pulse && pulse.recentReports > 0;
      const occupancy = hasSignal ? Math.min(100, Math.round((pulse.estimatedOccupancy / space.capacity) * 100)) : 0;
      const noise = hasSignal ? pulse.noiseLabel : "Pas de signal";
      const outletCount = hasSignal ? pulse.availableOutlets : "—";
      const updated = hasSignal ? `${pulse.confidenceLabel} · ${relativeTime(pulse.lastUpdated)}` : "sans signal";
      const icon = space.tags.some((tag) => tag.includes("Extérieur")) ? "◌" : space.tags.some((tag) => tag.includes("Réseaux")) ? "⌘" : space.tags.some((tag) => tag.includes("Équipe")) ? "▦" : "⌂";
      const tags = space.tags.slice(0, 3).map((tag) => `<span class="tag">${escapeHtml(tag)}</span>`).join("");
      return `<article class="space-card" style="animation-delay:${index * 35}ms">
        <div class="space-card-top"><span class="space-symbol">${icon}</span><span class="freshness ${hasSignal ? "is-fresh" : ""}"><i></i>${escapeHtml(updated)}</span></div>
        <h3 title="${escapeHtml(space.name)}">${escapeHtml(space.name)}</h3>
        <p class="space-location">${escapeHtml(space.building)} · ${escapeHtml(space.floor)}</p>
        <p class="space-description">${escapeHtml(space.description)}</p>
        <div class="occupancy-row"><span>Affluence estimée</span><strong>${hasSignal ? `${pulse.estimatedOccupancy} / ${space.capacity}` : "—"} <small>${hasSignal ? `· ${occupancy}%` : `· ${space.capacity} places`}</small></strong></div>
        <div class="occupancy-track"><div class="occupancy-fill ${occupancy > 75 ? "busy" : ""}" style="width:${occupancy}%"></div></div>
        <div class="space-data"><div class="data-point"><span class="data-icon">◉</span><span>Bruit <b>${escapeHtml(noise)}</b></span></div><div class="data-point"><span class="data-icon">⌁</span><span>Prises <b>${escapeHtml(outletCount)}</b></span></div></div>
        <div class="space-tags">${tags}</div>
        <button class="card-action" type="button" data-report-space="${escapeHtml(space.id)}">Partager mon observation <span>↗</span></button>
      </article>`;
    }).join("");
  }

  function relativeTime(value) {
    if (!value) return "sans signal";
    const minutes = Math.max(0, Math.floor((Date.now() - new Date(value).getTime()) / 60000));
    if (minutes < 1) return "à l’instant";
    if (minutes < 60) return `il y a ${minutes} min`;
    return `il y a ${Math.floor(minutes / 60)} h`;
  }

  function renderCircles() {
    if (!state.circles.length) {
      $("#circle-list").innerHTML = `<div class="empty-state">Pas encore de séance à venir. Lancez le premier cercle focus.</div>`;
      return;
    }
    const spacesById = new Map(state.spaces.map((space) => [space.id, space]));
    $("#circle-list").innerHTML = state.circles.map((circle, index) => {
      const date = new Date(circle.startsAt);
      const joined = circle.participants.some((participant) => participant.id === peerId);
      const people = circle.participants.slice(0, 4).map((person) => `<span class="person-dot" title="${escapeHtml(person.displayName)}">${escapeHtml(initials(person.displayName).slice(0, 1))}</span>`).join("");
      const remaining = circle.availableSeats > 0 ? `${circle.availableSeats} place${circle.availableSeats > 1 ? "s" : ""} restante${circle.availableSeats > 1 ? "s" : ""}` : "Complet";
      return `<article class="circle-card" style="animation-delay:${index * 45}ms">
        <div class="circle-date"><strong>${date.toLocaleDateString("fr-FR", { day: "2-digit" })}</strong><span>${escapeHtml(new Intl.DateTimeFormat("fr-FR", { month: "short" }).format(date).replace(".", ""))}</span></div>
        <div class="circle-meta"><p class="overline">${escapeHtml(hourMinute(circle.startsAt))} · ${escapeHtml(circle.durationMinutes)} MIN · ${escapeHtml(spacesById.get(circle.spaceId)?.name || "Espace")}</p><h3 title="${escapeHtml(circle.subject)}">${escapeHtml(circle.subject)}</h3><p>Avec ${escapeHtml(circle.hostName)} · ${escapeHtml(remaining)}</p><div class="circle-people">${people}<span class="people-count">${circle.participants.length} / ${circle.maxParticipants} participants</span></div></div>
        <button class="circle-action ${joined ? "joined" : ""}" type="button" data-circle-action="${joined ? "leave" : "join"}" data-circle-id="${escapeHtml(circle.id)}" ${!joined && circle.availableSeats <= 0 ? "disabled" : ""}>${joined ? "Quitter" : circle.availableSeats <= 0 ? "Complet" : "Rejoindre"}</button>
      </article>`;
    }).join("");
  }

  function refreshSelects() {
    const selectedReportSpace = $("#report-space").value;
    const selectedCircleSpace = $("#circle-space").value;
    const options = state.spaces.map((space) => `<option value="${escapeHtml(space.id)}">${escapeHtml(space.name)} · ${escapeHtml(space.building)}</option>`).join("");
    $("#report-space").innerHTML = options;
    $("#circle-space").innerHTML = options;
    if (state.spaces.some((space) => space.id === selectedReportSpace)) $("#report-space").value = selectedReportSpace;
    if (state.spaces.some((space) => space.id === selectedCircleSpace)) $("#circle-space").value = selectedCircleSpace;
    updateReportLimits();
  }

  function updateReportLimits() {
    const space = state.spaces.find((item) => item.id === $("#report-space").value) || state.spaces[0];
    const occupancy = $("#occupancy");
    const outlets = $("#report-form [name=availableOutlets]");
    if (!space) return;
    occupancy.max = space.capacity;
    occupancy.value = Math.min(Number(occupancy.value), space.capacity);
    outlets.max = space.powerOutlets;
    outlets.value = Math.min(Number(outlets.value || 0), space.powerOutlets);
    $("#occupancy-value").textContent = occupancy.value;
  }

  function openReport(spaceId) {
    refreshSelects();
    if (spaceId) $("#report-space").value = spaceId;
    updateReportLimits();
    const pulse = pulseFor($("#report-space").value);
    if (pulse?.recentReports) {
      $("#occupancy").value = pulse.estimatedOccupancy;
      $("#occupancy-value").textContent = pulse.estimatedOccupancy;
      $("#report-form [name=availableOutlets]").value = pulse.availableOutlets;
      $("#report-form [name=noiseLevel]").value = pulse.noiseLevel;
    }
    $("#report-error").textContent = "";
    $("#report-dialog").showModal();
  }

  function localDateTimeInput(date) {
    const pad = (number) => String(number).padStart(2, "0");
    return `${date.getFullYear()}-${pad(date.getMonth() + 1)}-${pad(date.getDate())}T${pad(date.getHours())}:${pad(date.getMinutes())}`;
  }

  function openCircle() {
    refreshSelects();
    const now = new Date();
    now.setHours(now.getHours() + 1, 0, 0, 0);
    const minimum = new Date(Date.now() + 5 * 60 * 1000);
    $("#circle-start").min = localDateTimeInput(minimum);
    $("#circle-start").value = localDateTimeInput(now);
    $("#circle-error").textContent = "";
    $("#circle-dialog").showModal();
  }

  async function submitForm(form, endpoint, errorSelector, afterMessage) {
    const button = form.querySelector("button[type=submit]");
    const data = new URLSearchParams(new FormData(form));
    if (endpoint === "/api/pulses") data.set("reporterId", peerId);
    if (endpoint === "/api/circles") { data.set("hostId", peerId); data.set("hostName", displayName); }
    button.disabled = true;
    $(errorSelector).textContent = "";
    try {
      await api(endpoint, { method: "POST", headers: { "Content-Type": "application/x-www-form-urlencoded;charset=UTF-8" }, body: data });
      form.closest("dialog").close();
      await refresh();
      toast(afterMessage);
    } catch (error) {
      $(errorSelector).textContent = error.message;
    } finally {
      button.disabled = false;
    }
  }

  async function circleAction(button) {
    const action = button.dataset.circleAction;
    const data = new URLSearchParams({ circleId: button.dataset.circleId, participantId: peerId });
    if (action === "join") data.set("participantName", displayName);
    button.disabled = true;
    try {
      await api(`/api/circles/${action}`, { method: "POST", headers: { "Content-Type": "application/x-www-form-urlencoded;charset=UTF-8" }, body: data });
      await refresh();
      toast(action === "join" ? "Vous avez rejoint le cercle focus." : "Vous avez quitté le cercle focus.");
    } catch (error) {
      toast(error.message, true);
      button.disabled = false;
    }
  }

  document.addEventListener("click", (event) => {
    const reportButton = event.target.closest("[data-report-space]");
    if (reportButton) openReport(reportButton.dataset.reportSpace);
    const actionButton = event.target.closest("[data-circle-action]");
    if (actionButton) circleAction(actionButton);
    const closeButton = event.target.closest("[data-close]");
    if (closeButton) $(`#${closeButton.dataset.close}`).close();
  });

  $("#open-report").addEventListener("click", () => openReport());
  $("#open-circle").addEventListener("click", openCircle);
  $("#aside-create").addEventListener("click", openCircle);
  $("#report-space").addEventListener("change", updateReportLimits);
  $("#occupancy").addEventListener("input", (event) => { $("#occupancy-value").textContent = event.target.value; });
  $("#space-search").addEventListener("input", (event) => { state.search = event.target.value; render(); });
  document.querySelectorAll(".filter-button").forEach((button) => button.addEventListener("click", () => {
    document.querySelectorAll(".filter-button").forEach((item) => item.classList.toggle("active", item === button));
    state.filter = button.dataset.filter;
    render();
  }));
  $("#report-form").addEventListener("submit", (event) => { event.preventDefault(); submitForm(event.currentTarget, "/api/pulses", "#report-error", "Merci, votre signal a été partagé."); });
  $("#circle-form").addEventListener("submit", (event) => { event.preventDefault(); submitForm(event.currentTarget, "/api/circles", "#circle-error", "Votre cercle focus est ouvert."); });
  $("#edit-profile").addEventListener("click", () => { $("#profile-input").value = displayName === "Étudiant·e" ? "" : displayName; $("#profile-dialog").showModal(); });
  $("#profile-form").addEventListener("submit", (event) => { event.preventDefault(); setProfile(new FormData(event.currentTarget).get("displayName")); $("#profile-dialog").close(); toast("Votre nom de session a été enregistré."); });

  $("#today-label").textContent = new Intl.DateTimeFormat("fr-FR", { weekday: "short", day: "numeric", month: "short" }).format(new Date()).toLocaleUpperCase("fr");
  setProfile(displayName);
  refresh();
  setInterval(refresh, 20_000);
  const events = new EventSource("/api/events");
  events.onopen = () => setConnection(true);
  events.onmessage = () => refresh();
  events.onerror = () => setConnection(false);

  const sections = [$("#spaces"), $("#circles")];
  if ("IntersectionObserver" in window) {
    const observer = new IntersectionObserver((entries) => {
      const visible = entries.filter((entry) => entry.isIntersecting).sort((a, b) => b.intersectionRatio - a.intersectionRatio)[0];
      if (!visible) return;
      document.querySelectorAll(".nav-link").forEach((link) => link.classList.toggle("active", link.hash === `#${visible.target.id}`));
    }, { rootMargin: "-20% 0px -65% 0px", threshold: [0, .25, .5] });
    sections.forEach((section) => observer.observe(section));
  }
})();
