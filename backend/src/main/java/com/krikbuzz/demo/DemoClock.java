package com.krikbuzz.demo;

/** The timetable of one replay: wait, first innings, break, second innings, result, then again. */
final class DemoClock {
    static final int WAIT = 30, BALL = 12, BREAK = 60, RESULT = 120; // seconds

    enum Phase { STARTING, FIRST, BREAK, SECOND, FINISHED }

    private final int firstBalls;
    private final int allBalls;

    DemoClock(int firstBalls, int allBalls) {
        this.firstBalls = firstBalls;
        this.allBalls = allBalls;
    }

    long length() {
        return WAIT + (long) allBalls * BALL + BREAK + RESULT;
    }

    /** How many balls have been bowled, this many seconds after the replay started. */
    int ballsDue(long elapsed) {
        long t = elapsed - WAIT;
        if (t < 0) return 0;
        long firstEnds = (long) firstBalls * BALL;
        if (t < firstEnds) return (int) (t / BALL) + 1;
        long second = t - firstEnds - BREAK;
        if (second < 0) return firstBalls;
        return (int) Math.min(allBalls, firstBalls + second / BALL + 1);
    }

    Phase phase(long elapsed) {
        long t = elapsed - WAIT;
        long firstEnds = (long) firstBalls * BALL;
        if (t < 0) return Phase.STARTING;
        if (t < firstEnds) return Phase.FIRST;
        if (t < firstEnds + BREAK) return Phase.BREAK;
        return t < (long) allBalls * BALL + BREAK ? Phase.SECOND : Phase.FINISHED;
    }
}
