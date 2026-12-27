import { createRequire } from "node:module";
import assert from "node:assert/strict";

const require = createRequire(import.meta.url);
const { createState, reduce } = require("../state.js");

function dispatch(state, type, extra = {}) {
  return reduce(state, { type, nowMs: extra.nowMs ?? state.nowMs, ...extra }).state;
}

// PC on -> screen awake, screensaver visible
{
  let s = createState({ pcOn: false, dimmed: true });
  s = dispatch(s, "PC_ON", { nowMs: 1 });
  assert.equal(s.pcOn, true);
  assert.equal(s.dimmed, false);
  assert.equal(s.screensaverVisible, true);
}

// PC off without manual keep-on -> dimmed black (no-root preview)
{
  let s = createState({ pcOn: true });
  s = dispatch(s, "PC_OFF", { nowMs: 2 });
  assert.equal(s.pcOn, false);
  assert.equal(s.manualKeepOn, false);
  assert.equal(s.dimmed, true);
}

// Manual power with PC off keeps screen on until pressed again
{
  let s = createState({ pcOn: true });
  s = dispatch(s, "PC_OFF", { nowMs: 3 });
  s = dispatch(s, "MANUAL_POWER", { nowMs: 4 });
  assert.equal(s.manualKeepOn, true);
  assert.equal(s.dimmed, false);
  s = dispatch(s, "MANUAL_POWER", { nowMs: 5 });
  assert.equal(s.manualKeepOn, false);
  assert.equal(s.dimmed, true);
}

// Tap opens Grok Bot; idle timeout returns to Minion
{
  let s = createState({ pcOn: true, idleTimeoutMs: 10_000, lastActivityMs: 0 });
  const tap = reduce(s, { type: "TAP", nowMs: 100 });
  s = tap.state;
  assert.equal(tap.launchGrokBot, true);
  assert.equal(s.grokBotOpen, true);
  assert.equal(s.screensaverVisible, false);

  s = dispatch(s, "TICK", { nowMs: 5_000 });
  assert.equal(s.grokBotOpen, true);

  const idle = reduce(s, { type: "TICK", nowMs: 10_100 });
  s = idle.state;
  assert.equal(idle.returnToMinion, true);
  assert.equal(s.grokBotOpen, false);
  assert.equal(s.screensaverVisible, true);
}

// Activity while Grok Bot is open resets the idle timer
{
  let s = createState({ pcOn: true, idleTimeoutMs: 10_000 });
  s = dispatch(s, "TAP", { nowMs: 0 });
  s = dispatch(s, "ACTIVITY", { nowMs: 8_000 });
  s = dispatch(s, "TICK", { nowMs: 12_000 });
  assert.equal(s.grokBotOpen, true);
  s = dispatch(s, "TICK", { nowMs: 18_000 });
  assert.equal(s.screensaverVisible, true);
}

console.log("preview state machine tests passed");
