package com.huawei.game.demo.official.tier.l5.strategy;

import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.stream.Collectors;

public record L5StrategyConfig(
        Intensity intensity,
        List<String> keyGuardNodes,
        int maxGuardAttempts,
        int guardGoodFruit,
        int minGoodFruitToGuard,
        int maxTaskClaims,
        int breakGuardGoodFruit,
        int breakGuardBadFruit,
        int forcePassAfterRound,
        boolean detourGuardEnabled) {

    public L5StrategyConfig {
        keyGuardNodes = List.copyOf(keyGuardNodes);
    }

    public static L5StrategyConfig defaultConfig() {
        return builder().build();
    }

    public static Builder builder() {
        return new Builder();
    }

    public static L5StrategyConfig fromArgs(String[] args, Map<String, String> environment) {
        Map<String, String> cli = Arrays.stream(args == null ? new String[0] : args)
                .filter(arg -> arg.startsWith("--") && arg.contains("="))
                .map(arg -> arg.substring(2).split("=", 2))
                .collect(Collectors.toMap(
                        pair -> normalizeKey(pair[0]),
                        pair -> pair[1],
                        (left, right) -> right));

        Builder builder = builder();
        applyString(builder::intensity, cli, environment, "intensity", "OFFICIAL_L5_INTENSITY", Intensity::parse);
        applyInt(builder::maxGuardAttempts, cli, environment, "max-guard-attempts", "OFFICIAL_L5_MAX_GUARD_ATTEMPTS");
        applyInt(builder::guardGoodFruit, cli, environment, "guard-good-fruit", "OFFICIAL_L5_GUARD_GOOD_FRUIT");
        applyInt(builder::minGoodFruitToGuard, cli, environment, "min-good-fruit-to-guard", "OFFICIAL_L5_MIN_GOOD_FRUIT_TO_GUARD");
        applyInt(builder::maxTaskClaims, cli, environment, "max-task-claims", "OFFICIAL_L5_MAX_TASK_CLAIMS");
        applyInt(builder::breakGuardGoodFruit, cli, environment, "break-guard-good-fruit", "OFFICIAL_L5_BREAK_GUARD_GOOD_FRUIT");
        applyInt(builder::breakGuardBadFruit, cli, environment, "break-guard-bad-fruit", "OFFICIAL_L5_BREAK_GUARD_BAD_FRUIT");
        applyInt(builder::forcePassAfterRound, cli, environment, "force-pass-after-round", "OFFICIAL_L5_FORCE_PASS_AFTER_ROUND");
        applyBoolean(builder::detourGuardEnabled, cli, environment, "detour-guard-enabled", "OFFICIAL_L5_DETOUR_GUARD_ENABLED");
        applyKeyNodes(builder, cli, environment);
        return builder.build();
    }

    private static void applyKeyNodes(Builder builder, Map<String, String> cli, Map<String, String> environment) {
        valueOf(cli, environment, "key-guard-nodes", "OFFICIAL_L5_KEY_GUARD_NODES")
                .map(value -> Arrays.stream(value.split(","))
                        .map(String::trim)
                        .filter(node -> !node.isEmpty())
                        .toList())
                .ifPresent(builder::keyGuardNodes);
    }

    private static void applyInt(
            IntSetter setter,
            Map<String, String> cli,
            Map<String, String> environment,
            String cliKey,
            String envKey) {
        valueOf(cli, environment, cliKey, envKey)
                .map(Integer::parseInt)
                .ifPresent(setter::set);
    }

    private static void applyBoolean(
            BooleanSetter setter,
            Map<String, String> cli,
            Map<String, String> environment,
            String cliKey,
            String envKey) {
        valueOf(cli, environment, cliKey, envKey)
                .map(Boolean::parseBoolean)
                .ifPresent(setter::set);
    }

    private static <T> void applyString(
            ValueSetter<T> setter,
            Map<String, String> cli,
            Map<String, String> environment,
            String cliKey,
            String envKey,
            Parser<T> parser) {
        valueOf(cli, environment, cliKey, envKey)
                .map(parser::parse)
                .ifPresent(setter::set);
    }

    private static Optional<String> valueOf(
            Map<String, String> cli,
            Map<String, String> environment,
            String cliKey,
            String envKey) {
        String cliValue = cli.get(normalizeKey(cliKey));
        if (cliValue != null) {
            return Optional.of(cliValue);
        }
        return Optional.ofNullable(environment == null ? null : environment.get(envKey));
    }

    private static String normalizeKey(String key) {
        return key.toLowerCase(Locale.ROOT).replace('_', '-');
    }

    public static final class Builder {
        private Intensity intensity;
        private List<String> keyGuardNodes;
        private Integer maxGuardAttempts;
        private Integer guardGoodFruit;
        private Integer minGoodFruitToGuard;
        private Integer maxTaskClaims;
        private Integer breakGuardGoodFruit;
        private Integer breakGuardBadFruit;
        private Integer forcePassAfterRound;
        private Boolean detourGuardEnabled;

        private Builder() {
        }

        public Builder intensity(Intensity value) {
            this.intensity = value;
            return this;
        }

        public Builder keyGuardNodes(List<String> value) {
            this.keyGuardNodes = value;
            return this;
        }

        public Builder maxGuardAttempts(int value) {
            this.maxGuardAttempts = value;
            return this;
        }

        public Builder guardGoodFruit(int value) {
            this.guardGoodFruit = value;
            return this;
        }

        public Builder minGoodFruitToGuard(int value) {
            this.minGoodFruitToGuard = value;
            return this;
        }

        public Builder maxTaskClaims(int value) {
            this.maxTaskClaims = value;
            return this;
        }

        public Builder breakGuardGoodFruit(int value) {
            this.breakGuardGoodFruit = value;
            return this;
        }

        public Builder breakGuardBadFruit(int value) {
            this.breakGuardBadFruit = value;
            return this;
        }

        public Builder forcePassAfterRound(int value) {
            this.forcePassAfterRound = value;
            return this;
        }

        public Builder detourGuardEnabled(boolean value) {
            this.detourGuardEnabled = value;
            return this;
        }

        public L5StrategyConfig build() {
            Intensity actualIntensity = Objects.requireNonNullElse(intensity, Intensity.NORMAL);
            int defaultMaxGuardAttempts = switch (actualIntensity) {
                case LOW -> 1;
                case NORMAL -> 5;
                case HIGH -> 6;
                case PUNISHER -> 7;
            };
            int defaultForcePassAfterRound = switch (actualIntensity) {
                case LOW -> 70;
                case NORMAL -> 45;
                case HIGH -> 40;
                case PUNISHER -> 35;
            };
            int defaultMaxTaskClaims = switch (actualIntensity) {
                case LOW -> 1;
                case NORMAL -> 6;
                case HIGH -> 7;
                case PUNISHER -> 8;
            };
            int actualGuardGoodFruit = guardGoodFruit == null ? 1 : guardGoodFruit;
            int actualMinGoodFruitToGuard = minGoodFruitToGuard == null
                    ? Math.max(2, actualGuardGoodFruit)
                    : minGoodFruitToGuard;

            return new L5StrategyConfig(
                    actualIntensity,
                    keyGuardNodes == null ? List.of("S03", "S07", "S10", "S11", "S13", "S14") : keyGuardNodes,
                    maxGuardAttempts == null ? defaultMaxGuardAttempts : maxGuardAttempts,
                    actualGuardGoodFruit,
                    actualMinGoodFruitToGuard,
                    maxTaskClaims == null ? defaultMaxTaskClaims : maxTaskClaims,
                    breakGuardGoodFruit == null ? 1 : breakGuardGoodFruit,
                    breakGuardBadFruit == null ? 1 : breakGuardBadFruit,
                    forcePassAfterRound == null ? defaultForcePassAfterRound : forcePassAfterRound,
                    detourGuardEnabled == null || detourGuardEnabled);
        }
    }

    @FunctionalInterface
    private interface Parser<T> {
        T parse(String value);
    }

    @FunctionalInterface
    private interface ValueSetter<T> {
        void set(T value);
    }

    @FunctionalInterface
    private interface IntSetter {
        void set(int value);
    }

    @FunctionalInterface
    private interface BooleanSetter {
        void set(boolean value);
    }
}
