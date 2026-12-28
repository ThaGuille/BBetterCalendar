package com.example.bbettercalendar.ui.calendar.domain;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import com.example.bbettercalendar.calendarEntries.AddEventActivity;
import com.example.bbettercalendar.calendarEntries.CalendarEntry;
import com.example.bbettercalendar.projects.Project;

import org.junit.Test;

/**
 * Fechas límite de tarea como entregas del calendario: mismo tipo que las de proyecto, distinguidas
 * por el signo del id (positivo = la tarea, negativo = el proyecto).
 */
public class TaskDeadlineItemMapperTest {

    private static final int ANY_COLOR = 0xFFE8796B;
    private static final long DEADLINE = 1_796_340_000_000L;

    private static CalendarEntry task(int id, String title, long deadline) {
        CalendarEntry entry = new CalendarEntry.EventBuilder()
                .setEventType(AddEventActivity.TYPE_TASK)
                .setEventTitle(title)
                .setEventDeadlineMillis(deadline)
                .build();
        entry.setId(id);
        return entry;
    }

    @Test
    public void sinFechaLimite_noHayItem() {
        assertNull(TaskDeadlineItemMapper.toItem(null, ANY_COLOR));
        assertNull(TaskDeadlineItemMapper.toItem(task(4, "Sin fecha", 0L), ANY_COLOR));
    }

    @Test
    public void laEntregaEsDeLongitudCeroEnElInstanteDeLaFechaLimite() {
        CalendarItem item = TaskDeadlineItemMapper.toItem(task(4, "Informe", DEADLINE), ANY_COLOR);
        assertNotNull(item);
        assertEquals(CalendarItem.Type.DEADLINE, item.getType());
        assertEquals(DEADLINE, item.getStartMillis());
        assertEquals(DEADLINE, item.getEndMillis());
        assertEquals(0L, item.durationMinutes());
        assertEquals("Informe", item.getTitle());
    }

    @Test
    public void elIdEsElDeLaTarea_yNoSeConfundeConUnProyecto() {
        CalendarItem item = TaskDeadlineItemMapper.toItem(task(4, "Informe", DEADLINE), ANY_COLOR);
        assertEquals(4, item.getId());
        assertTrue(TaskDeadlineItemMapper.isTaskDeadline(item));
        assertEquals(4, TaskDeadlineItemMapper.entryIdOf(item));
        // Para el mapeador de proyectos no es un proyecto: no navega a ninguno.
        assertTrue(ProjectDeadlineItemMapper.projectIdOf(item) <= 0);
    }

    @Test
    public void laEntregaDeUnProyectoNoTieneFilaDetras() {
        Project project = new Project();
        project.id = 9;
        project.name = "Tesis";
        project.softDeadlineMillis = DEADLINE;
        CalendarItem item = ProjectDeadlineItemMapper.toItem(project, ANY_COLOR);
        assertFalse(TaskDeadlineItemMapper.isTaskDeadline(item));
        assertEquals(0, TaskDeadlineItemMapper.entryIdOf(item));
        assertEquals(9, ProjectDeadlineItemMapper.projectIdOf(item));
    }

    @Test
    public void unaEntradaNormalDevuelveSuId_yUnEventoDelMovilNo() {
        CalendarItem own = new CalendarItem(12, "Cena", null, DEADLINE, DEADLINE + 3_600_000L,
                ANY_COLOR, CalendarItem.Type.EVENT);
        assertEquals(12, TaskDeadlineItemMapper.entryIdOf(own));
        assertFalse(TaskDeadlineItemMapper.isTaskDeadline(own));

        DeviceRef ref = new DeviceRef(77L, DEADLINE, 1L, "Personal", ANY_COLOR, false, false, null);
        CalendarItem phone = new CalendarItem(0, "Dentista", null, DEADLINE, DEADLINE + 3_600_000L,
                ANY_COLOR, CalendarItem.Type.EVENT, ref);
        assertEquals(0, TaskDeadlineItemMapper.entryIdOf(phone));
        assertEquals(0, TaskDeadlineItemMapper.entryIdOf(null));
    }
}
