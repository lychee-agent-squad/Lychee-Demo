package com.huawei.game.demo.official.d13.world;

import com.alibaba.fastjson.JSONArray;
import com.alibaba.fastjson.JSONObject;
import com.huawei.game.demo.official.d13.map.RouteMap;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** 一帧 inquire 解析出来的完整世界（自研领域模型，策略只读它）。 */
public final class World {
    public final int round;
    public final String phase;
    public final String matchId;
    public final Weather weather;
    public final PlayerView me;
    public final List<PlayerView> others;
    public final Map<String, Node> nodes;
    public final List<Task> tasks;
    public final List<Contest> contests;
    public final List<JSONObject> events;
    public final RouteMap map;

    private World(int round, String phase, String matchId, Weather weather, PlayerView me, List<PlayerView> others,
                 Map<String, Node> nodes, List<Task> tasks, List<Contest> contests, List<JSONObject> events,
                 RouteMap map) {
        this.round = round;
        this.phase = phase;
        this.matchId = matchId;
        this.weather = weather;
        this.me = me;
        this.others = others;
        this.nodes = nodes;
        this.tasks = tasks;
        this.contests = contests;
        this.events = events;
        this.map = map;
    }

    public static World parse(JSONObject inq, int myId, RouteMap map) {
        Weather weather = Weather.from(inq.getJSONObject("weather"));
        PlayerView me = null;
        List<PlayerView> others = new ArrayList<>();
        JSONArray players = inq.getJSONArray("players");
        if (players != null) {
            for (int i = 0; i < players.size(); i++) {
                PlayerView pv = PlayerView.from(players.getJSONObject(i));
                if (pv == null) {
                    continue;
                }
                if (pv.playerId == myId) {
                    me = pv;
                } else {
                    others.add(pv);
                }
            }
        }
        Map<String, Node> nodes = new HashMap<>();
        addNodes(inq.getJSONArray("nodes"), nodes);
        List<Task> tasks = new ArrayList<>();
        addTasks(inq.getJSONArray("tasks"), tasks);
        List<Contest> contests = new ArrayList<>();
        JSONArray cs = inq.getJSONArray("contests");
        addContests(cs != null ? cs : inq.getJSONArray("activeContests"), contests);
        List<JSONObject> events = new ArrayList<>();
        JSONArray es = inq.getJSONArray("events");
        if (es != null) {
            for (int i = 0; i < es.size(); i++) {
                JSONObject e = es.getJSONObject(i);
                if (e != null) {
                    events.add(e);
                }
            }
        }
        return new World(inq.getIntValue("round"), inq.getString("phase"), inq.getString("matchId"), weather, me,
                others, nodes, tasks, contests, events, map);
    }

    public Node node(String id) {
        return id == null ? null : nodes.get(id);
    }

    public PlayerView opponent() {
        return others.isEmpty() ? null : others.get(0);
    }

    public boolean rushPhase() {
        return "RUSH".equalsIgnoreCase(phase);
    }

    private static void addNodes(JSONArray arr, Map<String, Node> out) {
        if (arr == null) {
            return;
        }
        for (int i = 0; i < arr.size(); i++) {
            Node n = Node.from(arr.getJSONObject(i));
            if (n != null && n.id != null) {
                out.put(n.id, n);
            }
        }
    }

    private static void addTasks(JSONArray arr, List<Task> out) {
        if (arr == null) {
            return;
        }
        for (int i = 0; i < arr.size(); i++) {
            Task t = Task.from(arr.getJSONObject(i));
            if (t != null) {
                out.add(t);
            }
        }
    }

    private static void addContests(JSONArray arr, List<Contest> out) {
        if (arr == null) {
            return;
        }
        for (int i = 0; i < arr.size(); i++) {
            Contest c = Contest.from(arr.getJSONObject(i));
            if (c != null) {
                out.add(c);
            }
        }
    }
}
