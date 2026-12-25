#!/usr/bin/env python3
"""Plays Lode & Ember from the command line, for people and agents that test it. See docs/testing.md.

The game runs in a window on a hidden desktop, so nothing appears on yours. It stands still between orders.

  scripts/play.py start --scenario surface --seed 1     open a session (no --scenario: the title screen)
  scripts/play.py step 60 --hold D --aim 40,10          play one second, then report and take a picture
  scripts/play.py step 120 --hold RMB --aim 0,30 --sheet 6    the same with 6 pictures on one sheet
  scripts/play.py state | map | shot                    look without letting time pass
  scripts/play.py live 5 --real "D+ wait:1 D- LMB+ wait:1 LMB-"   real time, real key presses, frame times
  scripts/play.py replay                                repeat the session and compare every world hash
  scripts/play.py stop
"""
import argparse, ctypes, json, os, re, shutil, signal, socket, subprocess, sys, tempfile, threading, time
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
APP = ROOT / "desktop/build/install/lode-and-ember/bin/lode-and-ember"
HOME = ROOT / "captures/play"
LIMIT = os.environ.get("LODE_LIMIT", "taskset -c 0-3 nice -n 19 ionice -c3").split()
GPU = "/dev/dri/renderD128"
SWAY = """xwayland force
output HEADLESS-1 resolution {w}x{h} position 0 0
output HEADLESS-1 bg #000000 solid_color
default_border none
exec printf '%s' "$DISPLAY" > "$XDG_RUNTIME_DIR/x"
"""


class Trouble(Exception):
    pass


# ---- processes -------------------------------------------------------------------------------------------------------

def born(pid):
    """Start time of a process, so that a reused pid is never mistaken for ours."""
    try:
        return Path(f"/proc/{pid}/stat").read_text().rsplit(")", 1)[1].split()[19]
    except (OSError, IndexError):
        return None


def spawn(command, env, log):
    with open(log, "w") as out:
        p = subprocess.Popen(command, env=env, stdin=subprocess.DEVNULL, stdout=out, stderr=out, start_new_session=True, cwd=ROOT)
    return {"pid": p.pid, "born": born(p.pid)}


def alive(proc):
    return proc is not None and born(proc["pid"]) == proc["born"] and not zombie(proc["pid"])


def zombie(pid):
    try:
        return Path(f"/proc/{pid}/stat").read_text().rsplit(")", 1)[1].split()[0] == "Z"
    except OSError:
        return True


def end(proc):
    if not alive(proc):
        return
    for sig, patience in ((signal.SIGTERM, 5), (signal.SIGKILL, 2)):
        try:
            os.killpg(proc["pid"], sig)
        except ProcessLookupError:
            return
        limit = time.time() + patience
        while time.time() < limit:
            if not alive(proc):
                return
            time.sleep(0.05)


def tail(path, lines=25):
    try:
        return "\n".join(Path(path).read_text(errors="replace").splitlines()[-lines:])
    except OSError:
        return "(no log)"


# ---- sessions --------------------------------------------------------------------------------------------------------

class Session:
    def __init__(self, name):
        if not re.fullmatch(r"[A-Za-z0-9_-]{1,40}", name):
            raise Trouble("A session name has letters, digits, - and _ only")
        self.name, self.dir = name, HOME / name
        self.file, self.log = self.dir / "session.json", self.dir / "orders.jsonl"
        self.data = json.loads(self.file.read_text()) if self.file.exists() else None

    def save(self):
        self.file.write_text(json.dumps(self.data, indent=1))

    def start(self, scenario, seed, screen, size, keep):
        if self.data and alive(self.data.get("game")):
            raise Trouble(f"Session {self.name} is already running; use step, or stop it first")
        if self.data:
            self.stop()
        saves = self.dir / "data"
        if self.dir.exists():
            for old in self.dir.iterdir():
                if old == saves and keep:
                    continue
                shutil.rmtree(old) if old.is_dir() else old.unlink()
        (self.dir / "shots").mkdir(parents=True, exist_ok=True)
        saves.mkdir(exist_ok=True)
        # Short and private: a socket path may only have about 100 characters.
        run = tempfile.mkdtemp(prefix="lode-", dir=os.environ.get("XDG_RUNTIME_DIR") or None)
        self.data = {"scenario": scenario, "seed": seed, "size": size, "run": run, "shot": 0, "screen": screen}
        self.save()
        try:
            self._display(screen, size, run)
            self._game(scenario, seed, size, run, saves)
        except BaseException:
            self.stop()
            raise

    def _display(self, screen, size, run):
        d, (w, h) = self.data, map(int, size.split("x"))
        env = {k: v for k, v in os.environ.items() if k not in ("WAYLAND_DISPLAY", "DISPLAY", "SWAYSOCK", "XDG_SESSION_TYPE")}
        if screen == "auto":
            screen = "gpu" if shutil.which("sway") and shutil.which("Xwayland") and os.access(GPU, os.W_OK) else "soft"
        d["screen"] = screen
        if screen == "desktop":
            d["display"] = os.environ.get("DISPLAY")
        elif screen == "gpu":
            conf = Path(run) / "sway.conf"
            conf.write_text(SWAY.format(w=w, h=h))
            env |= {"XDG_RUNTIME_DIR": run, "WLR_BACKENDS": "headless", "WLR_LIBINPUT_NO_DEVICES": "1", "WLR_RENDER_DRM_DEVICE": GPU}
            d["desktop"] = spawn([*LIMIT, "sway", "-c", str(conf)], env, self.dir / "desktop.log")
            d["display"] = self._until(lambda: (Path(run) / "x").exists() and (Path(run) / "x").read_text(), d["desktop"], "desktop.log")
        else:
            number = Path(run) / "x"
            d["desktop"] = spawn(["sh", "-c", f'exec {" ".join(LIMIT)} Xvfb -displayfd 3 -screen 0 {w}x{h}x24 -nolisten tcp 3>"$1"',
                                  "sh", str(number)], env, self.dir / "desktop.log")
            d["display"] = ":" + self._until(lambda: number.exists() and number.read_text().strip(), d["desktop"], "desktop.log")
        self.save()

    def _game(self, scenario, seed, size, run, saves):
        d = self.data
        env = {k: v for k, v in os.environ.items() if k not in ("WAYLAND_DISPLAY", "SWAYSOCK")}
        env |= {"DISPLAY": d["display"], "XDG_SESSION_TYPE": "x11", "XDG_RUNTIME_DIR": run, "XDG_DATA_HOME": str(saves / "share"),
                "XDG_CONFIG_HOME": str(saves / "config"), "ALSOFT_DRIVERS": "null"}
        if d["screen"] == "soft":
            env["LIBGL_ALWAYS_SOFTWARE"] = "1"
        sock = f"{run}/c"
        scale = max(1, min(int(size.split("x")[0]) // 480, int(size.split("x")[1]) // 270))
        args = [str(APP), "--control", sock, "--seed", str(seed), "--scale", str(scale)]
        if scenario:
            args += ["--scenario", scenario]
        d["game"] = spawn([*LIMIT, *args], env, self.dir / "game.log")
        self.save()
        self._until(lambda: "Control: ready" in tail(self.dir / "game.log", 200), d["game"], "game.log", 90)

    def _until(self, ready, proc, log, seconds=20):
        limit = time.time() + seconds
        while time.time() < limit:
            value = ready()
            if value:
                return value
            if not alive(proc):
                raise Trouble(f"{log[:-4]} ended early:\n{tail(self.dir / log)}")
            time.sleep(0.05)
        raise Trouble(f"{log[:-4]} was not ready after {seconds} s:\n{tail(self.dir / log)}")

    def stop(self):
        if self.data:
            end(self.data.get("game"))
            end(self.data.get("desktop"))
            run = self.data.get("run")
            if run and Path(run).name.startswith("lode-"):
                shutil.rmtree(run, ignore_errors=True)
            self.data.update(game=None, desktop=None)
            self.save()

    def order(self, op, log=True, timeout=900, **fields):
        if not self.data or not alive(self.data.get("game")):
            raise Trouble(f"Session {self.name} is not running.\n{tail(self.dir / 'game.log', 12) if self.data else 'Use start first.'}")
        message = {"op": op, **{k: v for k, v in fields.items() if v is not None}}
        with socket.socket(socket.AF_UNIX) as s:
            s.settimeout(timeout)
            s.connect(self.data["run"] + "/c")
            s.sendall((json.dumps(message) + "\n").encode())
            with s.makefile(encoding="utf-8") as f:
                line = f.readline()
        if not line:
            raise Trouble(f"The game closed:\n{tail(self.dir / 'game.log')}")
        answer = json.loads(line)
        if log:
            with open(self.log, "a") as f:
                f.write(json.dumps({"order": message, "ok": answer["ok"], "hash": (answer.get("run") or {}).get("hash")}) + "\n")
        if not answer["ok"]:
            raise Trouble(("GAME CRASH\n" if answer.get("crash") else "") + str(answer.get("error")))
        return answer

    def picture(self, stem="shot"):
        self.data["shot"] += 1
        self.save()
        return str(self.dir / "shots" / f"{self.data['shot']:04d}-{stem}")


# ---- real keyboard and mouse -----------------------------------------------------------------------------------------

def press(display, script, size):
    """Sends key and mouse events through the X server, as a person's hardware would."""
    x, t = ctypes.CDLL("libX11.so.6"), ctypes.CDLL("libXtst.so.6")
    p, ul = ctypes.c_void_p, ctypes.c_ulong
    x.XOpenDisplay.restype, x.XOpenDisplay.argtypes = p, [ctypes.c_char_p]
    x.XStringToKeysym.restype, x.XStringToKeysym.argtypes = ul, [ctypes.c_char_p]
    x.XKeysymToKeycode.argtypes, x.XFlush.argtypes, x.XCloseDisplay.argtypes = [p, ul], [p], [p]
    t.XTestFakeKeyEvent.argtypes = t.XTestFakeButtonEvent.argtypes = [p, ctypes.c_uint, ctypes.c_int, ul]
    t.XTestFakeMotionEvent.argtypes = [p, ctypes.c_int, ctypes.c_int, ctypes.c_int, ul]
    d = x.XOpenDisplay(display.encode())
    if not d:
        raise Trouble(f"Cannot reach display {display}")
    names = {"Space": "space", "Enter": "Return", "Esc": "Escape", "Shift": "Shift_L"}
    buttons = {"LMB": 1, "MMB": 2, "RMB": 3, "WheelUp": 4, "WheelDown": 5}

    def send(name, down):
        if name in buttons:
            t.XTestFakeButtonEvent(d, buttons[name], down, 0)
        else:
            sym = x.XStringToKeysym((names.get(name, name.lower() if len(name) == 1 else name)).encode())
            if not sym:
                raise Trouble(f"Unknown key {name}")
            t.XTestFakeKeyEvent(d, x.XKeysymToKeycode(d, sym), down, 0)
        x.XFlush(d)

    # Xwayland switches to its test keyboard at the first event and loses that one, so spend a key nobody uses.
    send("Scroll_Lock", True)
    send("Scroll_Lock", False)
    time.sleep(0.2)
    held = set()
    try:
        for word in script.split():
            if word.startswith("wait:"):
                time.sleep(float(word[5:]))
            elif word.startswith("move:"):
                t.XTestFakeMotionEvent(d, -1, *map(int, word[5:].split(",")), 0)
                x.XFlush(d)
            elif word[-1] in "+-" and len(word) > 1:
                send(word[:-1], word[-1] == "+")
                (held.add if word[-1] == "+" else held.discard)(word[:-1])
            else:
                send(word, True)
                time.sleep(0.06)
                send(word, False)
    finally:
        for name in held:
            send(name, False)
        x.XCloseDisplay(d)


# ---- reports ---------------------------------------------------------------------------------------------------------

def num(v):
    return f"{v:.0f}" if isinstance(v, (int, float)) else str(v)


def report(a):
    """The answer in a few lines a reader can take in; state prints everything."""
    out = []
    if a.get("ticks"):
        out.append(f"{a['ticks']} ticks" + (f", stopped by {a['stoppedBy']}" if a.get("stoppedBy") else ""))
    if a.get("workMs"):
        for k, label in (("workMs", "work per frame"), ("frameMs", "frame to frame")):
            out.append(f"{label}: " + ", ".join(f"{n} {v} ms" for n, v in a[k].items()))
        out.append(f"{a['frames']} frames on {a['renderer']}")
    out.append("screen: " + " > ".join(a["screens"]))
    r = a.get("run")
    if r:
        p, m, d = r["player"], r["mission"], r["director"]
        out += [f"tick {r['tick']} {r['phase']}{' PAUSED' if r['paused'] else ''} | {m['title']} {m['done']}/{m['target']}: {m['task']}",
                f"player x {num(p['x'])} y {num(p['y'])} v {num(p['vx'])},{num(p['vy'])} {p['anim']}{'' if p['onGround'] else ' in the air'} | "
                f"health {num(p['health'])}/{num(p['maxHealth'])} fuel {p['fuel']} air {p['air']} status {p['status']}",
                f"level {r['level']} xp {r['xp01']} | bag {r['bag']['used']}/{r['bag']['capacity']} {r['bag']['contents']} | "
                f"{d['beat']}, surge in {num(d['untilSurge'])} s | enemies {r['enemiesByType'] or 0}"]
        if r["offer"]:
            out.append(f"cards: {[c['upgradeId'] for c in r['offer']]}")
        if r["focus"]:
            out.append(f"E: {r['focus']['type']} {r['focus']['prompt'] or ''}")
        out.append(f"hash {r['hash']}")
    if a.get("eventCounts"):
        out.append("events: " + ", ".join(f"{k} {v}" for k, v in a["eventCounts"].items()))
    for e in a.get("events", [])[:15]:
        out.append("  " + " ".join(f"{k}={v}" if k != "event" else v for k, v in e.items()))
    if len(a.get("events", [])) > 15:
        out.append(f"  ... {len(a['events']) - 15} more")
    for bad in {*a.get("problemsSeen", []), *((r or {}).get("problems") or [])}:
        out.append(f"PROBLEM: {bad}")
    if a.get("glError"):
        out.append(f"PROBLEM: OpenGL error {a['glError']}")
    return "\n".join(out)


def sheet(shots, target):
    columns = 2 if len(shots) <= 4 else 3
    subprocess.run([*LIMIT, "magick", "montage", *shots, "-tile", f"{columns}x", "-geometry", "+4+4", "-background", "#202028", target],
                   check=True, stdin=subprocess.DEVNULL)
    for s in shots:
        os.unlink(s)


def xy(text):
    try:
        x, y = map(float, text.split(","))
        return [x, y]
    except ValueError:
        raise argparse.ArgumentTypeError("wants X,Y") from None


def replay(old, screen):
    orders = [json.loads(line) for line in old.log.read_text().splitlines()]
    if any(o["order"]["op"] in ("live", "wait") for o in orders):
        print("Note: the session has live or wait orders; they depend on the clock, so hashes may differ after them.")
    new = Session(old.name + "-replay")
    new.start(old.data["scenario"], old.data["seed"], screen, old.data["size"], False)
    checked = 0
    try:
        for i, o in enumerate(orders):
            order = {k: v for k, v in o["order"].items() if k not in ("op", "every", "prefix")}
            try:
                got = (new.order(o["order"]["op"], log=False, **order).get("run") or {}).get("hash")
            except Trouble:
                if o["ok"]:
                    raise
                continue
            if o["hash"] is not None:
                checked += 1
                if got != o["hash"]:
                    print(f"DIFFERENT at order {i + 1}: {o['order']}\n  was {o['hash']}, now {got}")
                    return 1
    finally:
        new.stop()
    print(f"Same: {len(orders)} orders, {checked} world hashes compared")
    return 0


def selftest():
    """Is the harness itself in order? Simulated keys, real keys, pictures, state and replay, in about half a minute."""
    s = Session("selftest")
    bad = []

    def check(what, fine, detail=""):
        print(("ok    " if fine else "FAIL  ") + what + (f" ({detail})" if detail else ""))
        if not fine:
            bad.append(what)
    try:
        s.start("tier1", 1, "auto", "960x540", False)
        x0 = s.order("state", log=False)["run"]["player"]["x"]
        a = s.order("step", ticks=40, hold={"D": 40}, aim=[60, 0])
        check("simulated key moves the player", a["run"]["player"]["x"] > x0 + 10, f"{x0} to {a['run']['player']['x']}")
        again = s.order("state", log=False)["run"]["hash"]
        check("time stands still between orders", again == a["run"]["hash"])
        shot = Path(s.order("shot", log=False, path=s.picture() + ".png")["path"])
        colours = subprocess.run(["magick", str(shot), "-format", "%k", "info:"], capture_output=True, text=True, stdin=subprocess.DEVNULL)
        check("picture shows something", int(colours.stdout or 0) > 50, colours.stdout + " colours")
        check("replay gives the same hashes", replay(s, "auto") == 0)
        x1 = a["run"]["player"]["x"]
        thread = threading.Thread(target=press, args=(s.data["display"], "wait:.2 A+ wait:.8 A-", None))
        thread.start()
        a = s.order("live", seconds=2)
        thread.join()
        check("first real key moves the player", a["run"]["player"]["x"] < x1 - 5, f"{x1} to {a['run']['player']['x']}")
        check("no broken state", not a["run"]["problems"] and not a["glError"], str(a["run"]["problems"]))
        print(f"drawn by {a['renderer']} on screen type {s.data['screen']}")
    finally:
        s.stop()
    return 1 if bad else 0


def main():
    top = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    top.add_argument("-s", "--session", default="main", help="several sessions can run side by side")
    sub = top.add_subparsers(dest="op", required=True)
    a = sub.add_parser("start")
    a.add_argument("--scenario")
    a.add_argument("--seed", type=int, default=1)
    a.add_argument("--screen", choices=("auto", "gpu", "soft", "desktop"), default="auto",
                   help="gpu: hidden, real graphics card. soft: hidden, software drawing. desktop: a window you can see")
    a.add_argument("--size", default="960x540")
    a.add_argument("--keep", action="store_true", help="keep this session's save files from last time")
    a.add_argument("--no-build", action="store_true")
    a = sub.add_parser("step")
    a.add_argument("ticks", type=int, help="60 are one second")
    a.add_argument("--hold", default="", help="keys for the whole step or KEY:TICKS, for example D,Space:20,LMB")
    a.add_argument("--aim", type=xy, help="world px from the player's middle, right and down are positive")
    a.add_argument("--pointer", type=xy, help="canvas px, 480x270, for menus")
    a.add_argument("--wheel", type=int)
    a.add_argument("--stop", default="", help="end early at these events, for example LevelUp,PlayerHurt")
    a.add_argument("--sheet", type=int, default=0, metavar="N", help="N pictures of the step on one sheet")
    a.add_argument("--no-shot", action="store_true")
    a.add_argument("--bot", action="store_true", help="the miner bot plays, with real keys; it stops at screens it cannot handle")
    a = sub.add_parser("wait")
    a.add_argument("for_screen", help="for example PlayScreen, after loading")
    a.add_argument("--seconds", type=float, default=60)
    a = sub.add_parser("state")
    a.add_argument("--full", action="store_true")
    a = sub.add_parser("map")
    a.add_argument("--columns", type=int, default=80)
    a.add_argument("--rows", type=int, default=36)
    a.add_argument("--cell", type=int, default=8, help="world px per sign")
    sub.add_parser("shot")
    a = sub.add_parser("command", help="a core Command by name, past the interface")
    a.add_argument("name")
    a.add_argument("args", nargs="*")
    a = sub.add_parser("live")
    a.add_argument("seconds", type=float)
    a.add_argument("--real", default="", help='events: "D+ wait:1 D- Space move:700,300 LMB"')
    sub.add_parser("replay").add_argument("--screen", choices=("auto", "gpu", "soft"), default="auto")
    sub.add_parser("selftest", help="checks the harness itself").add_argument("--no-build", action="store_true")
    sub.add_parser("log", help="what the game printed")
    sub.add_parser("stop")
    o = top.parse_args()
    s = Session(o.session)

    if o.op == "start":
        if not o.no_build:
            subprocess.run([*LIMIT, "./gradlew", "-q", ":desktop:installDist"], cwd=ROOT, check=True, stdin=subprocess.DEVNULL)
        s.start(o.scenario, o.seed, o.screen, o.size, o.keep)
        print(f"Session {s.name} runs on {s.data['screen']} ({s.data['display']}), files in {s.dir}")
        print(report(s.order("state", log=False)))
    elif o.op == "step":
        hold = {}
        for part in filter(None, o.hold.split(",")):
            key, _, ticks = part.partition(":")
            hold[key] = int(ticks) if ticks else o.ticks
        stem = s.picture("sheet" if o.sheet else "step") if s.data else ""
        answer = s.order("step", ticks=o.ticks, hold=hold or None, aim=o.aim, pointer=o.pointer, wheel=o.wheel,
                         stop=[e for e in o.stop.split(",") if e] or None,
                         every=max(1, o.ticks // o.sheet) if o.sheet else None, prefix=stem if o.sheet else None, bot=o.bot or None)
        print(report(answer))
        if answer.get("shots"):
            sheet(answer["shots"], stem + ".png")
            print(f"sheet: {stem}.png")
        elif not o.no_shot and not o.sheet:
            print("picture: " + s.order("shot", log=False, path=stem + ".png")["path"])
    elif o.op == "wait":
        print(report(s.order("wait", screen=o.for_screen, seconds=o.seconds)))
    elif o.op == "state":
        answer = s.order("state", log=False)
        print(json.dumps(answer, indent=1) if o.full else report(answer))
    elif o.op == "map":
        print("\n".join(s.order("map", log=False, columns=o.columns, rows=o.rows, step=o.cell)["map"]))
    elif o.op == "shot":
        print(s.order("shot", log=False, path=s.picture() + ".png")["path"])
    elif o.op == "command":
        print("queued " + s.order("command", name=o.name, args=o.args or None)["queued"] + "; it takes effect in the next step")
    elif o.op == "live":
        fault = []

        def hands():
            try:
                time.sleep(0.3)
                press(s.data["display"], o.real, s.data["size"])
            except Exception as e:  # reported below, after the game has answered
                fault.append(e)
        thread = threading.Thread(target=hands)
        if o.real:
            if s.data and s.data.get("screen") == "desktop":
                raise Trouble("Real input goes to whatever has the focus, so it is not allowed on your own desktop")
            thread.start()
        answer = s.order("live", seconds=o.seconds)
        if o.real:
            thread.join()
        print(report(answer))
        print("picture: " + s.order("shot", log=False, path=s.picture("live") + ".png")["path"])
        if fault:
            raise Trouble(f"Input failed: {fault[0]}")
    elif o.op == "selftest":
        if not o.no_build:
            subprocess.run([*LIMIT, "./gradlew", "-q", ":desktop:installDist"], cwd=ROOT, check=True, stdin=subprocess.DEVNULL)
        return selftest()
    elif o.op == "replay":
        if not s.log.exists():
            raise Trouble("Nothing to replay")
        return replay(s, o.screen)
    elif o.op == "log":
        print(tail(s.dir / "game.log", 60))
    elif o.op == "stop":
        s.stop()
        print(f"Session {s.name} stopped")
    return 0


if __name__ == "__main__":
    try:
        sys.exit(main())
    except Trouble as e:
        print(e, file=sys.stderr)
        sys.exit(1)
    except subprocess.CalledProcessError as e:
        sys.exit(f"Failed: {e}")
