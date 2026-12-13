package ru.wancheez.b216widgets;

/** Keep the session token, never the player or its hosting view, across a gesture. */
final class SkipPress {
    enum Direction { PREVIOUS, NEXT }

    final Direction direction;
    private final Object token;
    private final float x, y;
    private final int slop;
    private boolean cancelled;

    SkipPress(Direction direction, Object token, float x, float y, int slop) {
        this.direction = direction;
        this.token = token;
        this.x = x;
        this.y = y;
        this.slop = slop;
    }

    void move(float currentX, float currentY, int pointers) {
        cancelled |= pointers != 1 || Math.hypot(currentX - x, currentY - y) > slop;
    }

    boolean cancelled() { return cancelled; }

    boolean matches(Object currentToken) {
        return !cancelled && token.equals(currentToken);
    }
}
