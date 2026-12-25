package com.krikbuzz.match;

/**
 * One delivery. "type" is always "ball" so WebSocket clients can tell message kinds apart.
 * "over" is one-based (0.1 is over 1, ball 1), the same numbering predictions use. "runs" is everything scored off the ball, extras included.
 */
public record Ball(String type, long seq, String matchId, int innings, Long teamId, int over, int ballInOver,
                   String ball, int runs, int batRuns, boolean legal, boolean wicket, boolean four, boolean six,
                   String label, String batter, String bowler, String line) {

    public Ball withLine(String newLine) {
        return new Ball(type, seq, matchId, innings, teamId, over, ballInOver, ball, runs, batRuns, legal,
                wicket, four, six, label, batter, bowler, newLine);
    }

    public Ball withSeq(long newSeq) {
        return new Ball(type, newSeq, matchId, innings, teamId, over, ballInOver, ball, runs, batRuns, legal,
                wicket, four, six, label, batter, bowler, line);
    }
}
