"""Synthetic capture phone for a game on the same IPv4 subnet.

Select a game mode on the specified device. By default, complete one 15-move
cycle. Use --classic in 经典跑酷, --wait in 动作通关 or --miss in 限时挑战.
With automatic gate passage enabled, add --assist to deliberately miss every move.
The game's countdown selects automatic (IDLE only) or walk/run input.
In walk/run mode use --stops alone or with --classic to pause on gate one.
No camera, network scan, or outgoing discovery is used. Only the specified
game receives replies.
"""
import argparse
import ipaddress
import re
import secrets
import socket
import time


MOVES = {
    "STAND", "HAND_L", "HAND_R", "HAND_BOTH", "STAR", "BEND_L", "BEND_R",
    "LEG_L", "LEG_R", "HAND_L_LEG_R", "HAND_R_LEG_L", "HAND_L_LEG_L",
    "HAND_R_LEG_R", "JUMP", "DUCK",
}
CLASSIC_MOVES = {"DUCK", "JUMP"}


class Capture:
    """One response per game report, independent of the UDP transport."""

    STOPS = {"STEP": 3.0, "TASK": 7.5, "CLEAR": 3.0}

    def __init__(self, wait=False, miss=False, classic=False, stops=False, assist=False):
        self.wait = wait
        self.miss = miss
        self.classic = classic
        self.stops = stops
        self.assist = assist
        self.automatic = None
        self.completed = []
        self.task = None
        self.stage = None
        self.started = 0
        self.holding = False
        self.answered = False
        self.previous_pose = "STAND"
        self.leaps = 0
        self.result = None

    def _enter(self, stage, move, now):
        # Check the last *sent* sample, not the elapsed time. Even if a report
        # is lost, a gate must not advance before we send the resume command.
        if self.holding:
            raise RuntimeError(f"{self.stage} advanced to {stage} while still IDLE")
        if stage == "END":
            if not self.miss or self.stage != "TASK" or self.completed or self.answered:
                raise RuntimeError(f"Unexpected END after {len(self.completed)} moves")
            self.result = f"Timed challenge ended on intentional miss of {self.task}"
        else:
            first = "TASK" if self.automatic else "STEP"
            expected = {None: first, "STEP": "TASK", "TASK": "CLEAR",
                        "CLEAR": "DONE", "DONE": first}[self.stage]
            if stage != expected:
                raise RuntimeError(f"Expected {expected} after {self.stage}, received {stage}")
        if stage == "TASK":
            if self.classic and move not in CLASSIC_MOVES:
                raise RuntimeError(f"Unexpected classic task: {move}")
            if not self.classic and (move not in MOVES or move in self.completed):
                raise RuntimeError(f"Unknown or repeated task in the first cycle: {move}")
            self.task = move
            self.answered = False
        elif stage == "CLEAR" and not self.assist and not self.answered:
            raise RuntimeError(f"Gate cleared before matching {self.task}")
        elif stage == "DONE":
            # DONE repeats during the crossing animation. Count only its onset.
            self.completed.append(self.task)
            self.task = None
            if self.classic and len(self.completed) == 6:
                if set(self.completed) != CLASSIC_MOVES:
                    raise RuntimeError(f"Classic course did not include both gestures: {self.completed}")
                self.result = "Passed 6 classic gates with both DUCK and JUMP"
            elif not self.classic and len(self.completed) == len(MOVES):
                self.result = f"Passed all {len(MOVES)} moves"
        self.stage = stage
        self.started = now

    def report(self, status, now):
        pose, gait = "STAND", "IDLE"
        if status in {"COUNT", "AUTO_COUNT"} and self.stage is None:
            automatic = status == "AUTO_COUNT"
            if self.automatic is not None and self.automatic != automatic:
                raise RuntimeError("Forward mode changed during countdown")
            if automatic and self.stops:
                raise RuntimeError("--stops requires walk/run mode (走跑前行)")
            self.automatic = automatic
        elif status in {"MENU", "WAIT", "PAUSE"} and self.stage is None:
            pass  # Stationary calibration.
        else:
            if self.automatic is None:
                raise RuntimeError(f"Expected COUNT or AUTO_COUNT before {status!r}")
            # Check the actual wire labels before sharing the crossing assertions.
            crossing = {"AUTO_CLEAR": "CLEAR", "AUTO_DONE": "DONE"} if self.automatic else {
                "STEP": "STEP", "CLEAR": "CLEAR", "DONE": "DONE"}
            if self.assist:
                del crossing["AUTO_CLEAR" if self.automatic else "CLEAR"]
                crossing["ASSIST_CLEAR"] = "CLEAR"
            task_prefix = "ASSIST " if self.assist else "TASK "
            if status.startswith(task_prefix):
                stage, move = "TASK", status[len(task_prefix):]
            elif status == "END" or status in crossing:
                stage, move = crossing.get(status, status), ""
            else:
                raise RuntimeError(f"Unexpected game status: {status!r}")
            if stage != self.stage:
                self._enter(stage, move, now)
            elapsed = now - self.started
            self.holding = self.stops and not self.completed and elapsed < self.STOPS.get(stage, 0)
            if stage == "TASK":
                if move != self.task:
                    raise RuntimeError(f"Changed {self.task} to {move} without DONE")
                if self.assist or self.holding or self.miss or (self.wait and not self.completed and elapsed <= 7.25):
                    # In auto mode, even a stationary wrong pose consumes the timer.
                    pose = "HAND_L" if move == "STAND" else "STAND"
                    if not self.automatic and not self.holding:
                        gait = "RUN"
                else:
                    self.answered = True
                    pose = move
            elif stage in {"STEP", "CLEAR", "DONE"} and not self.holding:
                pose = "OTHER"
                if not self.automatic:
                    gait = "WALK" if stage == "STEP" else "RUN"

        if pose == "JUMP" and self.previous_pose != "JUMP":
            self.leaps += 1
        self.previous_pose = pose
        return f"P {pose} {self.leaps} FRAME {gait}"


def exercise(game, wait=False, miss=False, classic=False, stops=False, assist=False):
    game = (game, 47721)
    session = secrets.token_hex(8)
    peer = None
    sequence = last_report = 0
    capture = Capture(wait, miss, classic, stops, assist)
    stages = []
    # Allow for calibration, approach, crossing and the optional first-gate holds.
    deadline = time.monotonic() + (45 if miss else 180)
    with socket.socket(socket.AF_INET, socket.SOCK_DGRAM) as sock:
        sock.settimeout(0.3)
        sock.bind(("", 47721))

        def send(kind, payload=""):
            nonlocal sequence
            sequence += 1
            destination = "-" if kind == "H" else peer
            message = f"CH1|C|{session}|{destination}|{sequence}|{kind}|{payload}"
            sock.sendto(message.encode(), game)

        try:
            while time.monotonic() < deadline:
                try:
                    data, source = sock.recvfrom(385)
                except socket.timeout:
                    continue
                if source != game or len(data) >= 385:
                    continue
                fields = data.decode(errors="replace").split("|", 6)
                if len(fields) != 7 or fields[:2] != ["CH1", "G"]:
                    continue
                _, _, source_id, target, seq, kind, status = fields
                if not re.fullmatch("[0-9a-f]{16}", source_id) or (peer and source_id != peer):
                    continue
                if kind == "H" and target == "-" and not status:
                    send("H")
                    continue
                if target != session:
                    continue
                if kind == "K":
                    peer = source_id
                    send("K", "CloudHop-test")
                if kind == "X" and source_id == peer:
                    raise RuntimeError("Game disconnected before the test finished")
                if kind != "D" or source_id != peer or not seq.isdecimal() or int(seq) <= last_report:
                    continue
                last_report = int(seq)
                if not stages or status != stages[-1]:
                    stages.append(status)
                    print("Game", status, flush=True)
                send("D", capture.report(status, time.monotonic()))
                if capture.result:
                    print(capture.result, flush=True)
                    return
            raise TimeoutError(f"Game did not complete the test. States: {stages}")
        finally:
            if peer:
                send("X")


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("game_ip", type=ipaddress.IPv4Address)
    mode = parser.add_mutually_exclusive_group()
    mode.add_argument("--classic", action="store_true", help="Pass 6 classic gates using DUCK and JUMP only")
    mode.add_argument("--wait", action="store_true", help="Hold a wrong pose for >7 s, then pass all moves")
    mode.add_argument("--miss", action="store_true", help="Miss the first timed task and expect END")
    parser.add_argument("--stops", action="store_true",
                        help="Walk/run only: hold still during approach, task and crossing on gate one")
    parser.add_argument("--assist", action="store_true",
                        help="Expect automatic passage in 动作通关 or 经典跑酷 and send only wrong poses")
    args = parser.parse_args()
    if args.assist and (args.wait or args.miss):
        parser.error("--assist requires default or --classic mode")
    if args.stops and (args.wait or args.miss):
        parser.error("--stops requires default or --classic mode")
    address = args.game_ip
    if not address.is_private or address.is_loopback or address.is_unspecified or address.is_reserved:
        parser.error("Expected the local IPv4 address displayed in the game lobby")
    exercise(str(address), args.wait, args.miss, args.classic, args.stops, args.assist)
