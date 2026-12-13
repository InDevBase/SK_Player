/**
 * Probe: which models does the installed agent consider available (valid credentials),
 * and can a GLM model answer a real prompt?
 *
 * Run:  node harness/models_probe.mjs
 * Writes harness/models_probe.json
 */
import { createRequire } from "node:module";
import { writeFileSync } from "node:fs";

const require = createRequire("/home/ubuntu/.npm/_npx/6a22fa5b6b8c03fb/node_modules/free-pi-cli/node_modules/@earendil-works/pi-coding-agent/");
const pi = await import("/home/ubuntu/.npm/_npx/6a22fa5b6b8c03fb/node_modules/free-pi-cli/node_modules/@earendil-works/pi-coding-agent/dist/index.js");

const out = { ts: new Date().toISOString(), available: [], all: [], glm: null, probe: null };

const runtime = await pi.ModelRuntime.create();
const available = await runtime.getAvailable();
out.available = available.map((m) => `${m.provider}/${m.id}`);

try {
	const all = await runtime.getAll?.();
	if (Array.isArray(all)) out.all = all.map((m) => `${m.provider}/${m.id}`);
} catch (e) {
	out.allError = String(e);
}

const glmModel =
	runtime.getModel("free-pi", "glm-5.2-highspeed") ??
	available.find((m) => /glm/i.test(m.id) || /glm/i.test(m.provider)) ??
	null;
out.glm = glmModel ? `${glmModel.provider}/${glmModel.id}` : null;

if (glmModel) {
	let text = "";
	try {
		const { session } = await pi.createAgentSession({ model: glmModel, modelRuntime: runtime });
		session.subscribe((event) => {
			if (event.type === "message_update" && event.assistantMessageEvent?.type === "text_delta") {
				text += event.assistantMessageEvent.delta;
			}
		});
		await session.prompt("Reply with exactly: GLM-OK");
		session.dispose();
		out.probe = { ok: text.trim().length > 0, text: text.trim().slice(0, 200) };
	} catch (e) {
		out.probe = { ok: false, error: String(e).slice(0, 300) };
	}
}

writeFileSync(new URL("./models_probe.json", import.meta.url), JSON.stringify(out, null, 2));
console.log(JSON.stringify(out, null, 2));
