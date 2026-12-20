"""Build the offline memory lookup data from ConceptNet Numberbatch 19.08.

Python 3.12, numpy 2.5.5, wordfreq 3.1.1, faiss-cpu 1.16.1
python tools/build_memory_graph.py numberbatch-19.08.txt.gz app/src/main/assets/related.bin
See app/src/main/assets/related-NOTICE.txt for source and redistribution terms.
"""
import gzip
import re
import struct
import sys

import faiss
import numpy as np
from wordfreq import top_n_list


def vocabulary(path):
    # Frequency selects English headwords from the much larger English vocabulary.
    # Keep Korean dictionary forms, including names and less frequent inflected words.
    english = top_n_list("en", 42000)[100:]
    allowed = set(english)
    words = {}
    with (gzip.open if path.endswith(".gz") else open)(path, "rb") as stream:
        for line in stream:
            if not line.startswith((b"/c/en/", b"/c/ko/")):
                continue
            uri, values = line.split(b" ", 1)
            word = uri[6:].decode()
            if (uri.startswith(b"/c/ko/") and re.fullmatch("[가-힣]{2,}", word)) or (
                uri.startswith(b"/c/en/") and word in allowed and re.fullmatch("[a-z]{2,}", word)
            ):
                words[word] = np.fromstring(values, sep=" ", dtype=np.float32)
    korean_count = sum(w[0] >= "가" for w in words)
    keep = set([w for w in english if w in words][:65535-korean_count])
    return {w: v for w, v in words.items() if w[0] >= "가" or w in keep}


def build(src, dst):
    data = vocabulary(src)
    words = sorted(data)
    split = next(i for i, w in enumerate(words) if w[0] >= "가")
    print("English", split, "Korean", len(words) - split, flush=True)
    assert 0 < split < len(words) < 65536
    vectors = np.stack([data[w] for w in words])
    faiss.normalize_L2(vectors)
    # Exact cosine neighbours, independently per language so common translations
    # don't crowd out paraphrases. No test data or manual synonym pairs.
    faiss.omp_set_num_threads(3)
    edges = [[] for _ in words]
    for start, end in [(0, split), (split, len(words))]:
        index = faiss.IndexFlatIP(vectors.shape[1])
        index.add(vectors[start:end])
        scores, ids = index.search(vectors, 17)
        for i, (similarities, targets) in enumerate(zip(scores, ids)):
            links = [(int(j)+start, min(255, round(float(s)*255)))
                     for j, s in zip(targets, similarities) if j+start != i and round(float(s)*255) >= 145]
            edges[i].extend(links[:16])
    # Big endian. Offset table followed by length-prefixed UTF-8 words and scored IDs.
    offset = 8 + len(words)*4
    records = bytearray()
    with open(dst, "wb") as f:
        f.write(struct.pack(">4sI", b"MRG1", len(words)))
        for word, links in zip(words, edges):
            f.write(struct.pack(">I", offset + len(records)))
            raw = word.encode()
            records += bytes([len(raw)]) + raw + bytes([len(links)])
            for j, score in sorted(links, key=lambda pair: (-pair[1], pair[0])):
                records += struct.pack(">HB", j, score)
        f.write(records)


if __name__ == "__main__":
    build(*sys.argv[1:])
