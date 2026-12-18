"""Embedded local HTTP JSON API server for Zound (runs inside the APK or standalone).

Exposes REST endpoints on http://127.0.0.1:8765 backed by the same ZoundApiService
(ytmusicapi + yt-dlp). Can be started/stopped from Android or run directly on desktop:
    python3 -m zound.local_server
"""

from __future__ import annotations

import json
import threading
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
from typing import Optional
from urllib.parse import parse_qs, urlparse

from zound import zound_api

_SERVER: Optional[ThreadingHTTPServer] = None
_THREAD: Optional[threading.Thread] = None
_PORT = 8765
_LOCK = threading.Lock()


class ZoundApiHandler(BaseHTTPRequestHandler):
    protocol_version = "HTTP/1.1"

    def log_message(self, format: str, *args) -> None:
        # Quiet on Android logcat
        pass

    def _send_json(self, status: int, payload: str) -> None:
        body = payload.encode("utf-8")
        self.send_response(status)
        self.send_header("Content-Type", "application/json; charset=utf-8")
        self.send_header("Content-Length", str(len(body)))
        self.send_header("Access-Control-Allow-Origin", "*")
        self.end_headers()
        self.wfile.write(body)

    def do_GET(self) -> None:
        parsed = urlparse(self.path)
        path = parsed.path.rstrip("/") or "/"
        qs = parse_qs(parsed.query)

        def param(name: str, default: str = "") -> str:
            vals = qs.get(name)
            return vals[0] if vals else default

        if path in ("/", "/health", "/api/status"):
            self._send_json(200, zound_api.get_engine_status())
        elif path == "/api/account":
            self._send_json(200, zound_api.get_account_status())
        elif path == "/api/library":
            self._send_json(200, zound_api.get_synced_library())
        elif path == "/api/home":
            self._send_json(200, zound_api.get_home(limit=int(param("limit", "7"))))
        elif path == "/api/mood":
            self._send_json(200, zound_api.get_mood_feed(param("params"), param("title")))
        elif path == "/api/explore":
            self._send_json(200, zound_api.get_explore(country=param("country")))
        elif path == "/api/suggestions":
            self._send_json(200, zound_api.get_search_suggestions(param("q")))
        elif path == "/api/search":
            self._send_json(
                200,
                zound_api.search(
                    query=param("q"),
                    filter_type=param("filter"),
                    limit=int(param("limit", "25")),
                ),
            )
        elif path == "/api/watch":
            self._send_json(
                200,
                zound_api.get_watch_playlist(
                    video_id=param("videoId"),
                    playlist_id=param("playlistId"),
                    radio=param("radio", "true").lower() != "false",
                    limit=int(param("limit", "25")),
                ),
            )
        elif path == "/api/lyrics":
            self._send_json(200, zound_api.get_lyrics(param("browseId")))
        elif path == "/api/related":
            self._send_json(200, zound_api.get_song_related(param("browseId")))
        elif path == "/api/album":
            self._send_json(200, zound_api.get_album(param("browseId")))
        elif path == "/api/playlist":
            self._send_json(200, zound_api.get_playlist(param("playlistId")))
        elif path == "/api/artist":
            self._send_json(200, zound_api.get_artist(param("channelId")))
        elif path == "/api/stream":
            self._send_json(
                200,
                zound_api.get_stream_url(
                    video_id=param("videoId"),
                    quality=param("quality", "high"),
                ),
            )
        else:
            self._send_json(404, json.dumps({"ok": False, "error": f"Unknown route: {path}"}))


def start_server(port: int = 8765) -> str:
    global _SERVER, _THREAD, _PORT
    with _LOCK:
        if _SERVER is not None:
            return json.dumps({"ok": True, "running": True, "url": get_server_url()})
        _PORT = int(port)
        try:
            _SERVER = ThreadingHTTPServer(("127.0.0.1", _PORT), ZoundApiHandler)
            _SERVER.daemon_threads = True
            _THREAD = threading.Thread(
                target=_SERVER.serve_forever,
                name="ZoundLocalApiServer",
                daemon=True,
            )
            _THREAD.start()
            return json.dumps({"ok": True, "running": True, "url": get_server_url()})
        except Exception as exc:
            _SERVER = None
            return json.dumps({"ok": False, "running": False, "error": str(exc)})


def stop_server() -> str:
    global _SERVER, _THREAD
    with _LOCK:
        if _SERVER is not None:
            try:
                _SERVER.shutdown()
                _SERVER.server_close()
            except Exception:
                pass
            _SERVER = None
            _THREAD = None
        return json.dumps({"ok": True, "running": False, "url": ""})


def is_running() -> bool:
    return _SERVER is not None


def get_server_url() -> str:
    return f"http://127.0.0.1:{_PORT}" if _SERVER is not None else ""


if __name__ == "__main__":
    print(f"Starting Zound standalone Python API server on http://127.0.0.1:{_PORT} ...")
    server = ThreadingHTTPServer(("127.0.0.1", _PORT), ZoundApiHandler)
    try:
        server.serve_forever()
    except KeyboardInterrupt:
        server.server_close()
