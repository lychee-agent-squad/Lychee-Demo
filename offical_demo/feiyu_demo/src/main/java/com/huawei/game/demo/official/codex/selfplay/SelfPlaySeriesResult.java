package com.huawei.game.demo.official.codex.selfplay;

public record SelfPlaySeriesResult(String seriesName, double demoAAverage, double demoBAverage,
                                   double marginRatioAgainstDemoB, boolean demoAMeetsTenPercentMargin) {
}
