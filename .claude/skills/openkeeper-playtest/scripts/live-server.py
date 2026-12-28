#!/usr/bin/env python3
"""live-server.py - page + MJPEG stream for the OpenKeeper playtest live view (stdlib only).

Routes: /            page (index.html in the live dir), /steps.txt etc. static
        /stream      multipart/x-mixed-replace MJPEG, newest frame only (slow clients skip frames)
        /frame.jpg   one JPEG: newest stream frame if the stream is alive, else an on-demand
                     ImageMagick `import` (the ~3 fps fallback)
        POST /interrupt  sets the level_wait interrupt flag (OPENKEEPER_MCP_INTERRUPT, default ~/.OpenKeeper/mcp-interrupt)
        /status      {"stream": true|false, "seq": n}
One ffmpeg x11grab process runs the whole time and is restarted if it dies.
Env: OK_STREAM_FPS (15), OK_STREAM_WIDTH (1280), OK_STREAM_Q (7, ffmpeg -q:v), OK_STREAM=0 turns the
stream off (fallback only), OK_STREAM_RETRY (5 s restart delay), OK_DISPLAY (:97), OK_PORT (8765),
OK_LIVE (live dir, default <OK_WORKDIR>/live, OK_WORKDIR default ~/.OpenKeeper/playtest).
OK_RECORD=1 (default off): the same ffmpeg also writes H.264 (fragmented MP4, playable even if ffmpeg is
killed) to <live>/rec/<YYYYmmdd-HHMMSS>[-<OK_RECORD_NAME>].mp4, one file per ffmpeg (re)start.
OK_RECORD_CRF (26). Recordings show original-game graphics: keep them local, never commit or upload.
"""
import http.server, json, os, shutil, signal, socketserver, subprocess, sys, threading, time

WORKDIR = os.environ.get("OK_WORKDIR") or os.path.expanduser("~/.OpenKeeper/playtest")
LIVE = os.environ.get("OK_LIVE") or os.path.join(WORKDIR, "live")
DISPLAY = os.environ.get("OK_DISPLAY", ":97")
PORT = int(os.environ.get("OK_PORT", "8765"))
FPS = os.environ.get("OK_STREAM_FPS", "15")
WIDTH = os.environ.get("OK_STREAM_WIDTH", "1280")
QUAL = os.environ.get("OK_STREAM_Q", "7")
ENABLED = (os.environ.get("OK_STREAM", "1") != "0" or os.environ.get("OK_RECORD", "0") == "1") and shutil.which("ffmpeg") is not None
RETRY = float(os.environ.get("OK_STREAM_RETRY", "5"))
RECORD = os.environ.get("OK_RECORD", "0") == "1"
CRF = os.environ.get("OK_RECORD_CRF", "26")
RECNAME = "".join(c for c in os.environ.get("OK_RECORD_NAME", "") if c.isalnum() or c in "_-")
BOUNDARY = "okframe"

cond = threading.Condition()
latest = None   # newest JPEG bytes
seq = 0
last_t = 0.0    # monotonic time of newest frame
ff = None       # ffmpeg Popen
stopping = False

def alive():
    return latest is not None and time.monotonic() - last_t < 2.0

def ffmpeg_loop():
    global ff, latest, seq, last_t
    while not stopping:
        cmd = ["ffmpeg", "-loglevel", "error", "-f", "x11grab", "-framerate", FPS, "-draw_mouse", "0",
               "-i", DISPLAY]
        if RECORD:
            os.makedirs(os.path.join(LIVE, "rec"), exist_ok=True)
            rec = os.path.join(LIVE, "rec", time.strftime("%Y%m%d-%H%M%S") + ("-" + RECNAME if RECNAME else "") + ".mp4")
            print("recording to", rec, flush=True)
            # one grab, one scale, two outputs: MJPEG to the pipe, H.264 to the file
            cmd += ["-filter_complex", "[0:v]scale=%s:-2,split=2[a][b]" % WIDTH,
                    "-map", "[a]", "-q:v", QUAL, "-f", "mjpeg", "-",
                    "-map", "[b]", "-c:v", "libx264", "-preset", "veryfast", "-crf", CRF, "-pix_fmt", "yuv420p",
                    "-g", str(int(float(FPS)) * 2), "-movflags", "+frag_keyframe+empty_moov", rec]
        else:
            cmd += ["-vf", "scale=%s:-2" % WIDTH, "-q:v", QUAL, "-f", "mjpeg", "-"]
        try:
            ff = subprocess.Popen(cmd, stdout=subprocess.PIPE, stdin=subprocess.DEVNULL)
            with open(os.path.join(LIVE, "ffmpeg.pid"), "w") as f:
                f.write(str(ff.pid))
            buf = b""
            while True:
                chunk = os.read(ff.stdout.fileno(), 65536)
                if not chunk:
                    break
                buf += chunk
                # EOI (FFD9) never occurs inside entropy data (FF is stuffed as FF00)
                while True:
                    i = buf.find(b"\xff\xd9")
                    if i < 0:
                        break
                    frame, buf = buf[:i + 2], buf[i + 2:]
                    with cond:
                        latest, seq, last_t = frame, seq + 1, time.monotonic()
                        cond.notify_all()
        except Exception as e:
            print("ffmpeg loop:", e, file=sys.stderr)
        finally:
            if ff:
                try: ff.kill()
                except Exception: pass
                ff.wait()
        with cond:
            cond.notify_all()
        time.sleep(RETRY)

fb_lock = threading.Lock()
fb = (0.0, b"")
def import_frame():
    global fb
    with fb_lock:
        if time.monotonic() - fb[0] > 0.25:
            env = dict(os.environ, DISPLAY=DISPLAY, MAGICK_THREAD_LIMIT="1")
            r = subprocess.run(["import", "-window", "root", "-resize", "1280x", "-quality", "70", "jpg:-"],
                               env=env, stdout=subprocess.PIPE, stderr=subprocess.DEVNULL, timeout=10)
            fb = (time.monotonic(), r.stdout)
        return fb[1]

class H(http.server.SimpleHTTPRequestHandler):
    def __init__(self, *a, **k):
        super().__init__(*a, directory=LIVE, **k)
    def log_message(self, *a): pass
    def end_headers(self):
        self.send_header("Cache-Control", "no-store")
        super().end_headers()
    def do_POST(self):
        if self.path.split("?")[0] != "/interrupt":
            self.send_error(404); return
        flag = os.environ.get("OPENKEEPER_MCP_INTERRUPT", os.path.expanduser("~/.OpenKeeper/mcp-interrupt"))
        os.makedirs(os.path.dirname(flag), exist_ok=True)
        open(flag, "w").close()   # the running level_wait sees it within ~0.2 s and consumes it
        self.send_response(204); self.end_headers()
    def do_GET(self):
        p = self.path.split("?")[0]
        try:
            if p == "/stream": return self.stream()
            if p == "/frame.jpg": return self.frame()
            if p == "/status": return self.status()
            return super().do_GET()
        except (BrokenPipeError, ConnectionResetError):
            pass
    def status(self):
        b = json.dumps({"stream": alive(), "seq": seq}).encode()
        self.send_response(200); self.send_header("Content-Type", "application/json")
        self.send_header("Content-Length", str(len(b))); self.end_headers(); self.wfile.write(b)
    def frame(self):
        with cond:
            data = latest if alive() else None
        if data is None:
            try: data = import_frame()
            except Exception: data = b""
        if not data:
            self.send_error(503); return
        self.send_response(200); self.send_header("Content-Type", "image/jpeg")
        self.send_header("Content-Length", str(len(data))); self.end_headers(); self.wfile.write(data)
    def stream(self):
        if not alive():
            self.send_error(503); return
        self.send_response(200)
        self.send_header("Content-Type", "multipart/x-mixed-replace; boundary=" + BOUNDARY)
        self.end_headers()
        mine = 0
        while True:
            with cond:
                cond.wait_for(lambda: seq != mine or stopping, timeout=3)
                if seq == mine or not alive():
                    if not alive(): return   # stream died: close, page falls back
                    continue
                data, mine = latest, seq
            self.wfile.write(("--%s\r\nContent-Type: image/jpeg\r\nContent-Length: %d\r\n\r\n" % (BOUNDARY, len(data))).encode()
                             + data + b"\r\n")
            self.wfile.flush()

class S(socketserver.ThreadingMixIn, http.server.HTTPServer):
    daemon_threads = True
    allow_reuse_address = True

def stop(*_):
    global stopping
    stopping = True
    if ff:
        try:
            ff.send_signal(signal.SIGINT)   # lets ffmpeg finish the recording file
            ff.wait(5)
        except Exception:
            try: ff.kill()
            except Exception: pass
    os._exit(0)

if __name__ == "__main__":
    signal.signal(signal.SIGTERM, stop); signal.signal(signal.SIGINT, stop)
    if ENABLED:
        threading.Thread(target=ffmpeg_loop, daemon=True).start()
    print("live-server on", PORT, "stream", "on" if ENABLED else "off", flush=True)
    S(("127.0.0.1", PORT), H).serve_forever()
