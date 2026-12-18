"""Zound Embedded Python Music API powered by ytmusicapi and yt-dlp.

Provides clean, normalized JSON responses for:
- YouTube Music Home feed & Mood chips
- Explore (New Releases, Charts, Moods & Genres)
- Search & Live Suggestions
- Watch Playlists / Radio / Up Next
- Synced & Plain Lyrics
- Related Songs & Artists
- Album, Artist & Playlist detail pages
- High-speed Audio Stream URL extraction via yt-dlp (with multi-client + ytmusicapi fallback)
"""

from __future__ import annotations

import json
import os
import re
import sys
import threading
import time
import traceback
from typing import Any, Dict, List, Optional, Tuple

# Ensure SSL certificate bundle from certifi is always available on Android
try:
    import certifi
    os.environ.setdefault("SSL_CERT_FILE", certifi.where())
    os.environ.setdefault("REQUESTS_CA_BUNDLE", certifi.where())
except Exception:
    pass

from ytmusicapi import YTMusic
from ytmusicapi.auth.browser import setup_browser
from ytmusicapi.helpers import get_authorization, initialize_headers, sapisid_from_cookie
from ytmusicapi.models.content.enums import LikeStatus
import yt_dlp

from zound import android_jsc

# ---------------------------------------------------------------------------
# Helpers & Normalizers
# ---------------------------------------------------------------------------

_STREAM_CACHE_TTL_SEC = 90 * 60  # 90 minutes (YouTube URLs typically last ~6 hours)
_DEFAULT_USER_AGENT = (
    "Mozilla/5.0 (Linux; Android 14; Pixel 8 Pro) AppleWebKit/537.36 "
    "(KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36"
)


def _upgrade_thumbnail(url: str, target_size: int = 544) -> str:
    """Upgrade low-res YouTube Music thumbnails to crisp high-resolution art."""
    if not url:
        return ""
    if url.startswith("//"):
        url = "https:" + url
    if "googleusercontent.com" in url or "ggpht.com" in url:
        # Replace =w60-h60-l90-rj or =s120 with crisp target_size
        url = re.sub(
            r"=w\d+-h\d+[^&\s]*",
            f"=w{target_size}-h{target_size}-l90-rj",
            url,
        )
        url = re.sub(r"=s\d+[^&\s]*", f"=s{target_size}", url)
    elif "i.ytimg.com" in url or "img.youtube.com" in url:
        url = url.replace("/default.jpg", "/hqdefault.jpg").replace("/mqdefault.jpg", "/hqdefault.jpg")
    return url


def _pick_thumbnail(item: Dict[str, Any], target_size: int = 544) -> str:
    thumbs = item.get("thumbnails") or item.get("thumbnail")
    if isinstance(thumbs, dict):
        thumbs = thumbs.get("thumbnails") or []
    if isinstance(thumbs, list) and thumbs:
        # Pick highest resolution available
        best = max(
            thumbs,
            key=lambda t: (t.get("width", 0) or 0) * (t.get("height", 0) or 0)
            if isinstance(t, dict)
            else 0,
        )
        if isinstance(best, dict):
            return _upgrade_thumbnail(best.get("url", ""), target_size=target_size)
    if isinstance(thumbs, str):
        return _upgrade_thumbnail(thumbs, target_size=target_size)
    return ""


def _parse_duration_seconds(duration_str: Optional[str], fallback: Any = None) -> int:
    if isinstance(fallback, (int, float)) and fallback > 0:
        return int(fallback)
    if not duration_str or not isinstance(duration_str, str):
        return 0
    parts = duration_str.strip().split(":")
    try:
        if len(parts) == 2:
            return int(parts[0]) * 60 + int(parts[1])
        if len(parts) == 3:
            return int(parts[0]) * 3600 + int(parts[1]) * 60 + int(parts[2])
    except ValueError:
        pass
    return 0


def _format_duration(seconds: int) -> str:
    if not seconds or seconds <= 0:
        return ""
    mins, secs = divmod(int(seconds), 60)
    hours, mins = divmod(mins, 60)
    if hours > 0:
        return f"{hours}:{mins:02d}:{secs:02d}"
    return f"{mins}:{secs:02d}"


def _extract_artists(item: Dict[str, Any]) -> Tuple[List[Dict[str, str]], str]:
    raw = item.get("artists") or item.get("author") or []
    if isinstance(raw, dict):
        raw = [raw]
    elif isinstance(raw, str):
        raw = [{"name": raw, "id": ""}]
    artists: List[Dict[str, str]] = []
    for entry in raw:
        if isinstance(entry, dict):
            name = (entry.get("name") or "").strip()
            if name:
                artists.append({"name": name, "id": entry.get("id") or ""})
        elif isinstance(entry, str) and entry.strip():
            artists.append({"name": entry.strip(), "id": ""})
    artist_text = ", ".join(a["name"] for a in artists)
    return artists, artist_text


def _normalize_track(
    item: Dict[str, Any],
    fallback_thumbnail: str = "",
    fallback_album: Optional[Dict[str, str]] = None,
    fallback_artists: Optional[List[Dict[str, str]]] = None,
) -> Optional[Dict[str, Any]]:
    if not isinstance(item, dict):
        return None
    video_id = item.get("videoId") or ""
    if not video_id:
        return None

    artists, artist_text = _extract_artists(item)
    if not artists and fallback_artists:
        artists = fallback_artists
        artist_text = ", ".join(a["name"] for a in artists)

    album_raw = item.get("album")
    if isinstance(album_raw, dict):
        album = {"name": album_raw.get("name") or "", "id": album_raw.get("id") or ""}
    elif isinstance(album_raw, str):
        album = {"name": album_raw, "id": ""}
    elif fallback_album:
        album = fallback_album
    else:
        album = {"name": "", "id": ""}

    thumb = _pick_thumbnail(item) or fallback_thumbnail
    if not thumb:
        thumb = f"https://i.ytimg.com/vi/{video_id}/hqdefault.jpg"

    dur_sec = _parse_duration_seconds(
        item.get("duration") or item.get("length"),
        item.get("duration_seconds"),
    )
    dur_str = item.get("duration") or item.get("length") or _format_duration(dur_sec)

    video_type = (item.get("videoType") or item.get("resultType") or "").lower()
    is_video = "video" in video_type and "atv" not in video_type

    return {
        "videoId": video_id,
        "title": (item.get("title") or "Unknown Title").strip(),
        "artists": artists,
        "artistText": artist_text or "Unknown Artist",
        "album": album,
        "thumbnail": thumb,
        "duration": dur_str,
        "durationSeconds": dur_sec,
        "isExplicit": bool(item.get("isExplicit", False)),
        "isVideo": is_video,
        "views": str(item.get("views") or ""),
        "playlistId": str(item.get("playlistId") or ""),
    }


def _normalize_shelf_item(item: Dict[str, Any]) -> Optional[Dict[str, Any]]:
    """Normalize a mixed YouTube Music shelf item (song, video, album, playlist, artist)."""
    if not isinstance(item, dict):
        return None

    video_id = item.get("videoId") or ""
    browse_id = item.get("browseId") or ""
    playlist_id = item.get("playlistId") or ""
    result_type = (item.get("resultType") or "").lower()

    artists, artist_text = _extract_artists(item)
    title = (item.get("title") or item.get("artist") or item.get("name") or "").strip()
    if not title:
        return None

    # Determine item kind
    if video_id:
        video_type = (item.get("videoType") or "").upper()
        kind = "video" if ("OMV" in video_type or "UGC" in video_type or result_type == "video") else "song"
    elif result_type == "artist" or (browse_id.startswith("UC") and not playlist_id):
        kind = "artist"
    elif result_type == "album" or browse_id.startswith("MPRE"):
        kind = "album"
    elif playlist_id or browse_id.startswith("VL") or browse_id.startswith("PL") or browse_id.startswith("RD"):
        kind = "playlist"
        if not playlist_id and browse_id:
            playlist_id = browse_id[2:] if browse_id.startswith("VL") else browse_id
    elif browse_id:
        kind = "playlist"
    else:
        return None

    # Compose subtitle just like YouTube Music
    subtitle_parts: List[str] = []
    if kind in ("song", "video"):
        if artist_text:
            subtitle_parts.append(artist_text)
        views = item.get("views")
        if views:
            subtitle_parts.append(str(views))
        elif isinstance(item.get("album"), dict) and item["album"].get("name"):
            subtitle_parts.append(item["album"]["name"])
    elif kind == "album":
        album_type = item.get("type") or "Album"
        subtitle_parts.append(album_type)
        if artist_text:
            subtitle_parts.append(artist_text)
        if item.get("year"):
            subtitle_parts.append(str(item["year"]))
    elif kind == "artist":
        subs = item.get("subscribers")
        subtitle_parts.append(f"{subs} subscribers" if subs else "Artist")
    elif kind == "playlist":
        desc = item.get("description") or item.get("subtitle") or ""
        if desc:
            subtitle_parts.append(str(desc))
        elif artist_text:
            subtitle_parts.append(artist_text)
        elif item.get("count"):
            subtitle_parts.append(f"{item['count']} songs")
        else:
            subtitle_parts.append("Playlist")

    thumb = _pick_thumbnail(item)
    if not thumb and video_id:
        thumb = f"https://i.ytimg.com/vi/{video_id}/hqdefault.jpg"

    dur_sec = _parse_duration_seconds(item.get("duration"), item.get("duration_seconds"))

    return {
        "kind": kind,
        "title": title,
        "subtitle": " • ".join(p for p in subtitle_parts if p),
        "thumbnail": thumb,
        "videoId": video_id,
        "browseId": browse_id,
        "playlistId": playlist_id,
        "artists": artists,
        "artistText": artist_text,
        "album": {
            "name": item["album"].get("name", "") if isinstance(item.get("album"), dict) else "",
            "id": item["album"].get("id", "") if isinstance(item.get("album"), dict) else "",
        },
        "duration": item.get("duration") or _format_duration(dur_sec),
        "durationSeconds": dur_sec,
        "isExplicit": bool(item.get("isExplicit", False)),
        "views": str(item.get("views") or ""),
    }


def _classify_shelf_layout(title: str, items: List[Dict[str, Any]]) -> str:
    lower = title.lower()
    if not items:
        return "carousel_square"
    song_count = sum(1 for i in items if i["kind"] == "song")
    video_count = sum(1 for i in items if i["kind"] == "video")
    artist_count = sum(1 for i in items if i["kind"] == "artist")

    if (
        "quick picks" in lower
        or "trending" in lower
        or "top songs" in lower
        or "start radio" in lower
        or (song_count >= len(items) * 0.7 and len(items) >= 4)
    ):
        return "quick_picks"
    if video_count >= len(items) * 0.6 or "video" in lower:
        return "carousel_wide"
    if artist_count >= len(items) * 0.6 or "artist" in lower:
        return "carousel_artist"
    return "carousel_square"


# ---------------------------------------------------------------------------
# Main Embedded Zound API Service
# ---------------------------------------------------------------------------

class ZoundApiService:
    def __init__(self, language: str = "en", location: str = "ID") -> None:
        self._lock = threading.RLock()
        self._language = language
        self._location = location
        self._auth_dir: Optional[str] = None
        self._auth_file: Optional[str] = None
        self._meta_file: Optional[str] = None
        self._brand_user: Optional[str] = None
        self._is_authenticated: bool = False
        self._account_info: Dict[str, Any] = {}
        self._yt: Optional[YTMusic] = None
        self._stream_cache: Dict[str, Tuple[float, Dict[str, Any]]] = {}
        self._mood_cache: Optional[Tuple[float, List[Dict[str, Any]]]] = None

    def set_auth_dir(self, auth_dir: str) -> None:
        if not auth_dir:
            return
        with self._lock:
            os.makedirs(auth_dir, exist_ok=True)
            self._auth_dir = auth_dir
            self._auth_file = os.path.join(auth_dir, "ytm_browser_auth.json")
            self._meta_file = os.path.join(auth_dir, "ytm_account_meta.json")
            self._load_saved_meta()
            self._yt = None

    def _load_saved_meta(self) -> None:
        if not self._meta_file or not os.path.isfile(self._meta_file):
            return
        try:
            with open(self._meta_file, "r", encoding="utf-8") as f:
                meta = json.load(f)
            self._brand_user = meta.get("brandUser") or None
            if isinstance(meta.get("accountInfo"), dict):
                self._account_info = meta["accountInfo"]
        except Exception:
            pass

    def _save_meta(self) -> None:
        if not self._meta_file:
            return
        try:
            with open(self._meta_file, "w", encoding="utf-8") as f:
                json.dump(
                    {
                        "brandUser": self._brand_user or "",
                        "accountInfo": self._account_info,
                    },
                    f,
                    ensure_ascii=False,
                )
        except Exception:
            pass

    def _has_saved_auth(self) -> bool:
        return bool(self._auth_file and os.path.isfile(self._auth_file))

    def _get_yt(self) -> YTMusic:
        with self._lock:
            if self._yt is None:
                if self._has_saved_auth():
                    try:
                        self._yt = YTMusic(
                            auth=self._auth_file,
                            user=self._brand_user or None,
                            language=self._language,
                            location=self._location,
                        )
                        self._is_authenticated = True
                        return self._yt
                    except Exception:
                        # Fall back to unauthenticated if saved auth became corrupted
                        self._is_authenticated = False
                try:
                    self._yt = YTMusic(language=self._language, location=self._location)
                except Exception:
                    self._yt = YTMusic()
                self._is_authenticated = False
            return self._yt

    def configure(self, language: str = "en", location: str = "ID") -> Dict[str, Any]:
        with self._lock:
            self._language = language or "en"
            self._location = (location or "ID").upper()
            self._yt = None
            self._mood_cache = None
        return {"ok": True, "language": self._language, "location": self._location}

    # -----------------------------------------------------------------------
    # YouTube Music Account Authentication & 2-Way Library Sync
    # -----------------------------------------------------------------------

    def _extract_sapisid(self, cookie: str) -> str:
        try:
            return sapisid_from_cookie(cookie)
        except Exception:
            # Check SAPISID / __Secure-1PAPISID fallback
            for key in ("__Secure-3PAPISID", "SAPISID", "__Secure-1PAPISID"):
                m = re.search(rf"(?:^|;\s*){re.escape(key)}=([^;\s]+)", cookie)
                if m:
                    return m.group(1).strip('"')
            raise ValueError(
                "Cookie tidak mengandung __Secure-3PAPISID. Pastikan login YouTube Music selesai sepenuhnya."
            )

    def login_with_cookie(
        self,
        cookie: str,
        user_agent: str = "",
        auth_user: str = "0",
        visitor_id: str = "",
        brand_user: str = "",
    ) -> Dict[str, Any]:
        raw_cookie = (cookie or "").strip()
        if not raw_cookie:
            raise ValueError("Cookie kosong")

        sapisid = self._extract_sapisid(raw_cookie)
        if "__Secure-3PAPISID=" not in raw_cookie:
            raw_cookie = f"{raw_cookie}; __Secure-3PAPISID={sapisid}"

        origin = "https://music.youtube.com"
        auth_header = get_authorization(f"{sapisid} {origin}")

        headers = dict(initialize_headers())
        headers["cookie"] = raw_cookie
        headers["authorization"] = auth_header
        headers["origin"] = origin
        headers["x-origin"] = origin
        headers["x-goog-authuser"] = str(auth_user or "0")
        if visitor_id:
            headers["x-goog-visitor-id"] = visitor_id
        if user_agent:
            headers["user-agent"] = user_agent

        with self._lock:
            if not self._auth_file:
                self._auth_file = os.path.join("/tmp", "zound_ytm_auth.json")
            with open(self._auth_file, "w", encoding="utf-8") as f:
                json.dump(headers, f, ensure_ascii=True, indent=2, sort_keys=True)
            self._brand_user = (brand_user or "").strip() or None
            self._yt = None
            self._mood_cache = None

        return self._verify_and_store_account()

    def login_with_raw_headers(self, headers_raw: str, brand_user: str = "") -> Dict[str, Any]:
        raw = (headers_raw or "").strip()
        if not raw:
            raise ValueError("Headers kosong")

        # Support pasting either full raw HTTP headers OR a plain Cookie string
        if ":" not in raw and "__Secure-3PAPISID" in raw:
            return self.login_with_cookie(cookie=raw, brand_user=brand_user)

        with self._lock:
            if not self._auth_file:
                self._auth_file = os.path.join("/tmp", "zound_ytm_auth.json")

        # If user pasted headers without authorization, compute SAPISIDHASH cleanly
        setup_browser(filepath=self._auth_file, headers_raw=raw)
        with open(self._auth_file, "r", encoding="utf-8") as f:
            parsed = json.load(f)
        if "authorization" not in {k.lower() for k in parsed} and "cookie" in {k.lower() for k in parsed}:
            cookie_val = next(v for k, v in parsed.items() if k.lower() == "cookie")
            sapisid = self._extract_sapisid(cookie_val)
            origin = "https://music.youtube.com"
            parsed["authorization"] = get_authorization(f"{sapisid} {origin}")
            parsed["origin"] = origin
            parsed["x-origin"] = origin
            with open(self._auth_file, "w", encoding="utf-8") as f:
                json.dump(parsed, f, ensure_ascii=True, indent=2, sort_keys=True)

        with self._lock:
            self._brand_user = (brand_user or "").strip() or None
            self._yt = None
            self._mood_cache = None

        return self._verify_and_store_account()

    def _verify_and_store_account(self) -> Dict[str, Any]:
        try:
            yt = self._get_yt()
            info = yt.get_account_info()
            account = {
                "loggedIn": True,
                "accountName": str(info.get("accountName") or "YouTube Music User"),
                "channelHandle": str(info.get("channelHandle") or ""),
                "accountPhotoUrl": _upgrade_thumbnail(str(info.get("accountPhotoUrl") or ""), target_size=256),
            }
            with self._lock:
                self._is_authenticated = True
                self._account_info = account
                self._save_meta()
            return {"ok": True, **account}
        except Exception as exc:
            # Clean up invalid credentials so the app does not get stuck in broken auth
            self.logout()
            raise RuntimeError(f"Verifikasi akun YouTube Music gagal: {exc}") from exc

    def logout(self) -> Dict[str, Any]:
        with self._lock:
            for path in (self._auth_file, self._meta_file):
                if path and os.path.isfile(path):
                    try:
                        os.remove(path)
                    except Exception:
                        pass
            self._brand_user = None
            self._is_authenticated = False
            self._account_info = {}
            self._yt = None
            self._mood_cache = None
            self._stream_cache.clear()
        return {
            "ok": True,
            "loggedIn": False,
            "accountName": "",
            "channelHandle": "",
            "accountPhotoUrl": "",
        }

    def get_account_status(self, refresh: bool = False) -> Dict[str, Any]:
        if not self._has_saved_auth():
            return {
                "ok": True,
                "loggedIn": False,
                "accountName": "",
                "channelHandle": "",
                "accountPhotoUrl": "",
            }
        if self._account_info and not refresh:
            # Ensure authenticated YTMusic client is active
            self._get_yt()
            return {"ok": True, **self._account_info, "loggedIn": self._is_authenticated}

        try:
            yt = self._get_yt()
            if not self._is_authenticated:
                return {
                    "ok": True,
                    "loggedIn": False,
                    "accountName": "",
                    "channelHandle": "",
                    "accountPhotoUrl": "",
                }
            info = yt.get_account_info()
            account = {
                "loggedIn": True,
                "accountName": str(info.get("accountName") or "YouTube Music User"),
                "channelHandle": str(info.get("channelHandle") or ""),
                "accountPhotoUrl": _upgrade_thumbnail(str(info.get("accountPhotoUrl") or ""), target_size=256),
            }
            with self._lock:
                self._account_info = account
                self._save_meta()
            return {"ok": True, **account}
        except Exception:
            if self._account_info:
                return {"ok": True, **self._account_info, "loggedIn": True}
            return {
                "ok": True,
                "loggedIn": False,
                "accountName": "",
                "channelHandle": "",
                "accountPhotoUrl": "",
            }

    def get_synced_library(self) -> Dict[str, Any]:
        yt = self._get_yt()
        if not self._is_authenticated:
            return {"ok": False, "error": "Not signed in to YouTube Music"}

        liked_tracks: List[Dict[str, Any]] = []
        playlists: List[Dict[str, Any]] = []
        albums: List[Dict[str, Any]] = []
        artists: List[Dict[str, Any]] = []
        history: List[Dict[str, Any]] = []

        try:
            liked_raw = yt.get_liked_songs(limit=100)
            liked_tracks = [
                t for t in (_normalize_track(r) for r in (liked_raw.get("tracks") or [])) if t
            ]
        except Exception:
            pass

        try:
            pl_raw = yt.get_library_playlists(limit=50)
            for p in pl_raw or []:
                pid = str(p.get("playlistId") or "")
                if not pid or pid == "LM":
                    continue
                playlists.append(
                    {
                        "playlistId": pid,
                        "title": str(p.get("title") or "Playlist").strip(),
                        "thumbnail": _pick_thumbnail(p),
                        "count": str(p.get("count") or ""),
                        "description": str(p.get("description") or ""),
                        "owned": bool(p.get("owned", True)),
                    }
                )
        except Exception:
            pass

        try:
            alb_raw = yt.get_library_albums(limit=50)
            for a in alb_raw or []:
                bid = str(a.get("browseId") or "")
                if not bid:
                    continue
                _, artist_text = _extract_artists(a)
                albums.append(
                    {
                        "id": bid,
                        "kind": "album",
                        "title": str(a.get("title") or "Album").strip(),
                        "subtitle": " • ".join(
                            x for x in (a.get("type") or "Album", artist_text, str(a.get("year") or "")) if x
                        ),
                        "thumbnail": _pick_thumbnail(a),
                    }
                )
        except Exception:
            pass

        try:
            subs_raw = yt.get_library_subscriptions(limit=50)
            if not subs_raw:
                subs_raw = yt.get_library_artists(limit=50)
            for ar in subs_raw or []:
                cid = str(ar.get("browseId") or "")
                if not cid:
                    continue
                subs = str(ar.get("subscribers") or "")
                artists.append(
                    {
                        "id": cid,
                        "kind": "artist",
                        "title": str(ar.get("artist") or ar.get("title") or "Artist").strip(),
                        "subtitle": f"{subs} subscribers" if subs else "Artist",
                        "thumbnail": _pick_thumbnail(ar),
                    }
                )
        except Exception:
            pass

        try:
            hist_raw = yt.get_history()
            seen = set()
            for r in hist_raw or []:
                t = _normalize_track(r)
                if t and t["videoId"] not in seen:
                    seen.add(t["videoId"])
                    history.append(t)
        except Exception:
            pass

        return {
            "ok": True,
            "likedTracks": liked_tracks,
            "playlists": playlists,
            "albums": albums,
            "artists": artists,
            "history": history[:60],
        }

    def rate_song(self, video_id: str, rating: str = "LIKE") -> Dict[str, Any]:
        yt = self._get_yt()
        if not self._is_authenticated:
            return {"ok": True, "synced": False}
        status_map = {
            "LIKE": LikeStatus.LIKE,
            "DISLIKE": LikeStatus.DISLIKE,
            "INDIFFERENT": LikeStatus.INDIFFERENT,
        }
        status = status_map.get((rating or "INDIFFERENT").upper(), LikeStatus.INDIFFERENT)
        yt.rate_song(video_id, status)
        return {"ok": True, "synced": True, "videoId": video_id, "rating": status.value}

    def sync_play_history(self, video_id: str) -> Dict[str, Any]:
        yt = self._get_yt()
        if not self._is_authenticated or not video_id:
            return {"ok": True, "synced": False}
        song = yt.get_song(video_id)
        resp = yt.add_history_item(song)
        return {"ok": True, "synced": True, "statusCode": getattr(resp, "status_code", 204)}

    def create_ytm_playlist(
        self, title: str, description: str = "", privacy: str = "PRIVATE", video_id: str = ""
    ) -> Dict[str, Any]:
        yt = self._get_yt()
        if not self._is_authenticated:
            raise RuntimeError("Login ke YouTube Music diperlukan untuk membuat playlist cloud.")
        video_ids = [video_id] if video_id else None
        res = yt.create_playlist(
            title=title.strip(),
            description=description or "",
            privacy_status=privacy if privacy in ("PUBLIC", "PRIVATE", "UNLISTED") else "PRIVATE",
            video_ids=video_ids,
        )
        pid = res if isinstance(res, str) else str(res.get("playlistId") or "")
        return {"ok": bool(pid), "playlistId": pid, "title": title.strip()}

    def add_to_ytm_playlist(self, playlist_id: str, video_id: str) -> Dict[str, Any]:
        yt = self._get_yt()
        if not self._is_authenticated:
            raise RuntimeError("Not signed in")
        clean_id = playlist_id[2:] if playlist_id.startswith("VL") else playlist_id
        res = yt.add_playlist_items(clean_id, [video_id], duplicates=False)
        status = res.get("status", "STATUS_SUCCEEDED") if isinstance(res, dict) else str(res)
        return {"ok": True, "playlistId": clean_id, "videoId": video_id, "status": status}

    def delete_ytm_playlist(self, playlist_id: str) -> Dict[str, Any]:
        yt = self._get_yt()
        if not self._is_authenticated:
            raise RuntimeError("Not signed in")
        clean_id = playlist_id[2:] if playlist_id.startswith("VL") else playlist_id
        yt.delete_playlist(clean_id)
        return {"ok": True, "playlistId": clean_id}

    def rate_playlist(self, playlist_id: str, like: bool = True) -> Dict[str, Any]:
        yt = self._get_yt()
        if not self._is_authenticated or not playlist_id:
            return {"ok": True, "synced": False}
        clean_id = playlist_id[2:] if playlist_id.startswith("VL") else playlist_id
        yt.rate_playlist(clean_id, LikeStatus.LIKE if like else LikeStatus.INDIFFERENT)
        return {"ok": True, "synced": True}

    def subscribe_artist(self, channel_id: str, subscribe: bool = True) -> Dict[str, Any]:
        yt = self._get_yt()
        if not self._is_authenticated or not channel_id:
            return {"ok": True, "synced": False}
        if subscribe:
            yt.subscribe_artist(channel_id)
        else:
            yt.unsubscribe_artists([channel_id])
        return {"ok": True, "synced": True}

    def get_mood_chips(self) -> List[Dict[str, Any]]:
        now = time.time()
        if self._mood_cache and (now - self._mood_cache[0]) < 3600:
            return self._mood_cache[1]

        yt = self._get_yt()
        chips: List[Dict[str, Any]] = []
        try:
            cats = yt.get_mood_categories()
            # Prioritize "Moods & moments" first, then Genres
            ordered_keys = sorted(
                cats.keys(),
                key=lambda k: 0 if "mood" in k.lower() else 1,
            )
            for category_name in ordered_keys:
                for entry in cats.get(category_name, []):
                    title = (entry.get("title") or "").strip()
                    params = entry.get("params") or ""
                    if title and params:
                        chips.append(
                            {
                                "title": title,
                                "params": params,
                                "category": category_name,
                            }
                        )
        except Exception:
            pass

        self._mood_cache = (now, chips)
        return chips

    def get_home(self, limit: int = 7) -> Dict[str, Any]:
        yt = self._get_yt()
        raw_sections = yt.get_home(limit=limit)
        shelves: List[Dict[str, Any]] = []
        for sec in raw_sections:
            title = (sec.get("title") or "").strip()
            contents = sec.get("contents") or []
            norm_items = [
                n for n in (_normalize_shelf_item(c) for c in contents) if n is not None
            ]
            if norm_items:
                shelves.append(
                    {
                        "title": title or "Recommended",
                        "layout": _classify_shelf_layout(title, norm_items),
                        "items": norm_items,
                    }
                )

        mood_chips = self.get_mood_chips()[:14]
        return {
            "ok": True,
            "moodChips": mood_chips,
            "shelves": shelves,
        }

    def get_mood_feed(self, params: str, title: str = "") -> Dict[str, Any]:
        yt = self._get_yt()
        playlists_raw = yt.get_mood_playlists(params)
        shelves: List[Dict[str, Any]] = []

        playlist_items = [
            n for n in (_normalize_shelf_item(p) for p in (playlists_raw or [])) if n is not None
        ]

        # Also pull tracks from the top mood playlist to render an instant Quick Picks shelf
        if playlist_items:
            first_pl = playlist_items[0].get("playlistId") or playlist_items[0].get("browseId")
            if first_pl:
                try:
                    pl_detail = yt.get_playlist(first_pl, limit=16)
                    quick_tracks = []
                    for t in (pl_detail.get("tracks") or [])[:16]:
                        norm = _normalize_shelf_item(t)
                        if norm:
                            quick_tracks.append(norm)
                    if quick_tracks:
                        shelves.append(
                            {
                                "title": f"{title} picks" if title else "Mood picks",
                                "layout": "quick_picks",
                                "items": quick_tracks,
                            }
                        )
                except Exception:
                    pass

            shelves.append(
                {
                    "title": f"{title} playlists" if title else "Playlists",
                    "layout": "carousel_square",
                    "items": playlist_items,
                }
            )

        return {"ok": True, "title": title, "shelves": shelves}

    def get_explore(self, country: str = "") -> Dict[str, Any]:
        yt = self._get_yt()
        loc = (country or self._location or "ZZ").upper()
        shelves: List[Dict[str, Any]] = []
        mood_categories: List[Dict[str, Any]] = []

        # 1. Try modern ytmusicapi get_explore()
        try:
            if hasattr(yt, "get_explore"):
                exp = yt.get_explore()
                if isinstance(exp, dict):
                    new_releases = exp.get("new_releases") or []
                    norm_releases = [
                        n for n in (_normalize_shelf_item(x) for x in new_releases) if n
                    ]
                    if norm_releases:
                        shelves.append(
                            {
                                "title": "New albums & singles",
                                "layout": "carousel_square",
                                "items": norm_releases,
                            }
                        )

                    top_songs = exp.get("top_songs")
                    if isinstance(top_songs, dict):
                        top_song_items = [
                            n
                            for n in (_normalize_shelf_item(x) for x in (top_songs.get("items") or []))
                            if n
                        ]
                        if top_song_items:
                            shelves.append(
                                {
                                    "title": "Top songs",
                                    "layout": "quick_picks",
                                    "items": top_song_items,
                                }
                            )

                    trending = exp.get("trending")
                    if isinstance(trending, dict):
                        trending_items = [
                            n
                            for n in (_normalize_shelf_item(x) for x in (trending.get("items") or []))
                            if n
                        ]
                        if trending_items:
                            shelves.append(
                                {
                                    "title": "Trending",
                                    "layout": "quick_picks",
                                    "items": trending_items,
                                }
                            )

                    new_videos = exp.get("new_videos") or []
                    norm_videos = [
                        n for n in (_normalize_shelf_item(x) for x in new_videos) if n
                    ]
                    if norm_videos:
                        shelves.append(
                            {
                                "title": "New music videos",
                                "layout": "carousel_wide",
                                "items": norm_videos,
                            }
                        )
        except Exception:
            pass

        # 2. Fetch Charts (top songs, videos, artists)
        try:
            charts = yt.get_charts(country=loc)
            if isinstance(charts, dict):
                songs_block = charts.get("songs") or {}
                if isinstance(songs_block, dict) and songs_block.get("items"):
                    items = [
                        n for n in (_normalize_shelf_item(x) for x in songs_block["items"]) if n
                    ]
                    if items and not any(s["title"] == "Top songs" for s in shelves):
                        shelves.insert(
                            0,
                            {
                                "title": f"Top songs ({loc})",
                                "layout": "quick_picks",
                                "items": items,
                            },
                        )

                videos_block = charts.get("videos") or {}
                if isinstance(videos_block, dict) and videos_block.get("items"):
                    items = [
                        n for n in (_normalize_shelf_item(x) for x in videos_block["items"]) if n
                    ]
                    if items:
                        shelves.append(
                            {
                                "title": "Top music videos",
                                "layout": "carousel_wide",
                                "items": items,
                            }
                        )

                artists_block = charts.get("artists") or {}
                if isinstance(artists_block, dict) and artists_block.get("items"):
                    items = [
                        n for n in (_normalize_shelf_item(x) for x in artists_block["items"]) if n
                    ]
                    if items:
                        shelves.append(
                            {
                                "title": "Top artists",
                                "layout": "carousel_artist",
                                "items": items,
                            }
                        )

                trending_block = charts.get("trending") or {}
                if isinstance(trending_block, dict) and trending_block.get("items"):
                    items = [
                        n for n in (_normalize_shelf_item(x) for x in trending_block["items"]) if n
                    ]
                    if items and not any(s["title"] == "Trending" for s in shelves):
                        shelves.append(
                            {
                                "title": "Trending now",
                                "layout": "quick_picks",
                                "items": items,
                            }
                        )
        except Exception:
            pass

        # 3. Moods & Genres grid
        try:
            mood_categories = self.get_mood_chips()
        except Exception:
            mood_categories = []

        return {
            "ok": True,
            "country": loc,
            "shelves": shelves,
            "moodsAndGenres": mood_categories,
        }

    def get_search_suggestions(self, query: str) -> Dict[str, Any]:
        q = (query or "").strip()
        if not q:
            return {"ok": True, "suggestions": []}
        yt = self._get_yt()
        raw = yt.get_search_suggestions(q, detailed_runs=False)
        suggestions = [str(s) for s in (raw or []) if isinstance(s, str)]
        return {"ok": True, "suggestions": suggestions[:10]}

    def search(self, query: str, filter_type: Optional[str] = None, limit: int = 25) -> Dict[str, Any]:
        q = (query or "").strip()
        if not q:
            return {"ok": True, "topResult": None, "sections": []}

        yt = self._get_yt()
        valid_filters = {
            "songs",
            "videos",
            "albums",
            "artists",
            "playlists",
            "community_playlists",
            "featured_playlists",
        }
        filt = filter_type if filter_type in valid_filters else None
        raw = yt.search(q, filter=filt, limit=limit)

        top_result = None
        grouped: Dict[str, List[Dict[str, Any]]] = {}

        for item in raw or []:
            category = item.get("category") or ""
            norm = _normalize_shelf_item(item)
            if not norm:
                continue

            if category.lower() == "top result" and top_result is None and filt is None:
                top_result = norm
                continue

            if not category:
                kind_map = {
                    "song": "Songs",
                    "video": "Videos",
                    "album": "Albums",
                    "artist": "Artists",
                    "playlist": "Playlists",
                }
                category = kind_map.get(norm["kind"], "Results")

            grouped.setdefault(category, []).append(norm)

        sections = [
            {"title": cat, "items": items}
            for cat, items in grouped.items()
            if items
        ]

        return {
            "ok": True,
            "query": q,
            "filter": filt or "all",
            "topResult": top_result,
            "sections": sections,
        }

    def get_watch_playlist(
        self,
        video_id: str = "",
        playlist_id: str = "",
        radio: bool = True,
        limit: int = 25,
    ) -> Dict[str, Any]:
        yt = self._get_yt()
        kwargs: Dict[str, Any] = {"limit": limit, "radio": bool(radio)}
        if video_id:
            kwargs["videoId"] = video_id
        if playlist_id:
            kwargs["playlistId"] = playlist_id

        data = yt.get_watch_playlist(**kwargs)
        tracks = [
            t for t in (_normalize_track(raw) for raw in (data.get("tracks") or [])) if t
        ]
        return {
            "ok": True,
            "playlistId": data.get("playlistId") or "",
            "lyricsBrowseId": data.get("lyrics") or "",
            "relatedBrowseId": data.get("related") or "",
            "tracks": tracks,
        }

    def get_lyrics(self, browse_id: str) -> Dict[str, Any]:
        if not browse_id:
            return {
                "ok": True,
                "hasTimestamps": False,
                "lines": [],
                "plainText": "",
                "source": "",
            }
        yt = self._get_yt()
        data = None
        try:
            data = yt.get_lyrics(browse_id, timestamps=True)
        except TypeError:
            data = yt.get_lyrics(browse_id)
        except Exception:
            try:
                data = yt.get_lyrics(browse_id)
            except Exception:
                data = None

        if not data:
            return {
                "ok": True,
                "hasTimestamps": False,
                "lines": [],
                "plainText": "",
                "source": "",
            }

        has_ts = bool(data.get("hasTimestamps", False))
        raw_lyrics = data.get("lyrics")
        source = str(data.get("source") or "")
        lines: List[Dict[str, Any]] = []
        plain_parts: List[str] = []

        if has_ts and isinstance(raw_lyrics, list):
            for entry in raw_lyrics:
                if isinstance(entry, dict):
                    txt = str(entry.get("text") or "")
                    start_ms = int(entry.get("start_time") or entry.get("startMs") or 0)
                    end_ms = int(entry.get("end_time") or entry.get("endMs") or 0)
                else:
                    txt = str(getattr(entry, "text", "") or "")
                    start_ms = int(getattr(entry, "start_time", 0) or 0)
                    end_ms = int(getattr(entry, "end_time", 0) or 0)
                lines.append({"text": txt, "startMs": start_ms, "endMs": end_ms})
                plain_parts.append(txt)
            plain_text = "\n".join(plain_parts)
        else:
            plain_text = str(raw_lyrics or "")
            has_ts = False

        return {
            "ok": True,
            "hasTimestamps": has_ts,
            "lines": lines,
            "plainText": plain_text,
            "source": source,
        }

    def get_song_related(self, browse_id: str) -> Dict[str, Any]:
        if not browse_id:
            return {"ok": True, "shelves": [], "about": ""}
        yt = self._get_yt()
        raw = yt.get_song_related(browse_id)
        shelves: List[Dict[str, Any]] = []
        about_text = ""

        for sec in raw or []:
            title = (sec.get("title") or "").strip()
            contents = sec.get("contents")
            if isinstance(contents, str):
                about_text = contents
                continue
            if isinstance(contents, list):
                items = [n for n in (_normalize_shelf_item(c) for c in contents) if n]
                if items:
                    shelves.append(
                        {
                            "title": title or "Related",
                            "layout": _classify_shelf_layout(title, items),
                            "items": items,
                        }
                    )

        return {"ok": True, "shelves": shelves, "about": about_text}

    def get_album(self, browse_id: str) -> Dict[str, Any]:
        yt = self._get_yt()
        data = yt.get_album(browse_id)
        thumb = _pick_thumbnail(data, target_size=720)
        artists, artist_text = _extract_artists(data)
        album_title = (data.get("title") or "Album").strip()
        album_ref = {"name": album_title, "id": browse_id}

        tracks = [
            t
            for t in (
                _normalize_track(
                    raw,
                    fallback_thumbnail=thumb,
                    fallback_album=album_ref,
                    fallback_artists=artists,
                )
                for raw in (data.get("tracks") or [])
            )
            if t
        ]

        return {
            "ok": True,
            "browseId": browse_id,
            "audioPlaylistId": data.get("audioPlaylistId") or "",
            "title": album_title,
            "type": data.get("type") or "Album",
            "artists": artists,
            "artistText": artist_text,
            "year": str(data.get("year") or ""),
            "trackCount": data.get("trackCount") or len(tracks),
            "duration": str(data.get("duration") or ""),
            "description": str(data.get("description") or ""),
            "thumbnail": thumb,
            "tracks": tracks,
        }

    def get_playlist(self, playlist_id: str, limit: int = 100) -> Dict[str, Any]:
        yt = self._get_yt()
        clean_id = playlist_id[2:] if playlist_id.startswith("VL") else playlist_id
        data = yt.get_playlist(clean_id, limit=limit)
        thumb = _pick_thumbnail(data, target_size=720)
        author = data.get("author")
        author_name = (
            author.get("name", "") if isinstance(author, dict) else str(author or "")
        )
        tracks = [
            t for t in (_normalize_track(raw) for raw in (data.get("tracks") or [])) if t
        ]

        return {
            "ok": True,
            "playlistId": data.get("id") or clean_id,
            "title": (data.get("title") or "Playlist").strip(),
            "author": author_name or "YouTube Music",
            "year": str(data.get("year") or ""),
            "trackCount": data.get("trackCount") or len(tracks),
            "duration": str(data.get("duration") or ""),
            "description": str(data.get("description") or ""),
            "thumbnail": thumb or (tracks[0]["thumbnail"] if tracks else ""),
            "tracks": tracks,
        }

    def get_artist(self, channel_id: str) -> Dict[str, Any]:
        yt = self._get_yt()
        data = yt.get_artist(channel_id)
        banner = _pick_thumbnail(data, target_size=1080)

        songs_sec = data.get("songs") or {}
        top_songs = [
            t
            for t in (_normalize_track(raw) for raw in (songs_sec.get("results") or []))
            if t
        ]

        shelves: List[Dict[str, Any]] = []
        for key, label, layout in (
            ("albums", "Albums", "carousel_square"),
            ("singles", "Singles & EPs", "carousel_square"),
            ("videos", "Videos", "carousel_wide"),
            ("related", "Fans might also like", "carousel_artist"),
        ):
            sec = data.get(key) or {}
            items = [
                n for n in (_normalize_shelf_item(r) for r in (sec.get("results") or [])) if n
            ]
            if items:
                shelves.append({"title": label, "layout": layout, "items": items})

        return {
            "ok": True,
            "channelId": data.get("channelId") or channel_id,
            "name": (data.get("name") or "Artist").strip(),
            "description": str(data.get("description") or ""),
            "subscribers": str(data.get("subscribers") or ""),
            "views": str(data.get("views") or ""),
            "shuffleId": str(data.get("shuffleId") or ""),
            "radioId": str(data.get("radioId") or ""),
            "thumbnail": banner,
            "songsBrowseId": str(songs_sec.get("browseId") or ""),
            "topSongs": top_songs,
            "shelves": shelves,
        }

    # -----------------------------------------------------------------------
    # Audio Stream Extraction via yt-dlp + live HTTP probe + ytmusicapi fallback
    # -----------------------------------------------------------------------

    def _rank_audio_formats(
        self, formats: List[Dict[str, Any]], quality: str
    ) -> List[Dict[str, Any]]:
        """Rank all ExoPlayer-compatible audio formats (Opus, M4A, and HLS AAC)."""
        candidates: List[Dict[str, Any]] = []
        for f in formats:
            url = f.get("url")
            if not url:
                continue
            proto = str(f.get("protocol") or "")
            if proto == "mhtml":
                continue
            vcodec = f.get("vcodec")
            acodec = f.get("acodec")
            fid = str(f.get("format_id") or "")
            is_hls_audio = "m3u8" in proto and vcodec in (None, "none") and fid in ("234", "233")
            is_direct_audio = acodec not in (None, "none") and vcodec in (None, "none")
            if is_direct_audio or is_hls_audio:
                candidates.append(f)

        # Include muxed fallback if no audio-only streams found
        if not candidates:
            candidates = [
                f
                for f in formats
                if f.get("url")
                and str(f.get("protocol") or "") != "mhtml"
                and f.get("acodec") not in (None, "none")
            ]

        def estimated_abr(fmt: Dict[str, Any]) -> float:
            abr = float(fmt.get("abr") or fmt.get("tbr") or 0)
            if abr > 0:
                return abr
            fid = str(fmt.get("format_id") or "")
            if fid == "234":
                return 128.0
            if fid == "233":
                return 48.0
            return 96.0

        def score(fmt: Dict[str, Any]) -> Tuple[int, float, int]:
            abr = estimated_abr(fmt)
            proto = str(fmt.get("protocol") or "")
            is_hls = "m3u8" in proto
            audio_only_bonus = 1 if fmt.get("vcodec") in (None, "none") else 0
            # Prefer direct progressive when bitrate is similar, never downgrade 128k HLS to 48k M4A
            direct_tiebreak = 1 if not is_hls else 0
            if quality == "low":
                return (audio_only_bonus, -abs(abr - 52.0), direct_tiebreak)
            if quality == "medium":
                return (audio_only_bonus, -abs(abr - 128.0), direct_tiebreak)
            return (audio_only_bonus, abr, direct_tiebreak)

        return sorted(candidates, key=score, reverse=True)

    def _probe_stream_playable(
        self, ydl: yt_dlp.YoutubeDL, url: str, headers: Dict[str, str], is_hls: bool
    ) -> bool:
        """Verify stream URL returns HTTP 200/206 instead of 403 Forbidden."""
        probe_headers = dict(headers)
        if not is_hls:
            probe_headers["Range"] = "bytes=0-511"
        try:
            req = yt_dlp.networking.Request(url, headers=probe_headers)
            resp = ydl.urlopen(req)
            try:
                status = getattr(resp, "status", 200) or 200
                chunk = resp.read(256)
                return status in (200, 206) and len(chunk) > 0
            finally:
                try:
                    resp.close()
                except Exception:
                    pass
        except Exception:
            return False

    def _extract_via_ytdlp(
        self, video_id: str, quality: str, player_clients: Optional[List[str]] = None
    ) -> Optional[Dict[str, Any]]:
        url = f"https://music.youtube.com/watch?v={video_id}"
        ydl_opts: Dict[str, Any] = {
            "quiet": True,
            "no_warnings": True,
            "noplaylist": True,
            "skip_download": True,
            "nocheckcertificate": True,
            "socket_timeout": 12,
            "retries": 1,
            "extract_flat": False,
        }
        if player_clients:
            ydl_opts["extractor_args"] = {
                "youtube": {"player_client": player_clients}
            }

        with yt_dlp.YoutubeDL(ydl_opts) as ydl:
            info = ydl.extract_info(url, download=False)
            if not info:
                return None

            formats = info.get("formats") or []
            ranked = self._rank_audio_formats(formats, quality)
            if not ranked:
                return None

            # Pick the highest-ranked format that passes live HTTP 200/206 verification
            chosen = None
            for fmt in ranked[:6]:
                f_url = fmt.get("url") or ""
                if not f_url:
                    continue
                is_hls = "m3u8" in str(fmt.get("protocol") or "") or ".m3u8" in f_url
                f_headers = dict(fmt.get("http_headers") or info.get("http_headers") or {})
                f_headers.setdefault("User-Agent", _DEFAULT_USER_AGENT)
                if self._probe_stream_playable(ydl, f_url, f_headers, is_hls):
                    chosen = (fmt, f_headers, is_hls)
                    break

            if chosen is None:
                return None

            fmt, headers, is_hls = chosen
            stream_url = fmt["url"]
            ext = "m3u8" if is_hls else (fmt.get("ext") or "m4a")
            mime = (
                "application/x-mpegURL"
                if is_hls
                else "audio/mp4"
                if ext in ("m4a", "mp4")
                else "audio/webm"
                if ext in ("webm", "opus")
                else "audio/mpeg"
            )
            fid = str(fmt.get("format_id") or "")
            raw_abr = float(fmt.get("abr") or fmt.get("tbr") or 0)
            bitrate = int(raw_abr) if raw_abr > 0 else (128 if fid == "234" else 48 if fid == "233" else 128)
            return {
                "ok": True,
                "videoId": video_id,
                "url": stream_url,
                "mimeType": mime,
                "ext": "AAC HLS" if is_hls else ext,
                "bitrate": bitrate,
                "durationSeconds": int(info.get("duration") or 0),
                "headers": headers,
                "source": "yt-dlp:" + (",".join(player_clients) if player_clients else "default") + f":fmt{fid}",
                "cached": False,
            }

    def _extract_via_ytmusic_fallback(self, video_id: str, quality: str) -> Optional[Dict[str, Any]]:
        """Direct fallback using ytmusicapi.get_song() streamingData if present."""
        yt = self._get_yt()
        song = yt.get_song(video_id)
        if not isinstance(song, dict):
            return None
        streaming = song.get("streamingData") or {}
        adaptive = streaming.get("adaptiveFormats") or []
        progressive = streaming.get("formats") or []

        candidates = []
        for f in adaptive + progressive:
            if not isinstance(f, dict) or not f.get("url"):
                continue
            mime = str(f.get("mimeType") or "")
            if mime.startswith("audio/") or (not adaptive and mime.startswith("video/")):
                bitrate = int(f.get("bitrate") or 0) // 1000
                candidates.append(
                    {
                        "url": f["url"],
                        "mimeType": mime.split(";")[0],
                        "ext": "m4a" if "mp4" in mime else "webm",
                        "bitrate": bitrate or 128,
                        "isAudioOnly": mime.startswith("audio/"),
                    }
                )
        if not candidates:
            return None

        if quality == "low":
            best = min(candidates, key=lambda c: (0 if c["isAudioOnly"] else 1, c["bitrate"]))
        elif quality == "medium":
            best = min(candidates, key=lambda c: (0 if c["isAudioOnly"] else 1, abs(c["bitrate"] - 128)))
        else:
            best = max(candidates, key=lambda c: (1 if c["isAudioOnly"] else 0, c["bitrate"]))

        details = song.get("videoDetails") or {}
        return {
            "ok": True,
            "videoId": video_id,
            "url": best["url"],
            "mimeType": best["mimeType"],
            "ext": best["ext"],
            "bitrate": best["bitrate"],
            "durationSeconds": int(details.get("lengthSeconds") or 0),
            "headers": {"User-Agent": _DEFAULT_USER_AGENT},
            "source": "ytmusicapi:direct",
            "cached": False,
        }

    def get_stream_url(self, video_id: str, quality: str = "high") -> Dict[str, Any]:
        vid = (video_id or "").strip()
        qual = (quality or "high").lower()
        cache_key = f"{vid}:{qual}"
        now = time.time()

        with self._lock:
            cached = self._stream_cache.get(cache_key)
            if cached and (now - cached[0]) < _STREAM_CACHE_TTL_SEC:
                result = dict(cached[1])
                result["cached"] = True
                return result

        errors: List[str] = []
        strategies: List[Tuple[str, Any]] = [
            ("yt-dlp:default", lambda: self._extract_via_ytdlp(vid, qual, None)),
            ("yt-dlp:mweb_web", lambda: self._extract_via_ytdlp(vid, qual, ["mweb", "web"])),
            ("yt-dlp:android_vr_tv", lambda: self._extract_via_ytdlp(vid, qual, ["android_vr", "tv"])),
            ("ytmusicapi:direct", lambda: self._extract_via_ytmusic_fallback(vid, qual)),
        ]

        for label, fn in strategies:
            try:
                res = fn()
                if res and res.get("url"):
                    with self._lock:
                        self._stream_cache[cache_key] = (now, res)
                    return res
            except Exception as exc:
                errors.append(f"{label}: {exc}")

        return {
            "ok": False,
            "videoId": vid,
            "error": " | ".join(errors) or "Unable to resolve audio stream",
        }

    def clear_stream_cache(self) -> Dict[str, Any]:
        with self._lock:
            count = len(self._stream_cache)
            self._stream_cache.clear()
        return {"ok": True, "cleared": count}

    def get_engine_status(self) -> Dict[str, Any]:
        import ytmusicapi
        try:
            import yt_dlp_ejs
            ejs_ver = getattr(yt_dlp_ejs, "version", getattr(yt_dlp_ejs, "__version__", "installed"))
        except Exception:
            ejs_ver = "not_installed"

        from zound import local_server

        return {
            "ok": True,
            "pythonVersion": sys.version.split()[0],
            "ytmusicapiVersion": getattr(ytmusicapi, "__version__", "unknown"),
            "ytdlpVersion": getattr(yt_dlp.version, "__version__", "unknown"),
            "ytdlpEjsVersion": str(ejs_ver),
            "androidV8JscStatus": android_jsc.get_jsc_status(),
            "cachedStreams": len(self._stream_cache),
            "location": self._location,
            "language": self._language,
            "localServerRunning": local_server.is_running(),
            "localServerUrl": local_server.get_server_url(),
            "loggedIn": self._is_authenticated,
            "accountName": self._account_info.get("accountName", ""),
        }


# ---------------------------------------------------------------------------
# Singleton & JSON Bridge Entrypoints (invoked directly by Kotlin/Chaquopy)
# ---------------------------------------------------------------------------

_API = ZoundApiService()


def get_api() -> ZoundApiService:
    return _API


def _safe_json(fn) -> str:
    try:
        data = fn()
        return json.dumps(data, ensure_ascii=False)
    except Exception as exc:
        return json.dumps(
            {
                "ok": False,
                "error": str(exc),
                "trace": traceback.format_exc(limit=4),
            },
            ensure_ascii=False,
        )


def init_engine(
    js_bridge: Any = None,
    language: str = "en",
    location: str = "ID",
    auth_dir: str = "",
) -> str:
    def _run():
        jsc_status = "skipped"
        if js_bridge is not None:
            jsc_status = android_jsc.register_android_js_bridge(js_bridge)
        if auth_dir:
            _API.set_auth_dir(auth_dir)
        _API.configure(language=language, location=location)
        # Restore saved authenticated session if present
        if _API._has_saved_auth():
            _API._get_yt()
        status = _API.get_engine_status()
        status["jscInit"] = jsc_status
        return status
    return _safe_json(_run)


def login_with_cookie(
    cookie: str,
    user_agent: str = "",
    auth_user: str = "0",
    visitor_id: str = "",
    brand_user: str = "",
) -> str:
    return _safe_json(
        lambda: _API.login_with_cookie(
            cookie=cookie,
            user_agent=user_agent,
            auth_user=auth_user,
            visitor_id=visitor_id,
            brand_user=brand_user,
        )
    )


def login_with_raw_headers(headers_raw: str, brand_user: str = "") -> str:
    return _safe_json(
        lambda: _API.login_with_raw_headers(headers_raw=headers_raw, brand_user=brand_user)
    )


def logout() -> str:
    return _safe_json(lambda: _API.logout())


def get_account_status(refresh: bool = False) -> str:
    return _safe_json(lambda: _API.get_account_status(refresh=bool(refresh)))


def get_synced_library() -> str:
    return _safe_json(lambda: _API.get_synced_library())


def rate_song(video_id: str, rating: str = "LIKE") -> str:
    return _safe_json(lambda: _API.rate_song(video_id=video_id, rating=rating))


def sync_play_history(video_id: str) -> str:
    return _safe_json(lambda: _API.sync_play_history(video_id=video_id))


def create_ytm_playlist(
    title: str, description: str = "", privacy: str = "PRIVATE", video_id: str = ""
) -> str:
    return _safe_json(
        lambda: _API.create_ytm_playlist(
            title=title,
            description=description,
            privacy=privacy,
            video_id=video_id,
        )
    )


def add_to_ytm_playlist(playlist_id: str, video_id: str) -> str:
    return _safe_json(
        lambda: _API.add_to_ytm_playlist(playlist_id=playlist_id, video_id=video_id)
    )


def delete_ytm_playlist(playlist_id: str) -> str:
    return _safe_json(lambda: _API.delete_ytm_playlist(playlist_id=playlist_id))


def rate_playlist(playlist_id: str, like: bool = True) -> str:
    return _safe_json(lambda: _API.rate_playlist(playlist_id=playlist_id, like=bool(like)))


def subscribe_artist(channel_id: str, subscribe: bool = True) -> str:
    return _safe_json(
        lambda: _API.subscribe_artist(channel_id=channel_id, subscribe=bool(subscribe))
    )


def configure(language: str = "en", location: str = "ID") -> str:
    return _safe_json(lambda: _API.configure(language=language, location=location))


def get_home(limit: int = 7) -> str:
    return _safe_json(lambda: _API.get_home(limit=int(limit)))


def get_mood_feed(params: str, title: str = "") -> str:
    return _safe_json(lambda: _API.get_mood_feed(params=params, title=title))


def get_explore(country: str = "") -> str:
    return _safe_json(lambda: _API.get_explore(country=country))


def get_search_suggestions(query: str) -> str:
    return _safe_json(lambda: _API.get_search_suggestions(query=query))


def search(query: str, filter_type: str = "", limit: int = 25) -> str:
    return _safe_json(
        lambda: _API.search(
            query=query,
            filter_type=filter_type or None,
            limit=int(limit),
        )
    )


def get_watch_playlist(
    video_id: str = "",
    playlist_id: str = "",
    radio: bool = True,
    limit: int = 25,
) -> str:
    return _safe_json(
        lambda: _API.get_watch_playlist(
            video_id=video_id,
            playlist_id=playlist_id,
            radio=bool(radio),
            limit=int(limit),
        )
    )


def get_lyrics(browse_id: str) -> str:
    return _safe_json(lambda: _API.get_lyrics(browse_id=browse_id))


def get_song_related(browse_id: str) -> str:
    return _safe_json(lambda: _API.get_song_related(browse_id=browse_id))


def get_album(browse_id: str) -> str:
    return _safe_json(lambda: _API.get_album(browse_id=browse_id))


def get_playlist(playlist_id: str, limit: int = 100) -> str:
    return _safe_json(lambda: _API.get_playlist(playlist_id=playlist_id, limit=int(limit)))


def get_artist(channel_id: str) -> str:
    return _safe_json(lambda: _API.get_artist(channel_id=channel_id))


def get_stream_url(video_id: str, quality: str = "high") -> str:
    return _safe_json(lambda: _API.get_stream_url(video_id=video_id, quality=quality))


def clear_stream_cache() -> str:
    return _safe_json(lambda: _API.clear_stream_cache())


def get_engine_status() -> str:
    return _safe_json(lambda: _API.get_engine_status())
