import {
  type ExtensionAPI,
  isToolCallEventType,
} from "@earendil-works/pi-coding-agent";

export default function (pi: ExtensionAPI) {
  pi.on("session_start", (_event, ctx) => {
    if (ctx.hasUI) {
      ctx.ui.notify("Bash approval gate loaded", "info");
    }
  });

  pi.on("tool_call", async (event, ctx) => {
    if (!isToolCallEventType("bash", event)) return;

    // No way to ask means no permission to execute.
    if (!ctx.hasUI) {
      return {
        block: true,
        reason: "Shell execution requires interactive approval.",
      };
    }

    const allowed = await ctx.ui.confirm(
      "Allow this shell command?",
      event.input.command,
    );

    if (!allowed) {
      return {
        block: true,
        reason: "Shell command denied by the user.",
      };
    }
  });
}
