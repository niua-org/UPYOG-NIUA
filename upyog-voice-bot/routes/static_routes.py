import os
import base64
import json
import logging
import mimetypes
import yaml
from flask import Blueprint, send_from_directory, Response
from services.constants import NO_CACHE_ASSET_FILES as _NO_CACHE_ASSET_FILES

logger = logging.getLogger(__name__)

static_bp = Blueprint("static_routes", __name__)

BASE_DIR = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))

_cached_avatar_b64 = None
_cached_bundled_html = None
_cached_bundled_sig = None


def _get_barge_in_v2_enabled() -> bool:
    """Reads barge_in_v2.enabled flag from config.yml (default False)."""
    cfg_path = os.path.join(BASE_DIR, "config.yml")
    if not os.path.exists(cfg_path):
        return False
    try:
        with open(cfg_path, "r", encoding="utf-8") as f:
            cfg = yaml.safe_load(f) or {}
        return bool((cfg.get("barge_in_v2") or {}).get("enabled", False))
    except Exception as err:
        logger.warning("Failed to read barge_in_v2 flag from config.yml: %s", err)
        return False


def _get_bhashini_asr_enabled() -> bool:
    """Reads bhashini_asr.enabled flag from config.yml (default False)."""
    cfg_path = os.path.join(BASE_DIR, "config.yml")
    if not os.path.exists(cfg_path):
        return False
    try:
        with open(cfg_path, "r", encoding="utf-8") as f:
            cfg = yaml.safe_load(f) or {}
        return bool((cfg.get("bhashini_asr") or {}).get("enabled", False))
    except Exception as err:
        logger.warning("Failed to read bhashini_asr flag from config.yml: %s", err)
        return False


def _get_avatar_b64_data() -> dict:
    """Encodes avatar MP4s to Base64 once and caches them across requests."""
    global _cached_avatar_b64
    if _cached_avatar_b64 is not None:
        return _cached_avatar_b64

    avatar_dir = os.path.join(BASE_DIR, "assets", "avatar")
    avatar_video_data = {}
    if os.path.exists(avatar_dir):
        for emotion in ["idle", "listening", "thinking", "talking"]:
            v_path = os.path.join(avatar_dir, f"{emotion}.mp4")
            if os.path.exists(v_path):
                try:
                    with open(v_path, "rb") as f:
                        avatar_video_data[emotion] = base64.b64encode(f.read()).decode("utf-8")
                except Exception as err:
                    logger.error("Error reading avatar video %s: %s", v_path, err)

    _cached_avatar_b64 = avatar_video_data
    return _cached_avatar_b64


def _compute_bundle_signature() -> tuple:
    """Computes an mtime signature for index.html, CSS, JS, and config.yml."""
    assets_dir = os.path.join(BASE_DIR, "assets")
    watched = [
        os.path.join(BASE_DIR, "index.html"),
        os.path.join(BASE_DIR, "config.yml"),
        os.path.join(assets_dir, "styles.css"),
        os.path.join(assets_dir, "constants.js"),
        os.path.join(assets_dir, "icons.js"),
        os.path.join(assets_dir, "chat.js"),
        os.path.join(assets_dir, "avatar.js"),
        os.path.join(assets_dir, "audio-vad-fallback.js"),
        os.path.join(assets_dir, "audio-barge-in.js"),
        os.path.join(assets_dir, "audio-asr.js"),
        os.path.join(assets_dir, "audio.js"),
    ]
    mtimes = []
    for p in watched:
        try:
            mtimes.append((p, os.path.getmtime(p)))
        except OSError:
            mtimes.append((p, None))
    return tuple(mtimes)


def get_bundled_index():
    """
    Inlines assets (CSS, JS, Avatar video data) directly into index.html to prevent
    API Gateway / Zuul / Ingress from returning 401 Unauthorized on unwhitelisted
    /assets/* sub-requests on testing/production.
    MP4 base64 encoding stays cached; JS/CSS/config.yml changes invalidate the HTML cache.
    """
    global _cached_bundled_html, _cached_bundled_sig
    sig = _compute_bundle_signature()
    if _cached_bundled_html is not None and _cached_bundled_sig == sig:
        return _cached_bundled_html

    index_path = os.path.join(BASE_DIR, "index.html")
    if not os.path.exists(index_path):
        return ""
    with open(index_path, "r", encoding="utf-8") as f:
        html = f.read()

    assets_dir = os.path.join(BASE_DIR, "assets")

    # Inline CSS
    css_path = os.path.join(assets_dir, "styles.css")
    if os.path.exists(css_path):
        with open(css_path, "r", encoding="utf-8") as f:
            css_content = f.read()
        html = html.replace('<link rel="stylesheet" href="assets/styles.css">', f"<style>\n{css_content}\n</style>")

    # Pre-encode avatar videos to Base64 (cached)
    avatar_video_data = _get_avatar_b64_data()
    avatar_b64_script = ""
    if avatar_video_data:
        avatar_b64_script = f"<script>\nwindow.AVATAR_VIDEO_BASE64 = {json.dumps(avatar_video_data)};\n</script>\n"

    # Inject feature flags before constants.js runs
    barge_in_v2_enabled = _get_barge_in_v2_enabled()
    bhashini_asr_enabled = _get_bhashini_asr_enabled()
    flag_script = (
        f"<script>\n"
        f"window.BARGE_IN_V2_ENABLED = {json.dumps(barge_in_v2_enabled)};\n"
        f"window.BHASHINI_ASR_ENABLED = {json.dumps(bhashini_asr_enabled)};\n"
        f"</script>\n"
    )

    # Inline JS files in exact required dependency order
    for js_file in ["constants.js", "icons.js", "chat.js", "avatar.js", "audio-vad-fallback.js", "audio-barge-in.js", "audio-asr.js", "audio.js"]:
        js_path = os.path.join(assets_dir, js_file)
        if os.path.exists(js_path):
            with open(js_path, "r", encoding="utf-8") as f:
                js_content = f.read()
            if js_file == "constants.js":
                html = html.replace(
                    f'<script src="assets/{js_file}"></script>',
                    f"{flag_script}<script>\n{js_content}\n</script>",
                )
            elif js_file == "avatar.js" and avatar_b64_script:
                html = html.replace(
                    f'<script src="assets/{js_file}"></script>',
                    f"{avatar_b64_script}<script>\n{js_content}\n</script>",
                )
            else:
                html = html.replace(
                    f'<script src="assets/{js_file}"></script>',
                    f"<script>\n{js_content}\n</script>",
                )

    _cached_bundled_html = html
    _cached_bundled_sig = sig
    return html


@static_bp.route("/")
@static_bp.route("/upyog-voice-bot", strict_slashes=False)
@static_bp.route("/upyog-voice-bot/")
def index_page():
    """
    Serves the chatbot UI (index.html).
    Route '/' handles direct local access at localhost:8090.
    Route '/upyog-voice-bot' handles requests routed through niautt's EKS ingress
    at niautt.niua.in/upyog-voice-bot.
    strict_slashes=False accepts both trailing-slash and non-trailing-slash URLs.
    """
    try:
        bundled_html = get_bundled_index()
        resp = Response(bundled_html, mimetype="text/html")
        resp.headers["Cache-Control"] = "no-cache, no-store, must-revalidate"
        return resp
    except Exception as e:
        logger.error("Error generating bundled index.html: %s", e)
        return send_from_directory(BASE_DIR, "index.html")


@static_bp.route("/assets/vad/<path:filename>")
@static_bp.route("/upyog-voice-bot/assets/vad/<path:filename>")
@static_bp.route("/upyog-voice/assets/vad/<path:filename>")
def serve_vad_assets(filename):
    """Serves vendored Silero VAD ONNX, onnxruntime-web WASM/MJS, and AudioWorklet files without indefinite caching."""
    vad_dir = os.path.join(BASE_DIR, "assets", "vad")
    mimetype = None
    if filename.endswith(".wasm"):
        mimetype = "application/wasm"
    elif filename.endswith(".mjs") or filename.endswith(".js"):
        mimetype = "application/javascript"
    elif filename.endswith(".onnx"):
        mimetype = "application/octet-stream"
    else:
        mimetype, _ = mimetypes.guess_type(filename)

    resp = send_from_directory(vad_dir, filename, mimetype=mimetype, max_age=0)
    resp.headers["Cache-Control"] = "no-cache, no-store, must-revalidate"
    resp.headers["Pragma"] = "no-cache"
    resp.headers["Expires"] = "0"
    return resp


@static_bp.route("/assets/<path:filename>")
@static_bp.route("/upyog-voice-bot/assets/<path:filename>")
@static_bp.route("/upyog-voice/assets/<path:filename>")
def serve_assets(filename):
    """
    Serves static files from the assets/ folder (styles.css, constants.js, icons.js, chat.js, audio.js).
    Three route aliases match all deployment paths — local dev, EKS ingress, and
    the production VM nginx proxy.
    """
    is_no_cache = filename in _NO_CACHE_ASSET_FILES or filename.startswith("vad/")
    resp = send_from_directory(
        os.path.join(BASE_DIR, "assets"),
        filename,
        max_age=0 if is_no_cache else None,
    )
    if is_no_cache:
        resp.headers["Cache-Control"] = "no-cache, no-store, must-revalidate"
        resp.headers["Pragma"] = "no-cache"
        resp.headers["Expires"] = "0"
    return resp


def register_static_routes(app):
    """Registers static routes Blueprint with the Flask app."""
    app.register_blueprint(static_bp)
