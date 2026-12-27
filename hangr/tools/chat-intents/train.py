"""Trains hangr's chat classifier: a linear layer on the embeddings the app already makes.

    python train.py          writes chat_intents.bin, trained on the practice half and examples.py
    python train.py --test   also scores it on the set-aside half (each look makes that half worth less)

Invented questions only. See README.md.
"""
import json, pathlib, random, re, sys
import numpy as np
from sklearn.linear_model import LogisticRegression
from examples import extra
from phone import Encoder

HERE = pathlib.Path(__file__).resolve().parent
HANGR = HERE.parent.parent
OUT = HANGR / "features/chat/src/commonMain/composeResources/files/chat_intents.bin"
# The order of ChatIntent in features/chat.
KINDS = ["none", "wear_count", "not_worn_since", "worn_on", "never_worn", "needs_wash", "last_outfit", "item_count", "most_worn"]
SURE = 0.6

cases = json.loads((HANGR.parent / "tools/nano/hangr-chat/questions.json").read_text(encoding="utf-8"))["cases"]
practice, unseen = ([c for c in cases if c["half"] == half] for half in ("dev", "test"))
plain = lambda text: re.sub(r"[^a-z0-9 ]", "", text.lower()).strip()
held_out = {plain(c["text"]) for c in unseen}
examples = [(text, kind) for text, kind in extra(random.Random(5)) if plain(text) not in held_out]
encode = Encoder(HANGR / "core/data/src/androidMain/assets/models")
texts = [c["text"] for c in practice] + [text for text, _ in examples]
kinds = [KINDS.index(c["want"][0]) if c["want"] else 0 for c in practice] + [KINDS.index(kind) for _, kind in examples]
model = LogisticRegression(C=100, max_iter=10000, class_weight="balanced").fit(encode(texts), kinds)
assert list(model.classes_) == list(range(len(KINDS)))
weights = np.hstack([model.coef_, model.intercept_[:, None]]).astype("<f4")
OUT.write_bytes(weights.tobytes())
print(f"{len(practice)} practice questions and {len(examples)} examples, {OUT.stat().st_size} bytes")

if "--test" in sys.argv:
    right = wrong = 0
    for case, vector in zip(unseen, encode([c["text"] for c in unseen])):
        raw = weights[:, :-1] @ vector + weights[:, -1]
        p = np.exp(raw - raw.max()); p /= p.sum()
        best = int(p.argmax())
        said = None if best == 0 or p[best] < SURE else KINDS[best]
        ok = said in case["want"] if case["want"] else said is None or said in case["fine"]
        right += ok
        wrong += said is not None and not ok
    print(f"set-aside half, the kind alone: {right} of {len(unseen)} right, {wrong} wrong answers")
