package com.yourname.got.logic.util;

import com.yourname.got.logic.model.GameOfThrones;

import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;

/**
 * The one clock every game rule reads (construction, upgrades, training, mines, missions, research, the day and
 * season counter...). It is the real time minus the time the game spent FROZEN, so:
 *
 *   - while the game is frozen now() does not move at all: nothing builds, produces, marches or ages;
 *   - when it is resumed everything carries on exactly where it stopped (nothing jumps, nothing is lost);
 *   - the freeze is stored in the game file (offset + freeze instant), so a frozen game stays frozen after the
 *     program is closed and opened again, for as long as needed.
 *
 * Without a loaded game (tests) the offset is 0 and now() is simply System.currentTimeMillis().
 * Only the game that is being played is "active"; call {@link #activate} whenever one is entered.
 */
public final class GameClock {
    private static long offset = 0L;
    private static Long frozenAt = null;

    private GameClock() {}

    /** Game time in milliseconds (a "virtual" System.currentTimeMillis()). */
    public static synchronized long now() {
        return frozenAt != null ? frozenAt : System.currentTimeMillis() - offset;
    }

    /** The same moment as a date-time (for the few classes that store LocalDateTime). */
    public static LocalDateTime nowDateTime() {
        return LocalDateTime.ofInstant(Instant.ofEpochMilli(now()), ZoneId.systemDefault());
    }

    public static synchronized boolean isFrozen() { return frozenAt != null; }

    /** Makes the clock follow this game (its saved offset and freeze state). Call when a game is entered or started. */
    public static synchronized void activate(GameOfThrones game) {
        offset = game != null ? game.getClockOffset() : 0L;
        frozenAt = game != null ? game.getClockFrozenAt() : null;
    }

    /** Stops time for the game. Returns false if it was already frozen. */
    public static synchronized boolean freeze(GameOfThrones game) {
        if (frozenAt != null) return false;
        frozenAt = System.currentTimeMillis() - offset;
        if (game != null) game.setClockState(offset, frozenAt);
        return true;
    }

    /** Lets time run again from the exact moment it stopped. Returns false if it was not frozen. */
    public static synchronized boolean resume(GameOfThrones game) {
        if (frozenAt == null) return false;
        offset = System.currentTimeMillis() - frozenAt;
        frozenAt = null;
        if (game != null) game.setClockState(offset, null);
        return true;
    }

    /**
     * Moves the game clock forward by this many milliseconds, as if that much game time had passed (works frozen or
     * running). Used by the demo "skip ahead" tool; everything that depends on time then sees the later moment.
     */
    public static synchronized void advance(GameOfThrones game, long millis) {
        if (millis <= 0) return;
        if (frozenAt != null) frozenAt = frozenAt + millis;
        else offset = offset - millis;
        if (game != null) game.setClockState(offset, frozenAt);
    }

    /** "Now" for a game that may not be the active one (lobby clean-up reads games from disk). */
    public static long nowFor(GameOfThrones game) {
        if (game == null) return now();
        Long f = game.getClockFrozenAt();
        return f != null ? f : System.currentTimeMillis() - game.getClockOffset();
    }

    /** Back to plain real time (tests). */
    public static synchronized void reset() {
        offset = 0L;
        frozenAt = null;
    }
}
