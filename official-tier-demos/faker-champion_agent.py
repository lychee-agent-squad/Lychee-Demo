#!/usr/bin/env python3
"""
Champion-oriented Lychee arena agent.

The client is intentionally standalone: no demo imports, no third-party
dependencies, and all decisions are driven by live start/inquire state.
"""

from __future__ import annotations

import argparse
import heapq
import json
import logging
import math
import re
import socket
import sys
import time
from dataclasses import dataclass, field
from typing import Any, Dict, Iterable, List, Optional, Sequence, Set, Tuple


LOG = logging.getLogger("lychee_champion")
UNQUOTED_NUMERIC_KEY = re.compile(r'([,{]\s*)(-?\d+)(\s*:)')


ROUTE_COST = {
    "ROAD": 1.38,
    "OFFICIAL_ROAD": 1.38,
    "WATER": 1.25,
    "MOUNTAIN": 1.78,
    "BRANCH": 1.55,
    "PALACE_ROAD": 1.38,
}

ROUTE_FRESHNESS_LOSS = {
    "ROAD": 0.055,
    "OFFICIAL_ROAD": 0.055,
    "WATER": 0.045,
    "MOUNTAIN": 0.07,
    "BRANCH": 0.065,
    "PALACE_ROAD": 0.055,
}

PROCESS_TYPES = {"TRANSFER", "BOARD", "WATER_TRANSFER", "PASS_TRANSFER", "PALACE_TRANSFER"}
DOCK_PROCESS_TYPES = {"BOARD", "WATER_TRANSFER"}
SCOUT_PROCESS_TYPES = {
    "CLAIM_RESOURCE",
    "CLAIM_TASK",
    "VERIFY",
    "VERIFY_GATE",
    "CLEAR_OBSTACLE",
    "BOARD",
    "WATER_TRANSFER",
}

TASK_PROCESS_TO_SCOUT = {
    "CLEAR_OBSTACLE": "CLAIM_TASK",
    "PASS_NODE": "CLAIM_TASK",
    "STATION_PROCESS": "CLAIM_TASK",
    "WIN_HORSE_WINDOW": "CLAIM_TASK",
    "WIN_DOCK_WINDOW": "CLAIM_TASK",
    "WIN_RESOURCE_WINDOW": "CLAIM_TASK",
    "DELIVER_FRESHNESS_CHECK": "CLAIM_TASK",
}

CARD_BEATS = {
    "YAN_DIE": {"QIANG_XING", "XIAN_GONG"},
    "QIANG_XING": {"XIAN_GONG"},
    "BING_ZHENG": {"YAN_DIE", "QIANG_XING"},
    "XIAN_GONG": {"BING_ZHENG"},
}

TASK_MILESTONES = [(60, 15), (90, 20), (110, 15)]
CORE_TASK_ROUTE = {"S03", "S07", "S09", "S11", "S13"}
ROUTE_PROFILE_TASK_NODES = {
    "official_road": {"S03", "S07", "S09", "S11", "S13"},
    "water": {"S04", "S05", "S09", "S13"},
    "branch": {"S04", "S07", "S09", "S11", "S13"},
    "mountain": {"S06", "S08", "S10", "S11"},
}
ROUTE_PROFILE_BUCKETS = {
    "official_road": {"ROAD"},
    "water": {"WATER"},
    "branch": {"ROAD", "WATER", "BRANCH"},
    "mountain": {"MOUNTAIN"},
}
HIGH_VALUE_CLEAR_TASKS = {"S08"}
TASK_FIRST_SCORE = 90
CHAMPION_TASK_SCORE = 110
TASK_CHASE_LAST_ROUND = 500
HIGH_VALUE_RESOURCES = ("FAST_HORSE", "INTEL", "ICE_BOX", "SHORT_HORSE", "PASS_TOKEN", "OFFICIAL_PERMIT")
RESOURCE_PRIORITY = {
    "FAST_HORSE": 30.0,
    "INTEL": 18.0,
    "ICE_BOX": 13.0,
    "SHORT_HORSE": 11.0,
    "PASS_TOKEN": 6.0,
    "OFFICIAL_PERMIT": 6.0,
    "BOAT_RIGHT": 1.0,
}

ROUTE_PROFILES = {
    "adaptive": {
        "label": "adaptive",
        "path": [],
    },
    "official_road": {
        "label": "official-road",
        "path": ["S01", "S02", "S03", "S07", "S09", "S10", "S11", "S12", "S13", "S14", "S15"],
    },
    "water": {
        "label": "water",
        "path": ["S01", "S02", "S04", "S05", "S09", "S10", "S11", "S12", "S13", "S14", "S15"],
    },
    "branch": {
        "label": "branch",
        "path": ["S01", "S02", "S04", "S07", "S09", "S11", "S12", "S13", "S14", "S15"],
    },
    "mountain": {
        "label": "mountain",
        "path": ["S01", "S06", "S08", "S10", "S11", "S12", "S13", "S14", "S15"],
    },
}


def utf8_frame(payload: Dict[str, Any]) -> bytes:
    body = json.dumps(payload, ensure_ascii=False, separators=(",", ":")).encode("utf-8")
    if len(body) > 99999:
        raise ValueError("message body too large for 5-byte prefix")
    return f"{len(body):05d}".encode("ascii") + body


def read_exact(sock: socket.socket, size: int) -> bytes:
    chunks: List[bytes] = []
    remaining = size
    while remaining > 0:
        chunk = sock.recv(remaining)
        if not chunk:
            raise EOFError("socket closed")
        chunks.append(chunk)
        remaining -= len(chunk)
    return b"".join(chunks)


def read_frame(sock: socket.socket) -> Dict[str, Any]:
    prefix = read_exact(sock, 5)
    # Server MessageUtils uses "%05d", which is a minimum width, not a cap.
    # If a large inquire frame exceeds 99999 bytes the prefix becomes 6+ digits.
    # The protocol document says 5 digits, but accepting the server's real
    # behavior avoids stream desynchronization in task-heavy late rounds.
    while True:
        try:
            peeked = sock.recv(1, socket.MSG_PEEK)
        except (AttributeError, OSError):
            peeked = b""
        if not peeked or not peeked[:1].isdigit():
            break
        prefix += read_exact(sock, 1)
    try:
        length = int(prefix.decode("ascii"))
    except ValueError as exc:
        raise ValueError(f"invalid frame prefix {prefix!r}") from exc
    body = read_exact(sock, length)
    text = body.decode("utf-8")
    try:
        return json.loads(text)
    except json.JSONDecodeError as exc:
        fixed = UNQUOTED_NUMERIC_KEY.sub(r'\1"\2"\3', text)
        if fixed == text:
            raise
        try:
            return json.loads(fixed)
        except json.JSONDecodeError:
            raise exc


def action(name: str, **kwargs: Any) -> Dict[str, Any]:
    data = {"action": name}
    for key, value in kwargs.items():
        if value is not None:
            data[key] = value
    return data


def get_id(item: Dict[str, Any], *names: str) -> Optional[str]:
    for name in names:
        value = item.get(name)
        if value is not None:
            return str(value)
    return None


def truthy(value: Any) -> bool:
    return bool(value) and str(value).lower() not in {"false", "0", "none", "null"}


@dataclass
class Edge:
    edge_id: str
    a: str
    b: str
    route_type: str
    distance: int
    bidirectional: bool = True
    path_id: str = ""
    points: List[Tuple[int, int]] = field(default_factory=list)

    def other(self, node_id: str) -> Optional[str]:
        if node_id == self.a:
            return self.b
        if self.bidirectional and node_id == self.b:
            return self.a
        return None


@dataclass
class Node:
    node_id: str
    node_type: str = ""
    process_type: Optional[str] = None
    process_round: int = 0
    terminal: bool = False
    start: bool = False
    x: int = 0
    y: int = 0


@dataclass
class TargetPlan:
    node_id: str
    reason: str
    value: float
    eta: int
    task_id: Optional[str] = None
    resource_type: Optional[str] = None


@dataclass
class Memory:
    processed_visits: Set[str] = field(default_factory=set)
    scout_inflight: Dict[str, int] = field(default_factory=dict)
    scout_seen: Dict[str, int] = field(default_factory=dict)
    contest_cards: Dict[str, List[Tuple[str, str]]] = field(default_factory=dict)
    contest_targets: Dict[str, Tuple[str, str]] = field(default_factory=dict)
    claimed_tasks: Set[str] = field(default_factory=set)
    last_node: Optional[str] = None
    last_round: int = 0
    last_target_reason: str = ""
    task_score_peak: int = 0
    suppressed_resources: Dict[Tuple[str, str], int] = field(default_factory=dict)
    suppressed_obstacles: Dict[str, int] = field(default_factory=dict)
    process_backoff_until: Dict[Tuple[str, str], int] = field(default_factory=dict)
    forced_route_profile: Optional[str] = None
    route_plan_locked: bool = False
    s02_process_blocked_round: int = 0
    s02_abstain_yield_until: int = 0


class MapGraph:
    def __init__(self) -> None:
        self.nodes: Dict[str, Node] = {}
        self.edges: Dict[str, Edge] = {}
        self.adj: Dict[str, List[Edge]] = {}
        self.start_node = "S01"
        self.gate_node = "S14"
        self.terminals: List[str] = ["S15"]
        self.grid_width = 0
        self.grid_height = 0
        self.weather_region_data: List[int] = []
        self.weather_region_rule: Dict[str, Dict[str, Any]] = {}

    def load_start(self, data: Dict[str, Any]) -> None:
        self.nodes.clear()
        self.edges.clear()
        self.adj.clear()
        self._load_weather_regions(data)

        for raw in data.get("nodes", []):
            node_id = str(raw.get("nodeId"))
            node_type = str(raw.get("type") or raw.get("nodeType") or "")
            node = Node(
                node_id=node_id,
                node_type=node_type,
                process_type=raw.get("processType"),
                process_round=int(raw.get("processRound") or 0),
                terminal=truthy(raw.get("terminal")) or node_type in {"FINISH", "TERMINAL"},
                start=truthy(raw.get("start")) or node_type == "START",
                x=int(raw.get("x") or 0),
                y=int(raw.get("y") or 0),
            )
            self.nodes[node_id] = node
            if node.start:
                self.start_node = node_id
            if node.terminal:
                self.terminals = [node_id]
            if node_type == "GATE" or raw.get("processType") == "VERIFY":
                self.gate_node = node_id

        for raw in data.get("edges", []):
            edge = self._edge(raw)
            self.edges[edge.edge_id] = edge
            self.adj.setdefault(edge.a, []).append(edge)
            if edge.bidirectional:
                self.adj.setdefault(edge.b, []).append(edge)

        self._load_route_paths(data)

        gameplay = data.get("map", {}).get("gameplay") or data.get("gameplay") or {}
        roles = gameplay.get("roles") or {}
        self.start_node = str(roles.get("startNodeId") or self.start_node)
        self.gate_node = str(roles.get("gateNodeId") or self.gate_node)
        terminal_ids = roles.get("terminalNodeIds") or self.terminals
        if terminal_ids:
            self.terminals = [str(terminal_ids[0])]

        self._apply_dynamic_nodes(data.get("nodes", []))

    def update_edges(self, edges: Sequence[Dict[str, Any]]) -> None:
        if not edges:
            return
        self.edges.clear()
        self.adj.clear()
        for raw in edges:
            edge = self._edge(raw)
            self.edges[edge.edge_id] = edge
            self.adj.setdefault(edge.a, []).append(edge)
            if edge.bidirectional:
                self.adj.setdefault(edge.b, []).append(edge)

    def update_nodes(self, nodes: Sequence[Dict[str, Any]]) -> None:
        self._apply_dynamic_nodes(nodes)

    def _apply_dynamic_nodes(self, nodes: Sequence[Dict[str, Any]]) -> None:
        for raw in nodes:
            node_id = str(raw.get("nodeId"))
            node = self.nodes.get(node_id)
            if node is None:
                node = Node(node_id=node_id)
                self.nodes[node_id] = node
            if raw.get("nodeType") is not None:
                node.node_type = str(raw.get("nodeType"))
            if raw.get("type") is not None and not node.node_type:
                node.node_type = str(raw.get("type"))
            if "processType" in raw:
                node.process_type = raw.get("processType")
            if "processRound" in raw:
                node.process_round = int(raw.get("processRound") or 0)
            if "terminal" in raw:
                node.terminal = truthy(raw.get("terminal"))
            if "start" in raw:
                node.start = truthy(raw.get("start"))
            if "x" in raw:
                node.x = int(raw.get("x") or 0)
            if "y" in raw:
                node.y = int(raw.get("y") or 0)

    def _edge(self, raw: Dict[str, Any]) -> Edge:
        return Edge(
            edge_id=str(raw.get("edgeId")),
            a=str(raw.get("fromNodeId") or raw.get("fromNode")),
            b=str(raw.get("toNodeId") or raw.get("toNode")),
            route_type=str(raw.get("routeType") or "ROAD"),
            distance=int(raw.get("distance") or 1),
            bidirectional=truthy(raw.get("bidirectional", True)),
            path_id=str(raw.get("pathId") or ""),
        )

    def _load_weather_regions(self, data: Dict[str, Any]) -> None:
        grid = data.get("grid") or {}
        self.grid_width = int(grid.get("width") or data.get("maxX") or 0)
        self.grid_height = int(grid.get("height") or data.get("maxY") or 0)
        self.weather_region_rule = data.get("weatherRegionRule") or {}
        layers = data.get("layers") or {}
        raw_layer = layers.get("weatherRegionData") or layers.get("weatherData") or {}
        if isinstance(raw_layer, dict):
            raw_data = str(raw_layer.get("data") or "")
        else:
            raw_data = str(raw_layer or "")
        self.weather_region_data = []
        for cell in raw_data.split(","):
            cell = cell.strip()
            if not cell:
                continue
            try:
                self.weather_region_data.append(int(cell))
            except ValueError:
                self.weather_region_data.append(0)

    def _load_route_paths(self, data: Dict[str, Any]) -> None:
        by_edge: Dict[str, List[Tuple[int, int]]] = {}
        for item in data.get("routePaths") or []:
            if not isinstance(item, dict):
                continue
            edge_id = str(item.get("edgeId") or "")
            path_id = str(item.get("pathId") or "")
            points = []
            for point in item.get("points") or []:
                if isinstance(point, dict):
                    points.append((int(point.get("x") or 0), int(point.get("y") or 0)))
            if edge_id and points:
                by_edge[edge_id] = points
            if path_id and points:
                by_edge[path_id] = points
        for edge in self.edges.values():
            edge.points = by_edge.get(edge.edge_id) or by_edge.get(edge.path_id) or []

    def neighbors(self, node_id: str) -> Iterable[Tuple[str, Edge]]:
        for edge in self.adj.get(node_id, []):
            other = edge.other(node_id)
            if other is not None:
                yield other, edge

    def edge_between(self, a: str, b: str) -> Optional[Edge]:
        for edge in self.adj.get(a, []):
            if edge.other(a) == b:
                return edge
        return None

    def node_process_type(self, node_id: str) -> Optional[str]:
        node = self.nodes.get(node_id)
        return node.process_type if node else None

    def is_terminal(self, node_id: str) -> bool:
        node = self.nodes.get(node_id)
        return bool(node and node.terminal) or node_id in self.terminals

    def is_gate(self, node_id: str) -> bool:
        node = self.nodes.get(node_id)
        if node_id == self.gate_node:
            return True
        if not node:
            return False
        return node.node_type.upper() == "GATE" or str(node.process_type).upper() == "VERIFY"

    def travel_rounds(self, edge: Edge, weather: Dict[str, Any], speed: float = 1.0) -> int:
        multiplier = ROUTE_COST.get(edge.route_type, 1.35)
        multiplier *= self.weather_multiplier(edge, weather)
        return max(1, int(math.ceil(edge.distance * multiplier / max(0.1, speed))))

    def weather_multiplier(self, edge: Edge, weather: Dict[str, Any]) -> float:
        multiplier = 1.0
        for event in weather.get("active", []) or []:
            if not self.weather_applies_to_edge(edge, event):
                continue
            if event.get("type") == "HEAVY_RAIN" and edge.route_type == "WATER":
                multiplier *= 1.35
            elif event.get("type") == "MOUNTAIN_FOG" and edge.route_type == "MOUNTAIN":
                multiplier *= 1.15
        return multiplier

    def weather_applies_to_edge(self, edge: Edge, event: Dict[str, Any]) -> bool:
        if not self.weather_region_data:
            return True
        weather_type = str(event.get("type") or "")
        rule = self.weather_region_rule.get(weather_type) or {}
        render_mode = str(rule.get("renderMode") or "").upper()
        if render_mode.startswith("FULLSCREEN"):
            return True
        code = int(rule.get("weatherRegionCode") or self._default_weather_code(weather_type))
        if code <= 0:
            return False
        points = list(edge.points)
        if not points:
            a = self.nodes.get(edge.a)
            b = self.nodes.get(edge.b)
            if a:
                points.append((a.x, a.y))
            if a and b:
                points.append(((a.x + b.x) // 2, (a.y + b.y) // 2))
            if b:
                points.append((b.x, b.y))
        return any(self._weather_code_at(x, y) == code for x, y in points)

    def route_has_weather(self, path: Sequence[str], event: Dict[str, Any]) -> bool:
        for a, b in zip(path, path[1:]):
            edge = self.edge_between(a, b)
            if edge and self.weather_applies_to_edge(edge, event):
                return True
        return False

    def _weather_code_at(self, x: int, y: int) -> int:
        if x < 0 or y < 0 or self.grid_width <= 0 or self.grid_height <= 0:
            return 0
        if x >= self.grid_width or y >= self.grid_height:
            return 0
        index = y * self.grid_width + x
        if index < 0 or index >= len(self.weather_region_data):
            return 0
        return self.weather_region_data[index]

    def _default_weather_code(self, weather_type: str) -> int:
        return {"HOT": 1, "HEAVY_RAIN": 2, "MOUNTAIN_FOG": 3}.get(weather_type, 0)

    def shortest_path(
        self,
        start: str,
        goals: Set[str],
        weather: Optional[Dict[str, Any]] = None,
        avoid_water_soon: bool = False,
        speed: float = 1.0,
    ) -> Tuple[int, List[str]]:
        if not start or not goals:
            return 10**9, []
        if start in goals:
            return 0, [start]
        weather = weather or {}
        dist: Dict[str, int] = {start: 0}
        prev: Dict[str, str] = {}
        heap: List[Tuple[int, str]] = [(0, start)]
        found: Optional[str] = None
        while heap:
            cost, node_id = heapq.heappop(heap)
            if cost != dist.get(node_id):
                continue
            if node_id in goals:
                found = node_id
                break
            for nxt, edge in self.neighbors(node_id):
                step = self.travel_rounds(edge, weather, speed=speed)
                if avoid_water_soon and edge.route_type == "WATER":
                    step += 12
                candidate = cost + step
                if candidate < dist.get(nxt, 10**9):
                    dist[nxt] = candidate
                    prev[nxt] = node_id
                    heapq.heappush(heap, (candidate, nxt))
        if found is None:
            return 10**9, []
        path = [found]
        while path[-1] != start:
            path.append(prev[path[-1]])
        path.reverse()
        return dist[found], path

    def route_distance(self, start: str, target: str) -> int:
        if start == target:
            return 0
        dist, _ = self.shortest_path(start, {target}, weather={})
        return dist


class ChampionStrategy:
    def __init__(self, player_id: int, opponent_model: str = "adaptive", route_profile: str = "adaptive") -> None:
        self.player_id = player_id
        self.opponent_model = opponent_model
        self.route_profile = route_profile if route_profile in ROUTE_PROFILES else "adaptive"
        self.graph = MapGraph()
        self.match_id = ""
        self.team_id = ""
        self.enemy_team_id = ""
        self.duration_round = 600
        self.start_players: List[Dict[str, Any]] = []
        self.task_templates: Dict[str, Dict[str, Any]] = {}
        self.memory = Memory()

    def on_start(self, msg_data: Dict[str, Any]) -> None:
        self.match_id = str(msg_data.get("matchId"))
        self.duration_round = int(msg_data.get("durationRound") or 600)
        self.graph.load_start(msg_data)
        self.task_templates = {
            str(t.get("taskTemplateId") or t.get("templateId")): t
            for t in msg_data.get("taskTemplates", [])
        }
        self.start_players = list(msg_data.get("players", []))
        for player in self.start_players:
            if int(player.get("playerId")) == self.player_id:
                self.team_id = str(player.get("teamId") or player.get("camp") or "")
        for player in self.start_players:
            tid = str(player.get("teamId") or player.get("camp") or "")
            if tid and tid != self.team_id:
                self.enemy_team_id = tid
        self._choose_opening_profile_from_rules()
        LOG.info("match=%s team=%s profile=%s start=%s gate=%s terminal=%s",
                 self.match_id, self.team_id, self._active_route_profile_name(),
                 self.graph.start_node, self.graph.gate_node, self.graph.terminals)

    def decide(self, inquire: Dict[str, Any]) -> List[Dict[str, Any]]:
        round_no = int(inquire.get("round") or 0)
        self.memory.last_round = round_no
        self.graph.update_edges(inquire.get("edges") or [])
        self.graph.update_nodes(inquire.get("nodes") or [])
        self._observe_events(inquire)

        me = self._player(inquire, self.player_id)
        enemy = self._enemy(inquire)
        if not me:
            return []
        self._choose_opening_profile_from_visible_plan(inquire, me, enemy)
        self._adjust_profile_from_live_state(inquire, me)

        current_node = me.get("currentNodeId")
        if current_node and current_node != self.memory.last_node:
            self.memory.processed_visits.discard(str(current_node))
            self.memory.last_node = str(current_node)

        actions: List[Dict[str, Any]] = []

        window = self._window_card_action(inquire, me, enemy)
        if window:
            actions.append(window)

        squad = self._squad_action(inquire, me)
        if squad:
            actions.append(squad)

        main = self._main_action(inquire, me, enemy)
        if main:
            actions.insert(0, main)

        LOG.debug("round=%s state=%s node=%s actions=%s reason=%s",
                  round_no, me.get("state"), me.get("currentNodeId"),
                  actions, self.memory.last_target_reason)
        return actions

    def _observe_events(self, inquire: Dict[str, Any]) -> None:
        events: List[Dict[str, Any]] = []
        events.extend(inquire.get("events") or [])
        events.extend(inquire.get("messages") or [])
        for result in inquire.get("actionResults") or []:
            if truthy(result.get("accepted")):
                continue
            events.append({"type": "ACTION_REJECTED", "payload": result})

        round_no = int(inquire.get("round") or 0)
        for event in events:
            payload = event.get("payload") or {}
            event_type = event.get("type")
            if event_type == "PROCESS_COMPLETE" and int(payload.get("playerId") or 0) == self.player_id:
                target = payload.get("targetNodeId")
                if target:
                    self.memory.processed_visits.add(str(target))
            elif event_type == "VERIFY_GATE_COMPLETE" and int(payload.get("playerId") or 0) == self.player_id:
                target = payload.get("nodeId") or self.graph.gate_node
                self.memory.processed_visits.add(str(target))
            elif event_type == "NODE_ENTER" and int(payload.get("playerId") or 0) == self.player_id:
                target = payload.get("nodeId")
                if target:
                    self.memory.processed_visits.discard(str(target))
            elif event_type == "TASK_COMPLETE" and int(payload.get("playerId") or 0) == self.player_id:
                task_id = payload.get("taskId")
                if task_id:
                    self.memory.claimed_tasks.add(str(task_id))
            elif event_type == "SCOUT_MARKER_ADD" and int(payload.get("playerId") or 0) == self.player_id:
                target = payload.get("targetNodeId")
                expire_round = int(payload.get("expireRound") or 0)
                if target:
                    self.memory.scout_seen[str(target)] = expire_round
                    self.memory.scout_inflight.pop(str(target), None)
            elif event_type == "SQUAD_DISPATCH" and int(payload.get("playerId") or 0) == self.player_id:
                target = payload.get("targetNodeId")
                complete = int(payload.get("completeRound") or 0)
                if target:
                    self.memory.scout_inflight[str(target)] = complete
            elif event_type == "WINDOW_CONTEST_START":
                contest_id = str(payload.get("contestId"))
                contest_type = str(payload.get("contestType") or "")
                target = str(payload.get("targetNodeId") or "")
                if contest_id and target:
                    self.memory.contest_targets[contest_id] = (contest_type, target)
            elif event_type == "WINDOW_CARD_REVEAL":
                contest_id = str(payload.get("contestId"))
                red_card = str(payload.get("redCard") or "ABSTAIN")
                blue_card = str(payload.get("blueCard") or "ABSTAIN")
                self.memory.contest_cards.setdefault(contest_id, []).append((red_card, blue_card))
                contest_type, target = self.memory.contest_targets.get(contest_id, ("", ""))
                my_card = red_card if self.team_id == "RED" else blue_card
                enemy_card = blue_card if self.team_id == "RED" else red_card
                if (
                    contest_type == "DOCK"
                    and target == "S02"
                    and str(payload.get("winner") or "") == "DRAW"
                    and enemy_card == "ABSTAIN"
                    and my_card != "ABSTAIN"
                ):
                    self.memory.s02_abstain_yield_until = max(self.memory.s02_abstain_yield_until, round_no + 35)
                    if self.route_profile == "adaptive":
                        self.memory.forced_route_profile = "branch"
            elif event_type == "WINDOW_CONTEST_REPEAT_SUPPRESSED":
                if payload.get("contestType") == "RESOURCE":
                    target = payload.get("targetNodeId")
                    resource = payload.get("resourceType")
                    until = int(payload.get("suppressUntilRound") or 0)
                    if target and resource and until:
                        self.memory.suppressed_resources[(str(target), str(resource))] = until
                elif payload.get("contestType") == "OBSTACLE":
                    target = payload.get("targetNodeId")
                    until = int(payload.get("suppressUntilRound") or 0)
                    if target and until:
                        self.memory.suppressed_obstacles[str(target)] = until
            elif event_type == "ACTION_REJECTED" and int(payload.get("playerId") or 0) == self.player_id:
                if payload.get("errorCode") == "OBJECT_BUSY":
                    target = payload.get("targetNodeId")
                    process_type = str(payload.get("objectKey") or "").split(":")[-1]
                    owner_process = str(payload.get("ownerProcessType") or "")
                    if target and process_type in PROCESS_TYPES and owner_process in PROCESS_TYPES | {"ROUND_CONFLICT"}:
                        wait_rounds = 1 + (self.player_id % 2)
                        self.memory.process_backoff_until[(str(target), process_type)] = round_no + wait_rounds
                        if str(target) == "S02":
                            self.memory.s02_process_blocked_round = round_no

    def _player(self, inquire: Dict[str, Any], player_id: int) -> Optional[Dict[str, Any]]:
        for player in inquire.get("players") or []:
            if int(player.get("playerId") or 0) == player_id:
                return player
        return None

    def _enemy(self, inquire: Dict[str, Any]) -> Optional[Dict[str, Any]]:
        for player in inquire.get("players") or []:
            if int(player.get("playerId") or 0) != self.player_id:
                return player
        return None

    def _node_state(self, inquire: Dict[str, Any], node_id: str) -> Dict[str, Any]:
        for node in inquire.get("nodes") or []:
            if str(node.get("nodeId")) == node_id:
                return node
        return {}

    def _active_tasks(self, inquire: Dict[str, Any]) -> List[Dict[str, Any]]:
        tasks = []
        for task in inquire.get("tasks") or []:
            state = str(task.get("state") or "")
            if "active" in task:
                active = truthy(task.get("active"))
            else:
                active = state in {"", "ACTIVE"}
            completed = truthy(task.get("completed")) or state == "COMPLETED"
            failed = truthy(task.get("failed")) or state.startswith("FAILED")
            if active and not completed and not failed:
                tasks.append(task)
        return tasks

    def _is_busy(self, me: Dict[str, Any]) -> bool:
        if me.get("delivered") or me.get("retired"):
            return True
        current_process = me.get("currentProcess")
        if current_process:
            return True
        state = str(me.get("state") or "")
        return state in {"PROCESSING", "VERIFYING", "FORCED_PASSING", "RESTING", "CONTESTING"}

    def _has_horse_buff(self, me: Dict[str, Any]) -> bool:
        return any((buff.get("type") in {"FAST_HORSE", "SHORT_HORSE"}) for buff in me.get("buffs") or [])

    def _speed_factor(self, me: Dict[str, Any]) -> float:
        speed = 1.0
        for buff in me.get("buffs") or []:
            btype = buff.get("type")
            if btype == "RUSH_SPEED":
                speed = max(speed, 1.3)
            elif btype == "FAST_HORSE":
                speed = max(speed, 1.2)
            elif btype == "SHORT_HORSE":
                speed = max(speed, 1.15)
        return speed

    def _window_card_action(
        self,
        inquire: Dict[str, Any],
        me: Dict[str, Any],
        enemy: Optional[Dict[str, Any]],
    ) -> Optional[Dict[str, Any]]:
        contests = inquire.get("contests") or []
        for contest in contests:
            if not self._contest_includes_me(contest):
                continue
            contest_id = str(contest.get("contestId"))
            card = self._choose_window_card(contest, me, enemy)
            return action("WINDOW_CARD", contestId=contest_id, card=card)
        return None

    def _contest_includes_me(self, contest: Dict[str, Any]) -> bool:
        participant_ids = {
            int(part.get("playerId") or 0)
            for part in contest.get("participants") or []
        }
        for key in ("redPlayerId", "bluePlayerId", "initiatorPlayerId", "defenderPlayerId"):
            if contest.get(key) is not None:
                participant_ids.add(int(contest.get(key) or 0))
        return self.player_id in participant_ids

    def _choose_window_card(
        self,
        contest: Dict[str, Any],
        me: Dict[str, Any],
        enemy: Optional[Dict[str, Any]],
    ) -> str:
        contest_id = str(contest.get("contestId"))
        history = self.memory.contest_cards.get(contest_id, [])
        enemy_last = None
        if history:
            red_card, blue_card = history[-1]
            enemy_last = blue_card if self.team_id == "RED" else red_card

        available = self._available_cards(me)
        s02_card = self._s02_opening_window_card(contest, available, enemy)
        if s02_card:
            return s02_card
        if enemy_last and enemy_last != "ABSTAIN":
            counters = [card for card in available if enemy_last in CARD_BEATS.get(card, set())]
            if counters:
                return min(counters, key=self._card_cost_rank)

        ctype = str(contest.get("contestType") or "")
        if ctype == "GATE":
            gate_card = self._gate_card(available, contest, history)
            if gate_card:
                return gate_card
        if ctype in {"OBSTACLE", "PASS", "DOCK"}:
            progress_card = self._progress_window_card(available, contest, history)
            if progress_card:
                return progress_card
        if ctype == "TASK" and self._is_preferred_task_node(str(contest.get("targetNodeId") or "")):
            task_card = self._task_window_card(available, contest, history)
            if task_card:
                return task_card
        critical = ctype == "TASK" and self._raw_task_score(me) >= 80
        if critical and enemy:
            enemy_cards = self._available_cards(enemy)
            best = self._best_expected_card(available, enemy_cards)
            if best:
                return best

        # Server loophole: valid cards do not beat ABSTAIN. A zero-cost draw is
        # usually superior to spending scarce window resources blindly.
        return "ABSTAIN"

    def _s02_opening_window_card(
        self,
        contest: Dict[str, Any],
        available: List[str],
        enemy: Optional[Dict[str, Any]],
    ) -> Optional[str]:
        if (
            str(contest.get("contestType") or "") != "DOCK"
            or str(contest.get("targetNodeId") or "") != "S02"
            or int(contest.get("round") or contest.get("startRound") or 0) > 80
        ):
            return None
        contest_id = str(contest.get("contestId"))
        history = self.memory.contest_cards.get(contest_id, [])
        if history:
            red_card, blue_card = history[-1]
            enemy_last = blue_card if self.team_id == "RED" else red_card
            if enemy_last and enemy_last != "ABSTAIN":
                counters = [card for card in available if enemy_last in CARD_BEATS.get(card, set())]
                if counters:
                    return min(counters, key=self._card_cost_rank)
            if self._looks_like_self_play_enemy(enemy) and red_card == blue_card == "XIAN_GONG" and "XIAN_GONG" in available:
                return "XIAN_GONG"
            if red_card == blue_card == "XIAN_GONG" and "BING_ZHENG" in available:
                return "BING_ZHENG"
        if self._looks_like_fixed_strategy_enemy(enemy) and "BING_ZHENG" in available:
            return "BING_ZHENG"
        if "XIAN_GONG" in available:
            return "XIAN_GONG"
        if "BING_ZHENG" in available:
            return "BING_ZHENG"
        return None

    def _looks_like_fixed_strategy_enemy(self, enemy: Optional[Dict[str, Any]]) -> bool:
        if not enemy:
            return False
        name = str(enemy.get("playerName") or enemy.get("name") or "").lower()
        return name.startswith("fixed_")

    def _looks_like_self_play_enemy(self, enemy: Optional[Dict[str, Any]]) -> bool:
        if not enemy:
            return False
        name = str(enemy.get("playerName") or enemy.get("name") or "").lower()
        return "adaptive" in name or "champion" in name or name.startswith("fixed_")

    def _gate_card(
        self,
        available: List[str],
        contest: Dict[str, Any],
        history: List[Tuple[str, str]],
    ) -> Optional[str]:
        return self._progress_window_card(available, contest, history)

    def _task_window_card(
        self,
        available: List[str],
        contest: Dict[str, Any],
        history: List[Tuple[str, str]],
    ) -> Optional[str]:
        if not history and "XIAN_GONG" in available:
            return "XIAN_GONG"
        return self._progress_window_card(available, contest, history)

    def _progress_window_card(
        self,
        available: List[str],
        contest: Dict[str, Any],
        history: List[Tuple[str, str]],
    ) -> Optional[str]:
        candidates = [card for card in ("BING_ZHENG", "XIAN_GONG", "YAN_DIE", "QIANG_XING") if card in available]
        if not candidates:
            return None
        # Required progress windows should not use the ABSTAIN draw denial trick.
        # Offset by player id to avoid mirror-agent ties.
        round_index = int(contest.get("roundIndex") or len(history) + 1)
        return candidates[(self.player_id + round_index + len(history)) % len(candidates)]

    def _available_cards(self, player: Dict[str, Any]) -> List[str]:
        cards = ["ABSTAIN"]
        resources = player.get("resources") or {}
        buffs = player.get("buffs") or []
        if int(player.get("guardActionPoint") or 0) > 0:
            cards.append("BING_ZHENG")
        if any(buff.get("type") in {"FAST_HORSE", "SHORT_HORSE", "RUSH_SPEED"} for buff in buffs):
            cards.append("QIANG_XING")
        elif int(resources.get("FAST_HORSE") or 0) > 0 or int(resources.get("SHORT_HORSE") or 0) > 0:
            cards.append("QIANG_XING")
        if int(resources.get("PASS_TOKEN") or 0) > 0 or int(resources.get("OFFICIAL_PERMIT") or 0) > 0:
            cards.append("YAN_DIE")
        if float(player.get("freshness") or 0) >= 80.0 and int(player.get("goodFruit") or 0) > 0:
            cards.append("XIAN_GONG")
        return cards

    def _best_expected_card(self, available: List[str], enemy_cards: List[str]) -> Optional[str]:
        candidates = [card for card in available if card != "ABSTAIN"]
        if not candidates:
            return None
        best_card = None
        best_score = -10**9
        for card in candidates:
            score = 0.0
            for enemy in enemy_cards:
                score += self._card_payoff(card, enemy)
            score /= max(1, len(enemy_cards))
            score -= self._card_cost_rank(card) * 0.05
            if score > best_score:
                best_score = score
                best_card = card
        return best_card

    def _card_payoff(self, a: str, b: str) -> int:
        if a == b:
            return 0
        if b in CARD_BEATS.get(a, set()):
            return 1
        if a in CARD_BEATS.get(b, set()):
            return -1
        return 0

    def _card_cost_rank(self, card: str) -> int:
        return {
            "ABSTAIN": 0,
            "XIAN_GONG": 1,
            "BING_ZHENG": 2,
            "YAN_DIE": 3,
            "QIANG_XING": 4,
        }.get(card, 9)

    def _squad_action(self, inquire: Dict[str, Any], me: Dict[str, Any]) -> Optional[Dict[str, Any]]:
        if int(me.get("squadAvailable") or 0) <= 0:
            return None
        if str(inquire.get("phase") or "NORMAL") == "RUSH":
            return None
        if str(me.get("state") or "") == "RESTING":
            return None

        round_no = int(inquire.get("round") or 0)
        targets = self._scout_targets(inquire, me)
        for node_id, eta, value in targets:
            if self._has_active_or_inflight_scout(node_id, round_no):
                continue
            delay = self._squad_delay(me, node_id, inquire)
            # Dispatch so the marker lands before arrival and stays alive.
            if eta < delay:
                continue
            if eta > delay + 45:
                continue
            self.memory.scout_inflight[node_id] = round_no + delay
            self.memory.last_target_reason = f"squad-scout:{node_id}"
            return action("SQUAD_SCOUT", targetNodeId=node_id)
        return None

    def _scout_targets(self, inquire: Dict[str, Any], me: Dict[str, Any]) -> List[Tuple[str, int, float]]:
        current = str(me.get("currentNodeId") or "")
        weather = inquire.get("weather") or {}
        speed = self._speed_factor(me)
        raw = self._raw_task_score(me)
        candidates: Dict[str, float] = {}

        # Known required process nodes on the main scoring corridor.
        for node_id in ["S02", "S04", "S05", "S11", "S13", self.graph.gate_node]:
            if node_id in self.graph.nodes:
                candidates[node_id] = max(candidates.get(node_id, 0.0), 20.0)

        for task in self._active_tasks(inquire):
            node_id = str(task.get("targetNodeId") or task.get("nodeId"))
            value = 24.0
            if self._is_preferred_task_node(node_id):
                value += 10.0
            if raw < CHAMPION_TASK_SCORE:
                value += 8.0
            candidates[node_id] = max(candidates.get(node_id, 0.0), value)

        # If holding INTEL, leave squad manpower for other nodes; INTEL can mark
        # the highest-value one instantly.
        if int((me.get("resources") or {}).get("INTEL") or 0) > 0:
            candidates[self.graph.gate_node] = candidates.get(self.graph.gate_node, 0.0) + 8.0

        result: List[Tuple[str, int, float]] = []
        for node_id, value in candidates.items():
            if not node_id or node_id not in self.graph.nodes or node_id == current:
                continue
            eta, _ = self.graph.shortest_path(current, {node_id}, weather, speed=speed)
            if eta >= 10**8:
                continue
            result.append((node_id, eta, value - eta * 0.03))
        result.sort(key=lambda item: item[2], reverse=True)
        return result

    def _has_active_or_inflight_scout(self, node_id: str, round_no: int) -> bool:
        expire = self.memory.scout_seen.get(node_id, 0)
        if expire >= round_no:
            return True
        complete = self.memory.scout_inflight.get(node_id, 0)
        return complete >= round_no

    def _squad_delay(self, me: Dict[str, Any], target_node_id: str, inquire: Dict[str, Any]) -> int:
        current = self.graph.nodes.get(str(me.get("currentNodeId") or ""))
        target = self.graph.nodes.get(target_node_id)
        if not current or not target:
            return 15
        distance = max(abs(current.x - target.x), abs(current.y - target.y))
        delay = max(3, int(math.ceil(distance / 3.0)))
        for event in (inquire.get("weather") or {}).get("active", []) or []:
            if event.get("type") == "MOUNTAIN_FOG":
                delay += 2
        return min(15, delay)

    def _main_action(
        self,
        inquire: Dict[str, Any],
        me: Dict[str, Any],
        enemy: Optional[Dict[str, Any]],
    ) -> Optional[Dict[str, Any]]:
        if me.get("delivered") or me.get("retired"):
            self.memory.last_target_reason = "delivered-or-retired"
            return None

        if self._is_busy(me):
            self.memory.last_target_reason = "busy-heartbeat"
            return None

        current = str(me.get("currentNodeId") or "")
        if not current:
            return None
        delivery_pressure = self._delivery_pressure(inquire, me)

        if me.get("routeEdgeId") and me.get("nextNodeId"):
            guard_action = self._guard_break_action(inquire, me, str(me.get("nextNodeId")), delivery_pressure)
            if guard_action:
                return guard_action
            # Empty heartbeat continues movement. If a previous active WAIT left
            # us in WAITING, restarting MOVE is safer.
            if str(me.get("state") or "") == "WAITING":
                self.memory.last_target_reason = "resume-paused-move"
                return action("MOVE", targetNodeId=me.get("nextNodeId"))
            self.memory.last_target_reason = "moving-heartbeat"
            return None

        if self._should_force_water_after_s02_loss(inquire, me, enemy):
            self.memory.forced_route_profile = "water"

        milestone_task = self._safe_current_milestone_task(inquire, me)
        if milestone_task:
            self.memory.last_target_reason = f"current-milestone-task:{milestone_task.get('taskId')}"
            return action("CLAIM_TASK", taskId=milestone_task.get("taskId"))

        priority_resource = self._priority_resource_before_task(inquire, me, enemy)
        if priority_resource:
            if self._should_yield_resource_claim(me, enemy, current):
                self.memory.last_target_reason = f"yield-priority-resource:{priority_resource}"
                return None
            self.memory.last_target_reason = f"claim-priority-resource:{priority_resource}"
            return action("CLAIM_RESOURCE", targetNodeId=current, resourceType=priority_resource)

        if not delivery_pressure:
            pre_process_task = self._task_at_current(inquire, me)
            if pre_process_task and self._should_claim_before_required_process(pre_process_task, current, me):
                self.memory.last_target_reason = f"pre-process-task:{pre_process_task.get('taskId')}"
                return action("CLAIM_TASK", taskId=pre_process_task.get("taskId"))

        node_process = self.graph.node_process_type(current)
        if node_process in PROCESS_TYPES and current not in self.memory.processed_visits:
            if self._should_backoff_public_process(inquire, current, node_process):
                self.memory.last_target_reason = f"backoff-process-conflict:{node_process}"
                return None
            if self._should_yield_public_process(me, enemy, current, node_process):
                self.memory.last_target_reason = f"yield-process:{node_process}"
                return None
            self.memory.last_target_reason = f"required-process:{node_process}"
            return action("dock" if node_process == "BOARD" else "PROCESS", targetNodeId=current)

        if self.graph.is_gate(current) and not me.get("verified"):
            if str(inquire.get("phase") or "") == "RUSH":
                self.memory.last_target_reason = "verify-gate"
                rush_tactic = "BREAK_ORDER" if int(me.get("rushTacticUsedCount") or 0) == 0 else None
                return action("VERIFY_GATE", targetNodeId=current, rushTactic=rush_tactic)
            self.memory.last_target_reason = "wait-for-rush-at-gate"
            return None

        if self.graph.is_terminal(current):
            if me.get("verified"):
                self.memory.last_target_reason = "deliver"
                return action("DELIVER")
            self.memory.last_target_reason = "terminal-needs-reverify"
            return action("MOVE", targetNodeId=self.graph.gate_node)

        resource_use = self._resource_use_action(inquire, me)
        if resource_use:
            return resource_use

        task_here = None if delivery_pressure else self._task_at_current(inquire, me)
        if task_here:
            self.memory.last_target_reason = f"claim-task:{task_here.get('taskId')}"
            return action("CLAIM_TASK", taskId=task_here.get("taskId"))

        resource_here = self._resource_at_current(inquire, me)
        if resource_here:
            if self._should_yield_resource_claim(me, enemy, current):
                self.memory.last_target_reason = f"yield-resource:{resource_here}"
                return None
            self.memory.last_target_reason = f"claim-resource:{resource_here}"
            return action("CLAIM_RESOURCE", targetNodeId=current, resourceType=resource_here)

        obstacle_action = None if delivery_pressure else self._obstacle_action(inquire, me)
        if obstacle_action:
            return obstacle_action

        if self._should_rush_protect(inquire, me):
            self.memory.last_target_reason = "rush-protect"
            return action("RUSH_PROTECT")

        target = self._choose_target(inquire, me, enemy)
        if target is None:
            self.memory.last_target_reason = "idle"
            return None
        if target.node_id == current:
            self.memory.last_target_reason = f"target-current:{target.reason}"
            return None
        return self._move_towards(inquire, me, target)

    def _should_claim_before_required_process(
        self,
        task: Dict[str, Any],
        current: str,
        me: Dict[str, Any],
    ) -> bool:
        if not self._is_preferred_task_node(current):
            return False
        if self._raw_task_score(me) >= TASK_FIRST_SCORE:
            return False
        target = str(task.get("targetNodeId") or task.get("nodeId"))
        if target != current:
            return False
        process_type = str(task.get("processType") or "")
        if process_type in {"PASS_NODE", "STATION_PROCESS"}:
            return True
        template_id = str(task.get("templateId") or task.get("taskTemplateId") or "")
        return template_id == "T06" or (process_type == "CLAIM_TASK" and int(task.get("score") or 0) >= 30)

    def _should_force_water_after_s02_loss(
        self,
        inquire: Dict[str, Any],
        me: Dict[str, Any],
        enemy: Optional[Dict[str, Any]],
    ) -> bool:
        if self.route_profile != "adaptive":
            return False
        if self.memory.forced_route_profile not in {None, "official_road"}:
            return False
        round_no = int(inquire.get("round") or 0)
        if not self.memory.s02_process_blocked_round or round_no > 90:
            return False
        if self._raw_task_score(me) > 0 or str(me.get("currentNodeId") or "") != "S02":
            return False
        return bool(enemy and str(enemy.get("currentNodeId") or "") in {"S03", "S04"})

    def _adjust_profile_from_live_state(self, inquire: Dict[str, Any], me: Dict[str, Any]) -> None:
        if self.route_profile != "adaptive":
            return
        active_profile = self._active_route_profile_name()
        round_no = int(inquire.get("round") or 0)
        current = str(me.get("currentNodeId") or "")
        raw = self._raw_task_score(me)
        if (
            active_profile == "mountain"
            and raw == 0
            and current == self.graph.start_node
            and not me.get("routeEdgeId")
            and round_no >= 20
        ):
            self.memory.forced_route_profile = "official_road"
            return
        enemy = self._enemy(inquire)
        if (
            active_profile == "mountain"
            and not self.memory.route_plan_locked
            and raw == 0
            and round_no <= 170
            and enemy
            and str(enemy.get("currentNodeId") or "") == "S04"
            and str(enemy.get("nextNodeId") or "") == "S07"
        ):
            self.memory.forced_route_profile = "official_road"

    def _choose_opening_profile_from_rules(self) -> None:
        if self.route_profile != "adaptive" or self.memory.forced_route_profile:
            return
        # Latest servers publish task refreshes from the rule plan, but the
        # concrete target can still be shifted by occupancy/fairness filters.
        # Keep adaptive unlocked until the first inquire frame exposes the
        # actual task nodes, then let task value/ETA choose the lane.
        return

    def _choose_opening_profile_from_visible_plan(
        self,
        inquire: Dict[str, Any],
        me: Dict[str, Any],
        enemy: Optional[Dict[str, Any]],
    ) -> None:
        if self.route_profile != "adaptive" or self.memory.forced_route_profile:
            return
        round_no = int(inquire.get("round") or 0)
        current = str(me.get("currentNodeId") or "")
        if round_no > 18 or current != self.graph.start_node or me.get("routeEdgeId"):
            return
        if self._raw_task_score(me) > 0:
            return
        scores = {
            profile: self._opening_profile_score(profile, inquire, me, enemy)
            for profile in ("official_road", "water", "branch", "mountain")
        }
        best_profile, best_score = max(scores.items(), key=lambda item: item[1])
        second_score = max(score for profile, score in scores.items() if profile != best_profile)
        if best_score >= second_score + 18.0:
            self.memory.forced_route_profile = best_profile
            self.memory.route_plan_locked = True

    def _opening_profile_score(
        self,
        profile: str,
        inquire: Dict[str, Any],
        me: Dict[str, Any],
        enemy: Optional[Dict[str, Any]],
    ) -> float:
        path = [str(node_id) for node_id in ROUTE_PROFILES[profile]["path"]]
        if not path:
            return -10**9
        weather = inquire.get("weather") or {}
        speed = self._speed_factor(me)
        route_rounds = self._path_rounds(path, weather, speed)
        if route_rounds >= 10**8:
            return -10**9

        score = 240.0 - route_rounds * 0.09
        profile_nodes = set(path)
        profile_buckets = ROUTE_PROFILE_BUCKETS.get(profile, set())
        visible_task_raw = 0
        for task in self._active_tasks(inquire):
            target = str(task.get("targetNodeId") or task.get("nodeId"))
            task_score = int(task.get("score") or 0)
            bucket = str(task.get("routeBucket") or "").upper()
            if target in profile_nodes:
                visible_task_raw += task_score
                score += task_score * 2.4
                if bucket in profile_buckets:
                    score += 18.0
                if self._task_start_intersects_profile(task, profile_nodes):
                    score += 12.0
            elif self._task_start_intersects_profile(task, profile_nodes):
                visible_task_raw += task_score
                score += task_score * 1.4
                if bucket in profile_buckets:
                    score += 10.0

        score += self._score_with_task_milestones(min(180, visible_task_raw)) * 0.28
        score += self._opening_contention_adjustment(profile, path, inquire, me, enemy)
        return score

    def _path_rounds(self, path: Sequence[str], weather: Dict[str, Any], speed: float = 1.0) -> int:
        total = 0
        for start, end in zip(path, path[1:]):
            edge = self.graph.edge_between(start, end)
            if not edge:
                return 10**9
            total += self.graph.travel_rounds(edge, weather, speed=speed)
        return total

    def _task_start_intersects_profile(self, task: Dict[str, Any], profile_nodes: Set[str]) -> bool:
        return bool(self._task_start_nodes(task) & profile_nodes)

    def _opening_contention_adjustment(
        self,
        profile: str,
        path: Sequence[str],
        inquire: Dict[str, Any],
        me: Dict[str, Any],
        enemy: Optional[Dict[str, Any]],
    ) -> float:
        adjustment = 0.0
        enemy_name = str((enemy or {}).get("playerName") or (enemy or {}).get("name") or "").lower()
        fixed_branch_enemy = enemy_name.startswith("fixed_")
        if fixed_branch_enemy:
            if len(path) > 1 and path[1] == "S02":
                adjustment -= 35.0
            if "S04" in path:
                adjustment -= 20.0
            if profile == "mountain":
                adjustment += 22.0
                for task in self._active_tasks(inquire):
                    target = str(task.get("targetNodeId") or task.get("nodeId"))
                    process_type = str(task.get("processType") or "")
                    if target in {"S06", "S08", "S10"} and int(task.get("score") or 0) >= 30:
                        adjustment += 18.0
                    if target == "S08" and process_type == "CLEAR_OBSTACLE":
                        adjustment += 16.0
        return adjustment

    def _safe_current_milestone_task(self, inquire: Dict[str, Any], me: Dict[str, Any]) -> Optional[Dict[str, Any]]:
        current = str(me.get("currentNodeId") or "")
        raw = self._raw_task_score(me)
        if raw >= CHAMPION_TASK_SCORE or not self._is_preferred_task_node(current):
            return None
        round_no = int(inquire.get("round") or 0)
        candidates = []
        for task in self._active_tasks(inquire):
            if not self._task_can_start_from(task, current):
                continue
            if not self._task_requirements_met(task, me, inquire):
                continue
            score = int(task.get("score") or 0)
            process_type = str(task.get("processType") or "")
            crosses_champion_milestone = raw + score >= CHAMPION_TASK_SCORE
            safe_on_route_bonus = (
                raw >= TASK_FIRST_SCORE
                and score >= 15
                and process_type in {"PASS_NODE", "STATION_PROCESS", "CLAIM_TASK"}
            )
            if not crosses_champion_milestone and not safe_on_route_bonus:
                continue
            process_round = int(task.get("processRound") or 4)
            remain = int(task.get("remainRound") or 999)
            if remain and process_round > remain + 2:
                continue
            finish_round = round_no + process_round
            eta_after = self._remaining_delivery_eta_from(current, inquire, me)
            delivery_margin = 16 if crosses_champion_milestone else 40
            if finish_round + eta_after + delivery_margin > self.duration_round:
                continue
            candidates.append(task)
        if not candidates:
            return None
        candidates.sort(key=lambda task: self._task_value(task, me, 0, inquire), reverse=True)
        return candidates[0]

    def _resource_use_action(self, inquire: Dict[str, Any], me: Dict[str, Any]) -> Optional[Dict[str, Any]]:
        resources = me.get("resources") or {}
        current = str(me.get("currentNodeId") or "")
        raw = self._raw_task_score(me)
        delivery_pressure = self._delivery_pressure(inquire, me)

        if (
            int(resources.get("ICE_BOX") or 0) > 0
            and 0 < float(me.get("freshness") or 0) <= 82.0
            and not self._should_delay_ice_box_for_task_tempo(inquire, me)
        ):
            self.memory.last_target_reason = "use-ice-box"
            return action("USE_RESOURCE", resourceType="ICE_BOX")

        if self._resource_task_at_current(inquire, me):
            return None

        if int(resources.get("FAST_HORSE") or 0) > 0 and not self._has_horse_buff(me):
            if self._route_blocked_by_adjacent_obstacle(inquire, me):
                return None
            if raw < CHAMPION_TASK_SCORE or self._remaining_delivery_eta(inquire, me) >= 24:
                self.memory.last_target_reason = "use-fast-horse"
                return action("USE_RESOURCE", resourceType="FAST_HORSE")

        if int(resources.get("SHORT_HORSE") or 0) > 0 and not self._has_horse_buff(me):
            if self._route_blocked_by_adjacent_obstacle(inquire, me):
                return None
            if raw < CHAMPION_TASK_SCORE or self._remaining_delivery_eta(inquire, me) >= 20:
                self.memory.last_target_reason = "use-short-horse"
                return action("USE_RESOURCE", resourceType="SHORT_HORSE")

        return None

    def _route_blocked_by_adjacent_obstacle(self, inquire: Dict[str, Any], me: Dict[str, Any]) -> bool:
        current = str(me.get("currentNodeId") or "")
        if not current or self.graph.is_terminal(current):
            return False
        path = self._route_profile_path()
        next_node = ""
        if current in path:
            index = path.index(current)
            if index < len(path) - 1:
                next_node = path[index + 1]
        if not next_node:
            target = self._route_profile_target(inquire, me)
            if target and self.graph.edge_between(current, target.node_id):
                next_node = target.node_id
        if not next_node or not self.graph.edge_between(current, next_node):
            return False
        node = self._node_state(inquire, next_node)
        if not truthy(node.get("hasObstacle")):
            return False
        return int(me.get("goodFruit") or 0) > 20

    def _should_delay_ice_box_for_task_tempo(self, inquire: Dict[str, Any], me: Dict[str, Any]) -> bool:
        raw = self._raw_task_score(me)
        if raw >= TASK_FIRST_SCORE:
            return False
        current = str(me.get("currentNodeId") or "")
        weather = inquire.get("weather") or {}
        speed = self._speed_factor(me)
        for task in self._active_tasks(inquire):
            node_id = str(task.get("targetNodeId") or task.get("nodeId"))
            if not self._route_profile_allows_node(node_id):
                continue
            if not self._task_candidate_allowed(task, me, 0, inquire):
                continue
            score = int(task.get("score") or 0)
            if raw + score < 60:
                continue
            eta, _path = self.graph.shortest_path(current, self._task_start_nodes(task), weather, self._avoid_water_soon(inquire), speed=speed)
            if eta <= 60:
                return True
        return False

    def _priority_resource_before_task(
        self,
        inquire: Dict[str, Any],
        me: Dict[str, Any],
        enemy: Optional[Dict[str, Any]],
    ) -> Optional[str]:
        current = str(me.get("currentNodeId") or "")
        if current not in {"S07", "S09"}:
            return None
        if self._delivery_pressure(inquire, me):
            return None
        held = me.get("resources") or {}
        if self._has_horse_buff(me) or int(held.get("FAST_HORSE") or 0) > 0 or int(held.get("SHORT_HORSE") or 0) > 0:
            return None
        node = self._node_state(inquire, current)
        stock = node.get("resourceStock") or {}
        if int(stock.get("FAST_HORSE") or 0) <= 0:
            return None
        return "FAST_HORSE"

    def _resource_task_at_current(self, inquire: Dict[str, Any], me: Dict[str, Any]) -> Optional[Dict[str, Any]]:
        current = str(me.get("currentNodeId") or "")
        resources = me.get("resources") or {}
        for task in self._active_tasks(inquire):
            target = str(task.get("targetNodeId") or task.get("nodeId"))
            if target != current or not self._task_can_start_from(task, current):
                continue
            template = self.task_templates.get(str(task.get("templateId") or task.get("taskTemplateId"))) or {}
            required = template.get("requiredResourceTypes") or []
            if required and any(int(resources.get(resource) or 0) > 0 for resource in required):
                if self._task_candidate_allowed(task, me, 0, inquire):
                    return task
        return None

    def _should_backoff_public_process(self, inquire: Dict[str, Any], node_id: str, process_type: str) -> bool:
        round_no = int(inquire.get("round") or 0)
        until = self.memory.process_backoff_until.get((node_id, process_type), 0)
        return until >= round_no

    def _should_yield_public_process(
        self,
        me: Dict[str, Any],
        enemy: Optional[Dict[str, Any]],
        node_id: str,
        process_type: str,
    ) -> bool:
        if not enemy or enemy.get("delivered") or enemy.get("retired"):
            return False
        if str(enemy.get("currentNodeId") or "") != node_id:
            return False
        if (
            node_id == "S02"
            and process_type == "TRANSFER"
            and self.memory.s02_abstain_yield_until > 0
            and self.memory.s02_abstain_yield_until >= self.memory.last_round
        ):
            return True
        enemy_process = enemy.get("currentProcess") or {}
        if enemy_process:
            same_target = str(enemy_process.get("targetNodeId") or "") == node_id
            same_type = str(enemy_process.get("processType") or enemy_process.get("action") or "")
            if same_target and (process_type in same_type or same_type in {process_type, "PROCESS"}):
                return True
        return False

    def _should_yield_resource_claim(
        self,
        me: Dict[str, Any],
        enemy: Optional[Dict[str, Any]],
        node_id: str,
    ) -> bool:
        if not enemy or enemy.get("delivered") or enemy.get("retired"):
            return False
        if str(enemy.get("currentNodeId") or "") != node_id:
            return False
        enemy_process = enemy.get("currentProcess") or {}
        if enemy_process:
            same_target = str(enemy_process.get("targetNodeId") or "") == node_id
            action_name = str(enemy_process.get("action") or enemy_process.get("processType") or "")
            if same_target and "CLAIM_RESOURCE" in action_name:
                return True
        return False

    def _intel_target(self, inquire: Dict[str, Any], me: Dict[str, Any]) -> Optional[str]:
        round_no = int(inquire.get("round") or 0)
        raw = self._raw_task_score(me)
        candidates = self._scout_targets(inquire, me)
        for node_id, eta, _value in candidates:
            if raw < CHAMPION_TASK_SCORE and node_id == self.graph.gate_node:
                continue
            if eta <= 45 and not self._has_active_or_inflight_scout(node_id, round_no):
                return node_id
        for node_id in [self.graph.gate_node, "S13", "S11", "S07", "S09"]:
            if node_id in self.graph.nodes and not self._has_active_or_inflight_scout(node_id, round_no):
                return node_id
        return None

    def _task_at_current(self, inquire: Dict[str, Any], me: Dict[str, Any]) -> Optional[Dict[str, Any]]:
        current = str(me.get("currentNodeId") or "")
        candidates = []
        for task in self._active_tasks(inquire):
            if not self._task_candidate_allowed(task, me, 0, inquire):
                continue
            if self._task_can_start_from(task, current) and self._task_requirements_met(task, me, inquire):
                candidates.append(task)
        if not candidates:
            return None
        candidates.sort(key=lambda task: self._task_value(task, me, 0, inquire), reverse=True)
        return candidates[0]

    def _task_can_start_from(self, task: Dict[str, Any], node_id: str) -> bool:
        target = str(task.get("targetNodeId") or task.get("nodeId"))
        if target == node_id:
            return True
        process_type = str(task.get("processType") or task.get("taskType") or "")
        return process_type == "CLEAR_OBSTACLE" and self.graph.edge_between(node_id, target) is not None

    def _task_requirements_met(self, task: Dict[str, Any], me: Dict[str, Any], inquire: Dict[str, Any]) -> bool:
        template = self.task_templates.get(str(task.get("templateId") or task.get("taskTemplateId"))) or {}
        required_freshness = float(template.get("requiredFreshness") or 0)
        if required_freshness and float(me.get("freshness") or 0) < required_freshness:
            return False
        required_resources = template.get("requiredResourceTypes") or []
        if required_resources:
            if not any(self._resource_requirement_satisfied(resource, me, inquire) for resource in required_resources):
                return False
        process_type = str(task.get("processType") or "")
        if process_type == "CLEAR_OBSTACLE":
            node = self._node_state(inquire, str(task.get("targetNodeId") or task.get("nodeId")))
            if not truthy(node.get("hasObstacle")):
                return False
        return True

    def _task_candidate_allowed(
        self,
        task: Dict[str, Any],
        me: Dict[str, Any],
        eta: int,
        inquire: Dict[str, Any],
    ) -> bool:
        process_type = str(task.get("processType") or "")
        target = str(task.get("targetNodeId") or task.get("nodeId"))
        raw = self._raw_task_score(me)
        score = int(task.get("score") or 20)
        raw_after = min(180, raw + score)
        round_no = int(inquire.get("round") or 0)
        if process_type == "CLEAR_OBSTACLE" and target in {"S06", "S08"}:
            finish_round = round_no + eta + int(task.get("processRound") or 6)
            route_clear_task = self._is_preferred_task_node(target) and self._active_route_profile_name() == "mountain"
            if (target in HIGH_VALUE_CLEAR_TASKS or route_clear_task) and score >= 30 and raw < TASK_FIRST_SCORE:
                current = str(me.get("currentNodeId") or "")
                if raw <= 0 and current not in {"S06", "S08"}:
                    return False
                remain = int(task.get("remainRound") or 999)
                return finish_round <= round_no + remain + 4 and finish_round <= 430
            reaches_key_milestone = (
                raw < 60 <= raw_after or raw < TASK_FIRST_SCORE <= raw_after or raw < CHAMPION_TASK_SCORE <= raw_after
            )
            if not reaches_key_milestone:
                return False
            if finish_round > 360:
                return False
        template_id = str(task.get("templateId") or task.get("taskTemplateId") or "")
        if target in {"S04", "S05"}:
            if process_type in {"WIN_HORSE_WINDOW", "WIN_DOCK_WINDOW"}:
                return False
            if template_id == "T08" and str(me.get("currentNodeId") or "") not in {"S04", "S05"}:
                return self._active_route_profile_name() in {"water", "branch"}
        return True

    def _task_value(self, task: Dict[str, Any], me: Dict[str, Any], eta: int, inquire: Dict[str, Any]) -> float:
        score = int(task.get("score") or 20)
        raw_before = self._raw_task_score(me)
        raw_after = min(180, raw_before + score)
        marginal = self._score_with_task_milestones(raw_after) - self._score_with_task_milestones(raw_before)
        unlock = 0.0
        if raw_before < 60 <= raw_after:
            unlock += 35.0
        if raw_before < 90 <= raw_after:
            unlock += 115.0
        if raw_before < 110 <= raw_after:
            unlock += 55.0
        if raw_before < TASK_FIRST_SCORE:
            unlock += 34.0
        elif raw_before < CHAMPION_TASK_SCORE:
            unlock += 20.0
        remain = int(task.get("remainRound") or 999)
        urgency = 12.0 if remain < eta + int(task.get("processRound") or 4) + 15 else 0.0
        target = str(task.get("targetNodeId") or task.get("nodeId"))
        route_bonus = 0.0
        preferred_node = self._is_preferred_task_node(target)
        bucket = str(task.get("routeBucket") or "").upper()
        active_profile = self._active_route_profile_name()
        if preferred_node:
            route_bonus += 22.0
        if bucket and bucket in ROUTE_PROFILE_BUCKETS.get(active_profile, set()):
            route_bonus += 12.0
        if target in {"S07", "S09", "S13"}:
            route_bonus += 8.0
        if raw_before < TASK_FIRST_SCORE and target in {"S10", "S11"} and score >= 30:
            route_bonus += 95.0
        elif raw_before < TASK_FIRST_SCORE and target in {"S10", "S11"} and score >= 15:
            route_bonus += 34.0
        process_type = str(task.get("processType") or "")
        template_id = str(task.get("templateId") or task.get("taskTemplateId") or "")
        if template_id == "T06" or process_type in {"WIN_HORSE_WINDOW", "CLAIM_TASK"} and score >= 30:
            if target in {"S07", "S09"} or preferred_node:
                route_bonus += 42.0
        if template_id == "T08" and active_profile not in {"water", "branch"}:
            route_bonus -= 70.0
        if process_type == "CLEAR_OBSTACLE":
            if (target in HIGH_VALUE_CLEAR_TASKS or preferred_node) and score >= 30:
                route_bonus += 14.0
            elif target in {"S06", "S08"}:
                route_bonus -= 55.0
            elif target not in CORE_TASK_ROUTE:
                route_bonus -= 20.0
        return marginal + unlock + urgency + route_bonus - eta * 0.10

    def _score_with_task_milestones(self, raw: int) -> int:
        result = max(0, raw)
        for threshold, bonus in TASK_MILESTONES:
            if raw >= threshold:
                result += bonus
        return min(180, result)

    def _raw_task_score(self, me: Dict[str, Any]) -> int:
        raw = int(me.get("taskScore") or 0)
        self.memory.task_score_peak = max(self.memory.task_score_peak, raw)
        return raw

    def _resource_at_current(self, inquire: Dict[str, Any], me: Dict[str, Any]) -> Optional[str]:
        current = str(me.get("currentNodeId") or "")
        round_no = int(inquire.get("round") or 0)
        node = self._node_state(inquire, current)
        stock = node.get("resourceStock") or {}
        held = me.get("resources") or {}
        delivery_pressure = self._delivery_pressure(inquire, me)
        priorities: List[Tuple[float, str]] = []
        for resource, count in stock.items():
            if int(count or 0) <= 0:
                continue
            if resource == "INTEL":
                continue
            if resource in {"PASS_TOKEN", "OFFICIAL_PERMIT"} and self._raw_task_score(me) < TASK_FIRST_SCORE:
                continue
            if resource in {"PASS_TOKEN", "OFFICIAL_PERMIT"} and (
                self._raw_task_score(me) >= TASK_FIRST_SCORE or int(held.get(resource) or 0) > 0
            ):
                continue
            if resource == "ICE_BOX" and not self._should_claim_ice_box_now(inquire, me, held, delivery_pressure):
                continue
            if delivery_pressure and resource not in {"ICE_BOX", "FAST_HORSE", "SHORT_HORSE"}:
                continue
            if self.memory.suppressed_resources.get((current, str(resource)), 0) >= round_no:
                continue
            if resource == "ICE_BOX" and float(me.get("freshness") or 0) > 95 and int(held.get(resource) or 0) > 0:
                continue
            if resource in {"FAST_HORSE", "SHORT_HORSE"} and (
                int(held.get("FAST_HORSE") or 0) > 0 or int(held.get("SHORT_HORSE") or 0) > 0
            ):
                continue
            if resource == "SHORT_HORSE" and current == "S08" and self._raw_task_score(me) >= TASK_FIRST_SCORE:
                continue
            priority = RESOURCE_PRIORITY.get(str(resource), 0.0)
            if priority > 0:
                priorities.append((priority, str(resource)))
        if not priorities:
            return None
        priorities.sort(reverse=True)
        return priorities[0][1]

    def _should_claim_ice_box_now(
        self,
        inquire: Dict[str, Any],
        me: Dict[str, Any],
        held: Dict[str, Any],
        delivery_pressure: bool,
    ) -> bool:
        freshness = float(me.get("freshness") or 0)
        if freshness <= 84:
            return True
        if int(held.get("ICE_BOX") or 0) > 0:
            return False
        if delivery_pressure:
            return False
        current = str(me.get("currentNodeId") or "")
        raw = self._raw_task_score(me)
        if current in {"S06", "S08"} and raw >= 60 and self._remaining_delivery_eta(inquire, me) >= 120:
            return True
        if current not in self._route_profile_nodes():
            return False
        if self._remaining_delivery_eta(inquire, me) < 70:
            return False
        if self._weather_forecast_within(inquire, "HOT", 70):
            return True
        return self._remaining_route_weather_forecast_within(inquire, me, "HEAVY_RAIN", 45)

    def _weather_forecast_within(self, inquire: Dict[str, Any], weather_type: str, rounds: int) -> bool:
        round_no = int(inquire.get("round") or 0)
        weather = inquire.get("weather") or {}
        for event in weather.get("active", []) or []:
            if event.get("type") == weather_type:
                return True
        for event in weather.get("forecast", []) or []:
            if event.get("type") != weather_type:
                continue
            start = int(event.get("startRound") or 9999)
            if 0 <= start - round_no <= rounds:
                return True
        return False

    def _remaining_route_weather_forecast_within(
        self,
        inquire: Dict[str, Any],
        me: Dict[str, Any],
        weather_type: str,
        rounds: int,
    ) -> bool:
        current = str(me.get("currentNodeId") or "")
        if not current:
            return False
        _eta, path = self.graph.shortest_path(current, set(self.graph.terminals), weather={})
        if len(path) < 2:
            return False
        round_no = int(inquire.get("round") or 0)
        weather = inquire.get("weather") or {}
        for event in (weather.get("active") or []) + (weather.get("forecast") or []):
            if event.get("type") != weather_type:
                continue
            start = int(event.get("startRound") or round_no)
            if start > round_no and start - round_no > rounds:
                continue
            if self.graph.route_has_weather(path, event):
                return True
        return False

    def _obstacle_action(self, inquire: Dict[str, Any], me: Dict[str, Any]) -> Optional[Dict[str, Any]]:
        current = str(me.get("currentNodeId") or "")
        for node_id in [current] + [n for n, _edge in self.graph.neighbors(current)]:
            node = self._node_state(inquire, node_id)
            if not truthy(node.get("hasObstacle")):
                continue
            task = self._clear_task_for_node(inquire, node_id)
            if task and self._task_candidate_allowed(task, me, 0, inquire) and self._task_requirements_met(task, me, inquire):
                self.memory.last_target_reason = f"claim-clear-task:{task.get('taskId')}"
                return action("CLAIM_TASK", taskId=task.get("taskId"))
            # Do not proactively clear arbitrary adjacent obstacles. A mirrored
            # opponent can turn that into a zero-progress obstacle window loop.
            # Route-blocking obstacles are handled inside _move_towards.
            if node_id == current and int(me.get("goodFruit") or 0) > 20:
                self.memory.last_target_reason = f"clear-obstacle:{node_id}"
                return action("CLEAR", targetNodeId=node_id)
        return None

    def _clear_task_for_node(self, inquire: Dict[str, Any], node_id: str) -> Optional[Dict[str, Any]]:
        for task in self._active_tasks(inquire):
            if str(task.get("targetNodeId") or task.get("nodeId")) == node_id:
                if str(task.get("processType") or "") == "CLEAR_OBSTACLE":
                    return task
        return None

    def _should_rush_protect(self, inquire: Dict[str, Any], me: Dict[str, Any]) -> bool:
        if str(inquire.get("phase") or "") != "RUSH":
            return False
        if int(me.get("rushTacticUsedCount") or 0) > 0:
            return False
        if float(me.get("freshness") or 0) > 55:
            return False
        if self.graph.is_gate(str(me.get("currentNodeId") or "")):
            return False
        return self._remaining_delivery_eta(inquire, me) > 20

    def _active_route_profile_name(self) -> str:
        return self.memory.forced_route_profile or self.route_profile

    def _preferred_task_nodes(self) -> Set[str]:
        active_profile = self._active_route_profile_name()
        return set(ROUTE_PROFILE_TASK_NODES.get(active_profile, CORE_TASK_ROUTE))

    def _is_preferred_task_node(self, node_id: str) -> bool:
        return node_id in self._preferred_task_nodes()

    def _route_profile_path(self) -> List[str]:
        active_profile = self._active_route_profile_name()
        profile = ROUTE_PROFILES.get(active_profile) or ROUTE_PROFILES["adaptive"]
        return [str(node_id) for node_id in profile.get("path", [])]

    def _route_profile_nodes(self) -> Set[str]:
        return set(self._route_profile_path())

    def _route_profile_allows_node(self, node_id: str) -> bool:
        path = self._route_profile_path()
        return not path or node_id in path

    def _route_profile_target(self, inquire: Dict[str, Any], me: Dict[str, Any]) -> Optional[TargetPlan]:
        path = self._route_profile_path()
        if not path:
            return None

        current = str(me.get("currentNodeId") or "")
        if not current:
            return None
        if self.graph.is_terminal(current):
            return None

        weather = inquire.get("weather") or {}
        speed = self._speed_factor(me)
        if current in path:
            index = path.index(current)
            if index >= len(path) - 1:
                return None
            next_node = path[index + 1]
            edge = self.graph.edge_between(current, next_node)
            eta = self.graph.travel_rounds(edge, weather, speed=speed) if edge else self.graph.route_distance(current, next_node)
            return TargetPlan(next_node, f"route:{self.route_profile}", 520.0, eta)

        candidates: List[TargetPlan] = []
        for node_id in path:
            eta, _path = self.graph.shortest_path(current, {node_id}, weather, self._avoid_water_soon(inquire), speed=speed)
            if eta < 10**8:
                candidates.append(TargetPlan(node_id, f"route:{self.route_profile}:rejoin", 470.0 - eta * 0.10, eta))
        if not candidates:
            return None
        candidates.sort(key=lambda plan: plan.value, reverse=True)
        return candidates[0]

    def _choose_target(
        self,
        inquire: Dict[str, Any],
        me: Dict[str, Any],
        enemy: Optional[Dict[str, Any]],
    ) -> Optional[TargetPlan]:
        current = str(me.get("currentNodeId") or "")
        weather = inquire.get("weather") or {}
        avoid_water = self._avoid_water_soon(inquire)
        speed = self._speed_factor(me)
        raw = self._raw_task_score(me)
        delivery_pressure = self._delivery_pressure(inquire, me)
        plans: List[TargetPlan] = []
        lead_protect = self._should_lead_protect_delivery(inquire, me, enemy)

        for task in self._active_tasks(inquire):
            if lead_protect or delivery_pressure:
                continue
            node_id = str(task.get("targetNodeId") or task.get("nodeId"))
            if not self._route_profile_allows_node(node_id):
                continue
            start_nodes = self._task_start_nodes(task)
            if self._route_profile_path():
                start_nodes = {node_id for node_id in start_nodes if self._route_profile_allows_node(node_id)}
                if not start_nodes:
                    continue
            eta, path = self.graph.shortest_path(current, start_nodes, weather, avoid_water, speed=speed)
            if eta >= 10**8:
                continue
            remain = int(task.get("remainRound") or 999)
            process_round = int(task.get("processRound") or 4)
            if remain and eta + process_round > remain + 4:
                continue
            if not self._task_candidate_allowed(task, me, eta, inquire):
                continue
            if int(inquire.get("round") or 0) + eta + process_round + self._remaining_delivery_eta_from(node_id, inquire, me) > self.duration_round - 16:
                continue
            if not self._task_requirements_eventually_met(task, me, inquire):
                continue
            value = self._task_value(task, me, eta, inquire)
            if path:
                plans.append(TargetPlan(path[-1], f"task:{task.get('taskId')}", value, eta,
                                        task_id=str(task.get("taskId"))))

        for node in inquire.get("nodes") or []:
            node_id = str(node.get("nodeId"))
            if not self._route_profile_allows_node(node_id):
                continue
            for resource, count in (node.get("resourceStock") or {}).items():
                if int(count or 0) <= 0 or resource not in HIGH_VALUE_RESOURCES:
                    continue
                if lead_protect and resource not in {"FAST_HORSE", "SHORT_HORSE", "ICE_BOX"}:
                    continue
                if delivery_pressure:
                    continue
                if not self._resource_worth_detour(resource, me):
                    continue
                eta, _path = self.graph.shortest_path(current, {node_id}, weather, avoid_water, speed=speed)
                if eta >= 10**8:
                    continue
                value = RESOURCE_PRIORITY.get(str(resource), 0.0) - eta * 0.10
                if raw < CHAMPION_TASK_SCORE and resource in {"FAST_HORSE", "SHORT_HORSE", "INTEL"}:
                    value += 16.0
                if node_id in CORE_TASK_ROUTE:
                    value += 8.0
                if delivery_pressure and resource not in {"FAST_HORSE", "ICE_BOX"}:
                    value -= 30.0
                plans.append(TargetPlan(node_id, f"resource:{resource}", value, eta, resource_type=str(resource)))

        delivery_value = self._delivery_value(inquire, me)
        delivery_node = self.graph.gate_node if not me.get("verified") else self.graph.terminals[0]
        eta, _ = self.graph.shortest_path(current, {delivery_node}, weather, avoid_water, speed=speed)
        plans.append(TargetPlan(delivery_node, "delivery", delivery_value - eta * 0.07, eta))

        profile_target = self._route_profile_target(inquire, me)
        if profile_target and not delivery_pressure:
            plans.append(profile_target)

        if not plans:
            return None
        plans.sort(key=lambda plan: plan.value, reverse=True)
        selected = plans[0]
        self.memory.last_target_reason = (
            f"{selected.reason}@{selected.node_id}/value={selected.value:.1f}/eta={selected.eta}"
        )
        return selected

    def _task_start_nodes(self, task: Dict[str, Any]) -> Set[str]:
        target = str(task.get("targetNodeId") or task.get("nodeId"))
        process_type = str(task.get("processType") or "")
        if process_type != "CLEAR_OBSTACLE":
            return {target}
        nodes = {target}
        for nxt, _edge in self.graph.neighbors(target):
            nodes.add(nxt)
        return nodes

    def _task_requirements_eventually_met(
        self,
        task: Dict[str, Any],
        me: Dict[str, Any],
        inquire: Dict[str, Any],
    ) -> bool:
        template = self.task_templates.get(str(task.get("templateId") or task.get("taskTemplateId"))) or {}
        required = template.get("requiredResourceTypes") or []
        if not required:
            return True
        resources = me.get("resources") or {}
        if any(self._resource_requirement_satisfied(res, me, inquire) for res in required):
            return True
        target = str(task.get("targetNodeId") or task.get("nodeId"))
        node = self._node_state(inquire, target)
        stock = node.get("resourceStock") or {}
        return any(int(stock.get(res) or 0) > 0 for res in required)

    def _resource_requirement_satisfied(self, resource: str, me: Dict[str, Any], inquire: Dict[str, Any]) -> bool:
        resources = me.get("resources") or {}
        if int(resources.get(resource) or 0) > 0:
            return True
        return False

    def _resource_worth_detour(self, resource: str, me: Dict[str, Any]) -> bool:
        held = me.get("resources") or {}
        if resource == "FAST_HORSE":
            return not self._has_horse_buff(me) and int(held.get("FAST_HORSE") or 0) <= 0
        if resource == "SHORT_HORSE":
            return not self._has_horse_buff(me) and int(held.get("FAST_HORSE") or 0) <= 0
        if resource == "ICE_BOX":
            return float(me.get("freshness") or 0) <= 94 or int(held.get("ICE_BOX") or 0) <= 0
        if resource == "INTEL":
            return int(held.get("INTEL") or 0) <= 0
        return int(held.get(resource) or 0) <= 0

    def _delivery_value(self, inquire: Dict[str, Any], me: Dict[str, Any]) -> float:
        raw = self._raw_task_score(me)
        round_no = int(inquire.get("round") or 0)
        freshness = float(me.get("freshness") or 0)
        pressure = 0.0
        if round_no >= 360:
            pressure += max(0, round_no - 360) * 0.25
        if round_no >= 390:
            pressure += max(0, round_no - 390) * 0.45
        if round_no >= 420 and raw >= 60:
            pressure += 90.0 + (round_no - 420) * 0.80
        if round_no >= 455:
            pressure += 140.0 + (round_no - 455) * 1.10
        if round_no >= TASK_CHASE_LAST_ROUND:
            pressure += 80.0 + (round_no - TASK_CHASE_LAST_ROUND) * 1.4
        if freshness < 50:
            pressure += 35.0
        if freshness < 35:
            pressure += 70.0
        if freshness < 25:
            pressure += 120.0

        value = 10.0 + pressure
        if raw < 60:
            value -= 120.0
            if pressure:
                value += 160.0
        elif raw < TASK_FIRST_SCORE:
            value -= 65.0
            if pressure:
                value += 125.0
        elif raw < CHAMPION_TASK_SCORE:
            value += 65.0
        else:
            value += 145.0
        if self._is_ahead(me, self._enemy(inquire)) and raw >= TASK_FIRST_SCORE:
            value += 35.0
        if self._should_lead_protect_delivery(inquire, me, self._enemy(inquire)):
            value += 180.0
        return value

    def _should_lead_protect_delivery(
        self,
        inquire: Dict[str, Any],
        me: Dict[str, Any],
        enemy: Optional[Dict[str, Any]],
    ) -> bool:
        round_no = int(inquire.get("round") or 0)
        raw = self._raw_task_score(me)
        if me.get("delivered"):
            return False
        if raw >= TASK_FIRST_SCORE and round_no >= 330 and self._is_ahead(me, enemy):
            return not (enemy and enemy.get("delivered"))
        if round_no < 360 or raw < 50:
            return False
        if not self._is_ahead(me, enemy):
            return False
        if enemy and enemy.get("delivered"):
            return False
        return True

    def _is_ahead(self, me: Dict[str, Any], enemy: Optional[Dict[str, Any]]) -> bool:
        if not enemy:
            return False
        my_score = self._visible_score(me)
        enemy_score = self._visible_score(enemy)
        if my_score or enemy_score:
            return my_score >= enemy_score + 35
        return self._raw_task_score(me) >= int(enemy.get("taskScore") or 0) + 40

    def _visible_score(self, player: Dict[str, Any]) -> int:
        detail = player.get("scoreDetail") or {}
        if isinstance(detail, dict) and detail.get("total") is not None:
            return int(detail.get("total") or 0)
        return int(player.get("totalScore") or player.get("score") or 0)

    def _delivery_pressure(self, inquire: Dict[str, Any], me: Dict[str, Any]) -> bool:
        round_no = int(inquire.get("round") or 0)
        freshness = float(me.get("freshness") or 0)
        raw = self._raw_task_score(me)
        if self._should_lead_protect_delivery(inquire, me, self._enemy(inquire)):
            return True
        if round_no >= 455:
            return True
        if round_no >= 430 and raw < TASK_FIRST_SCORE:
            return True
        if round_no >= 420 and raw >= 60:
            return True
        if round_no >= TASK_CHASE_LAST_ROUND and raw < TASK_FIRST_SCORE:
            return True
        eta = self._remaining_delivery_eta(inquire, me)
        verify_and_deliver = 14 if not me.get("verified") else 4
        return round_no + eta + verify_and_deliver >= self.duration_round - 95 or freshness < 28

    def _avoid_water_soon(self, inquire: Dict[str, Any]) -> bool:
        round_no = int(inquire.get("round") or 0)
        weather = inquire.get("weather") or {}
        for event in weather.get("active", []) or []:
            if event.get("type") == "HEAVY_RAIN":
                return True
        for event in weather.get("forecast", []) or []:
            if event.get("type") == "HEAVY_RAIN":
                start = int(event.get("startRound") or 9999)
                if 0 <= start - round_no <= 45:
                    return True
        return False

    def _move_towards(self, inquire: Dict[str, Any], me: Dict[str, Any], target: TargetPlan) -> Optional[Dict[str, Any]]:
        current = str(me.get("currentNodeId") or "")
        avoid_water = self._avoid_water_soon(inquire)
        weather = inquire.get("weather") or {}
        speed = self._speed_factor(me)
        path: List[str] = []
        if target.reason.startswith("route:") and self.graph.edge_between(current, target.node_id):
            path = [current, target.node_id]
        else:
            _eta, path = self.graph.shortest_path(current, {target.node_id}, weather, avoid_water, speed=speed)
        if len(path) < 2:
            return None
        nxt = path[1]
        guard_action = self._guard_break_action(inquire, me, nxt, target.reason == "delivery")
        if guard_action:
            return guard_action
        node = self._node_state(inquire, nxt)
        if truthy(node.get("hasObstacle")):
            clear_task = self._clear_task_for_node(inquire, nxt)
            if clear_task and self._task_candidate_allowed(clear_task, me, target.eta, inquire):
                self.memory.last_target_reason = f"claim-adjacent-clear-task:{clear_task.get('taskId')}"
                return action("CLAIM_TASK", taskId=clear_task.get("taskId"))
            round_no = int(inquire.get("round") or 0)
            if self.memory.suppressed_obstacles.get(nxt, 0) >= round_no:
                self.memory.last_target_reason = f"forced-pass-suppressed-obstacle:{nxt}"
                return action("FORCED_PASS", targetNodeId=nxt)
            self.memory.last_target_reason = f"clear-before-move:{nxt}"
            return action("CLEAR", targetNodeId=nxt)
        self.memory.last_target_reason = f"move:{current}->{nxt} for {target.reason}"
        return action("MOVE", targetNodeId=nxt)

    def _guard_break_action(
        self,
        inquire: Dict[str, Any],
        me: Dict[str, Any],
        node_id: str,
        delivery_pressure: bool,
    ) -> Optional[Dict[str, Any]]:
        node = self._node_state(inquire, node_id)
        guard = node.get("guard") or {}
        guard_active = truthy(guard.get("active")) and int(guard.get("defense") or 0) > 0
        if not guard_active or not guard.get("ownerTeamId") or guard.get("ownerTeamId") == self.team_id:
            return None
        defense = int(guard.get("defense") or 0)
        bad = min(2, int(me.get("badFruit") or 0))
        good = min(2, int(me.get("goodFruit") or 0))
        if bad * 4 + good * 2 >= defense:
            self.memory.last_target_reason = f"break-guard:{node_id}"
            return action("BREAK_GUARD", targetNodeId=node_id, goodFruit=good, badFruit=bad)
        if delivery_pressure or int(inquire.get("round") or 0) > 430:
            self.memory.last_target_reason = f"forced-pass-guard:{node_id}"
            return action("FORCED_PASS", targetNodeId=node_id)
        return None

    def _remaining_delivery_eta(self, inquire: Dict[str, Any], me: Dict[str, Any]) -> int:
        current = str(me.get("currentNodeId") or "")
        return self._remaining_delivery_eta_from(current, inquire, me)

    def _remaining_delivery_eta_from(self, current: str, inquire: Dict[str, Any], me: Dict[str, Any]) -> int:
        target = self.graph.terminals[0] if me.get("verified") else self.graph.gate_node
        eta, _ = self.graph.shortest_path(
            current,
            {target},
            inquire.get("weather") or {},
            self._avoid_water_soon(inquire),
            speed=self._speed_factor(me),
        )
        return eta


class LycheeClient:
    def __init__(self, host: str, port: int, player_id: int, name: str, version: str, strategy: ChampionStrategy) -> None:
        self.host = host
        self.port = port
        self.player_id = player_id
        self.name = name[:16]
        self.version = version[:8]
        self.strategy = strategy
        self.sock: Optional[socket.socket] = None

    def connect(self) -> None:
        self.sock = socket.create_connection((self.host, self.port), timeout=10)
        self.sock.settimeout(None)
        self.send("registration", {
            "playerId": self.player_id,
            "playerName": self.name,
            "version": self.version,
        })
        LOG.info("registered player_id=%s name=%s", self.player_id, self.name)

    def send(self, msg_name: str, msg_data: Dict[str, Any]) -> None:
        if self.sock is None:
            raise RuntimeError("not connected")
        payload = {"msg_name": msg_name, "msg_data": msg_data}
        self.sock.sendall(utf8_frame(payload))

    def recv(self) -> Dict[str, Any]:
        if self.sock is None:
            raise RuntimeError("not connected")
        return read_frame(self.sock)

    def run(self) -> None:
        self.connect()
        assert self.sock is not None
        while True:
            msg = self.recv()
            name = msg.get("msg_name")
            data = msg.get("msg_data") or {}
            if name == "start":
                self.strategy.on_start(data)
                self.send("ready", {
                    "matchId": self.strategy.match_id,
                    "round": int(data.get("round") or 1),
                    "playerId": self.player_id,
                })
                LOG.info("ready sent match=%s", self.strategy.match_id)
            elif name == "inquire":
                actions = self.strategy.decide(data)
                self.send("action", {
                    "matchId": str(data.get("matchId") or self.strategy.match_id),
                    "round": int(data.get("round") or 0),
                    "playerId": self.player_id,
                    "actions": actions,
                })
            elif name == "over":
                self._print_over(data)
                return
            elif name == "error":
                LOG.warning("server error: %s", data)
            else:
                LOG.debug("ignored message %s", msg)

    def _print_over(self, data: Dict[str, Any]) -> None:
        winner = data.get("winnerPlayerId")
        LOG.info("game over winner=%s reason=%s", winner, data.get("overReason"))
        for player in data.get("players") or []:
            LOG.info(
                "player=%s delivered=%s score=%s detail=%s",
                player.get("playerId"),
                player.get("delivered"),
                player.get("totalScore"),
                player.get("scoreDetail"),
            )


def parse_args(argv: Sequence[str]) -> argparse.Namespace:
    parser = argparse.ArgumentParser(description="Run the Lychee champion agent.")
    parser.add_argument("--host", default="127.0.0.1")
    parser.add_argument("--port", type=int, default=30000)
    parser.add_argument("--player-id", type=int, required=True)
    parser.add_argument("--name", default="Champion")
    parser.add_argument("--version", default="1.0")
    parser.add_argument("--opponent-model", choices=["adaptive", "deny"], default="adaptive")
    parser.add_argument("--route-profile", choices=sorted(ROUTE_PROFILES), default="adaptive")
    parser.add_argument("--log-level", default="INFO", choices=["DEBUG", "INFO", "WARNING", "ERROR"])
    parser.add_argument("--reconnect-delay", type=float, default=0.0)
    return parser.parse_args(argv)


def main(argv: Sequence[str]) -> int:
    args = parse_args(argv)
    logging.basicConfig(
        level=getattr(logging, args.log_level),
        format="%(asctime)s %(levelname)s %(message)s",
    )
    strategy = ChampionStrategy(args.player_id, opponent_model=args.opponent_model, route_profile=args.route_profile)
    client = LycheeClient(args.host, args.port, args.player_id, args.name, args.version, strategy)
    while True:
        try:
            client.run()
            return 0
        except KeyboardInterrupt:
            LOG.info("interrupted")
            return 130
        except (ConnectionError, EOFError, OSError) as exc:
            LOG.error("connection failed: %s", exc)
            if args.reconnect_delay <= 0:
                return 2
            time.sleep(args.reconnect_delay)
            client = LycheeClient(args.host, args.port, args.player_id, args.name, args.version, strategy)


if __name__ == "__main__":
    raise SystemExit(main(sys.argv[1:]))
