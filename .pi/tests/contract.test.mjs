import { test } from 'node:test';
import assert from 'node:assert/strict';
import { mkdtempSync, mkdirSync, writeFileSync, symlinkSync, linkSync, readFileSync, rmSync, realpathSync } from 'node:fs';
import { tmpdir } from 'node:os';
import { join } from 'node:path';
import workflow from '../extensions/workflow/index.ts';
import { artifact, safePath, contractInput, TOOLS, KEY } from '../extensions/workflow/core.ts';

function harness(root, entries = [], active = ['read', 'bash', 'write']) {
  const handlers = {}, commands = {}, notices = [];
  const statuses = new Map(), widgets = new Map();
  let tools = [...active], sessions = 0;
  const pi = { on: (n,f) => handlers[n] = f, registerCommand: (n,c) => commands[n] = c.handler,
    getAllTools: () => [...new Set([...TOOLS, 'bash', ...active])].map(name => ({name})),
    getActiveTools: () => tools, setActiveTools: n => tools = [...n] };
  const ctx = { cwd: root, hasUI: true, isIdle: () => true,
    ui: { notify: x => notices.push(x), setStatus: (key, value) => statuses.set(key, value),
      setWidget: (key, value) => widgets.set(key, value), select: async () => 'Resume draft' },
    sessionManager: { getBranch: () => entries },
    newSession: async ({setup}) => { sessions++; entries = []; await setup({appendCustomEntry: (customType,data) => entries.push({type:'custom',customType,data})}); workflow(pi); handlers.session_start({},ctx); return {cancelled:false}; } };
  workflow(pi); handlers.session_start({},ctx);
  return {handlers,commands,ctx,notices,statuses,widgets,get tools(){return tools},get sessions(){return sessions},get entries(){return entries}};
}
test('contract slice: filesystem policy and mocked lifecycle', async () => {
  const root = realpathSync(mkdtempSync(join(tmpdir(),'contract-')));
  try {
    mkdirSync(join(root,'.git')); mkdirSync(join(root,'docs')); mkdirSync(join(root,'.pi/skills/contract'),{recursive:true});
    writeFileSync(join(root,'docs/project-brief.md'),'brief'); writeFileSync(join(root,'.pi/skills/contract/SKILL.md'),'procedure');
    const target = artifact(root,'abc-12');
    for (const slug of ['', '../x','A','a--b','a/b','a b']) assert.throws(()=>artifact(root,slug));
    assert.equal(target,join(root,'docs/features/abc-12/contract.md'));
    assert.equal(safePath(root,target,target,root),target);
    for (const path of ['app/a', 'docs/features/abc-12/plan.md','docs/features/abc-12/../abc-12/contract.md']) assert.throws(()=>safePath(root,target,path,root));
    mkdirSync(join(root,'docs/features/abc-12'),{recursive:true}); writeFileSync(target,'draft');
    for (const draft of ['Status: Draft — not approved', 'Examples use approved vendors; desired behaviour remains a draft.']) {
      writeFileSync(target,draft);
      const draftSession = harness(root);
      await draftSession.commands['create-contract']('abc-12',draftSession.ctx);
      assert.equal(draftSession.sessions,1);
      assert.equal(draftSession.entries[0].data.intent,'resume draft');
      assert.deepEqual(draftSession.tools,TOOLS);
      assert.equal(readFileSync(target,'utf8'),draft);
      for (const toolName of ['write','edit']) {
        assert.equal(draftSession.handlers.tool_call({toolName,input:{path:target}},draftSession.ctx),undefined);
      }
    }
    writeFileSync(target,'existing approved contract');
    const reopening = harness(root);
    const originalTools = [...reopening.tools], originalEntries = [...reopening.entries];
    reopening.ctx.ui.select = async () => 'Approved contract: explicitly reopen for revision';
    let confirmations = 0;
    reopening.ctx.ui.confirm = async () => { confirmations++; return false; };
    await reopening.commands['create-contract']('abc-12',reopening.ctx);
    assert.equal(confirmations,1);
    assert.equal(reopening.sessions,0);
    assert.deepEqual(reopening.tools,originalTools);
    assert.deepEqual(reopening.entries,originalEntries);
    assert.equal(readFileSync(target,'utf8'),'existing approved contract');
    reopening.ctx.ui.confirm = async () => { confirmations++; return true; };
    await reopening.commands['create-contract']('abc-12',reopening.ctx);
    assert.equal(confirmations,2);
    assert.equal(reopening.sessions,1);
    assert.equal(reopening.entries[0].data.intent,'reopened approved contract');
    assert.deepEqual(reopening.tools,TOOLS);
    assert.equal(readFileSync(target,'utf8'),'existing approved contract');
    assert.equal(reopening.handlers.tool_call({toolName:'edit',input:{path:target}},reopening.ctx),undefined);
    writeFileSync(target,'draft');
    const h = harness(root);
    await h.commands['create-contract']('abc-12',h.ctx);
    assert.equal(h.sessions,1); assert.deepEqual(h.tools,TOOLS); assert.equal(readFileSync(target,'utf8'),'draft');
    const expectedStatus = 'contract · docs/features/abc-12/contract.md';
    const expectedWidget = ['Contract: abc-12 (resume draft)',
      'Next stage: /create-plan abc-12'];
    assert.equal(h.statuses.get(KEY),expectedStatus);
    assert.deepEqual(h.widgets.get(KEY),expectedWidget); // Exactly two lines: no duplicate artifact path.
    assert.equal(h.entries[0].data.target,target); // Display shortening must not change canonical state.
    for (const toolName of ['write','edit']) {
      assert.equal(h.handlers.tool_call({toolName,input:{path:target}},h.ctx),undefined);
      assert.equal(h.handlers.tool_call({toolName,input:{path:'app/a'}},h.ctx).block,true);
    }
    assert.equal(h.handlers.tool_call({toolName:'bash',input:{}},h.ctx).block,true);
    const options = {sections:{}};
    h.handlers.before_agent_start({systemPromptOptions:options},h.ctx);
    const first = options.sections.contract_workflow;
    h.handlers.before_agent_start({systemPromptOptions:options},h.ctx);
    assert.equal(options.sections.contract_workflow,first);
    assert.match(first,/PROJECT BRIEF INPUT/); assert.match(first,/EXISTING TARGET INPUT/);
    // Old sessions may include question in their pre-workflow baseline.
    const legacy = structuredClone(h.entries);
    legacy[0].data.baseline = ['read', 'question', 'bash'];
    const migrated = harness(root,legacy);
    assert.deepEqual(migrated.tools,TOOLS);
    await migrated.commands['workflow-off']('',migrated.ctx);
    assert.deepEqual(migrated.tools,['read','ask_user_question','bash']);
    assert.deepEqual(legacy[0].data.baseline,['read','question','bash'], 'Stored state stays unchanged');
    const legacyOff = harness(root,[{type:'custom',customType:KEY,data:{version:1,stage:'off',baseline:['question','ask_user_question']}}]);
    assert.deepEqual(legacyOff.tools,['ask_user_question']);
    const resumed = harness(root,h.entries);
    assert.deepEqual(resumed.tools,TOOLS);
    assert.equal(resumed.statuses.get(KEY),expectedStatus);
    assert.deepEqual(resumed.widgets.get(KEY),expectedWidget);
    await resumed.commands['workflow-off']('',resumed.ctx);
    assert.equal(resumed.sessions,1); assert.deepEqual(resumed.tools,['read','bash','write']);
    assert.equal(resumed.statuses.get(KEY),undefined);
    assert.equal(resumed.widgets.get(KEY),undefined);
    // Restoring off state must also clear stale UI, without invoking the exit command.
    resumed.statuses.set(KEY,expectedStatus); resumed.widgets.set(KEY,expectedWidget);
    resumed.handlers.session_tree({},resumed.ctx);
    assert.equal(resumed.statuses.get(KEY),undefined);
    assert.equal(resumed.widgets.get(KEY),undefined);
    const normal = harness(root,[...h.entries]);
    normal.entries.splice(0); // Navigate from contract mode to a branch with no workflow entry.
    normal.handlers.session_tree({},normal.ctx);
    assert.equal(normal.statuses.get(KEY),undefined);
    assert.equal(normal.widgets.get(KEY),undefined);
    const bad = harness(root,[{type:'custom',customType:KEY,data:{stage:'contract'}}]);
    assert.ok(!bad.tools.includes('write')); assert.equal(bad.handlers.tool_call({toolName:'edit',input:{path:target}},bad.ctx).block,true);
    h.ctx.isIdle = () => false; await h.commands['workflow-off']('',h.ctx); assert.equal(h.sessions,1);
    rmSync(target); symlinkSync(join(root,'docs/project-brief.md'),target); assert.throws(()=>safePath(root,target,target,root));
    rmSync(join(root,'docs/features'),{recursive:true}); symlinkSync(tmpdir(),join(root,'docs/features')); assert.throws(()=>safePath(root,target,target,root));
  } finally { rmSync(root,{recursive:true,force:true}); }
});

test('planning: entry, fingerprint, mocked lifecycle, baseline and filesystem regressions', async () => {
  const root = realpathSync(mkdtempSync(join(tmpdir(),'planning-')));
  try {
    mkdirSync(join(root,'.git'));
    for (const stage of ['contract','plan']) {
      mkdirSync(join(root,`.pi/skills/${stage}`),{recursive:true});
      writeFileSync(join(root,`.pi/skills/${stage}/SKILL.md`),`${stage} procedure`);
    }
    mkdirSync(join(root,'docs/features/feature'),{recursive:true});
    writeFileSync(join(root,'docs/project-brief.md'),'brief');
    const contract = artifact(root,'feature'), plan = artifact(root,'feature','plan');
    const h = harness(root);
    for (const slug of ['../feature','BAD','feature']) await h.commands['create-plan'](slug,h.ctx);
    assert.equal(h.sessions,0); // invalid slugs and absent contract
    writeFileSync(contract,'# Draft — not approved\n');
    let confirmations = 0;
    h.ctx.ui.confirm = async () => { confirmations++; return false; };
    h.ctx.isIdle = () => false;
    await h.commands['create-plan']('feature',h.ctx);
    assert.equal(confirmations,0);
    h.ctx.isIdle = () => true;
    h.ctx.hasUI = false;
    await h.commands['create-plan']('feature',h.ctx);
    assert.equal(confirmations,0);
    h.ctx.hasUI = true;
    await h.commands['create-plan']('feature',h.ctx);
    assert.equal(h.sessions,0); assert.deepEqual(h.tools,['read','bash','write']);
    assert.equal(readFileSync(contract,'utf8'),'# Draft — not approved\n');
    h.ctx.ui.confirm = async () => { writeFileSync(contract,'changed during approval'); return true; };
    await h.commands['create-plan']('feature',h.ctx);
    assert.equal(h.sessions,0); assert.match(h.notices.at(-1),/contents changed/);
    writeFileSync(plan,'draft with approved vendor wording');
    h.ctx.ui.confirm = async () => true;
    h.ctx.ui.select = async () => { writeFileSync(contract,'changed during classification'); return 'Resume draft'; };
    await h.commands['create-plan']('feature',h.ctx);
    assert.equal(h.sessions,0);
    h.ctx.ui.select = async () => 'Cancel';
    await h.commands['create-plan']('feature',h.ctx); assert.equal(h.sessions,0);
    h.ctx.ui.select = async () => 'Approved plan: explicitly reopen for revision';
    h.ctx.ui.confirm = async title => title !== 'Explicit reopening approval';
    await h.commands['create-plan']('feature',h.ctx); assert.equal(h.sessions,0);
    h.ctx.ui.confirm = async () => true;
    // Simulate another extension cancelling replacement: no tool/state changes.
    const replacement = h.ctx.newSession;
    h.ctx.newSession = async () => ({cancelled:true});
    await h.commands['create-plan']('feature',h.ctx);
    assert.equal(h.sessions,0); assert.deepEqual(h.tools,['read','bash','write']);
    h.ctx.newSession = replacement;
    await h.commands['create-plan']('feature',h.ctx);
    assert.equal(h.sessions,1); assert.deepEqual(h.tools,TOOLS);
    assert.equal(h.entries[0].data.intent,'reopened approved plan');
    assert.equal(h.entries[0].data.approvedInput.sha256,contractInput(root,'feature',root).sha256);
    assert.equal(readFileSync(plan,'utf8'),'draft with approved vendor wording');
    assert.equal(h.statuses.get(KEY),'plan · docs/features/feature/plan.md');
    assert.deepEqual(h.widgets.get(KEY),['Plan: feature (reopened approved plan)','Intended next stage (unavailable): /implement feature']);
    assert.equal(h.commands.implement,undefined);
    for (const toolName of ['write','edit']) {
      assert.equal(h.handlers.tool_call({toolName,input:{path:plan}},h.ctx),undefined);
      for (const path of [contract,'app/source','docs/features/feature/../feature/plan.md'])
        assert.equal(h.handlers.tool_call({toolName,input:{path}},h.ctx).block,true);
    }
    const options = {sections:{contract_workflow:'stale'}};
    h.handlers.before_agent_start({systemPromptOptions:options},h.ctx);
    const first = options.sections.plan_workflow;
    h.handlers.before_agent_start({systemPromptOptions:options},h.ctx);
    assert.deepEqual(Object.keys(options.sections),['plan_workflow']);
    assert.equal(options.sections.plan_workflow,first);
    assert.match(first,/APPROVED CONTRACT INPUT/); assert.match(first,/reopened approved plan/);
    // Stage transitions must retain the original unrestricted baseline, even via off.
    await h.commands['create-contract']('other',h.ctx);
    assert.deepEqual(h.entries[0].data.baseline,['read','bash','write']);
    await h.commands['create-plan']('feature',h.ctx);
    const saved = structuredClone(h.entries);
    const original = readFileSync(contract);
    for (const mutate of [
      () => writeFileSync(contract,Buffer.concat([original,Buffer.from('\r\n')])),
      () => rmSync(contract),
      () => { rmSync(contract); symlinkSync(plan,contract); },
      () => { rmSync(contract); linkSync(plan,contract); },
    ]) {
      rmSync(contract,{force:true}); writeFileSync(contract,original);
      const current = harness(root,structuredClone(saved));
      mutate();
      assert.equal(current.handlers.tool_call({toolName:'write',input:{path:plan}},current.ctx).block,true);
      assert.ok(!current.tools.includes('write'));
      assert.match(current.statuses.get(KEY),/BLOCKED/);
      assert.match(current.widgets.get(KEY).join('\n'),/\/workflow-off, then \/create-plan feature/);
      const restored = harness(root,structuredClone(saved));
      assert.ok(!restored.tools.includes('write'));
      restored.handlers.session_tree({},restored.ctx);
      assert.ok(!restored.tools.includes('edit'));
      const blockedOptions = {sections:{}};
      restored.handlers.before_agent_start({systemPromptOptions:blockedOptions},restored.ctx);
      assert.match(blockedOptions.sections.plan_workflow,/BLOCKED/);
      assert.equal(readFileSync(plan,'utf8'),'draft with approved vendor wording');
      await restored.commands['workflow-off']('',restored.ctx);
      assert.deepEqual(restored.tools,['read','bash','write']);
      assert.equal(restored.widgets.get(KEY),undefined);
    }
    rmSync(contract); writeFileSync(contract,original);
    const clean = harness(root,structuredClone(saved));
    clean.entries.splice(0); clean.handlers.session_tree({},clean.ctx);
    assert.deepEqual(clean.tools,['read','bash','write']);
    const missingProcedure = harness(root);
    rmSync(join(root,'.pi/skills/plan/SKILL.md'));
    missingProcedure.ctx.ui.confirm = async () => { assert.fail('Prerequisites must precede confirmation'); };
    await missingProcedure.commands['create-plan']('feature',missingProcedure.ctx);
    assert.equal(missingProcedure.sessions,0);
    // Plan destination hard links and symlinks use the same exact-artifact guard.
    rmSync(plan); linkSync(contract,plan); assert.throws(()=>safePath(root,plan,plan,root));
    rmSync(plan); symlinkSync(contract,plan); assert.throws(()=>safePath(root,plan,plan,root));
  } finally { rmSync(root,{recursive:true,force:true}); }
});
