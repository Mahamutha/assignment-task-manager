package app;

import parser.LlmClient;

/** Test double: always returns the same reply and counts how many times it was asked. No key, no internet. */
public class FakeLlmClient implements LlmClient {

    private final String reply;
    private int calls;

    public FakeLlmClient(String reply) {
        this.reply = reply;
    }

    @Override
    public synchronized String send(String prompt) {
        calls++;
        return reply;
    }

    public synchronized int getCalls() {
        return calls;
    }
}
