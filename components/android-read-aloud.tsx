"use client";

import { useEffect, useRef, useState, type MouseEvent } from "react";
import { SquareIcon, Volume2Icon } from "lucide-react";
import { type AndroidSpeechEvent } from "@/lib/android-host";

export function AndroidReadAloud() {
	const active = useRef<string | null>(null);
	const [reading, setReading] = useState(false);
	const [error, setError] = useState("");
	useEffect(() => {
		const receive = (event: Event) => {
			const { id, state, value } = (event as AndroidSpeechEvent).detail;
			if (id !== active.current || state === "reading") return;
			active.current = null;
			setReading(false);
			if (state === "error") setError(value);
		};
		window.addEventListener("lh-android-reading", receive);
		return () => {
			window.removeEventListener("lh-android-reading", receive);
			if (active.current) window.lhAndroidCommand?.("read-stop", active.current);
		};
	}, []);
	const toggle = (event: MouseEvent<HTMLButtonElement>) => {
		if (active.current) {
			window.lhAndroidCommand?.("read-stop", active.current);
			return;
		}
		const source = event.currentTarget.closest(".lh-source-passage")?.querySelector(".lh-prose");
		if (!source) return;
		const copy = source.cloneNode(true) as HTMLElement;
		for (const item of copy.querySelectorAll("pre, code, .katex, svg, table, button, [data-testid^=md-mermaid]")) item.remove();
		const text = Array.from(copy.querySelectorAll("p, h1, h2, h3, h4, h5, h6"))
			.map((line) => line.textContent?.trim()).filter(Boolean).join("\n")
			|| copy.textContent?.trim() || "";
		if (!text) {
			setError("This passage has no readable lesson text.");
			return;
		}
		if (text.length > 40000) {
			setError("This passage is too long for Android read aloud.");
			return;
		}
		const id = crypto.randomUUID();
		active.current = id;
		setReading(true);
		setError("");
		window.lhAndroidCommand?.("read", id, text);
	};
	const Icon = reading ? SquareIcon : Volume2Icon;
	return (
		<div className="mt-1">
			<button type="button" data-testid="android-read-aloud" className="inline-flex min-h-12 items-center gap-2 rounded-md px-2 text-xs text-muted-foreground" onClick={toggle}>
				<Icon className="size-4" aria-hidden />{reading ? "Stop reading" : "Read aloud"}
			</button>
			{error && <p role="status" className="text-sm text-muted-foreground">{error}</p>}
		</div>
	);
}
