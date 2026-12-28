# Trying Nano on made-up examples

One command runs a whole set on a phone with Gemini Nano, and another scores the answers on the computer. Everything here is invented: never put a real entry or question in.

```bash
bash tools/nano/run_round.sh <adb serial> lattice tools/nano/lattice-entries
python -I tools/nano/score.py tools/nano/lattice-entries tools/nano/lattice-entries/results/<new>.jsonl --before tools/nano/lattice-entries/results/<last>.jsonl

bash tools/nano/run_round.sh <adb serial> hangr tools/nano/hangr-chat
bash tools/nano/run_round.sh <adb serial> lattice tools/nano/lattice-entries details   # "Find details" itself
python -I tools/nano/show_details.py tools/nano/lattice-entries tools/nano/lattice-entries/results/<new>.jsonl
```

The phone needs the debug app (`:lattice:app:installDebug` or `:hangr:app:installFullDebug`), has to be unlocked, and shows the lab while it runs. About 250 entries take two minutes. A new round needs no new build: change the JSON and run it again.

`lattice-sentences` is the question "Find details" asks about each sentence (`HeadingQuestion` in core/ai), its options also in reverse (`back`) and with someone's own headings (`own`). `lattice-headings` is the round that chose the question. The app takes the mean of `full` and `back`, needs 0.6, and leaves out sentences about the writer: 45 of 51 practice sentences right, and 46 of the 51 others, with 1 of 33 suggestions wrong in each (2026-12-28). Gift ideas are mostly missed.

- **Write the right answers before running anything**, and give each case a half. Change questions and `rules.json` by looking at `dev`. Look at `test` once, with the final choice.
- **One right answer out of several is one "choices" question**, not a yes/no question for each: those say yes together. Give it a "none" option.
- **Describe both answers of a question**, ask one idea at a time, and list no examples: the model takes them for the whole list.
- **Keep the raw answers.** They repeat exactly for the same text and questions, so rules can be tried later without the phone.
- An app adds a kind of test with a `LabTask` in its debug `NanoLabActivity`.

## hangr's own features

`hangr-assistant` and `hangr-captions` run hangr's real assistant and photo captions on the wardrobe in the debug app, and also keep what the app asked Nano and what it said. Nano is slow at writing, so allow some minutes for each. After many requests in a row it answers "busy" for up to a minute; the lab waits and asks again, and that wait is not in an answer's time.

```bash
for set in hangr-assistant hangr-captions; do bash tools/nano/run_round.sh <adb serial> hangr tools/nano/$set; done
python -I tools/nano/show_hangr.py <demo.hangr> <page.html> tools/nano/hangr-assistant tools/nano/hangr-assistant/results/<new>.jsonl
```

Restore a demo wardrobe in the debug app first (`hangr/tools/demo-backup`): the caption round names pieces by their id. A round sets that debug app to on-device AI, so no question goes to a cloud provider, and the caption round downloads Google's caption model if the phone doesn't have it. It saves no caption to the wardrobe.

`hangr-outfits` can't be run any more: suggestions stopped using Nano because of these results (#303). In `questions` Nano chose from up to 25 outfits, in `choice` the Decisions API chose from the same list, and in `again` Nano was asked again with the list in reverse: both followed the order of the list instead of the outfits. In `questions-2` hangr chose and Nano only said why each outfit works, in sentences that said little and were sometimes wrong. The "vibe" in a case is the style Nano was asked for.

The lab itself is `shared/nano/lab`. It is in debug builds only, and only adb can start it.
