# Handoff — The Cost of Knowing (Chennai Sangamam, 5 Dec 2026)

Talk by Muthukumaran Navaneethakrishnan & Shaama Manoharan. 45 minutes, three acts.
State as of 2026-12-04.

## Layout

```
deck/index.html        the slides (39). Open in Chrome, fullscreen. S = speaker notes.
act1-ctx-optimize/     Act 1: same task, two agents side by side
act2-klark/            Act 2: one agent asks another (design system -> customer-portal)
act3-magic/            Act 3: post-quantum prototype + voice to terminal
archive/               everything older: rehearsal notes, cue sheet, A/B harness, runs, evidence
```

Every act has the same shape: `start-<act>-t1.java`, `start-<act>-t2.java`, `clear-<act>.java`, and `lib/`.
They are JBang scripts (`brew install jbangdev/tap/jbang`). Run them from inside the act folder.
Each start script is a few lines calling four steps: `setup()`, `run()`, `display()`, `teardown()`.

## Act 1 · ctx-optimize (slide 4: Open Terminal)

```
cd act1-ctx-optimize
./clear-ctx.java        # wipe old code + screen
./start-ctx-t1.java     # left window: no hooks
./start-ctx-t2.java     # right window: hooks + code graph
```

- Gson source: one clean copy at `~/data/sangamam/gson` (commit b3f4ca20, history of 1, no remote).
  Setup copies it to `codebase/baseline` or `codebase/ctx` (git-ignored). For ctx it also builds the
  code graph and turns on output/image compression, in a private home (`~/data/sangamam/ctx-home`).
- Prompt, spec, diagram, build tool, hook settings: `act1-ctx-optimize/assets/`.
- Model: claude-sonnet-5-5 (Haiku was tried and was too slow).
- Prints: input tokens, output tokens, tool calls, time taken. Logs + usage.json: `~/data/sangamam/live/<folder>/`.
  Agent's old code is saved as a patch in `~/data/sangamam/backups/` before each reset.
- Live run is real model cost (well under $1 per terminal) and takes about 2–5 minutes.
- `DRY=1 ./start-ctx-t1.java` shows the steps without calling the model.

Numbers:
- Slides 5–6 (recorded run big-task-1): input 1,350,941 -> 535,501 (-60.4%), output 25,276 -> 15,266, tool calls 22 -> 14.
- Live pair on 2026-12-04 (Sonnet): input 921,186 -> 823,566 (-10.6%), output 20,330 -> 16,124 (-20.7%), tool calls 17 -> 20.
- A live run will not match the slides. Decide: keep recorded numbers on slides, or say "today's run".
- Input = uncached + cache read + cache write. Output = model-generated tokens. Correctness of the feature is not verified in either run.

## Act 2 · Klark (slide 21: Open Terminal)

```
cd act2-klark
./start-klark-t1.java   # claude in terminal1 (design-system specialist: tokens.json, components.md, a11y-policy.md)
./start-klark-t2.java   # from terminal2 (customer-portal): klark msg send --wait-reply 60 to the design-system agent
```

- The message goes to `deemwar-one-os/kaveri-design-system` (the agent running in the screenplay-klark worktree).
  If you start the agent from `act2-klark/terminal1` instead, check its address with `klark msg ls --local`
  and change it in start-klark-t2.java. Not rehearsed live from these scripts yet.
- Slide 14 says "ABC Design System -> customer-portal" (deck rename on main), while the files still say Kaveri Cloud.
- Slide 25: hub UI at http://127.0.0.1:7470 (opened by hand).

## Act 3 · magic (slides 28–38)

```
cd act3-magic
./start-magic-t1.java   # post-quantum prototype (UniComm) from ~/muthu/gitworkspace/postquant/mvp
./start-magic-t2.java   # dmcp terminal status
```

- Build first: `cd ~/muthu/gitworkspace/postquant/mvp && cargo build --release`. Not built/checked yet.
- The ChatGPT voice step is manual; the voice prompt has never been tested.

## Open items

1. Which numbers on slides 5–6 (recorded vs live).
2. Act 2 agent address and a full dry run of the Klark ask.
3. Act 3 build + voice test.
4. Tender source for the post-quantum slide (placeholder).
5. Fresh Klark screenshot without the overlay banner (deck/images/klark-sessions.png).
6. Cue sheet (archive/rehearsal/cue-sheet-v1.md) still describes the old /tmp/talk setup; the scripts above replace it.
7. Old harness folder `~/ctxo-ab-gson-work` is no longer used by act 1; delete when sure.

## Rules kept during prep

No fabricated numbers; token counts not costs on slides; the name ctx-optimize appears only from the reveal slide;
no commands on audience slides; no paid model runs without the owner's go.
