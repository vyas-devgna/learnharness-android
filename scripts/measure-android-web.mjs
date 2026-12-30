import { spawn } from "node:child_process";
import { once } from "node:events";
import { mkdtemp, readFile, rm } from "node:fs/promises";
import { createConnection, createServer } from "node:net";
import { tmpdir } from "node:os";
import path from "node:path";
import { setTimeout as delay } from "node:timers/promises";
import { gzipSync } from "node:zlib";

// Measure the standalone server without a real profile or provider account.
const root = path.resolve(import.meta.dirname, "../.next/standalone");
const routes = ["/", "/chat/new", "/api/settings"];
const repetitions = Number(process.env.LH_BENCH_REPETITIONS ?? 3);
if (!Number.isInteger(repetitions) || repetitions < 1 || repetitions > 20) {
	throw new Error("LH_BENCH_REPETITIONS must be between 1 and 20");
}
await readFile(path.join(root, "server.js"));

async function measure(route) {
	const profile = await mkdtemp(path.join(tmpdir(), "lh-android-benchmark-"));
	const listener = createServer();
	listener.listen(0, "127.0.0.1");
	await once(listener, "listening");
	const { port } = listener.address();
	await new Promise((resolve) => listener.close(resolve));
	const base = `http://127.0.0.1:${port}`;
	const started = performance.now();
	const child = spawn(process.execPath, ["server.js"], {
		cwd: root,
		env: {
			SystemRoot: process.env.SystemRoot,
			TEMP: process.env.TEMP ?? tmpdir(),
			TMPDIR: tmpdir(),
			HOME: profile,
			USERPROFILE: profile,
			NODE_ENV: "production",
			HOSTNAME: "127.0.0.1",
			PORT: String(port),
			LH_DATA_DIR: path.join(profile, "data"),
			LH_AUTH_FILE: path.join(profile, "auth.json"),
			NEXT_TELEMETRY_DISABLED: "1",
		},
		stdio: ["ignore", "pipe", "pipe"],
	});
	const exited = once(child, "close");
	let output = "";
	for (const pipe of [child.stdout, child.stderr]) {
		pipe.on("data", (chunk) => { output = (output + chunk).slice(-4096); });
	}
	try {
		const deadline = started + 20_000;
		for (;;) {
			if (child.exitCode !== null || performance.now() > deadline) {
				throw new Error(`Server failed to listen for ${route}: ${output}`);
			}
			const socket = createConnection({ port, host: "127.0.0.1" });
			try {
				await once(socket, "connect");
				break;
			} catch (error) {
				if (error.code !== "ECONNREFUSED") throw error;
			} finally {
				socket.destroy();
			}
			await delay(20);
		}
		const listening = performance.now();
		const response = await fetch(base + route, { signal: AbortSignal.timeout(60_000) });
		if (!response.ok) throw new Error(`${route}: HTTP ${response.status}`);
		const html = await response.text();
		const complete = performance.now();
		const scripts = [...new Set([...html.matchAll(/<script[^>]+src="(\/_next\/static\/[^"]+\.js)"/g)].map((match) => match[1]))];
		const buffers = await Promise.all(scripts.map((src) => readFile(path.join(root, src.replace("/_next/", ".next/")))));
		return {
			portMs: Math.round(listening - started),
			firstResponseMs: Math.round(complete - listening),
			totalMs: Math.round(complete - started),
			scriptCount: buffers.length,
			scriptBytes: buffers.reduce((size, buffer) => size + buffer.length, 0),
			scriptGzipBytes: buffers.reduce((size, buffer) => size + gzipSync(buffer).length, 0),
		};
	} catch (error) {
		throw new Error(`Failed measuring ${route}: ${output}`, { cause: error });
	} finally {
		child.kill();
		await exited;
		await rm(profile, { recursive: true, force: true, maxRetries: 5, retryDelay: 100 });
	}
}

const results = {};
for (const route of routes) {
	results[route] = [];
	for (let run = 0; run < repetitions; run++) results[route].push(await measure(route));
}
console.log(JSON.stringify({ node: process.version, platform: process.platform, results }, null, 2));
if (process.argv.includes("--check")) {
	const budgets = { "/": 540_000, "/chat/new": 500_000 };
	for (const [route, limit] of Object.entries(budgets)) {
		const [{ scriptGzipBytes }] = results[route];
		if (scriptGzipBytes > limit) throw new Error(`${route} loads ${scriptGzipBytes} bytes gzipped. Budget is ${limit}.`);
	}
}
