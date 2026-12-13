package com.fliphelper;

import java.util.List;

class Risk
{
    enum Level { LOW, MEDIUM, HIGH }

    final int score;
    final Level level;
    final List<String> notes;

    Risk(int score, List<String> notes)
    {
        this.score = score;
        this.level = score < 30 ? Level.LOW : score < 55 ? Level.MEDIUM : Level.HIGH;
        this.notes = notes;
    }
}
