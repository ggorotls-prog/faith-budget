package app.recordkit.fin;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.Calendar;

public class FinNightTest {
    private static long at(int y, int m, int d, int h, int min) {
        Calendar k = Calendar.getInstance();
        k.clear();
        k.set(y, m - 1, d, h, min, 0);
        return k.getTimeInMillis();
    }

    @Test public void 밤9시_전에는_안_묻는다() {
        assertFalse(FinNight.due(at(2027, 1, 2, 20, 59), 0));
        assertTrue(FinNight.due(at(2027, 1, 2, 21, 0), 0));
    }

    @Test public void 하루에_한_번만() {
        int today = FinNight.day(at(2027, 1, 2, 21, 0));
        assertFalse(FinNight.due(at(2027, 1, 2, 23, 30), today));
        assertFalse(FinNight.due(at(2027, 1, 3, 0, 30), today));
        assertTrue(FinNight.due(at(2027, 1, 3, 21, 1), today));
        assertTrue(FinNight.due(at(2028, 1, 2, 21, 0), today));
    }

    @Test public void 다음_9시() {
        assertEquals(at(2027, 1, 2, 21, 0), FinNight.nextAt(at(2027, 1, 2, 15, 0)));
        assertEquals(at(2027, 1, 3, 21, 0), FinNight.nextAt(at(2027, 1, 2, 21, 0)));
        assertEquals(at(2027, 1, 1, 21, 0), FinNight.nextAt(at(2026, 12, 31, 22, 0)));
    }
}
