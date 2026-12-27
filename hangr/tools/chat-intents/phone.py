"""The phone's text embeddings: WordPieceTokenizer and OnnxEmbeddingEncoder, in Python."""
import re, unicodedata
import numpy as np, onnxruntime as ort

LENGTH = 128

def punct(ch):
    c = ord(ch)
    return 33 <= c <= 47 or 58 <= c <= 64 or 91 <= c <= 96 or 123 <= c <= 126 or unicodedata.category(ch)[0] == "P"

class Encoder:
    def __init__(self, models):
        self.vocab = {line.rstrip(): i for i, line in enumerate(open(f"{models}/vocab.txt", encoding="utf-8"))}
        self.session = ort.InferenceSession(f"{models}/arctic-embed-xs-q8.onnx", providers=["CPUExecutionProvider"])

    def tokens(self, text):
        text = "".join(" " if c.isspace() else c for c in text if c.isspace() or unicodedata.category(c) != "Cc").strip().lower()
        text = "".join(c for c in unicodedata.normalize("NFD", text) if unicodedata.category(c) != "Mn")
        out = []
        for word in "".join(f" {c} " if punct(c) else c for c in text).split():
            start, pieces = 0, []
            while start < len(word):
                end = len(word)
                while end > start and ("##" if start else "") + word[start:end] not in self.vocab: end -= 1
                if end == start: pieces = ["[UNK]"]; break
                pieces.append(("##" if start else "") + word[start:end]); start = end
            out += pieces
        return [self.vocab[t] for t in ["[CLS]", *out[:LENGTH - 2], "[SEP]"]]

    def __call__(self, texts):
        rows = []
        for text in texts:
            t = self.tokens(text); ids = np.zeros((1, LENGTH), np.int64); mask = ids.copy(); ids[0, :len(t)] = t; mask[0, :len(t)] = 1
            hidden = self.session.run(None, {"input_ids": ids, "attention_mask": mask, "token_type_ids": np.zeros_like(ids)})[0][0]
            v = hidden[:len(t)].mean(0); rows.append(v / np.linalg.norm(v))
        return np.array(rows, np.float32)
