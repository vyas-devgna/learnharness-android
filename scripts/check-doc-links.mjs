import { existsSync, readdirSync, readFileSync, statSync } from "node:fs";
import path from "node:path";
import { fileURLToPath } from "node:url";
import { fromMarkdown } from "mdast-util-from-markdown";

const root = fileURLToPath(new URL("../", import.meta.url));
const entries = ["README.md", "CHANGELOG.md", "CONTRIBUTING.md", "SECURITY.md"];
for (const file of readdirSync(path.join(root, "docs"), { recursive: true })) {
	if (file.endsWith(".md")) entries.push(path.join("docs", file));
}

function walk(node, visit) {
	visit(node);
	for (const child of node.children ?? []) walk(child, visit);
}

function text(node) {
	return node.value ?? node.children?.map(text).join("") ?? "";
}

const anchors = new Map();
function documentAnchors(file) {
	if (!anchors.has(file)) {
		const counts = new Map();
		const ids = new Set();
		walk(fromMarkdown(readFileSync(file, "utf8")), (node) => {
			if (node.type === "heading") {
				const slug = text(node).toLowerCase().trim().replace(/[^\p{L}\p{N}_ -]/gu, "").replaceAll(" ", "-");
				const duplicates = counts.get(slug) ?? 0;
				ids.add(duplicates ? `${slug}-${duplicates}` : slug);
				counts.set(slug, duplicates + 1);
			} else if (node.type === "html") {
				for (const match of node.value.matchAll(/\b(?:id|name)="([^"]+)"/g)) ids.add(match[1]);
			}
		});
		anchors.set(file, ids);
	}
	return anchors.get(file);
}

const failures = [];
let checked = 0;
for (const entry of entries) {
	const file = path.join(root, entry);
	const check = (href, node) => {
		if (/^(?:[a-z][a-z\d+.-]*:|\/\/)/i.test(href)) return;
		const [route, fragment] = href.split("#", 2).map(decodeURIComponent);
		const target = route ? path.resolve(path.dirname(file), route) : file;
		checked++;
		const report = (issue) => failures.push(`${entry}:${node.position.start.line} ${issue}: ${href}`);
		if (path.relative(root, target).startsWith("..") || !existsSync(target)) report("missing local target");
		else if (fragment && target.endsWith(".md") && statSync(target).isFile() && !documentAnchors(target).has(fragment)) report("missing anchor");
	};
	walk(fromMarkdown(readFileSync(file, "utf8")), (node) => {
		if (["link", "image", "definition"].includes(node.type)) check(node.url, node);
		if (node.type === "html") {
			for (const match of node.value.matchAll(/\b(?:href|src)="([^"]+)"/g)) check(match[1], node);
		}
	});
}

if (failures.length) {
	console.error(failures.join("\n"));
	process.exitCode = 1;
} else console.log(`Checked ${checked} local documentation links across ${entries.length} files.`);
