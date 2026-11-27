package parser;

import exception.ServiceUnavailableException;

import java.util.function.Supplier;

/**
 * Factory: decides which TaskParser to build. A Supplier is returned instead of a parser, so the key is read
 * on each call. A missing key then becomes a 503 response, not a crash at startup.
 */
public final class ParserFactory {

    private ParserFactory() {
    }

    /** Offline: no key needed. */
    public static Supplier<TaskParser> ruleBased() {
        return RuleBasedTaskParser::new;
    }

    /** Real model: reads LLM_API_KEY, LLM_PROVIDER and LLM_MODEL when the parser is needed. */
    public static Supplier<TaskParser> fromEnvironment() {
        return () -> new LlmTaskParser(llmClientFromEnvironment());
    }

    /** Uses the given client. The tests use this with fakes. */
    public static Supplier<TaskParser> withClient(LlmClient client) {
        return () -> new LlmTaskParser(client);
    }

    /** The offline parser when offline is true, otherwise the model parser. */
    public static Supplier<TaskParser> choose(boolean offline) {
        return offline ? ruleBased() : fromEnvironment();
    }

    /** Builds the real HTTP client. Throws 503 when LLM_API_KEY is missing. Never prints the key. */
    public static LlmClient llmClientFromEnvironment() {
        String key = System.getenv("LLM_API_KEY");
        if (key == null || key.isBlank()) {
            throw new ServiceUnavailableException("LLM_API_KEY is not set, so the language model is unavailable");
        }
        return new HttpLlmClient(key, System.getenv("LLM_PROVIDER"), System.getenv("LLM_MODEL"));
    }
}
