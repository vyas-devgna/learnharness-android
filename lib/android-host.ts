"use client";

import { useSyncExternalStore } from "react";

declare global {
	interface Window {
		lhAndroidCommand?: (command: string, id?: string, value?: string) => void;
		lhAndroidOnDeviceDictation?: boolean;
	}
}

export type AndroidSpeechEvent = CustomEvent<{ id: string; state: string; value: string }>;

function subscribe(callback: () => void) {
	window.addEventListener("lh-android-bridge", callback);
	return () => window.removeEventListener("lh-android-bridge", callback);
}

export function useAndroidHost() {
	return useSyncExternalStore(subscribe, () => Boolean(window.lhAndroidCommand), () => false);
}
