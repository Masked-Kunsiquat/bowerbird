"""Scores a round of yes/no questions from its raw probabilities, and compares it with another round.

usage: python -I tools/nano/score.py <set folder> <results.jsonl> [--before <results.jsonl>] [--half dev|test|all] [--misses]

The set folder holds questions.json (questions and cases with their right answers) and rules.json (how
probabilities become answers). Shows the dev half unless told otherwise: change questions and rules by
looking at dev only, and look at test once, with the final choice.
"""
import argparse
import json
import math
import pathlib
import statistics


def wilson(k, n):
    """A share k of n with its 95% range."""
    if not n:
        return "  -"
    z, p = 1.96, k / n
    mid, half = p + z * z / (2 * n), z * math.sqrt(p * (1 - p) / n + z * z / (4 * n * n))
    d = 1 + z * z / n
    return f"{100 * p:3.0f}% ({100 * max(0, (mid - half) / d):.0f}-{100 * min(1, (mid + half) / d):.0f})"


def answers(path):
    """Each case's probabilities for the whole text, and the round's times and failures."""
    found, ms, errors, end = {}, [], 0, None
    for line in pathlib.Path(path).read_text(encoding="utf-8").splitlines():
        row = json.loads(line)
        end = row if "end" in row else end
        errors += "error" in row and "case" in row
        if "p" in row and row["unit"] == "whole":
            ms.append(row["ms"])
            found.setdefault(row["case"], {}).update(row["p"])
    return found, ms, errors, end


def verdict(rules, p, text):
    """The routes that say yes: the mean of their questions reaches "at", and their gate is open.
    With "one_of", only the most likely of them, and none if one of the "else" is more likely."""
    if "one_of" in rules:
        chance = {route: statistics.mean(p[q] for q in rule["mean"]) for route, rule in rules["routes"].items()}
        best = max(chance, key=chance.get)
        return {best} if chance[best] >= max(rules["routes"][best]["at"], *(p[q] for q in rules["one_of"]["else"])) else set()
    got = set()
    for route, rule in rules["routes"].items():
        gate = rules.get("gate") if rule.get("gated") else None
        is_open = not gate or p[gate["question"]] >= gate["at"] or gate.get("or_text", "\0") in text
        if is_open and statistics.mean(p[q] for q in rule["mean"]) >= rule["at"]:
            got.add(route)
    return got


def is_right(case, got, one=False):
    """All that is wanted and nothing else. When only [one] can be named, one of several wanted is enough."""
    wanted = bool(got) if one and len(case["want"]) > 1 else set(case["want"]) <= got
    return wanted and got <= set(case["want"]) | set(case["fine"])


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("set", type=pathlib.Path)
    parser.add_argument("results")
    parser.add_argument("--before")
    parser.add_argument("--half", default="dev", choices=["dev", "test", "all"])
    parser.add_argument("--misses", action="store_true")
    a = parser.parse_args()
    cases = [c for c in json.loads((a.set / "questions.json").read_text(encoding="utf-8"))["cases"] if a.half in ("all", c["half"])]
    rules = json.loads((a.set / "rules.json").read_text(encoding="utf-8"))
    needed = {q for rule in rules["routes"].values() for q in rule["mean"]}
    needed |= set(rules.get("one_of", {}).get("else", []))

    def judged(path):
        found, ms, errors, end = answers(path)
        return {c["id"]: verdict(rules, found[c["id"]], c["text"]) for c in cases if needed <= set(found.get(c["id"], {}))}, ms, errors, end

    now, ms, errors, end = judged(a.results)
    asked = [c for c in cases if c["id"] in now]
    print(f"{a.half}: {len(asked)} of {len(cases)} answered, {errors} failed requests, ended: {end and end['end']}")
    if not asked:
        raise SystemExit("nothing to score")
    print(f"speed: median {statistics.median(ms):.0f} ms a request, slowest {max(ms)} ms")
    one = "one_of" in rules
    right = sum(is_right(c, now[c["id"]], one) for c in asked)
    print(f"entirely right: {right} of {len(asked)} {wilson(right, len(asked))}\n")
    if one and (several := sum(len(c["want"]) > 1 for c in asked)):
        print(f"({several} want more than one answer; this kind of question names one, and that counts as right)\n")
    for route in rules["routes"]:
        yes = [c for c in asked if route in c["want"]]
        no = [c for c in asked if route not in c["want"] and route not in c["fine"]]
        hits, false = (sum(route in now[c["id"]] for c in some) for some in (yes, no))
        print(f"  {route:16} found {hits:3} of {len(yes):<3} {wilson(hits, len(yes)):14} false alarms {false:3} of {len(no):<3} {wilson(false, len(no))}")
    print("\nby kind:")
    for tag in dict.fromkeys(c["tag"] for c in asked):
        some = [c for c in asked if c["tag"] == tag]
        print(f"  {tag:16} {sum(is_right(c, now[c['id']], one) for c in some):3} of {len(some)}")

    def show(title, some):
        print(f"\n{title}: {len(some)}")
        for c in some:
            print(f"  {c['id']}: said {sorted(now[c['id']])}, right is {c['want']}  {c['text'][:90]}")

    if a.before:
        old = judged(a.before)[0]
        both = [c for c in asked if c["id"] in old]
        print(f"\nagainst {pathlib.Path(a.before).name}: {sum(is_right(c, old[c['id']], one) for c in both)} right then, {sum(is_right(c, now[c['id']], one) for c in both)} now, of {len(both)}")
        show("got worse", [c for c in both if is_right(c, old[c["id"]], one) and not is_right(c, now[c["id"]], one)])
        show("got better", [c for c in both if not is_right(c, old[c["id"]], one) and is_right(c, now[c["id"]], one)])
    if a.misses:
        show("wrong", [c for c in asked if not is_right(c, now[c["id"]], one)])


if __name__ == "__main__":
    main()
