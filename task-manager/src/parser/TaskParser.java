package parser;

/**
 * Strategy: turns plain English into a ParsedTask. The service does not care which implementation it gets.
 *
 * To plug in a new parser, implement this interface. It must return the fields even when some are null,
 * and it must throw a subclass of ApiException (for example BadGatewayException) when it cannot parse.
 * The service validates whatever this returns, so a parser cannot save bad data.
 */
public interface TaskParser {

    /** @param today the current date as YYYY-MM-DD, so words like "tomorrow" can be resolved */
    ParsedTask parse(String text, String today);
}
