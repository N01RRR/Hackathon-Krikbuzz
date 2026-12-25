package com.krikbuzz;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.krikbuzz.match.Ball;
import com.krikbuzz.match.BallStore;
import org.junit.jupiter.api.Test;

class BallStoreTest {
    private static Ball ball(String match) {
        return new Ball("ball", 0, match, 1, 1L, 1, 1, "0.1", 0, 0, true, false, false, false, "no run", "A", "B", "");
    }

    @Test
    void eachMatchIsNumberedFromOne() {
        BallStore store = new BallStore();
        assertEquals(1, store.addIfNew("x1", ball("x")).orElseThrow().seq());
        assertEquals(2, store.addIfNew("x2", ball("x")).orElseThrow().seq());
        assertEquals(1, store.addIfNew("y1", ball("y")).orElseThrow().seq());
        assertEquals(true, store.addIfNew("x1", ball("x")).isEmpty());
        assertEquals(3, store.addIfNew("x3", ball("x")).orElseThrow().seq());
    }

    @Test
    void numbersCarryOnIntoTheNextDemoMatch() {
        BallStore store = new BallStore();
        store.startMatch("demo", 1);
        store.addIfNew("1|0", ball("demo"));
        store.addIfNew("1|1", ball("demo"));
        store.startMatch("demo", 2);
        assertEquals(3, store.addIfNew("2|0", ball("demo")).orElseThrow().seq());
        assertEquals(1, store.since("demo", 0).size()); // a newcomer sees the current match
        assertEquals(2, store.since("demo", 1).size()); // a reconnecting fan misses nothing
    }

    @Test
    void aFollowerIgnoresABallItAlreadyHas() {
        BallStore store = new BallStore();
        Ball first = ball("x").withSeq(1);
        store.applyRemote(first);
        store.applyRemote(first);
        assertEquals(1, store.since("x", 0).size());
        assertEquals(1, store.lastSeq("x"));
    }
}
