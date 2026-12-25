package com.krikbuzz.commentary;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.krikbuzz.match.Ball;
import org.junit.jupiter.api.Test;

class CommentaryServiceTest {
    @Test
    void refusesNumbersThatAreNotFromTheBall() {
        Ball four = new Ball("ball", 1, "demo", 1, 1L, 1, 3, "0.3", 4, 4, true, false, true, false, "FOUR", "A", "B", "");
        assertTrue(CommentaryService.grounded("A finds the rope for 4!", four));
        assertFalse(CommentaryService.grounded("That takes A to 37.", four));
        assertFalse(CommentaryService.grounded("A brings up his fifty!", four));
    }
}
