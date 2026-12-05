
## ctx-optimize Code Mode — use it first (https://muthuishere.github.io/ctx-optimize/code-mode/)

This repo has a ctx-optimize code graph. Work fast, in few turns:

0. First, invoke the `ctx-optimize` skill with the Skill tool and follow it.
1. Then, before reading any code, run ONE Code Mode program from the `gson` folder that finds and plans in one go:
   ```
   cd gson && ctx-optimize code run - --input '{"terms":"nesting limit json reader","symbols":["GsonBuilder.create","Gson.newJsonReader","Gson.newJsonWriter","JsonTreeReader","JsonTreeWriter"]}' --json <<'JS'
   import { planEdits } from "ctx:edit"
   const q = await ops.ctx.query({args: [input.terms, "--budget", "1500"]});
   const hits = q.result.hits.slice(0, 8).map(h => ({label: h.node.label, at: h.node.source + ":" + h.node.location}));
   const p = await planEdits(input.symbols);
   ({hits, files: p.filesTouched, tests: p.testsToRun.slice(0, 15), missing: p.missing})
   JS
   ```
   Return only what you will cite (labels, file:line). (Use `q.result.hits`: the `ctx:find` module reads `q.hits` and fails in v0.18.2.)
2. Read only the line ranges it points to (`sed -n A,Bp file`), never whole files.
3. Batch edits: change several files in one command where you can.
4. Build once, run the tests once; re-run only after a fix.

Full guide: .claude/skills/ctx-optimize/references/code-mode.md
