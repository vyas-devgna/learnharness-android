export const ANDROID_RELEASES_URL = "https://github.com/vyas-devgna/learnharness-android/releases";

function androidVersion(version: string): number[] | null {
	const match = /^(\d+)\.(\d+)\.(\d+)-android\.(\d+)-rc\.(\d+)$/.exec(version);
	if (!match) return null;
	const parts = match.slice(1).map(Number);
	return parts.every(Number.isSafeInteger) ? parts : null;
}

function compareVersions(a: number[], b: number[]): number {
	for (const [index, part] of a.entries()) {
		const difference = part - (b[index] ?? 0);
		if (difference !== 0) return difference;
	}
	return 0;
}

export function findAndroidUpdate(releases: unknown, installed: string): string | null {
	const version = androidVersion(installed);
	if (!version || !Array.isArray(releases)) throw new Error("Invalid Android release metadata");
	let newest = version;
	let tag: string | null = null;
	for (const release of releases) {
		if (release?.draft !== false || typeof release.tag_name !== "string" || !release.tag_name.startsWith("v")) continue;
		const name = release.tag_name.slice(1);
		const parts = androidVersion(name);
		if (!parts || compareVersions(parts, newest) <= 0 || !Array.isArray(release.assets)) continue;
		if (!release.assets.some((asset: { name?: string } | null) => asset?.name === `learnharness-${name}-arm64-v8a.apk`)) continue;
		newest = parts;
		tag = release.tag_name;
	}
	return tag;
}
