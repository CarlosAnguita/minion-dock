/**
 * Testable dock state machine shared conceptually with the Android app.
 * PC on/off, manual keep-on, tap -> Grok Bot, idle return to Minion.
 */
(function (root, factory) {
  if (typeof module === "object" && module.exports) {
    module.exports = factory();
  } else {
    root.MinionDockState = factory();
  }
})(typeof self !== "undefined" ? self : this, function () {
  const DEFAULT_IDLE_MS = 10_000;

  function createState(overrides) {
    return Object.assign(
      {
        pcOn: true,
        manualKeepOn: false,
        screenOn: true,
        dimmed: false,
        screensaverVisible: true,
        grokBotOpen: false,
        lastActivityMs: 0,
        idleTimeoutMs: DEFAULT_IDLE_MS,
        nowMs: 0,
      },
      overrides || {}
    );
  }

  function keepAwake(state) {
    return Boolean(state.pcOn || state.manualKeepOn);
  }

  function applyPower(state) {
    if (keepAwake(state)) {
      state.screenOn = true;
      state.dimmed = false;
    } else {
      // Pre-unlock / no-root preview: dim to black instead of a real sleep.
      state.screenOn = true;
      state.dimmed = true;
      state.grokBotOpen = false;
      state.screensaverVisible = true;
    }
    return state;
  }

  function reduce(prev, event) {
    const state = Object.assign({}, prev);
    const now = event.nowMs != null ? event.nowMs : state.nowMs;
    state.nowMs = now;
    let launchGrokBot = false;
    let returnToMinion = false;

    switch (event.type) {
      case "PC_ON":
        state.pcOn = true;
        applyPower(state);
        state.screensaverVisible = true;
        state.grokBotOpen = false;
        break;
      case "PC_OFF":
        state.pcOn = false;
        applyPower(state);
        break;
      case "MANUAL_POWER":
        if (!state.pcOn) {
          if (state.manualKeepOn && !state.dimmed) {
            // Second press: release manual keep-on and dim/sleep.
            state.manualKeepOn = false;
            applyPower(state);
          } else {
            state.manualKeepOn = true;
            state.screenOn = true;
            state.dimmed = false;
          }
        }
        break;
      case "SCREEN_ON":
        state.screenOn = true;
        state.dimmed = false;
        if (!state.pcOn) {
          state.manualKeepOn = true;
        }
        break;
      case "SCREEN_OFF":
        state.manualKeepOn = false;
        state.screenOn = false;
        state.dimmed = false;
        state.grokBotOpen = false;
        state.screensaverVisible = true;
        break;
      case "TAP":
        if (state.dimmed) {
          break;
        }
        if (keepAwake(state) && state.screensaverVisible) {
          state.screensaverVisible = false;
          state.grokBotOpen = true;
          state.lastActivityMs = now;
          launchGrokBot = true;
        } else if (state.grokBotOpen) {
          state.lastActivityMs = now;
        }
        break;
      case "ACTIVITY":
        if (state.grokBotOpen) {
          state.lastActivityMs = now;
        }
        break;
      case "TICK":
        if (
          state.grokBotOpen &&
          now - state.lastActivityMs >= state.idleTimeoutMs
        ) {
          state.grokBotOpen = false;
          state.screensaverVisible = true;
          returnToMinion = true;
        }
        break;
      case "RETURN_TO_MINION":
        state.grokBotOpen = false;
        state.screensaverVisible = true;
        state.lastActivityMs = now;
        returnToMinion = true;
        break;
      case "SET_IDLE_TIMEOUT":
        state.idleTimeoutMs = Math.max(1000, Number(event.idleTimeoutMs) || DEFAULT_IDLE_MS);
        break;
      default:
        break;
    }

    return { state, launchGrokBot, returnToMinion, keepAwake: keepAwake(state) };
  }

  return { createState, reduce, keepAwake, DEFAULT_IDLE_MS };
});
