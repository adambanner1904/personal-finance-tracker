import { lstatSync, realpathSync, readFileSync } from 'node:fs';
import { resolve, relative, sep, dirname, join } from 'node:path';
import { createHash } from 'node:crypto';

export const TOOLS = ['read', 'grep', 'find', 'ls', 'ask_user_question', 'write', 'edit'];
// Normalize only the saved legacy tool name; never mutate persisted entries.
export function migrateQuestionBaseline(state: any) {
  if (!state || !Array.isArray(state.baseline)) return state;
  return { ...state, baseline: [...new Set(state.baseline.map((name: unknown) =>
    name === 'question' ? 'ask_user_question' : name))] };
}
export const KEY = 'project-workflow-v1';
export function artifact(root: string, feature: string, stage = 'contract') {
  if (!/^[a-z0-9]+(?:-[a-z0-9]+)*$/.test(feature)) throw Error('Feature must be a lowercase hyphenated slug.');
  if (!['contract', 'plan'].includes(stage)) throw Error('Unknown artifact stage');
  return join(root, 'docs/features', feature, `${stage}.md`);
}
// Reject every existing symlink component, including dangling links. Missing parents
// are legitimate: built-in write creates them. Never create directories here.
export function safePath(root: string, target: string, raw: unknown, cwd: string) {
  if (typeof raw !== 'string' || !raw || raw.includes('\0')) throw Error('Invalid path');
  const text = raw.startsWith('@') ? raw.slice(1) : raw;
  if (text.split(/[\\/]/).includes('..')) throw Error('Traversal is not allowed');
  const path = resolve(cwd, text);
  if (path !== target) throw Error(`Only ${target} may be modified`);
  const rel = relative(root, path);
  if (rel.startsWith(`..${sep}`) || rel === '..') throw Error('Outside repository');
  let current = root;
  for (const part of rel.split(sep)) {
    current = join(current, part);
    try {
      const stat = lstatSync(current);
      if (stat.isSymbolicLink()) throw Error('Symlink components are not allowed');
      if (current !== path && !stat.isDirectory()) throw Error('Parent is not a directory');
      if (current === path && (!stat.isFile() || stat.nlink > 1)) throw Error('Target must be an ordinary, unlinked file');
    } catch (e: any) { if (e.code !== 'ENOENT') throw e; }
  }
  return path;
}
export function repository(cwd: string) {
  let dir = realpathSync(cwd);
  for (;;) {
    try { lstatSync(join(dir, '.git')); return dir; } catch (e: any) { if (e.code !== 'ENOENT') throw e; }
    const parent = dirname(dir); if (parent === dir) throw Error('Repository root not found'); dir = parent;
  }
}
export function optional(path: string) {
  try { return readFileSync(path, 'utf8'); } catch (e: any) { if (e.code === 'ENOENT') return undefined; throw e; }
}
// Hash raw bytes, not decoded/normalized Markdown. Missing inputs are never drafts.
export function contractInput(root: string, feature: string, cwd: string) {
  const path = artifact(root, feature, 'contract');
  safePath(root, path, path, cwd);
  const bytes = readFileSync(path);
  safePath(root, path, path, cwd);
  return { path, sha256: createHash('sha256').update(bytes).digest('hex'), text: bytes.toString('utf8') };
}
export function approvedContract(state: any, cwd: string) {
  const input = contractInput(state.root, state.feature, cwd);
  if (input.path !== state.approvedInput?.path || input.sha256 !== state.approvedInput?.sha256)
    throw Error('Approved contract contents changed; approval no longer matches.');
  return input;
}
export function validate(state: any, cwd: string, names: string[]) {
  if (!state || state.version !== 1 || !['contract', 'plan', 'off'].includes(state.stage) ||
      !Array.isArray(state.baseline) || !state.baseline.every((x: any) => typeof x === 'string' && names.includes(x))) throw Error('Invalid workflow state or unavailable baseline tools');
  if (state.stage === 'off') return;
  if (state.root !== repository(cwd) || state.target !== artifact(state.root, state.feature, state.stage) ||
      !['new draft', 'resume draft', `reopened approved ${state.stage === 'plan' ? 'plan' : 'contract'}`].includes(state.intent)) throw Error('Invalid active workflow target');
  safePath(state.root, state.target, state.target, cwd);
  if (state.stage === 'plan' && (state.approvedInput?.path !== artifact(state.root, state.feature, 'contract') ||
      !/^[a-f0-9]{64}$/.test(state.approvedInput?.sha256 ?? ''))) throw Error('Invalid approved contract fingerprint');
  for (const tool of TOOLS) if (!names.includes(tool)) throw Error(`Required tool unavailable: ${tool}`);
}
