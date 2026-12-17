"""Run against the loopback local profile. No external API or credentials."""
import json
import statistics
import time
from io import BytesIO

import requests
from reportlab.pdfgen.canvas import Canvas

API = "http://127.0.0.1:8080/api/v1"
HTTP = requests.Session()
HTTP.trust_env = False
TOPICS = ["sample", "duration", "accuracy", "dropout", "precision", "recall"]
ALIASES = ["cohort", "period", "correctness", "attrition", "positive predictive value", "sensitivity"]
UNKNOWN = ["weather", "price", "funding", "latitude", "sponsor", "altitude"]


def upload(index):
    buf = BytesIO()
    pdf = Canvas(buf, invariant=1)
    pages = []
    for i, topic in enumerate(TOPICS):
        text = f"Study {index} reports {topic} value {10 + index * 10 + i}."
        pages.append(text)
        pdf.drawString(40, 750, text)
        pdf.showPage()
    pdf.save()
    r = HTTP.post(API + "/papers", files={"file": ("paper.pdf", buf.getvalue(), "application/pdf")}, timeout=180)
    r.raise_for_status()
    return r.json()["paper"], pages


def cases(ids):
    for i, topic in enumerate(TOPICS):
        for paper in ids:
            yield "direct", topic, [paper], i+1
        yield "paraphrase", ALIASES[i], ids[:1], i+1
        yield "comparison", topic, ids, i+1
        yield "absent", UNKNOWN[i], ids[:1], None


def measure(corpus, strategy, kind, query, ids, page):
    hits = {}
    for paper in ids:
        r = HTTP.get(f"{API}/papers/{paper}/search", params=dict(strategy=strategy, q=query), timeout=180)
        r.raise_for_status()
        hits[paper] = r.json()
    start = time.perf_counter()
    r = HTTP.post(API + ("/ask" if len(ids) == 1 else "/compare"),
                  json=dict(question=query, papers=ids, strategy=strategy), timeout=240)
    elapsed = time.perf_counter() - start
    r.raise_for_status()
    data = r.json()
    refs = data["citations"]
    correct = [c for c in refs if c["paper"] in ids and c["page"] == page and page
               and c["quote"].strip() and c["quote"] in corpus[c["paper"]][page-1]]
    return dict(kind=kind, query=query, strategy=strategy, seconds=elapsed,
                recall=sum(any(h["page"] == page for h in hs) for hs in hits.values())/len(ids) if page else None,
                citations=len(refs), valid=len(correct),
                covered=set(ids) == {c["paper"] for c in correct},
                abstained=data["status"] == "insufficient_evidence",
                response=data, retrieved=hits, tokens=int(r.headers.get("X-Chat-Tokens", 0)) or None, cost=None)


def mean(xs):
    return statistics.mean(xs) if xs else None


def run():
    corpus = dict(upload(i) for i in range(2))
    for method in ("keyword", "semantic"):
        rows = []
        for kind, q, ids, page in cases(list(corpus)):
            try:
                row = measure(corpus, method, kind, q, ids, page)
                rows.append(row)
            except (requests.RequestException, KeyError, ValueError) as err:
                row = dict(query=q, strategy=method, error=type(err).__name__)
            print(json.dumps(row), flush=True)
        known = [r for r in rows if r["recall"] is not None]
        count = sum(r["citations"] for r in rows)
        print(json.dumps(dict(strategy=method, completed=len(rows), attempted=30,
              recall_at_5=mean([r["recall"] for r in known]),
              citation_precision=sum(r["valid"] for r in rows)/count if count else None,
              cited_all_expected=mean([r["covered"] for r in known]),
              correct_abstention=mean([r["abstained"] for r in rows if r["kind"] == "absent"]),
              median_seconds=statistics.median(r["seconds"] for r in rows) if rows else None,
              tokens=sum(r["tokens"] for r in rows) if len(rows)==30 and all(r["tokens"] for r in rows) else None, cost=None)))


if __name__ == "__main__":
    run()
