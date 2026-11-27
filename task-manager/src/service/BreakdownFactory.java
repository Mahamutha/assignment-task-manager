package service;

import parser.LlmClient;
import parser.ParserFactory;

import java.util.function.Supplier;

/** Factory for breakdown strategies. Same idea as ParserFactory: the key is read when the strategy is needed. */
public final class BreakdownFactory {

    private BreakdownFactory() {
    }

    public static Supplier<BreakdownStrategy> ruleBased() {
        return RuleBasedBreakdownStrategy::new;
    }

    public static Supplier<BreakdownStrategy> fromEnvironment() {
        return () -> new LlmBreakdownStrategy(ParserFactory.llmClientFromEnvironment());
    }

    public static Supplier<BreakdownStrategy> withClient(LlmClient client) {
        return () -> new LlmBreakdownStrategy(client);
    }

    public static Supplier<BreakdownStrategy> choose(boolean offline) {
        return offline ? ruleBased() : fromEnvironment();
    }
}
