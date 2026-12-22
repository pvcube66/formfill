"""Stand-in for Groq in tests: answers fields by the start of their label."""
import json, re
from http.server import BaseHTTPRequestHandler, HTTPServer

ANSWERS = {
    "Full name": "Asha Rao", "Email": "asha@example.com", "Phone": "+91 90000 00000", "current company": "Acme",
    "City": "Pune", "Date of birth": "1999-04-07", "Start month": "2026-02", "Best time": "10:30", "Years": "4",
    "Country": "India", "Gender": "Male", "Willing": "Yes", "Are you willing": "Yes", "Notice": "30 days",
    "Which languages": "C++ | Kotlin", "Why do you": "I enjoy building useful apps.", "Anything": "No",
    "LinkedIn": "https://linkedin.com/in/example", "I declare": "true",
}

class Handler(BaseHTTPRequestHandler):
    def do_POST(self):
        body = json.loads(self.rfile.read(int(self.headers["Content-Length"])))
        fields = json.loads(re.search(r"FIELDS:\n(.*)", body["messages"][1]["content"], re.S).group(1))
        fills = [{"id": f["id"], "value": v} for f in fields for k, v in ANSWERS.items() if f["label"].startswith(k)]
        reply = json.dumps({"choices": [{"message": {"content": json.dumps({"fills": fills})}}]}).encode()
        self.send_response(200)
        self.send_header("Content-Length", str(len(reply)))
        self.end_headers()
        self.wfile.write(reply)

HTTPServer(("127.0.0.1", 8767), Handler).serve_forever()
