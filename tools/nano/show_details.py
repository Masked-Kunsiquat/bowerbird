"""Shows a "Find details" round for reading: what the model said, and what grounding let through.

usage: python -I tools/nano/show_details.py <set folder> <results.jsonl> [--before <results.jsonl>]
"""
import argparse
import json
import pathlib


def load(path):
    rows = [json.loads(line) for line in pathlib.Path(path).read_text(encoding="utf-8").splitlines()]
    return {row["case"]: row for row in rows if "case" in row}


def kept(row):
    return [f"{d['category']}: {d['text']}" for d in row.get("kept", [])]


parser = argparse.ArgumentParser()
parser.add_argument("set", type=pathlib.Path)
parser.add_argument("results")
parser.add_argument("--before")
a = parser.parse_args()
now, old = load(a.results), load(a.before) if a.before else {}
for case in json.loads((a.set / "details.json").read_text(encoding="utf-8"))["cases"]:
    row = now.get(case["id"], {"error": "not asked"})
    print(f"\n{case['id']} ({case['person']}): {case['text']}")
    if "error" in row:
        print(f"  failed: {row['error']}")
        continue
    for detail in kept(row) or ["nothing"]:
        print(f"  kept     {detail}")
    # No text means the whole sentence.
    let_through = [k["text"] for k in row["kept"]] + [k.get("sentence") for k in row["kept"]]
    dropped = [d for d in row["said"] if (d["sentence"] if d["text"] is None else d["text"].strip()) not in let_through]
    for d in dropped:
        print(f"  dropped  {d['category']}: {d['text'] or 'the whole sentence'} (sentence {d['sentence'] + 1})")
    if case["id"] in old and kept(old[case["id"]]) != kept(row):
        print(f"  before   {kept(old[case['id']])}")
