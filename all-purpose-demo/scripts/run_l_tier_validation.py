#!/usr/bin/env python3
"""Run all-purpose demo against L1-L6 in both registration orders."""

from __future__ import annotations

import argparse
import json
import os
import signal
import socket
import subprocess
import sys
import time
from dataclasses import dataclass
from datetime import datetime
from pathlib import Path
from typing import Any


ROOT = Path(__file__).resolve().parents[4]
DEMO_ROOT = ROOT / "lychee-agent-squad" / "Lychee-Demo"
SERVER_ROOT = ROOT / "lychee-agent-squad" / "Lychee-Arena-Server"
SERVER_JAR = SERVER_ROOT / "server" / "target" / "Lychee-Arena-Server-1.0.0-SNAPSHOT.jar"
RUNS_ROOT = ROOT / "all-purpose-validation-runs"


@dataclass(frozen=True)
class Player:
    player_id: int
    name: str
    jar: Path


@dataclass(frozen=True)
class Match:
    match_id: str
    red: Player
    blue: Player
    expected_winner_id: int
    seed: int = 2026062201


ALL_PURPOSE_JAR = DEMO_ROOT / "all-purpose-demo" / "target" / "all-purpose-demo-java-client.jar"

TIERS = [
    ("L1", "official-tier-demos/L1-starter-blocker/target/l1-starter-blocker-1.0.0-SNAPSHOT.jar"),
    ("L2", "official-tier-demos/L2-resource-interceptor/target/l2-resource-interceptor-1.0.0-SNAPSHOT.jar"),
    ("L3", "official-tier-demos/L3-score-raider/target/l3-score-raider-1.0.0-SNAPSHOT.jar"),
    ("L4", "official-tier-demos/L4-contest-controller/target/l4-contest-controller-1.0.0-SNAPSHOT.jar"),
    ("L5", "official-tier-demos/L5-leaderboard-champion/target/l5-leaderboard-champion-1.0.0-SNAPSHOT.jar"),
    ("L6", "official-tier-demos/l6-champion-planner/target/official-l6-champion-planner-java-client.jar"),
]


def parse_args() -> argparse.Namespace:
    parser = argparse.ArgumentParser()
    parser.add_argument("--round-timeout-ms", type=int, default=50)
    parser.add_argument("--register-timeout-ms", type=int, default=30000)
    parser.add_argument("--ready-timeout-ms", type=int, default=30000)
    parser.add_argument("--server-timeout-sec", type=int, default=300)
    parser.add_argument("--run-name", default="")
    parser.add_argument("--tiers", default=",".join(label for label, _ in TIERS),
                        help="Comma-separated tier labels to run, for example L5,L6")
    return parser.parse_args()


def tier_player(label: str, player_id: int) -> Player:
    jar = next(Path(path) for tier, path in TIERS if tier == label)
    return Player(player_id, f"{label}-tier-{player_id}", DEMO_ROOT / jar)


def all_purpose_player(player_id: int) -> Player:
    return Player(player_id, f"all-purpose-{player_id}", ALL_PURPOSE_JAR)


def matches(tier_labels: set[str] | None = None) -> list[Match]:
    result: list[Match] = []
    for index, (label, _) in enumerate(TIERS, start=1):
        if tier_labels is not None and label not in tier_labels:
            continue
        all_red = all_purpose_player(9000 + index)
        tier_blue = tier_player(label, 9100 + index)
        result.append(Match(f"AP_RED_vs_{label}", all_red, tier_blue, all_red.player_id))

        tier_red = tier_player(label, 9200 + index)
        all_blue = all_purpose_player(9300 + index)
        result.append(Match(f"{label}_RED_vs_AP", tier_red, all_blue, all_blue.player_id))
    return result


def selected_tiers(raw_value: str) -> set[str]:
    labels = {item.strip().upper() for item in raw_value.split(",") if item.strip()}
    valid = {label for label, _ in TIERS}
    unknown = labels - valid
    if unknown:
        raise SystemExit(f"Unknown tier label(s): {', '.join(sorted(unknown))}")
    if not labels:
        raise SystemExit("At least one tier must be selected")
    return labels


def ensure_artifacts(selected: list[Match]) -> None:
    paths = [SERVER_JAR]
    paths.extend(player.jar for match in selected for player in (match.red, match.blue))
    missing = [path for path in sorted(set(paths), key=str) if not path.exists()]
    if missing:
        raise SystemExit("Missing jar artifact(s):\n" + "\n".join(str(path) for path in missing))


def free_port() -> int:
    with socket.socket(socket.AF_INET, socket.SOCK_STREAM) as sock:
        sock.bind(("127.0.0.1", 0))
        return int(sock.getsockname()[1])


def wait_for_port(port: int, timeout_sec: float = 15.0) -> None:
    deadline = time.time() + timeout_sec
    last_error: OSError | None = None
    while time.time() < deadline:
        try:
            with socket.create_connection(("127.0.0.1", port), timeout=0.2):
                return
        except OSError as exc:
            last_error = exc
            time.sleep(0.1)
    raise RuntimeError(f"Server port {port} did not open: {last_error}")


def start_client(player: Player, port: int, log_dir: Path) -> subprocess.Popen:
    env = os.environ.copy()
    env.update(
        {
            "LYCHEE_BACKEND_HOST": "127.0.0.1",
            "LYCHEE_BACKEND_PORT": str(port),
            "LYCHEE_PLAYER_ID": str(player.player_id),
            "LYCHEE_PLAYER_NAME": player.name,
            "LYCHEE_CLIENT_VERSION": "all-purpose-validation",
        }
    )
    if "all-purpose-demo" in str(player.jar):
        env.setdefault("ALL_PURPOSE_PROFILE", "winrate")
        env.setdefault("ALL_PURPOSE_STRENGTH", "100")

    cmd = [
        "java",
        "-jar",
        str(player.jar),
        "--host",
        "127.0.0.1",
        "--port",
        str(port),
        "--backend-host",
        "127.0.0.1",
        "--backend-port",
        str(port),
        "--player-id",
        str(player.player_id),
        "--player-name",
        player.name,
    ]
    out = (log_dir / f"{player.player_id}.stdout.log").open("w", encoding="utf-8")
    err = (log_dir / f"{player.player_id}.stderr.log").open("w", encoding="utf-8")
    return subprocess.Popen(cmd, stdout=out, stderr=err, env=env)


def terminate_process(proc: subprocess.Popen, timeout_sec: float = 5.0) -> None:
    if proc.poll() is not None:
        return
    proc.terminate()
    try:
        proc.wait(timeout=timeout_sec)
    except subprocess.TimeoutExpired:
        proc.send_signal(signal.SIGKILL)
        proc.wait(timeout=timeout_sec)


def run_match(match: Match, run_dir: Path, args: argparse.Namespace) -> dict[str, Any]:
    match_dir = run_dir / "matches" / match.match_id
    log_dir = match_dir / "logs"
    replay_dir = match_dir / "replay"
    log_dir.mkdir(parents=True, exist_ok=True)
    replay_dir.mkdir(parents=True, exist_ok=True)

    port = free_port()
    server_cmd = [
        "java",
        "-jar",
        str(SERVER_JAR),
        "-h",
        "127.0.0.1",
        "-p",
        str(port),
        "-r",
        str(replay_dir),
        "-n",
        "2",
        "-C",
        f"{match.red.player_id},{match.blue.player_id}",
        "-a",
        str(args.round_timeout_ms),
        "-c",
        str(args.register_timeout_ms),
        "-d",
        str(args.ready_timeout_ms),
        "-l",
        "INFO",
        "--seed",
        str(match.seed),
        "--red-player-id",
        str(match.red.player_id),
        "--blue-player-id",
        str(match.blue.player_id),
        "--match-id",
        match.match_id,
    ]
    server_out = (log_dir / "server.stdout.log").open("w", encoding="utf-8")
    server_err = (log_dir / "server.stderr.log").open("w", encoding="utf-8")
    server = subprocess.Popen(server_cmd, stdout=server_out, stderr=server_err)
    clients: list[subprocess.Popen] = []
    started_at = time.time()
    status = "ok"
    error = ""
    try:
        wait_for_port(port)
        clients.append(start_client(match.red, port, log_dir))
        clients.append(start_client(match.blue, port, log_dir))
        server.wait(timeout=args.server_timeout_sec)
    except subprocess.TimeoutExpired:
        status = "timeout"
        error = f"server did not finish within {args.server_timeout_sec}s"
        terminate_process(server)
    except Exception as exc:
        status = "error"
        error = str(exc)
        terminate_process(server)
    finally:
        for client in clients:
            terminate_process(client)
        server_out.close()
        server_err.close()

    outcome = parse_outcome(replay_dir / "replay.txt")
    winner = int(outcome.get("winnerPlayerId") or 0)
    return {
        "match": match.match_id,
        "status": status,
        "error": error,
        "seconds": round(time.time() - started_at, 2),
        "serverExit": server.returncode,
        "clientExit": [client.returncode for client in clients],
        "red": match.red.name,
        "blue": match.blue.name,
        "expectedWinnerId": match.expected_winner_id,
        "winnerPlayerId": winner,
        "passed": status == "ok" and winner == match.expected_winner_id,
        "players": outcome.get("players", []),
        "replay": str(replay_dir / "replay.txt"),
    }


def parse_outcome(replay_path: Path) -> dict[str, Any]:
    if not replay_path.exists():
        return {}
    finish: dict[str, Any] = {}
    with replay_path.open("r", encoding="utf-8") as handle:
        for line in handle:
            line = line.strip()
            if not line:
                continue
            try:
                obj = json.loads(line)
            except json.JSONDecodeError:
                continue
            if "winnerPlayerId" in obj or obj.get("type") == "finish":
                finish = obj
    return finish


def write_summary(run_dir: Path, results: list[dict[str, Any]]) -> None:
    lines = ["# All-Purpose Demo L-Tier Validation", ""]
    for result in results:
        mark = "PASS" if result["passed"] else "FAIL"
        lines.append(
            f"- {mark} {result['match']}: winner={result['winnerPlayerId']} "
            f"expected={result['expectedWinnerId']} status={result['status']} seconds={result['seconds']}"
        )
        for player in result.get("players", []):
            player_id = player.get("playerId") or player.get("id")
            score = player.get("totalScore")
            delivered = player.get("delivered")
            lines.append(f"  - player={player_id} score={score} delivered={delivered}")
        if result["error"]:
            lines.append(f"  - error: {result['error']}")
    (run_dir / "summary.md").write_text("\n".join(lines) + "\n", encoding="utf-8")
    (run_dir / "results.json").write_text(json.dumps(results, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")


def main() -> int:
    args = parse_args()
    selected = matches(selected_tiers(args.tiers))
    ensure_artifacts(selected)
    RUNS_ROOT.mkdir(parents=True, exist_ok=True)
    suffix = args.run_name.strip() or datetime.now().strftime("%Y%m%d-%H%M%S-l-tier-validation")
    run_dir = RUNS_ROOT / suffix
    if run_dir.exists():
        raise SystemExit(f"Run directory already exists: {run_dir}")
    run_dir.mkdir(parents=True)
    print(f"RUN_DIR {run_dir}", flush=True)

    results: list[dict[str, Any]] = []
    for index, match in enumerate(selected, start=1):
        print(f"START {index}/{len(selected)} {match.match_id}", flush=True)
        result = run_match(match, run_dir, args)
        results.append(result)
        print(
            f"DONE {match.match_id} passed={result['passed']} "
            f"winner={result['winnerPlayerId']} expected={result['expectedWinnerId']} "
            f"seconds={result['seconds']}",
            flush=True,
        )
    write_summary(run_dir, results)
    print(f"SUMMARY {run_dir / 'summary.md'}", flush=True)
    return 0 if all(result["passed"] for result in results) else 1


if __name__ == "__main__":
    sys.exit(main())
