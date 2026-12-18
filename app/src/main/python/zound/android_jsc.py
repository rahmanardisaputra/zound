"""Custom yt-dlp JS Challenge Provider backed by Android's native V8 JavaScriptEngine.

Subclasses yt-dlp's EJSBaseJCP so yt-dlp + yt-dlp-ejs solve YouTube signature and
n-parameter challenges using Android's isolated Chromium V8 JavaScriptSandbox (with
WebView fallback) directly inside a single APK — no Deno/Node binary required.
"""

from __future__ import annotations

import logging
from typing import Any

logger = logging.getLogger("zound.android_jsc")

_REGISTERED = False
_JS_BRIDGE_REF = None
_STATUS = "not_initialized"


def register_android_js_bridge(js_bridge: Any) -> str:
    """Register the Kotlin AndroidJsBridge instance and hook yt-dlp's JSC framework."""
    global _JS_BRIDGE_REF, _REGISTERED, _STATUS
    _JS_BRIDGE_REF = js_bridge
    if _REGISTERED:
        return _STATUS

    try:
        from yt_dlp.extractor.youtube.jsc._builtin.ejs import EJSBaseJCP
        from yt_dlp.extractor.youtube.jsc.provider import (
            JsChallengeProvider,
            JsChallengeProviderError,
            JsChallengeRequest,
            register_preference,
            register_provider,
        )
    except Exception as exc:
        _STATUS = f"jsc_unavailable:{exc}"
        logger.warning("yt-dlp JSC EJSBaseJCP unavailable: %s", exc)
        return _STATUS

    @register_provider
    class AndroidV8JCP(EJSBaseJCP):
        PROVIDER_NAME = "android-v8"
        PROVIDER_VERSION = "1.0.0"
        JS_RUNTIME_NAME = "android-v8"

        def is_available(self, /) -> bool:
            if not self._available or _JS_BRIDGE_REF is None:
                return False
            try:
                return bool(_JS_BRIDGE_REF.isAvailable())
            except Exception:
                return False

        def _run_js_runtime(self, stdin: str, /) -> str:
            if _JS_BRIDGE_REF is None:
                raise JsChallengeProviderError("Android JS bridge not initialized")

            # Capture console.log output as stdout JSON string expected by EJSBaseJCP
            wrapped_script = (
                "(function(){\n"
                "  var __zound_out = [];\n"
                "  var __stringify = function(v) {\n"
                "    if (typeof v === 'string') return v;\n"
                "    try { return JSON.stringify(v); } catch(e) { return String(v); }\n"
                "  };\n"
                "  var __log = function() {\n"
                "    var parts = [];\n"
                "    for (var i = 0; i < arguments.length; i++) parts.push(__stringify(arguments[i]));\n"
                "    __zound_out.push(parts.join(' '));\n"
                "  };\n"
                "  var console = { log: __log, info: __log, warn: function(){}, error: function(){}, debug: function(){} };\n"
                "  globalThis.console = console;\n"
                "  globalThis.print = __log;\n"
                + stdin
                + "\n  return __zound_out.join('\\n');\n"
                "})();"
            )
            try:
                result = _JS_BRIDGE_REF.evaluateJavaScript(wrapped_script)
                if result is None:
                    raise JsChallengeProviderError("Android V8 returned null result")
                result_str = str(result).strip()
                if result_str.startswith("__ZOUND_JS_ERROR__:"):
                    raise JsChallengeProviderError(result_str)
                if not result_str:
                    raise JsChallengeProviderError("Android V8 returned empty output")
                return result_str
            except JsChallengeProviderError:
                raise
            except Exception as exc:
                raise JsChallengeProviderError(f"Android V8 execution error: {exc}") from exc

    @register_preference(AndroidV8JCP)
    def _prefer_android_v8(
        provider: JsChallengeProvider,
        requests: list[JsChallengeRequest],
    ) -> int:
        return 1000

    _REGISTERED = True
    _STATUS = "active_android_v8"
    logger.info("Registered AndroidV8JCP (EJSBaseJCP) with yt-dlp JSC framework")
    return _STATUS


def get_jsc_status() -> str:
    return _STATUS
