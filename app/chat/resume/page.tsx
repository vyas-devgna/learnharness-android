import { redirect } from "next/navigation";
import { listChats } from "@/src/server";

export const dynamic = "force-dynamic";

export default function ResumePage() {
	const newest = listChats()[0];
	redirect(newest ? `/chat/${encodeURIComponent(newest.id)}` : "/chat/new");
}
