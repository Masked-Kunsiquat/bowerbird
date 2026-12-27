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

## hangr's own features

`hangr-assistant`, `hangr-outfits` and `hangr-captions` run hangr's real assistant, suggestions and photo captions on the wardrobe in the debug app, and also keep what the app asked Nano and what it said. Nano is slow at writing, so allow some minutes for each. After many requests in a row it answers "busy" for up to a minute; the lab waits and asks again, and that wait is not in an answer's time.

```bash
for set in hangr-assistant hangr-outfits hangr-captions; do bash tools/nano/run_round.sh <adb serial> hangr tools/nano/$set; done
python -I tools/nano/show_hangr.py <demo.hangr> <page.html> tools/nano/hangr-outfits tools/nano/hangr-outfits/results/<new>.jsonl
```

Restore a demo wardrobe in the debug app first (`hangr/tools/demo-backup`): the caption round names pieces by their id. A round sets that debug app to on-device AI, so no question goes to a cloud provider, and the caption round downloads Google's caption model if the phone doesn't have it. It saves no caption to the wardrobe. An outfit marked "hangr's own ranking" means Nano's answer couldn't be used.

`hangr-outfits` also has a `choice` round: after each suggestion, the Decisions API picks from the same outfits Nano was given, once in hangr's order and once in reverse. Picks that change with the order say nothing about taste. Its `question` can be reworded, and `most` lowered (26 at most) if the list is too long for it, without a new build. The `again` round asks Nano itself three more times: the same list, the list in reverse, and in reverse without hangr's scores for the pieces. A `case` keeps its id in every round of a folder.

The lab itself is `nano/lab`. It is in debug builds only, and only adb can start it.
