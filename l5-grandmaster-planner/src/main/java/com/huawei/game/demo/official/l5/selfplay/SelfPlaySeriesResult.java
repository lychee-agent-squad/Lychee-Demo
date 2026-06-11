package com.huawei.game.demo.official.l5.selfplay;

public record SelfPlaySeriesResult(String seriesName, double demoAAverage, double demoBAverage,
                                   double marginRatioAgainstDemoB, boolean demoAMeetsTenPercentMargin) {
}
