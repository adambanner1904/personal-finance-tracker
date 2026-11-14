import type { ExtensionAPI } from '@earendil-works/pi-coding-agent';
import { readFileSync } from 'node:fs';
import { join, relative } from 'node:path';
import { artifact, repository, safePath, optional, validate, contractInput, approvedContract, migrateQuestionBaseline, TOOLS, KEY } from './core.ts';

export default function workflow(pi: ExtensionAPI) {
  let state: any;
  let blocker: string | undefined;
  const names = () => pi.getAllTools().map(t => t.name);
  function fail(ctx: any, error: unknown) {
    blocker = String(error);
    pi.setActiveTools(['read', 'grep', 'find', 'ls', 'ask_user_question'].filter(n => names().includes(n)));
    const recovery = state?.stage === 'plan'
      ? `/workflow-off, then /create-plan ${state.feature} to review and confirm the current contract again.`
      : '/workflow-off to leave the blocked workflow.';
    ctx.ui.setStatus(KEY, `WORKFLOW BLOCKED: ${blocker}`);
    ctx.ui.setWidget(KEY, ['Modifications disabled.', recovery]);
    ctx.ui.notify(`Workflow modifications disabled: ${blocker}. ${recovery}`, 'error');
  }
  function inputs(s: any, cwd: string) {
    if (s.stage === 'plan') return {
      procedure: readFileSync(join(s.root, '.pi/skills/plan/SKILL.md'), 'utf8'),
      approved: approvedContract(s, cwd).text,
      contract: optional(s.target),
    };
    return {
      procedure: readFileSync(join(s.root, '.pi/skills/contract/SKILL.md'), 'utf8'),
      brief: readFileSync(join(s.root, 'docs/project-brief.md'), 'utf8'),
      contract: optional(s.target),
    };
  }
  function restore(_: any, ctx: any) {
    const priorBaseline = state?.baseline;
    state = undefined; blocker = undefined;
    const entry = ctx.sessionManager.getBranch().filter((e: any) => e.type === 'custom' && e.customType === KEY).at(-1);
    ctx.ui.setStatus(KEY, undefined); ctx.ui.setWidget(KEY, undefined);
    if (!entry) {
      if (priorBaseline) {
        try { validate({ version: 1, stage: 'off', baseline: priorBaseline }, ctx.cwd, names()); pi.setActiveTools(priorBaseline); }
        catch (e) { fail(ctx, e); }
      }
      return;
    }
    state = migrateQuestionBaseline(entry.data);
    try {
      validate(state, ctx.cwd, names());
      if (state.stage === 'off') { pi.setActiveTools(state.baseline); return; }
      inputs(state, ctx.cwd);
      pi.setActiveTools(TOOLS);
      ctx.ui.setStatus(KEY, `${state.stage} · ${relative(state.root, state.target)}`);
      ctx.ui.setWidget(KEY, state.stage === 'plan'
        ? [`Plan: ${state.feature} (${state.intent})`, `Intended next stage (unavailable): /implement ${state.feature}`]
        : [`Contract: ${state.feature} (${state.intent})`, `Next stage: /create-plan ${state.feature}`]);
    } catch (e) { fail(ctx, e); }
  }
  pi.on('session_start', restore);
  pi.on('session_tree', restore);
  pi.registerCommand('create-contract', {
    description: 'Start a fresh contract session for a feature slug',
    handler: async (args, ctx) => {
      try {
        if (!ctx.isIdle()) throw Error('Wait until the agent is idle.');
        if (blocker) throw Error(blocker);
        const root = repository(ctx.cwd), feature = args.trim(), target = artifact(root, feature);
        safePath(root, target, target, ctx.cwd);
        const baseline = state ? state.baseline : pi.getActiveTools();
        const existing = optional(target);
        let intent = 'new draft';
        if (existing !== undefined) {
          if (!ctx.hasUI) throw Error('Existing contract requires interactive draft/approval classification.');
          const choice = await ctx.ui.select('Existing contract: confirm its authority (existence is not approval)',
            ['Resume draft', 'Approved contract: explicitly reopen for revision', 'Cancel']);
          if (!choice || choice === 'Cancel') return;
          intent = choice === 'Resume draft' ? 'resume draft' : 'reopened approved contract';
          if (intent === 'reopened approved contract' && !await ctx.ui.confirm('Explicit reopening approval', 'Authorize revision of this approved contract?')) return;
        }
        const next = { version: 1, stage: 'contract', root, feature, target, baseline, intent };
        validate(next, ctx.cwd, names()); inputs(next, ctx.cwd);
        if (!ctx.isIdle()) throw Error('Agent is no longer idle.');
        await ctx.newSession({ setup: async sm => { sm.appendCustomEntry(KEY, next); } });
        // Replacement session_start owns tool/UI restoration. No stale pi/ctx use.
      } catch (e) { ctx.ui.notify(String(e), 'error'); }
    },
  });
  pi.registerCommand('create-plan', {
    description: 'Start a fresh planning session from an explicitly approved contract',
    handler: async (args, ctx) => {
      try {
        if (!ctx.isIdle()) throw Error('Wait until the agent is idle.');
        if (blocker) throw Error(blocker);
        const root = repository(ctx.cwd), feature = args.trim(), target = artifact(root, feature, 'plan');
        safePath(root, target, target, ctx.cwd);
        const input = contractInput(root, feature, ctx.cwd);
        const baseline = state ? state.baseline : pi.getActiveTools();
        let intent = 'new draft';
        const next = { version: 1, stage: 'plan', root, feature, target, baseline, intent,
          approvedInput: { path: input.path, sha256: input.sha256 } };
        // Validate all prerequisites before presenting approval or replacing anything.
        validate(next, ctx.cwd, names()); inputs(next, ctx.cwd);
        if (!ctx.hasUI) throw Error('Planning requires explicit interactive contract approval confirmation.');
        if (!await ctx.ui.confirm('Contract reviewed and approved for planning?',
          `Confirm you reviewed and approved the current ${relative(root, input.path)} for planning.\nSHA-256: ${input.sha256}\nExistence or document wording is not approval.`)) return;
        approvedContract(next, ctx.cwd);
        safePath(root, target, target, ctx.cwd);
        if (optional(target) !== undefined) {
          const choice = await ctx.ui.select('Existing plan: confirm its authority (existence is not approval)',
            ['Resume draft', 'Approved plan: explicitly reopen for revision', 'Cancel']);
          if (!choice || choice === 'Cancel') return;
          intent = choice === 'Resume draft' ? 'resume draft' : 'reopened approved plan';
          if (intent === 'reopened approved plan' && !await ctx.ui.confirm('Explicit reopening approval', 'Authorize revision of this approved plan?')) return;
        }
        next.intent = intent;
        validate(next, ctx.cwd, names()); inputs(next, ctx.cwd);
        if (!ctx.isIdle()) throw Error('Agent is no longer idle.');
        approvedContract(next, ctx.cwd);
        await ctx.newSession({ setup: async sm => { sm.appendCustomEntry(KEY, next); } });
      } catch (e) { ctx.ui.notify(String(e), 'error'); }
    },
  });
  pi.registerCommand('workflow-off', {
    description: 'Start a fresh normal session and restore the prior tool set',
    handler: async (_args, ctx) => {
      try {
        if (!ctx.isIdle()) throw Error('Wait until the agent is idle.');
        if (!state) throw Error('No active workflow.');
        const next = { version: 1, stage: 'off', baseline: state.baseline };
        // Exit must not depend on the broken target or approved input.
        validate(next, ctx.cwd, names());
        await ctx.newSession({ setup: async sm => { sm.appendCustomEntry(KEY, next); } });
      } catch (e) { ctx.ui.notify(String(e), 'error'); }
    },
  });
  pi.on('before_agent_start', (event, ctx) => {
    delete event.systemPromptOptions.sections.contract_workflow;
    delete event.systemPromptOptions.sections.plan_workflow;
    if (!state || state.stage === 'off') return;
    try {
      if (blocker) throw Error(blocker);
      validate(state, ctx.cwd, names());
      const data = inputs(state, ctx.cwd);
      pi.setActiveTools(TOOLS);
      if (state.stage === 'plan') {
        event.systemPromptOptions.sections.plan_workflow = [
          `MODE: plan\nFEATURE: ${state.feature}\nONLY ARTIFACT: ${state.target}\nINTENT: ${state.intent}`,
          'PLANNING PROCEDURE (automatically loaded):\n' + data.procedure,
          `APPROVED CONTRACT INPUT (read-only; SHA-256: ${state.approvedInput.sha256}):\n${data.approved}`,
          `EXISTING PLAN INPUT (${state.intent}; saving is not approval):\n${data.contract ?? '(absent)'}`,
          `On completion provide: /implement ${state.feature}\nUnavailable; no implementation command is registered. Saving the plan is not approval.`,
        ].join('\n\n');
        return;
      }
      event.systemPromptOptions.sections.contract_workflow = [
        `MODE: contract\nFEATURE: ${state.feature}\nONLY ARTIFACT: ${state.target}\nINTENT: ${state.intent}`,
        'PROCEDURE (automatically loaded):\n' + data.procedure,
        'PROJECT BRIEF INPUT (not approval):\n' + data.brief,
        'EXISTING TARGET INPUT (not approval):\n' + (data.contract ?? '(absent)'),
        `On completion provide: /create-plan ${state.feature}\nPlanning command is now available (supersedes the contract procedure's old unavailable notice). Requires explicit review/approval confirmation. Saving is not approval.`,
      ].join('\n\n');
    } catch (e) {
      fail(ctx, e);
      event.systemPromptOptions.sections[state.stage === 'plan' ? 'plan_workflow' : 'contract_workflow'] =
        `BLOCKED: ${blocker}. Do not modify files. Use /workflow-off, then /create-plan ${state.feature} to review and confirm the current contract again.`;
    }
  });
  pi.on('tool_call', (event, ctx) => {
    if (!state && !blocker || state?.stage === 'off' && !blocker) return;
    try {
      if (blocker) throw Error(blocker);
      try {
        validate(state, ctx.cwd, names());
        if (state.stage === 'plan') approvedContract(state, ctx.cwd);
      } catch (e) { fail(ctx, e); throw e; }
      if (!TOOLS.includes(event.toolName)) throw Error('Tool excluded in workflow mode');
      if (['write', 'edit'].includes(event.toolName)) {
        safePath(state.root, state.target, event.input.path, ctx.cwd);
      }
    } catch (e) { return { block: true, reason: String(e) }; }
  });
}
