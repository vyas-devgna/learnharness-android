import assert from "node:assert/strict";
import { test } from "node:test";
import { findAndroidUpdate } from "../lib/android-releases.ts";

function release(tag: string, options: { draft?: boolean; debug?: boolean } = {}) {
	return {
		tag_name: `v${tag}`,
		draft: options.draft ?? false,
		assets: [{ name: `learnharness-${tag}-arm64-v8a${options.debug ? "-debug" : ""}.apk` }],
	};
}

test("Android updates pick the numerically newest published signed ARM64 build", () => {
	assert.equal(findAndroidUpdate([
		release("0.4.1-android.9-rc.4"),
		release("0.4.1-android.20-rc.1", { debug: true }),
		release("0.4.1-android.21-rc.1", { draft: true }),
		release("0.4.1-android.10-rc.2"),
		release("0.4.1"),
	], "0.4.1-android.5-rc.1"), "v0.4.1-android.10-rc.2");
});

test("Android updates never suggest the installed or older releases", () => {
	assert.equal(findAndroidUpdate([
		release("0.4.1-android.5-rc.1"),
		release("0.4.1-android.4-rc.1"),
	], "0.4.1-android.5-rc.1"), null);
	assert.throws(() => findAndroidUpdate({}, "0.4.1-android.5-rc.1"));
});
