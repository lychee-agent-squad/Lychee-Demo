package com.huawei.game.demo.official.allpurpose.selfplay;

public record SelfPlaySeriesResult(String seriesName, double demoAAverage, double demoBAverage,
                                   double marginRatioAgainstDemoB, boolean demoAMeetsTenPercentMargin) {
}
