"""Loopback HTTP test double for the Ollama endpoints used by Spring AI."""
import hashlib
import json
import re
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer


def vector(text):
    v = [0.] * 768
    for word in re.findall("[a-z]+", text.split(": ", 1)[-1].lower()):
        v[int(hashlib.sha256(word.encode()).hexdigest(), 16) % len(v)] += 1
    return v


def extract(payload):
    refs = {}
    for src in payload["sources"]:
        if payload["question"] in src["text"].lower():
            refs[src["paper"]] = dict(id=src["id"], paper=src["paper"], page=src["page"], quote=src["text"])
    return dict(answer=" ".join(x["quote"] for x in refs.values()), citations=list(refs.values()))


class Handler(BaseHTTPRequestHandler):
    def do_POST(self):
        if self.headers.get("Transfer-Encoding") == "chunked":
            body = bytearray()
            while size := int(self.rfile.readline().strip(), 16):
                body.extend(self.rfile.read(size))
                self.rfile.readline()
            self.rfile.readline()
            req = json.loads(body)
        else:
            req = json.loads(self.rfile.read(int(self.headers["Content-Length"])))
        result = dict(model=req["model"])
        if self.path == "/api/embed":
            result["embeddings"] = [vector(t) for t in req["input"]]
        elif self.path == "/api/chat":
            answer = extract(json.loads(req["messages"][-1]["content"]))
            result.update(done=True, message=dict(role="assistant", content=json.dumps(answer)))
        else:
            return self.send_error(404)
        raw = json.dumps(result).encode()
        self.send_response(200)
        self.send_header("Content-Type", "application/json")
        self.send_header("Content-Length", str(len(raw)))
        self.end_headers()
        self.wfile.write(raw)


if __name__ == "__main__":
    ThreadingHTTPServer(("127.0.0.1", 11435), Handler).serve_forever()
