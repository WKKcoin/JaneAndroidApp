"""Minimal server-side managed LLM proxy for Jane Android app.

Store your LLM provider API key ONLY in server environment variables (never inside the APK).
Example:
    export LLM_API_KEY="your-server-side-key"
    python3 server/jane_proxy.py
"""
import json
import os
from http.server import BaseHTTPRequestHandler, HTTPServer


class JaneProxyHandler(BaseHTTPRequestHandler):
    def do_POST(self):
        if self.path != "/api/chat":
            self.send_response(404)
            self.end_headers()
            return

        length = int(self.headers.get("Content-Length", "0"))
        body = json.loads(self.rfile.read(length).decode("utf-8"))
        user_msg = body.get("message", "")

        # Replace this stub with your HTTPS call to Gemini / your managed LLM
        # using os.environ["LLM_API_KEY"] on the server side only.
        api_key_present = bool(os.environ.get("LLM_API_KEY"))
        reply_text = (
            f"Server connected (key configured={api_key_present}). "
            f"Jane received: {user_msg}"
        )

        resp = json.dumps({"reply": reply_text, "action": None}).encode("utf-8")
        self.send_response(200)
        self.send_header("Content-Type", "application/json; charset=utf-8")
        self.send_header("Content-Length", str(len(resp)))
        self.end_headers()
        self.wfile.write(resp)


if __name__ == "__main__":
    port = int(os.environ.get("PORT", "8080"))
    print(f"Jane proxy listening on http://0.0.0.0:{port}/api/chat")
    HTTPServer(("0.0.0.0", port), JaneProxyHandler).serve_forever()
