package pomodoro.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.Test;
import pomodoro.core.DayConfig;
import pomodoro.core.DayType;
import pomodoro.core.Goal;
import pomodoro.core.Minutes;
import pomodoro.core.Peak;

class SetupFormTest {

    @Test
    void theDefaultFormBuildsTheDesignsExampleDay() {
        assertEquals(DayConfig.defaults(), SetupForm.defaults().toConfig());
    }

    @Test
    void editsEndUpInTheConfig() {
        SetupForm f = SetupForm.defaults();
        f.wake = Minutes.of(6, 30);
        f.sessionsPerUnit = 3;
        f.longBreak = 40;
        f.gymOn = false;
        f.meals.get(1).skip = true;
        f.goals.put(DayType.LIGHT, new Goal(3, 1));
        f.peak = Peak.EVENING;

        DayConfig c = f.toConfig();

        assertEquals(Minutes.of(6, 30), c.wake());
        assertEquals(3, c.sessionsPerUnit());
        assertEquals(40, c.longBreak());
        assertEquals(false, c.gym().on());
        assertEquals(true, c.meals().get(1).skip());
        assertEquals(new Goal(3, 1), c.goals().get(DayType.LIGHT));
        assertEquals(Peak.EVENING, c.peak());
    }

    @Test
    void shortFocusSuggestsAShortBreak() {
        SetupForm f = SetupForm.defaults();

        f.chooseFocus(25);
        assertEquals(5, f.shortBreak);
        f.chooseFocus(50);
        assertEquals(10, f.shortBreak);
    }

    @Test
    void aUnitIsThreeSessionsByDefaultWhateverTheFocusLength() {
        SetupForm f = SetupForm.defaults();
        assertEquals(3, f.sessionsPerUnit);

        f.chooseFocus(25);
        assertEquals(3, f.sessionsPerUnit);
        f.sessionsPerUnit = 5;
        f.chooseFocus(50);
        assertEquals(5, f.sessionsPerUnit);              // picking a focus length leaves the unit as set
    }

    @Test
    void otherFocusLengthsLeaveTheBreakAlone() {
        SetupForm f = SetupForm.defaults();
        f.shortBreak = 15;

        f.chooseFocus(90);

        assertEquals(90, f.focus);
        assertEquals(15, f.shortBreak);
    }

    @Test
    void aFinishTimeAtMidnightIsAProblem() {
        SetupForm f = SetupForm.defaults();
        assertNull(f.problem());

        f.finishBy = 0;

        assertNotNull(f.problem());
        assertThrows(IllegalStateException.class, f::toConfig);
    }

    @Test
    void somethingRunningPastMidnightIsAProblem() {
        SetupForm f = SetupForm.defaults();
        f.leisureStart = Minutes.of(23, 0);
        f.leisureLength = 90;

        assertEquals("Free time runs past midnight.", f.problem());
    }

    @Test
    void aSwitchedOffGymCannotCauseAProblem() {
        SetupForm f = SetupForm.defaults();
        f.gymStart = Minutes.of(23, 30);
        f.gymLength = 120;
        f.gymOn = false;

        assertNull(f.problem());
    }
}
