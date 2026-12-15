package net.FoxyWoxy.gensiss2money.Feature.Market;

/** Outcome of a market action: whether it worked and a line to show the player. */
public record MarketResult(boolean ok, String message) {
    public static MarketResult ok(String message) { return new MarketResult(true, message); }
    public static MarketResult fail(String message) { return new MarketResult(false, message); }
}