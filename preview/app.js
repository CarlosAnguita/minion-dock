(function () {
  const DAYS = ["domingo", "lunes", "martes", "miércoles", "jueves", "viernes", "sábado"];
  const MONTHS = ["ene", "feb", "mar", "abr", "may", "jun", "jul", "ago", "sep", "oct", "nov", "dic"];
  const WEATHER_URL =
    "https://api.open-meteo.com/v1/forecast?latitude=39.5696&longitude=2.6502&current=temperature_2m,weather_code,is_day&daily=temperature_2m_max,temperature_2m_min&timezone=Europe%2FMadrid&forecast_days=1";

  const phone = document.getElementById("phone");
  const shift = document.getElementById("shift");
  const screensaver = document.getElementById("screensaver");
  const grok = document.getElementById("grok");
  const dimmer = document.getElementById("dimmer");
  const clockEl = document.getElementById("clock");
  const dateEl = document.getElementById("date");
  const weatherIcon = document.getElementById("weather-icon");
  const weatherTemp = document.getElementById("weather-temp");
  const weatherDesc = document.getElementById("weather-desc");
  const weatherRange = document.getElementById("weather-range");
  const canvas = document.getElementById("minion");
  const ctx = canvas.getContext("2d");
  const pcToggle = document.getElementById("pc-toggle");
  const pcLabel = document.getElementById("pc-label");
  const manualPower = document.getElementById("manual-power");
  const idleSeconds = document.getElementById("idle-seconds");
  const avatarStyle = document.getElementById("avatar-style");
  const avatarFile = document.getElementById("avatar-file");
  const fullscreenBtn = document.getElementById("fullscreen");
  const simBar = document.getElementById("sim-bar");
  const simToggle = document.getElementById("sim-toggle");
  const simStatus = document.getElementById("sim-status");
  const backMinion = document.getElementById("back-minion");

  let dock = MinionDockState.createState({
    pcOn: true,
    idleTimeoutMs: 10_000,
    lastActivityMs: Date.now(),
    nowMs: Date.now(),
  });

  let style = "blob";
  let customImage = null;
  let blinkUntil = 0;
  let nextBlink = performance.now() + 1800;
  let lookX = 0;
  let lookTarget = 0;
  let nextLook = performance.now() + 2400;
  let burnX = 0;
  let burnY = 0;

  function weatherInfo(code, isDay) {
    const night = isDay === 0;
    if (code === 0) return { icon: night ? "☾" : "☀", text: night ? "Despejado" : "Despejado" };
    if (code === 1) return { icon: night ? "☾" : "🌤", text: "Mayormente despejado" };
    if (code === 2) return { icon: "⛅", text: "Parcialmente nublado" };
    if (code === 3) return { icon: "☁", text: "Nublado" };
    if (code === 45 || code === 48) return { icon: "🌫", text: "Niebla" };
    if (code >= 51 && code <= 57) return { icon: "🌦", text: "Llovizna" };
    if (code >= 61 && code <= 67) return { icon: "🌧", text: "Lluvia" };
    if (code >= 71 && code <= 77) return { icon: "❄", text: "Nieve" };
    if (code >= 80 && code <= 82) return { icon: "🌧", text: "Chubascos" };
    if (code >= 85 && code <= 86) return { icon: "❄", text: "Chubascos de nieve" };
    if (code >= 95) return { icon: "⛈", text: "Tormenta" };
    return { icon: "·", text: "Tiempo actual" };
  }

  function pad(n) {
    return String(n).padStart(2, "0");
  }

  function renderClock() {
    const now = new Date();
    clockEl.textContent = pad(now.getHours()) + ":" + pad(now.getMinutes());
    dateEl.textContent = DAYS[now.getDay()] + ", " + now.getDate() + " " + MONTHS[now.getMonth()];
  }

  function applyWeatherFallback() {
    weatherIcon.textContent = "";
    weatherTemp.textContent = "--°";
    weatherDesc.textContent = "Sin datos del tiempo";
    weatherRange.textContent = "Palma de Mallorca";
  }

  async function refreshWeather() {
    try {
      const res = await fetch(WEATHER_URL, { cache: "no-store" });
      if (!res.ok) throw new Error("weather http " + res.status);
      const data = await res.json();
      if (data.error) throw new Error(data.reason || "weather error");
      const current = data.current || {};
      const daily = data.daily || {};
      const info = weatherInfo(current.weather_code, current.is_day);
      const temp = Math.round(current.temperature_2m);
      const min = Math.round((daily.temperature_2m_min || [])[0]);
      const max = Math.round((daily.temperature_2m_max || [])[0]);
      weatherIcon.textContent = info.icon;
      weatherTemp.textContent = Number.isFinite(temp) ? temp + "°" : "--°";
      weatherDesc.textContent = info.text + " · Palma de Mallorca";
      weatherRange.textContent =
        "mín " + (Number.isFinite(min) ? min : "--") + "° · máx " + (Number.isFinite(max) ? max : "--") + "°";
    } catch (err) {
      applyWeatherFallback();
    }
  }

  function dispatch(type, extra) {
    const result = MinionDockState.reduce(dock, Object.assign({ type, nowMs: Date.now() }, extra || {}));
    dock = result.state;
    renderDock();
    return result;
  }

  function renderDock() {
    const dimmed = dock.dimmed || !dock.screenOn;
    dimmer.classList.toggle("hidden", !dimmed);
    screensaver.classList.toggle("hidden", !dock.screensaverVisible || dock.grokBotOpen);
    grok.classList.toggle("hidden", !dock.grokBotOpen || dimmed);
    pcToggle.checked = dock.pcOn;
    pcLabel.textContent = dock.pcOn ? "PC encendido" : "PC apagado";
    let status = dock.screensaverVisible ? "Salvapantallas Minion" : "Grok Bot simulado";
    status += dock.pcOn ? " · PC encendido" : " · PC apagado";
    if (dock.manualKeepOn) status += " · encendido manual";
    if (dimmed) status = "Pantalla atenuada · PC apagado";
    simStatus.textContent = status;
  }

  function drawBlob(t, blink, look) {
    const w = canvas.width;
    const h = canvas.height;
    ctx.clearRect(0, 0, w, h);
    ctx.fillStyle = "#000000";
    ctx.fillRect(0, 0, w, h);

    const breath = 1 + Math.sin(t / 1400) * 0.025;
    const cx = w / 2;
    const cy = h / 2 + Math.sin(t / 1800) * 6;
    const rx = 168 * breath;
    const ry = 188 * breath;

    const halo = ctx.createRadialGradient(cx, cy, 40, cx, cy, 260);
    halo.addColorStop(0, "rgba(80, 90, 110, 0.18)");
    halo.addColorStop(1, "rgba(0, 0, 0, 0)");
    ctx.fillStyle = halo;
    ctx.beginPath();
    ctx.arc(cx, cy, 260, 0, Math.PI * 2);
    ctx.fill();

    const body = ctx.createRadialGradient(cx - 30, cy - 40, 20, cx, cy, 210);
    body.addColorStop(0, "#2a2d33");
    body.addColorStop(0.55, "#14161a");
    body.addColorStop(1, "#07080a");
    ctx.fillStyle = body;
    ctx.beginPath();
    ctx.ellipse(cx, cy, rx, ry, 0, 0, Math.PI * 2);
    ctx.fill();

    drawEyes(cx, cy - 10, look, blink, "#e8eef7", "#0b0d10");
  }

  function drawClassic(t, blink, look) {
    const w = canvas.width;
    const h = canvas.height;
    ctx.clearRect(0, 0, w, h);
    ctx.fillStyle = "#000000";
    ctx.fillRect(0, 0, w, h);

    const breath = 1 + Math.sin(t / 1400) * 0.02;
    const cx = w / 2;
    const cy = h / 2 + 10;
    ctx.fillStyle = "#f5d000";
    ctx.beginPath();
    ctx.ellipse(cx, cy, 150 * breath, 190 * breath, 0, 0, Math.PI * 2);
    ctx.fill();

    ctx.fillStyle = "#3b6ea5";
    ctx.fillRect(cx - 118, cy + 70, 236, 110);
    ctx.fillStyle = "#2b2b2b";
    ctx.fillRect(cx - 18, cy + 70, 36, 110);

    ctx.strokeStyle = "#c0c4cc";
    ctx.lineWidth = 16;
    ctx.beginPath();
    ctx.ellipse(cx, cy - 28, 92, 70, 0, 0, Math.PI * 2);
    ctx.stroke();
    ctx.fillStyle = "#dfe7f2";
    ctx.beginPath();
    ctx.ellipse(cx, cy - 28, 84, 62, 0, 0, Math.PI * 2);
    ctx.fill();

    drawEyes(cx, cy - 28, look, blink, "#ffffff", "#1d4ed8", 1);
  }

  function drawCustom(t) {
    const w = canvas.width;
    const h = canvas.height;
    ctx.clearRect(0, 0, w, h);
    ctx.fillStyle = "#000000";
    ctx.fillRect(0, 0, w, h);
    if (!customImage) {
      drawBlob(t, 0, 0);
      return;
    }
    const breath = 1 + Math.sin(t / 1400) * 0.02;
    const size = 340 * breath;
    ctx.save();
    ctx.beginPath();
    ctx.arc(w / 2, h / 2, size / 2, 0, Math.PI * 2);
    ctx.clip();
    ctx.drawImage(customImage, w / 2 - size / 2, h / 2 - size / 2, size, size);
    ctx.restore();
  }

  function drawEyes(cx, cy, look, blink, sclera, pupil, single) {
    const eyeY = cy;
    const open = 1 - blink;
    if (single) {
      drawEye(cx, eyeY, 46, 46 * open, look, sclera, pupil);
      return;
    }
    drawEye(cx - 48, eyeY, 28, 34 * open, look, sclera, pupil);
    drawEye(cx + 48, eyeY, 28, 34 * open, look, sclera, pupil);
  }

  function drawEye(x, y, rx, ry, look, sclera, pupil) {
    ctx.fillStyle = sclera;
    ctx.beginPath();
    ctx.ellipse(x, y, rx, Math.max(ry, 1.2), 0, 0, Math.PI * 2);
    ctx.fill();
    if (ry < 4) return;
    ctx.fillStyle = pupil;
    ctx.beginPath();
    ctx.arc(x + look * 8, y + 2, Math.min(rx, ry) * 0.42, 0, Math.PI * 2);
    ctx.fill();
  }

  function frame(t) {
    if (t > nextBlink) {
      blinkUntil = t + 140;
      nextBlink = t + 2200 + Math.random() * 2600;
    }
    if (t > nextLook) {
      lookTarget = (Math.random() * 2 - 1) * 0.9;
      nextLook = t + 1800 + Math.random() * 2400;
    }
    lookX += (lookTarget - lookX) * 0.04;
    const blink = t < blinkUntil ? 1 : 0;
    if (style === "classic") drawClassic(t, blink, lookX);
    else if (style === "custom") drawCustom(t);
    else drawBlob(t, blink, lookX);
    requestAnimationFrame(frame);
  }

  function nudgeBurnIn() {
    const amp = 12;
    burnX = Math.round((Math.random() * 2 - 1) * amp);
    burnY = Math.round((Math.random() * 2 - 1) * amp);
    shift.style.transform = "translate(" + burnX + "px, " + burnY + "px)";
  }

  phone.addEventListener("click", function (ev) {
    if (ev.target.closest("#back-minion")) return;
    dispatch("TAP");
  });

  grok.addEventListener("pointerdown", function () {
    dispatch("ACTIVITY");
  });

  backMinion.addEventListener("click", function (ev) {
    ev.stopPropagation();
    dispatch("RETURN_TO_MINION");
  });

  pcToggle.addEventListener("change", function () {
    dispatch(pcToggle.checked ? "PC_ON" : "PC_OFF");
  });

  manualPower.addEventListener("click", function () {
    dispatch("MANUAL_POWER");
  });

  idleSeconds.addEventListener("change", function () {
    const seconds = Number(idleSeconds.value) || 10;
    dispatch("SET_IDLE_TIMEOUT", { idleTimeoutMs: seconds * 1000 });
  });

  avatarStyle.addEventListener("change", function () {
    style = avatarStyle.value;
  });

  avatarFile.addEventListener("change", function () {
    const file = avatarFile.files && avatarFile.files[0];
    if (!file) return;
    const img = new Image();
    img.onload = function () {
      customImage = img;
      style = "custom";
      avatarStyle.value = "custom";
    };
    img.src = URL.createObjectURL(file);
  });

  fullscreenBtn.addEventListener("click", function () {
    const target = phone;
    if (!document.fullscreenElement) {
      (target.requestFullscreen || target.webkitRequestFullscreen).call(target);
    } else {
      (document.exitFullscreen || document.webkitExitFullscreen).call(document);
    }
  });

  simToggle.addEventListener("click", function () {
    const collapsed = simBar.classList.toggle("collapsed");
    simToggle.setAttribute("aria-expanded", collapsed ? "false" : "true");
  });

  renderClock();
  refreshWeather();
  renderDock();
  requestAnimationFrame(frame);
  setInterval(renderClock, 1000);
  setInterval(refreshWeather, 30 * 60 * 1000);
  setInterval(function () {
    dispatch("TICK");
  }, 250);
  setInterval(nudgeBurnIn, 45_000);
  setTimeout(nudgeBurnIn, 8_000);
})();
