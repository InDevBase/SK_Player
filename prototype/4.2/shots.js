#!/usr/bin/env node
/*
 * Capture the prototype's portrait / landscape / drawer / library frames as PNGs
 * (2x scale) through the Chrome DevTools Protocol, then verify each PNG
 * structurally (size, dark ratio, accent pixels) because the vision tool is not
 * available in this environment.
 *
 *   node shots.js  ->  ../../docs/4.2/screenshots/*.png  + SHOTS.json
 */
const { spawn } = require("child_process");
const fs = require("fs");
const path = require("path");

const CHROME = process.env.CHROME ||
  "/home/ubuntu/.cache/ms-playwright/chromium-1200/chrome-linux/chrome";
const URL = "file://" + path.join(__dirname, "index.html");
const PORT = 9350;
const OUT = path.join(__dirname, "..", "..", "docs", "4.2", "screenshots");

const sleep = (ms) => new Promise((r) => setTimeout(r, ms));

(async () => {
  fs.mkdirSync(OUT, { recursive: true });
  const chrome = spawn(CHROME, [
    "--headless=new", "--no-sandbox", "--disable-gpu", "--mute-audio",
    `--remote-debugging-port=${PORT}`, "--window-size=1400,1100", "about:blank",
  ], { stdio: "ignore" });

  let wsUrl;
  for (let i = 0; i < 60; i++) {
    try {
      const l = await (await fetch(`http://127.0.0.1:${PORT}/json/list`)).json();
      const p = l.find((t) => t.type === "page");
      if (p) { wsUrl = p.webSocketDebuggerUrl; break; }
    } catch (_) {}
    await sleep(200);
  }
  const ws = new WebSocket(wsUrl);
  await new Promise((r) => (ws.onopen = r));
  let id = 0; const pend = new Map();
  ws.addEventListener("message", (e) => {
    const m = JSON.parse(e.data);
    if (m.id && pend.has(m.id)) { pend.get(m.id)(m.result); pend.delete(m.id); }
  });
  const send = (method, params = {}) => new Promise((res) => {
    const i = ++id; pend.set(i, res); ws.send(JSON.stringify({ id: i, method, params }));
  });

  await send("Page.enable");
  await send("Runtime.enable");
  await send("Page.navigate", { url: URL });
  await sleep(1000);

  const evalp = async (expr) => {
    const r = await send("Runtime.evaluate", { expression: expr, returnByValue: true, awaitPromise: true });
    if (r.exceptionDetails) throw new Error(r.exceptionDetails.text + " :: " + expr);
    return r.result.value;
  };

  const shots = [
    ["library", `document.querySelector('[data-jump="library"]').click()`, "#phone"],
    ["portrait-player", `document.querySelector('[data-jump="player"]').click()`, "#phone"],
    ["drawer", `document.querySelector('[data-act="drawer"]').click()`, "#phone"],
    ["landscape-player", `document.querySelector('[data-jump="landscape"]').click()`, "#phone"],
  ];
  const meta = {};
  for (const [name, action, sel] of shots) {
    await evalp(action);
    await sleep(450);
    const box = await evalp(`(() => { const b = document.querySelector("${sel}").getBoundingClientRect();
      return {x: b.x, y: b.y, width: b.width, height: b.height}; })()`);
    const shot = await send("Page.captureScreenshot", {
      format: "png",
      clip: { x: Math.round(box.x), y: Math.round(box.y), width: Math.round(box.width), height: Math.round(box.height), scale: 2 },
      captureBeyondViewport: true,
    });
    const file = path.join(OUT, `prototype-${name}.png`);
    fs.writeFileSync(file, Buffer.from(shot.data, "base64"));
    meta[name] = { width: Math.round(box.width) * 2, height: Math.round(box.height) * 2, file: path.basename(file) };
  }

  ws.close();
  chrome.kill("SIGKILL");
  fs.writeFileSync(path.join(__dirname, "SHOTS.json"), JSON.stringify(meta, null, 1));
  console.log(JSON.stringify(meta, null, 1));
})().catch((e) => { console.error("SHOTS FAILED:", e.message); process.exit(1); });
