"""Shows a round of hangr's assistant, outfits or captions as one page with the photos, for a person to judge.

    python -I tools/nano/show_hangr.py <demo.hangr> <new page.html> <set folder> <results.jsonl> [<set folder> <results.jsonl> ...]

The backup is the one the phone's debug app was filled with. The page holds its photos: keep it out of the repository.
"""
import base64, html, json, pathlib, sqlite3, statistics, sys, tempfile, zipfile

backup, page, *rounds = sys.argv[1:]
if not rounds or len(rounds) % 2:
    sys.exit(__doc__)
archive = zipfile.ZipFile(backup)
with tempfile.TemporaryDirectory() as folder:
    database = pathlib.Path(folder, "closet.db")
    database.write_bytes(archive.read("closet.db"))
    db = sqlite3.connect(database)
    photos = dict(db.execute("SELECT id, image_path FROM clothing_items"))
    occasions = dict(db.execute("SELECT id, name FROM occasions"))
    db.close()
text = lambda value: html.escape(str(value))


def piece(item):
    try:
        photo = base64.b64encode(archive.read(f"images/{photos.get(item['id'])}")).decode()
    except KeyError:
        photo = ""
    return f'<figure><img alt="" src="data:image/jpeg;base64,{photo}"><figcaption>{text(item["name"])}</figcaption></figure>'


def pieces(items):
    return f'<div class="row">{"".join(piece(item) for item in items)}</div>'


def answer(row):
    if "error" in row or "failed" in row:
        yield f'<p class="bad">{text(row.get("error") or row["failed"])}</p>'
    if "caption" in row:
        yield f'<p>{text(row["caption"])}</p>'
    if "text" in row:
        yield f'<p>{text(row["text"])}</p>' + (f'<p>{text(row["reason"])}</p>' if row.get("reason") else "")
        yield pieces(row["items"])
        if row["item_count"] > len(row["items"]):
            yield f'<p>and {row["item_count"] - len(row["items"])} more</p>'
    if row.get("notes"):
        yield f'<p><i>hangr noted: {text(row["notes"])}</i></p>'
    for outfit in row.get("outfits", []):
        by = outfit.get("by") or {True: "Nano", False: "hangr's own ranking"}.get(outfit.get("by_nano"), "hangr")
        yield f'<p><b>{by}</b> {text(outfit["reason"] or "")}</p>' + pieces(outfit["items"])
    if row.get("heard"):
        heard = "\n".join(json.dumps(line, ensure_ascii=False)[:1500] for line in row["heard"])
        yield f"<details><summary>What Nano was asked and said</summary><pre>{text(heard)}</pre></details>"


def asked(case):
    if "text" in case:
        return case["text"]
    if "vibe" in case:
        weather = case.get("weather")
        sky = f'{weather["low"]} to {weather["high"]} °C' + ", rain" * weather["rain"] + ", wind" * weather["wind"] if weather else "any weather"
        return f'{case["vibe"]}, {occasions.get(case.get("occasion"), "any occasion")}, {sky}'
    return ""


body = []
for folder, results in zip(rounds[::2], rounds[1::2]):
    rounds_here = [json.loads(file.read_text(encoding="utf-8")) for file in sorted(pathlib.Path(folder).glob("*.json"))]
    cases = {case["id"]: case for one in rounds_here for case in one.get("cases", [])}
    rows = [json.loads(line) for line in pathlib.Path(results).read_text(encoding="utf-8").splitlines()]
    end = next((row for row in rows if "end" in row), {"end": "cut off"})
    rows = [row for row in rows if "case" in row]
    times = [row["ms"] for row in rows if "ms" in row]
    speed = f", {statistics.median(times) / 1000:.1f} s in the middle, {max(times) / 1000:.1f} s at most" if times else ""
    body.append(f"<h1>{text(pathlib.Path(folder).name)}</h1><p>{len(rows)} answers{speed}</p>")
    if end["end"] != "done":
        body.append(f'<p class="bad">The round didn\'t finish: {text(end["end"])} {text(end.get("error", ""))}</p>')
    for row in rows:
        case = cases[row["case"]]
        shown = pieces([{"id": case["item"], "name": row.get("name", "")}]) if "item" in case else ""
        took = f'{row["ms"] / 1000:.1f} s' if "ms" in row else "not timed"
        unit = "" if row["unit"] == "whole" else f' ({row["unit"]})'
        body.append(f'<section><h2>{row["case"]}{text(unit)} {text(asked(case))} <small>{took}</small></h2>{shown}{"".join(answer(row))}</section>')
style = "body{font:16px system-ui;max-width:60rem;margin:2rem auto;padding:0 1rem;background:#fff;color:#222}section{border-top:1px solid #ccc}h2{font-size:1.1rem}small{color:#666}.row{display:flex;flex-wrap:wrap;gap:.5rem}figure{width:7rem;margin:0;font-size:.75rem}img{width:100%}.bad{color:#b00}pre{white-space:pre-wrap;overflow-wrap:anywhere}"
pathlib.Path(page).write_text(f'<!doctype html><html lang="en"><meta charset="utf-8"><title>hangr with Nano</title><style>{style}</style>{"".join(body)}', encoding="utf-8")
print("wrote", page)
