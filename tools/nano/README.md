# Trying Nano on made-up examples

One command runs a whole set on a phone with Gemini Nano, and another scores the answers on the computer. Everything here is invented: never put a real entry or question in.

```bash
bash tools/nano/run_round.sh <adb serial> lattice tools/nano/lattice-entries
python -I tools/nano/score.py tools/nano/lattice-entries tools/nano/lattice-entries/results/<new>.jsonl --before tools/nano/lattice-entries/results/<last>.jsonl

bash tools/nano/run_round.sh <adb serial> hangr tools/nano/hangr-chat
bash tools/nano/run_round.sh <adb serial> lattice tools/nano/lattice-entries details   # "Find details" itself
python -I tools/nano/show_details.py tools/nano/lattice-entries tools/nano/lattice-entries/results/<new>.jsonl
```

The phone needs the debug app (`:app:installDebug`, or `installFullDebug` in `hangr/`), has to be unlocked, and shows the lab while it runs. About 250 entries take two minutes. A new round needs no new build: change the JSON and run it again.

- **Write the right answers before running anything**, and give each case a half. Change questions and `rules.json` by looking at `dev`. Look at `test` once, with the final choice.
- **One right answer out of several is one "choices" question**, not a yes/no question for each: those say yes together. Give it a "none" option.
- **Describe both answers of a question**, ask one idea at a time, and list no examples: the model takes them for the whole list.
- **Keep the raw answers.** They repeat exactly for the same text and questions, so rules can be tried later without the phone.
- An app adds a kind of test with a `LabTask` in its debug `NanoLabActivity`.

The lab itself is `nano/lab`. It is in debug builds only, and only adb can start it.
