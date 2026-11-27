package app;

import parser.LlmClient;

import java.io.IOException;

/**
 * Test double that misbehaves. Give it a bad reply (empty title, impossible date, malformed text),
 * or use timingOut() to simulate a failed or timed-out call. Counts calls like FakeLlmClient.
 */
public class FaultyLlmClient implements LlmClient {

    private final String reply;
    private int calls;

    /** @param reply the bad text to return; null means the call fails with an IOException */
    public FaultyLlmClient(String reply) {
        this.reply = reply;
    }

    public static FaultyLlmClient timingOut() {
        return new FaultyLlmClient(null);
    }

    @Override
    public synchronized String send(String prompt) throws IOException {
        calls++;
        if (reply == null) {
            throw new IOException("simulated timeout");
        }
        return reply;
    }

    public synchronized int getCalls() {
        return calls;
    }
}
