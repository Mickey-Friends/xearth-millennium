"""CI check of the built viewer: pixels against xearth 1.1, then the window."""
import base64
import ctypes
import io
import os
from pathlib import Path
import subprocess
import sys
import time

from PIL import Image, ImageChops, ImageGrab

exe = str(Path(sys.argv[1]).resolve())
out = Path(sys.argv[2])
out.mkdir(exist_ok=True)
golden = Path(__file__).resolve().parent.parent / "tests" / "golden"

frame = out / "frame.ppm"
subprocess.run([exe, "--snapshot", str(frame), "--time", "1734782400",
                "--view", "36,-103", "--grid", "--label", "--nostars"],
               check=True, timeout=30, env=dict(os.environ, TZ="UTC0"))
ours = Image.open(frame).convert("RGB")
ours.save(out / "snapshot.png")
delta = ImageChops.difference(ours, Image.open(golden / "x11.png").convert("RGB"))
differing = sum(p != (0, 0, 0) for p in delta.getdata())
print(f"::notice title=golden::{differing} pixels differ from xearth 1.1, "
      f"box {delta.getbbox()}")

user = ctypes.windll.user32
user.SetProcessDPIAware()
app = subprocess.Popen([exe])
try:
    window = 0
    for _ in range(50):
        time.sleep(0.2)
        window = user.FindWindowW("xearth", None)
        if window:
            break
    assert window, "no window"
    user.SetWindowPos(window, -1, 20, 20, 900, 700, 0x40)
    user.SetForegroundWindow(window)

    def shot(name):
        time.sleep(1.5)
        image = ImageGrab.grab(bbox=(20, 20, 920, 720)).convert("RGB")
        image.save(out / (name + ".png"))
        return image

    def changed(a, b):
        return ImageChops.difference(a, b).getbbox() is not None

    first = shot("window")
    user.SetCursorPos(470, 370)
    user.mouse_event(0x0002, 0, 0, 0, 0)            # button down
    for step in range(1, 21):
        user.SetCursorPos(470 + 10 * step, 370 + 3 * step)
        time.sleep(0.05)
    user.mouse_event(0x0004, 0, 0, 0, 0)            # button up
    dragged = shot("dragged")
    assert changed(first, dragged), "drag did nothing"
    for _ in range(5):
        user.mouse_event(0x0800, 0, 0, 120, 0)      # wheel away: zoom in
        time.sleep(0.1)
    zoomed = shot("zoomed")
    assert changed(dragged, zoomed), "wheel did nothing"
    user.keybd_event(0x7A, 0, 0, 0)                 # F11
    user.keybd_event(0x7A, 0, 2, 0)
    time.sleep(1.5)
    ImageGrab.grab().save(out / "fullscreen.png")
    assert app.poll() is None, "viewer exited"
finally:
    app.kill()
    # A small contact sheet in the run's notes, readable without a download.
    # A note holds 4 KB and a step ten notes, so it goes out in nine pieces.
    sheet = Image.new("RGB", (900, 700))
    for i, name in enumerate(("window", "dragged", "zoomed", "fullscreen")):
        path = out / (name + ".png")
        if path.exists():
            small = Image.open(path).convert("RGB")
            small.thumbnail((450, 350))
            sheet.paste(small, (450 * (i % 2), 350 * (i // 2)))
    for quality in range(70, 4, -5):
        data = io.BytesIO()
        sheet.save(data, "JPEG", quality=quality, optimize=True)
        text = base64.b64encode(data.getvalue()).decode()
        if len(text) <= 9 * 4000:
            break
    for i in range(0, min(len(text), 9 * 4000), 4000):
        print(f"::notice title=sheet {i // 4000}::{text[i:i + 4000]}")
assert differing == 0, "picture differs from xearth 1.1"
