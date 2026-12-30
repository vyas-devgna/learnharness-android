import assert from "node:assert/strict";
import { spawn } from "node:child_process";
import { once } from "node:events";
import { cp, mkdir, mkdtemp, rm, writeFile } from "node:fs/promises";
import { createServer } from "node:net";
import { tmpdir } from "node:os";
import path from "node:path";
import { setTimeout as delay } from "node:timers/promises";
import puppeteer from "puppeteer-core";

const chrome = process.env.LH_TEST_CHROME;
if (!chrome) throw new Error("Set LH_TEST_CHROME to a Chromium or Edge executable.");
const profile = await mkdtemp(path.join(tmpdir(), "lh-android-web-"));
const root = path.resolve(import.meta.dirname, "..");
const fixtures = path.join(root, "tests/fixtures/golden-data");
const out = process.env.LH_MOBILE_CAPTURES;
const listener = createServer().listen(0, "127.0.0.1");
await once(listener, "listening");
const { port } = listener.address();
await new Promise((resolve) => listener.close(resolve));
const base = `http://127.0.0.1:${port}`;
const version = "0.4.1-android.5-rc.1";
let browser;
let server;
try {
	await cp(fixtures, path.join(profile, "data"), { recursive: true });
	const demoId = "chat_android_showcase";
	const time = Date.parse("2026-12-29T12:00:00Z");
	await writeFile(path.join(profile, "data/chats", demoId + ".json"), JSON.stringify({
		id: demoId, title: "How plants use light", createdAt: new Date(time).toISOString(), updatedAt: new Date(time).toISOString(),
		messages: [
			{ id: "demo-user", role: "user", content: "How do plants use light to make sugar?", timestamp: time },
			{ id: "demo-teacher", role: "assistant", api: "openai-completions", provider: "demo", model: "fixture", stopReason: "stop",
				content: [{ type: "text", text: "### From light to sugar\n\nA leaf is like a small workshop. **Chlorophyll** captures light energy. The plant uses that energy to build sugars from water and carbon dioxide.\n\nOne way to remember it: light powers the work, while water and carbon dioxide supply the ingredients.\n\n**Try it:** If a leaf is kept in the dark, which part of the process loses its energy source?" }],
				timestamp: time + 1000, usage: { input: 0, output: 0, cacheRead: 0, cacheWrite: 0, totalTokens: 0,
					cost: { input: 0, output: 0, cacheRead: 0, cacheWrite: 0, total: 0 } } },
		],
	}));
	if (out) await mkdir(out, { recursive: true });
	server = spawn(process.execPath, ["server.js"], {
		cwd: path.join(root, ".next/standalone"),
		env: {
			SystemRoot: process.env.SystemRoot, HOME: profile, USERPROFILE: profile, TMPDIR: tmpdir(),
			HOSTNAME: "127.0.0.1", PORT: String(port), NODE_ENV: "production", NEXT_TELEMETRY_DISABLED: "1",
			LH_DATA_DIR: path.join(profile, "data"), LH_AUTH_FILE: path.join(profile, "auth.json"),
			LH_ANDROID_VERSION: version,
		},
		stdio: ["ignore", "inherit", "inherit"],
	});
	const deadline = Date.now() + 45_000;
	for (;;) {
		if (server.exitCode !== null || Date.now() > deadline) throw new Error("Standalone server did not become ready");
		const response = await fetch(base + "/api/android/releases", { signal: AbortSignal.timeout(1500) }).catch(() => null);
		if (response?.ok) break;
		await delay(120);
	}
	browser = await puppeteer.launch({
		executablePath: chrome,
		headless: true,
		userDataDir: path.join(profile, "chrome"),
		args: ["--no-sandbox", "--disable-background-networking", "--disable-sync"],
	});
	const page = await browser.newPage();
	await page.setUserAgent((await browser.userAgent()) + " LearnHarnessAndroid");
	await page.evaluateOnNewDocument(() => {
		const commands = [];
		window.lhTestAndroidCommands = commands;
		window.lhAndroidCommand = (command, id, value) => {
			commands.push({ command, id, value });
			if (command === "read-stop") {
				window.dispatchEvent(new CustomEvent("lh-android-reading", { detail: { id, state: "done", value: "" } }));
			}
			if (command === "backup-status") {
				window.dispatchEvent(new CustomEvent("lh-android-backup", { detail: { enabled: false, message: "Automatic backups are off." } }));
			}
		};
	});
	await page.setRequestInterception(true);
	page.on("request", (request) => {
		const url = new URL(request.url());
		if (url.pathname === "/api/android/releases" && url.searchParams.has("check")) {
			void request.respond({
				contentType: "application/json",
				body: JSON.stringify({ installed: version, update: { tag: "v0.4.1-android.6-rc.1", url: "https://github.com/vyas-devgna/learnharness-android/releases/tag/v0.4.1-android.6-rc.1" } }),
			});
		} else if (url.origin !== base && url.protocol === "https:") void request.abort();
		else void request.continue();
	});
	const errors = [];
	page.on("pageerror", (error) => errors.push(error.message));
	const widths = [320, 340, 360, 375, 384, 390, 393, 400, 412, 430, 480, 600, 639, 640, 641, 768, 900, 927, 928, 929, 1024];
	const viewport = (width, height = width < 600 ? 800 : 560) =>
		page.setViewport({ width, height, isMobile: true, hasTouch: true, deviceScaleFactor: 2 });
	const navigation = async (route) => {
		const response = await page.goto(base + route, { waitUntil: "domcontentloaded", timeout: 60_000 });
		assert.equal(response.status(), 200, route);
		await page.waitForSelector(".lh-sidebar", { timeout: 15_000 });
	};
	const capture = async (name) => {
		if (!out) return;
		await page.evaluate(() => document.fonts.ready);
		await page.screenshot({ path: path.join(out, name + ".png") });
	};
	const teach = "/chat/chat_mv27rrra_feff23b6";
	const practice = "/chat/chat_mv293wv5_10656952";
	let narrowChecks = 0;
	for (const route of ["/", teach, practice, "/chat/new?mode=practice"]) {
		await viewport(360);
		await navigation(route);
		for (const width of widths) {
			await viewport(width);
			await page.evaluate(() => new Promise((resolve) => requestAnimationFrame(() => requestAnimationFrame(resolve))));
			const overflow = await page.evaluate(() => document.documentElement.scrollWidth - window.innerWidth);
			assert.ok(overflow <= 1, `${route} at ${width}px overflows by ${overflow}px`);
			narrowChecks++;
		}
	}
	await viewport(360);
	await navigation("/");
	await page.waitForSelector("canvas", { timeout: 15_000 });
	await capture("knowledge-graph");

	await navigation("/chat/" + demoId);
	const read = await page.waitForSelector("[data-testid=android-read-aloud]");
	await read.evaluate((button) => button.scrollIntoView({ block: "center" }));
	await capture("lesson");
	await read.click();
	await page.waitForFunction(() => window.lhTestAndroidCommands.some((item) => item.command === "read" && item.value.includes("Chlorophyll")));
	await page.click("[data-testid=android-read-aloud]");
	await page.waitForFunction(() => document.querySelector("[data-testid=android-read-aloud]")?.textContent.includes("Read aloud"));

	await navigation("/chat/new");
	await page.waitForSelector("[data-file-path-input]");
	const shared = "A browser passage about effective study.";
	await page.evaluate((value) => {
		sessionStorage.setItem("lh-android-share", value);
		window.dispatchEvent(new Event("lh-android-share"));
	}, shared);
	await page.waitForFunction(() => Array.from(document.querySelectorAll("button")).some((button) => button.textContent === "Add to draft"));
	await capture("share-to-draft");
	await page.locator("::-p-aria(Add to draft)").click();
	await page.waitForFunction((value) => (document.querySelector("[data-file-path-input]")?.textContent ?? "").includes(value), {}, shared);
	assert.equal(await page.evaluate(() => sessionStorage.getItem("lh-android-share")), null);
	assert.equal(new URL(page.url()).pathname, "/chat/new", "Sharing must not submit a lesson");

	await page.locator("[aria-label='Open sidebar']").click();
	await page.locator("[data-testid=settings-entry]").click();
	await page.locator("[data-testid=settings-nav-general]").click();
	await page.waitForFunction((name) => document.querySelector("[data-testid=row-version]")?.textContent.includes(name), {}, version);
	await page.waitForFunction(() => document.querySelector("[data-testid=backup-restore]")?.textContent.includes("Automatic encrypted backups"));
	await capture("settings-and-backup");
	await page.locator("[data-testid=row-version] button").click();
	await page.waitForFunction(() => document.querySelector("[data-testid=row-version]")?.textContent.includes("android.6-rc.1 is available"));
	assert.notEqual(await page.$("[data-testid=backup-restore]"), null);
	await page.keyboard.press("Escape");
	await page.waitForSelector("[data-testid=settings-dialog]", { hidden: true });

	assert.deepEqual(errors, [], "Browser page errors");
	console.log(`${narrowChecks} responsive checks, read-aloud bridge, share-to-draft, lazy Settings, backup status, manual update and Escape passed.`);
} finally {
	await browser?.close();
	if (server?.exitCode === null) {
		const exited = once(server, "close");
		server.kill();
		await exited;
	}
	await rm(profile, { recursive: true, force: true, maxRetries: 5, retryDelay: 100 });
}
