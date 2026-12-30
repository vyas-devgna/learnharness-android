"use client";

import { useEffect, useRef, useState } from "react";
import { DownloadIcon, GitMergeIcon, LockIcon, ShieldCheckIcon, Trash2Icon, UploadIcon, XIcon } from "lucide-react";
import { useAndroidHost } from "@/lib/android-host";

interface Summary {
	sessions: number;
	graphRecords: number;
	promptOverrides: number;
	includesSettings: boolean;
}

export function BackupRestoreSection() {
	const android = useAndroidHost();
	const input = useRef<HTMLInputElement>(null);
	const [file, setFile] = useState<File | null>(null);
	const [password, setPassword] = useState("");
	const [downloadUrl, setDownloadUrl] = useState("");
	const [summary, setSummary] = useState<Summary | null>(null);
	const [busy, setBusy] = useState(false);
	const [confirmReplace, setConfirmReplace] = useState(false);
	const [message, setMessage] = useState("");
	const [error, setError] = useState("");
	const [automatic, setAutomatic] = useState<{ enabled: boolean; message: string } | null>(null);
	useEffect(() => {
		if (!android) return;
		const receive = (event: Event) => setAutomatic((event as CustomEvent<{ enabled: boolean; message: string }>).detail);
		window.addEventListener("lh-android-backup", receive);
		window.lhAndroidCommand?.("backup-status");
		return () => window.removeEventListener("lh-android-backup", receive);
	}, [android]);

	async function createBackup() {
		setBusy(true);
		setError("");
		setDownloadUrl("");
		setMessage("Creating encrypted backup…");
		try {
			const body = new FormData();
			body.set("operation", "export");
			body.set("password", password);
			const response = await fetch("/api/backup", { method: "POST", body });
			const result = await response.json() as { error?: string; downloadUrl?: string };
			if (!response.ok || !result.downloadUrl) throw new Error(result.error ?? "The backup could not be created.");
			setDownloadUrl(result.downloadUrl);
			setPassword("");
			setMessage("Encrypted backup ready. Save it to a private location.");
		} catch (reason) {
			setError(reason instanceof Error ? reason.message : "The backup could not be created.");
			setMessage("");
		} finally { setBusy(false); }
	}

	async function transfer(operation: "preview" | "merge" | "replace", selected = file) {
		if (!selected) return;
		setBusy(true);
		setError("");
		setMessage(operation === "preview" ? "Unlocking and checking backup…" : "Restoring backup…");
		try {
			const body = new FormData();
			body.set("operation", operation);
			body.set("password", password);
			body.set("backup", selected, selected.name);
			const response = await fetch("/api/backup", { method: "POST", body });
			const result = await response.json() as { error?: string; summary?: Summary };
			if (!response.ok || !result.summary) throw new Error(result.error ?? "The backup could not be processed.");
			if (operation === "preview") {
				setSummary(result.summary);
				setMessage("Backup checked. Choose how to restore it.");
			} else {
				setMessage("Restore complete. Reloading LearnHarness…");
				setPassword("");
				window.setTimeout(() => window.location.reload(), 350);
			}
		} catch (reason) {
			setError(reason instanceof Error ? reason.message : "The backup could not be checked or restored.");
			setMessage("");
		} finally { setBusy(false); }
	}

	function chooseFile(next: File | null) {
		setFile(next);
		setPassword("");
		setDownloadUrl("");
		setSummary(null);
		setConfirmReplace(false);
		setMessage("");
		setError("");
	}

	return (
		<div className="min-w-0 space-y-3 border-t border-border px-5 py-4" data-testid="backup-restore">
			<div className="min-w-0">
				<h3 className="flex items-center gap-2 font-ui text-sm font-medium">
					<LockIcon className="size-3.5 shrink-0 text-muted-foreground" aria-hidden="true" />
					Backup and restore
				</h3>
				<p className="mt-1 break-words text-xs text-muted-foreground">
					Encrypts sessions, graph, settings &amp; prompts (up to 24 MiB). Keep the password safe—it cannot be recovered.
				</p>
				<details className="mt-1 text-xs text-muted-foreground/80">
					<summary className="cursor-pointer select-none hover:text-foreground">Details</summary>
					<p className="mt-1 break-words">Save the download within five minutes. Provider keys, subscription sign-ins, diagnostics and temporary jobs aren’t included.</p>
				</details>
			</div>
			<label className="block min-w-0 space-y-1 text-xs text-muted-foreground" htmlFor="backup-password">
				<span className="block">Password (min 12 chars)</span>
				<input
					id="backup-password"
					type="password"
					autoComplete="new-password"
					maxLength={1024}
					value={password}
					onChange={(event) => { setPassword(event.currentTarget.value); setError(""); }}
					className="min-h-11 w-full max-w-md rounded-sm border border-border bg-background px-3 py-2 text-base text-foreground sm:min-h-12 sm:text-sm"
					data-testid="backup-password"
				/>
			</label>
			<div className="grid grid-cols-2 gap-2 sm:flex sm:flex-wrap">
				<button type="button" className="inline-flex min-h-11 max-w-full items-center justify-center gap-1.5 rounded-sm border border-border px-3 py-2 text-xs hover:bg-accent disabled:opacity-50 sm:min-h-12 sm:px-4 sm:text-sm" onClick={() => void createBackup()} disabled={busy || password.length < 12} data-testid="backup-create">
					<LockIcon className="size-3.5 shrink-0" aria-hidden="true" />
					<span>Create<span className="hidden sm:inline"> encrypted backup</span></span>
				</button>
				{downloadUrl && <a href={downloadUrl} download="learnharness-backup.lhbackup" className="inline-flex min-h-11 max-w-full items-center justify-center gap-1.5 rounded-sm border border-border px-3 py-2 text-xs hover:bg-accent sm:min-h-12 sm:px-4 sm:text-sm" data-testid="backup-export"><DownloadIcon className="size-3.5 shrink-0" aria-hidden="true" /><span>Save<span className="hidden sm:inline"> encrypted backup</span></span></a>}
				<input
					ref={input}
					type="file"
					accept=".lhbackup,application/octet-stream"
					className="sr-only"
					aria-label="Choose a LearnHarness backup"
					data-testid="backup-file"
					onChange={(event) => chooseFile(event.currentTarget.files?.[0] ?? null)}
				/>
				<button type="button" className="inline-flex min-h-11 max-w-full items-center justify-center gap-1.5 rounded-sm border border-border px-3 py-2 text-xs hover:bg-accent disabled:opacity-50 sm:min-h-12 sm:px-4 sm:text-sm" onClick={() => { if (input.current) { input.current.value = ""; input.current.click(); } }} disabled={busy}>
					<UploadIcon className="size-3.5 shrink-0" aria-hidden="true" />
					<span>Restore<span className="hidden sm:inline"> (choose file)</span></span>
				</button>
			</div>
			{file && (
				<div className="min-w-0 space-y-2">
					<p className="break-all text-xs text-muted-foreground">Selected: {file.name}</p>
					<button type="button" className="inline-flex min-h-11 max-w-full items-center gap-1.5 rounded-sm border border-border px-4 py-2 text-sm hover:bg-accent disabled:opacity-50 sm:min-h-12" onClick={() => void transfer("preview")} disabled={busy || password.length < 12} data-testid="backup-check"><ShieldCheckIcon className="size-3.5 shrink-0" aria-hidden="true" />Check backup</button>
				</div>
			)}
			{summary && (
				<div className="min-w-0 space-y-3 rounded-sm border border-border p-3" data-testid="backup-preview">
					<p className="break-words text-xs text-muted-foreground">
						{summary.sessions} sessions · {summary.graphRecords} knowledge records · {summary.promptOverrides} prompt overrides · {summary.includesSettings ? "settings included" : "no settings"}
					</p>
					<div className="flex flex-wrap gap-2">
						<button type="button" className="inline-flex min-h-11 items-center gap-1.5 rounded-sm bg-foreground px-3 py-2 text-xs text-background disabled:opacity-50 sm:min-h-12 sm:px-4 sm:text-sm" onClick={() => void transfer("merge")} disabled={busy} data-testid="backup-merge"><GitMergeIcon className="size-3.5 shrink-0" aria-hidden="true" /><span>Merge<span className="hidden sm:inline">, keeping this phone’s records</span></span></button>
						<button type="button" className="inline-flex min-h-11 items-center gap-1.5 rounded-sm border border-border px-3 py-2 text-xs hover:bg-accent disabled:opacity-50 sm:min-h-12 sm:px-4 sm:text-sm" onClick={() => setConfirmReplace(true)} disabled={busy} data-testid="backup-replace"><Trash2Icon className="size-3.5 shrink-0" aria-hidden="true" /><span>Replace<span className="hidden sm:inline"> learning data</span></span></button>
					</div>
					{confirmReplace && (
						<div className="min-w-0 space-y-2 border-t border-border pt-3" role="group" aria-label="Confirm replacing learning data">
							<p className="break-words text-xs text-muted-foreground">This replaces the sessions, knowledge, settings and prompt overrides currently on this phone. Credentials and temporary jobs remain.</p>
							<div className="flex flex-wrap gap-2">
								<button type="button" className="inline-flex min-h-11 items-center gap-1.5 rounded-sm border border-red-500/50 px-4 py-2 text-sm text-red-500 disabled:opacity-50 sm:min-h-12" onClick={() => void transfer("replace")} disabled={busy} data-testid="backup-confirm-replace"><Trash2Icon className="size-3.5 shrink-0" aria-hidden="true" />Confirm replace</button>
								<button type="button" className="inline-flex min-h-11 items-center gap-1.5 rounded-sm border border-border px-4 py-2 text-sm sm:min-h-12" onClick={() => setConfirmReplace(false)} disabled={busy}><XIcon className="size-3.5 shrink-0" aria-hidden="true" />Cancel</button>
							</div>
						</div>
					)}
				</div>
			)}
			{message && <p role="status" className="break-words text-xs text-muted-foreground">{message}</p>}
			{error && <p role="alert" className="break-words text-xs text-red-500">{error}</p>}
			{automatic && (
				<details className="border-t border-border pt-2 text-xs text-muted-foreground">
					<summary className="min-h-12 cursor-pointer py-3 text-sm text-foreground">Automatic encrypted backups</summary>
					<p>Save a new backup when you open the app after a week. Android protects the saved password on this phone. Keep a copy of the password for restore and remove old backups from the chosen folder as needed.</p>
					<p role="status" className="my-2">{automatic.message}</p>
					<div className="flex flex-wrap gap-2">
						{automatic.enabled ? (
							<>
								<button type="button" className="min-h-12 rounded-sm border border-border px-3" onClick={() => window.lhAndroidCommand?.("backup-run")}>Back up now</button>
								<button type="button" className="min-h-12 rounded-sm border border-border px-3" onClick={() => window.lhAndroidCommand?.("backup-disable")}>Turn off</button>
							</>
						) : (
							<button type="button" className="min-h-12 rounded-sm border border-border px-3 disabled:opacity-50" disabled={password.length < 12} onClick={() => {
								window.lhAndroidCommand?.("backup-enable", undefined, password);
								setPassword("");
							}}>Choose backup folder</button>
						)}
					</div>
				</details>
			)}
		</div>
	);
}
