# chat-intents

Trains the small classifier that tells hangr's chat which of its eight instant answers a question is for, or none. It is one linear layer (9 kinds x 385 numbers, 14 KB) on the embeddings the app already makes for wardrobe search, so it runs on the phone.

```bash
python -m venv venv && venv/bin/pip install -r requirements.txt   # Windows: venv/Scripts/pip
venv/bin/python train.py        # writes features/chat/.../files/chat_intents.bin
```

- `phone.py` is the app's tokenizer and encoder (`WordPieceTokenizer`, `OnnxEmbeddingEncoder`) in Python, on the same bundled model.
- `examples.py` has invented training questions made from templates. The rest are the practice half (`dev`) of `tools/nano/hangr-chat/questions.json` in the repo root.
- `train.py --test` scores the set-aside half (`test`). Don't tune on it: each look makes it worth less.

**Results, 2026-12-27.** All questions are invented, so real ones may do worse. "Right" includes passing on what has no instant answer; "wrong" is an instant answer to a different question.

| | Practice (189, cross-validated) | Set aside (183, seen once) |
|---|---|---|
| The kind alone | 169 right, 6 wrong | 159 right, 11 wrong |
| Through `PatternChatRouter` | 167 right, 5 wrong | 157 right, 6 wrong |
| Its text patterns without the classifier | 110 right, 6 wrong | 115 right, 9 wrong |

Rules were added after that and aren't in these numbers: a few more phrasings ("two days ago", "how many wears does my parka have", "what haven't I worn" in the text patterns), and guards for questions that ask for advice, for a number of times, or for what *was* worn ("what have I worn lately" looks like "what haven't I worn lately" to the model).
