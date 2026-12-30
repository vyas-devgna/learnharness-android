import { resolveSettings } from "../core/settings-resolution.ts";
import { slotsConfigured } from "../core/settings.ts";
import { readSettings } from "../store/settings.ts";

export { readSettings as readSettingsRecord };

/** Page shell settings that do not require the agent/runtime composition. */
export function readShellSettings() {
	const record = readSettings();
	return {
		configured: slotsConfigured(record?.models),
		graphRendering: resolveSettings(record).graph.rendering,
	};
}
