package com.krikbuzz.demo;

import static org.junit.jupiter.api.Assertions.assertTrue;

import com.krikbuzz.match.Ball;
import java.util.ArrayList;
import java.util.Optional;
import java.util.Random;
import org.junit.jupiter.api.Test;

class SimulatorTest {
    @Test
    void everyMatchEndsWithinTheRules() {
        for (int seed = 0; seed < 50; seed++) {
            Random random = new Random(seed);
            var match = new ArrayList<Ball>();
            for (Optional<Ball> b = Simulator.next(match, random); b.isPresent(); b = Simulator.next(match, random)) {
                match.add(b.get());
                assertTrue(match.size() < 400, "match never ends");
            }
            for (int innings = 1; innings <= 2; innings++) {
                var balls = Simulator.innings(match, innings);
                assertTrue(balls.stream().filter(Ball::legal).count() <= 120);
                assertTrue(balls.stream().filter(Ball::wicket).count() <= 10);
            }
        }
    }
}
