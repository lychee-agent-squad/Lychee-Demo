package com.huawei.game.demo.official.l6.selfplay;

public record SelfPlaySeriesResult(String seriesName, double demoAAverage, double demoBAverage,
                                   double marginRatioAgainstDemoB, boolean demoAMeetsTenPercentMargin) {
}
