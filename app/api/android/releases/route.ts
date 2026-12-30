import { ANDROID_RELEASES_URL, findAndroidUpdate } from "@/lib/android-releases";

export const dynamic = "force-dynamic";

export async function GET(request: Request) {
	const installed = process.env.LH_ANDROID_VERSION;
	if (!installed) return new Response(null, { status: 404 });
	const headers = { "Cache-Control": "no-store" };
	const url = new URL(request.url);
	if (!url.searchParams.has("check")) return Response.json({ installed }, { headers });
	try {
		const response = await fetch("https://api.github.com/repos/vyas-devgna/learnharness-android/releases?per_page=20", {
			headers: { Accept: "application/vnd.github+json" },
			cache: "no-store",
			redirect: "error",
			signal: AbortSignal.timeout(8_000),
		});
		if (!response.ok) throw new Error("GitHub releases unavailable");
		const tag = findAndroidUpdate(await response.json(), installed);
		return Response.json({ installed, update: tag && { tag, url: `${ANDROID_RELEASES_URL}/tag/${tag}` } }, { headers });
	} catch {
		return Response.json({ installed, error: "Couldn’t check for Android updates. Try again later." }, { headers, status: 502 });
	}
}
