# Act 1 · ctx-optimize

The same task, two agents, side by side. Terminal 1 runs the agent as it is.
Terminal 2 runs the same model with ctx-optimize: the code graph, output shrink and image shrink.
At the end, each terminal prints what the run used.

## Needs

- [JBang](https://www.jbang.dev): `brew install jbangdev/tap/jbang`
- [Claude Code](https://claude.com/claude-code) (`claude`), logged in. Each run is a real model run and costs money.
- [ctx-optimize](https://www.npmjs.com/package/@muthuishere/ctx-optimize) on the PATH (terminal 2 only)
- git, and Java 21 or later
- One clean copy of Gson at `~/data/sangamam/gson`, pinned to commit `b3f4ca20`:

```
mkdir -p ~/data/sangamam/gson && cd ~/data/sangamam/gson
git init -q && git fetch -q --depth 1 https://github.com/google/gson b3f4ca20087f9066de4c340522ff84e0558e1ad1
git checkout -q FETCH_HEAD && git remote remove origin 2>/dev/null; true
```

## Run

Open two terminals side by side, both inside this folder:

```
cd act1-ctx-optimize
./clear-ctx.java          # once: remove old copies, clear the screen
./start-ctx-t1.java       # left terminal: without ctx-optimize
./start-ctx-t2.java       # right terminal: with ctx-optimize
```

Run each script once before the talk: JBang compiles on the first run.
`DRY=1 ./start-ctx-t1.java` shows the steps without calling the model.
If something goes wrong on stage: `./clear-ctx.java`.

## What happens

Each start script calls four steps of `lib/Agent.java`:

1. `setup()` copies `~/data/sangamam/gson` to `codebase/baseline` or `codebase/ctx`.
   For `ctx` it also builds the code graph and turns on output and image compression, using a private home in `~/data/sangamam/ctx-home`.
2. `run()` starts `claude -p` with `assets/prompt.md` and prints one line per tool call.
3. `check()` runs the full Gson test suite (`assets/tools/test.sh`) and rates the change with [jevx](https://muthuishere.github.io/jevx/): code quality and test quality, each poor / fair / good / excellent with a 0–3 score. Needs `jevx` and `sec` (key `TYPESAFE_API_KEY`).
4. `display()` prints input tokens, output tokens, tool calls, time taken, then tests, code quality and test quality.
5. `teardown()` saves `usage.json` and the full log in `~/data/sangamam/live/<baseline|ctx>/`.

## Files

| Path | What |
|---|---|
| `start-ctx-t1.java`, `start-ctx-t2.java` | the two runs (model and task are set here) |
| `clear-ctx.java` | removes both copies (old code saved as a patch in `~/data/sangamam/backups/`) |
| `lib/Agent.java` | setup, run, display, teardown |
| `assets/prompt.md` | the prompt; `{SPEC}` and `{DIAGRAM}` are filled in |
| `assets/spec.md`, `assets/diagram.png` | the 44 KB spec and the 1920x1080 diagram |
| `assets/tools/build.sh` | how the agent compiles Gson without Maven |
| `assets/settings/baseline.json`, `ctx.json` | hooks: none, and the ctx-optimize hooks |
| `codebase/` | the working copies (made per run, not in git) |

## How the counts are made

- Input tokens = uncached input + cache read + cache write, from the run's final result.
- Output tokens = tokens the model wrote.
- One run per side. Two runs can take different paths, so numbers vary between runs. Correctness of the feature is not checked.

## Timing

Measured with claude-sonnet-5-5, both terminals started together:

| Run | Terminal 1 | Terminal 2 |
|---|---:|---:|
| 2026-12-04, morning | 136 s | about 105 s of model time (wall time longer) |
| 2026-12-04, 14:27 IST | 709 s (11.8 min) | 820 s (13.7 min) |

Plan for 2 to 15 minutes. Start both before the slide that needs them.
