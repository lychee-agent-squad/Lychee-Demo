package com.huawei.game.client.l3;

import com.alibaba.fastjson.JSONObject;
import com.huawei.game.client.l3.model.ActionCommand;
import com.huawei.game.client.l3.model.GameSnapshot;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class GameSnapshotMatchIdTest {
    @Test
    void snapshotUsesServerMatchIdInsteadOfHardcodedDefault() {
        GameSnapshot snapshot = new GameSnapshot(1001);
        assertThat(snapshot.getMatchId()).isEmpty();

        JSONObject start = new JSONObject();
        start.put("matchId", "match_20260612_103012_428_1001_vs_2002_a9f31c7b");
        snapshot.updateStart(start);

        JSONObject action = ActionCommand.waitAction()
                .toGameActions(snapshot.getMatchId(), 1001, snapshot.getRound());

        assertThat(action.getString("matchId"))
                .isEqualTo("match_20260612_103012_428_1001_vs_2002_a9f31c7b");
    }
}
