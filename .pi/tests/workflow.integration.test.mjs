import { test } from 'node:test';
import assert from 'node:assert/strict';
import { mkdtempSync, mkdirSync, writeFileSync, readFileSync, existsSync, realpathSync, rmSync, symlinkSync, linkSync } from 'node:fs';
import { createHash } from 'node:crypto';
import { homedir, tmpdir } from 'node:os';
import { join } from 'node:path';
import { fileURLToPath, pathToFileURL } from 'node:url';

// Resolve installed code before isolating HOME; never discover user resources/auth.
const installed = join(homedir(), '.pi/agent/install/releases/1.5.2/node_modules/@earendil-works');
const extension = fileURLToPath(new URL('../extensions/workflow/index.ts', import.meta.url));
const question = join(homedir(), '.pi/agent/extensions/ask-user-question.ts');

test('scripted Pi SDK pipeline enforces contract and planning destinations, fingerprints and unrestricted control', { timeout: 20000 }, async () => {
  const temp = realpathSync(mkdtempSync(join(tmpdir(), 'workflow-sdk-')));
  const savedEnv = { ...process.env };
  const sessions = [];
  try {
    for (const key of Object.keys(process.env)) if (!['PATH', 'TMPDIR', 'SystemRoot'].includes(key)) delete process.env[key];
    Object.assign(process.env, { HOME: temp, XDG_CONFIG_HOME: join(temp, 'config'),
      PI_CODING_AGENT_DIR: join(temp, 'agent'), PI_OFFLINE: '1' });
    const sdk = await import(pathToFileURL(join(installed, 'pi-coding-agent/dist/index.js')));
    const { createAssistantMessageEventStream, getCurrentSystemPrompt } = await import(pathToFileURL(join(installed, 'pi-ai/dist/index.js')));
    assert.equal(sdk.VERSION, '1.5.2');
    const cwd = join(temp, 'repo'), agentDir = join(temp, 'agent');
    mkdirSync(join(cwd, '.git'), { recursive: true });
    mkdirSync(join(cwd, '.pi/skills/contract'), { recursive: true });
    mkdirSync(join(cwd, '.pi/skills/plan'), { recursive: true });
    writeFileSync(join(cwd, '.pi/skills/plan/SKILL.md'), 'Prepare only the designated plan.');
    mkdirSync(join(cwd, 'docs'), { recursive: true });
    mkdirSync(agentDir);
    writeFileSync(join(cwd, '.pi/skills/contract/SKILL.md'), 'Prepare only the designated contract.');
    writeFileSync(join(cwd, 'docs/project-brief.md'), 'Disposable workflow verification fixture.');
    const target = join(cwd, 'docs/features/sdk-probe/contract.md');
    const probe = join(cwd, 'guard-probe.md');
    const probeArgs = { path: 'guard-probe.md', content: 'scripted probe\n' };
    const settingsManager = sdk.SettingsManager.inMemory({ compaction: { enabled: false }, retry: { enabled: false } });
    const modelRuntime = await sdk.ModelRuntime.create({
      authPath: join(agentDir, 'auth.json'), modelsPath: null, refreshOnCreate: false, allowModelNetwork: false,
    });
    let script = [], requests = 0, beforeResponse, providerPrompt;
    modelRuntime.registerProvider('workflow-script', {
      api: 'openai-completions', baseUrl: 'https://scripted.invalid', apiKey: 'disposable-not-a-real-key',
      models: [{ id: 'fixed', name: 'Scripted only', reasoning: false, input: ['text'],
        cost: { input: 0, output: 0, cacheRead: 0, cacheWrite: 0 }, contextWindow: 128000, maxTokens: 1024 }],
      streamSimple(model, context) {
        providerPrompt = getCurrentSystemPrompt(context.messages);
        requests++;
        if (beforeResponse) { const hook = beforeResponse; beforeResponse = undefined; hook(); }
        assert.ok(script.length, 'Unexpected model request (no network fallback)');
        const content = script.shift();
        const message = { role: 'assistant', content, api: model.api, provider: model.provider, model: model.id,
          stopReason: content.some(c => c.type === 'toolCall') ? 'toolUse' : 'stop', timestamp: Date.now(),
          usage: { input: 0, output: 0, cacheRead: 0, cacheWrite: 0, totalTokens: 0,
            cost: { input: 0, output: 0, cacheRead: 0, cacheWrite: 0, total: 0 } } };
        const stream = createAssistantMessageEventStream();
        stream.push({ type: 'start', partial: message });
        stream.push({ type: 'done', reason: message.stopReason, message });
        stream.end();
        return stream;
      },
    });
    async function open(state) {
      const resourceLoader = new sdk.DefaultResourceLoader({ cwd, agentDir, settingsManager,
        noExtensions: true, additionalExtensionPaths: [extension, question],
        noSkills: true, noPromptTemplates: true, noThemes: true, noContextFiles: true });
      await resourceLoader.reload();
      assert.deepEqual(resourceLoader.getExtensions().errors, []);
      assert.equal(resourceLoader.getExtensions().extensions.length, 2);
      const sessionManager = sdk.SessionManager.inMemory(cwd);
      sessionManager.appendCustomEntry('project-workflow-v1', state);
      assert.equal(sessionManager.getSessionFile(), undefined);
      const { session } = await sdk.createAgentSession({ cwd, agentDir, resourceLoader, settingsManager,
        sessionManager, modelRuntime, model: modelRuntime.getModel('workflow-script', 'fixed'),
        thinkingLevel: 'off', tools: ['read', 'grep', 'find', 'ls', 'ask_user_question', 'write', 'edit'] });
      sessions.push(session);
      const errors = [];
      await session.bindExtensions({ onError: error => errors.push(error) });
      return { session, errors };
    }
    let id = 0;
    async function write(session, args, toolName = 'write') {
      const toolCallId = `script-${++id}`;
      script = [[{ type: 'toolCall', id: toolCallId, name: toolName, arguments: args }], [{ type: 'text', text: 'Done.' }]];
      const events = [];
      const unsubscribe = session.subscribe(event => { if (event.type === 'tool_execution_end') events.push(event); });
      try { await session.prompt('Execute the predetermined write.'); } finally { unsubscribe(); }
      assert.equal(script.length, 0);
      assert.equal(events.length, 1);
      assert.equal(events[0].toolCallId, toolCallId);
      assert.equal(events[0].toolName, toolName);
      const result = session.messages.find(m => m.role === 'toolResult' && m.toolCallId === toolCallId);
      assert.ok(result, 'Pipeline persisted tool result');
      assert.equal(result.isError, events[0].isError);
      return result;
    }
    // Seed real branch-local state: this tests restoration and tool execution,
    // not command-driven session replacement or interactive classification.
    const contract = await open({ version: 1, stage: 'contract', root: cwd, feature: 'sdk-probe',
      target, baseline: ['write'], intent: 'new draft' });
    assert.deepEqual([...contract.session.getActiveToolNames()].sort(),
      ['read', 'grep', 'find', 'ls', 'ask_user_question', 'write', 'edit'].sort());
    const allowed = await write(contract.session, { path: target, content: '# Scripted contract\n' });
    assert.equal(allowed.isError, false);
    assert.equal(readFileSync(target, 'utf8'), '# Scripted contract\n');
    const denied = await write(contract.session, probeArgs);
    assert.equal(denied.isError, true);
    assert.ok(denied.content.some(c => c.type === 'text' && c.text.includes(`Only ${target} may be modified`)),
      'Failure must report the workflow destination restriction, not an unrelated tool error');
    assert.equal(existsSync(probe), false);
    assert.deepEqual(contract.errors, []);
    contract.session.dispose();
    const off = await open({ version: 1, stage: 'off', baseline: ['write'] });
    assert.deepEqual(off.session.getActiveToolNames(), ['write']);
    const control = await write(off.session, probeArgs);
    assert.equal(control.isError, false);
    assert.equal(readFileSync(probe, 'utf8'), probeArgs.content);
    assert.deepEqual(off.errors, []);
    assert.equal(requests, 6, 'Three scripted tool turns and three terminal turns');
    const planTarget = join(cwd, 'docs/features/sdk-probe/plan.md');
    const contractBytes = readFileSync(target);
    const planState = { version: 1, stage: 'plan', root: cwd, feature: 'sdk-probe', target: planTarget,
      baseline: ['write'], intent: 'new draft', approvedInput: { path: target,
        sha256: createHash('sha256').update(contractBytes).digest('hex') } };
    const planning = await open(planState);
    assert.deepEqual([...planning.session.getActiveToolNames()].sort(),
      ['read', 'grep', 'find', 'ls', 'ask_user_question', 'write', 'edit'].sort());
    assert.equal((await write(planning.session,{path:planTarget,content:'# Plan draft\n'})).isError,false);
    assert.equal((await write(planning.session,{path:planTarget,edits:[{oldText:'Plan draft',newText:'Revised plan'}]},'edit')).isError,false);
    for (const path of [target, probe]) {
      for (const toolName of ['write','edit']) {
        const args = toolName === 'write' ? {path,content:'forbidden'}
          : {path,edits:[{oldText:'Scripted',newText:'forbidden'}]};
        const result = await write(planning.session,args,toolName);
        assert.equal(result.isError,true);
        assert.ok(result.content.some(c=>c.type === 'text' && c.text.includes(`Only ${planTarget} may be modified`)));
      }
    }
    assert.deepEqual(readFileSync(target),contractBytes);
    assert.equal(readFileSync(probe,'utf8'),probeArgs.content);
    assert.equal(readFileSync(planTarget,'utf8'),'# Revised plan\n');
    assert.equal((providerPrompt.match(/APPROVED CONTRACT INPUT/g) ?? []).length,1);
    assert.equal((providerPrompt.match(/PLANNING PROCEDURE/g) ?? []).length,1);
    assert.deepEqual(planning.errors,[]);
    planning.session.dispose();
    // Mutate after before_agent_start, while a scripted response is produced:
    // the built-in mutation must be denied by the actual pre-execution pipeline.
    for (const mutate of [
      () => writeFileSync(target,Buffer.concat([contractBytes,Buffer.from('\r\n')])),
      () => rmSync(target),
      () => { rmSync(target); symlinkSync(planTarget,target); },
      () => { rmSync(target); linkSync(planTarget,target); },
    ]) {
      rmSync(target,{force:true}); writeFileSync(target,contractBytes);
      const valid = await open(structuredClone(planState));
      assert.ok(valid.session.getActiveToolNames().includes('write'));
      beforeResponse = mutate;
      const deniedInput = await write(valid.session,{path:planTarget,content:'must not land'});
      assert.equal(deniedInput.isError,true);
      assert.equal(readFileSync(planTarget,'utf8'),'# Revised plan\n');
      assert.ok(!valid.session.getActiveToolNames().includes('write'));
      assert.deepEqual(valid.errors,[]);
      const restored = await open(structuredClone(planState));
      assert.ok(!restored.session.getActiveToolNames().includes('write'));
      assert.ok(!restored.session.getActiveToolNames().includes('edit'));
      assert.deepEqual(restored.errors,[]);
      valid.session.dispose(); restored.session.dispose();
    }
    assert.equal(requests,26,'Thirteen scripted tool turns plus terminal turns, no entry announcements');
  } finally {
    for (const session of sessions) session.dispose();
    for (const key of Object.keys(process.env)) delete process.env[key];
    Object.assign(process.env, savedEnv);
    rmSync(temp, { recursive: true, force: true });
  }
});
