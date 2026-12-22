package com.krikbuzz;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.krikbuzz.feed.SportmonksMapper;
import org.junit.jupiter.api.Test;

class SportmonksMapperTest {
    private final ObjectMapper json = new ObjectMapper();

    @Test
    void parsesBallsInOrderAndFlagsExtras() throws Exception {
        JsonNode fixture = json.readTree("""
            {"balls":{"data":[
              {"id":2,"ball":0.2,"scoreboard":"S1","batsman_id":7,"bowler_id":9,
               "score":{"name":"Wide","runs":1,"wide":1,"is_wicket":false}},
              {"id":1,"ball":0.1,"scoreboard":"S1","batsman":{"data":{"fullname":"A Batter"}},
               "bowler":{"data":{"fullname":"B Bowler"}},
               "score":{"name":"FOUR","runs":4,"four":true,"is_wicket":false}}
            ]}}""");
        var balls = SportmonksMapper.balls("42", fixture);
        assertEquals(2, balls.size());
        assertEquals("0.1", balls.get(0).ball().ball());
        assertEquals(4, balls.get(0).ball().batRuns());
        assertTrue(balls.get(0).ball().legal());
        assertFalse(balls.get(1).ball().legal());
        assertEquals(0, balls.get(1).ball().batRuns());
    }

    @Test
    void mapsAMatchWithScores() throws Exception {
        JsonNode f = json.readTree("""
            {"id":5,"live":true,"type":"T20","status":"1st Innings","localteam_id":1,"visitorteam_id":2,
             "localteam":{"data":{"id":1,"name":"Team One","code":"T1"}},
             "visitorteam":{"data":{"id":2,"name":"Team Two"}},
             "runs":{"data":[{"team_id":1,"inning":1,"score":50,"wickets":2,"overs":6.3}]}}""");
        var m = SportmonksMapper.match(f);
        assertEquals(20, m.maxOvers());
        assertEquals("TT", m.away().code());
        assertEquals(50, m.scores().get(0).runs());
    }
}
