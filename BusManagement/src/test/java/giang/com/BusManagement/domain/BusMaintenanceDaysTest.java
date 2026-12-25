package giang.com.BusManagement.domain;

import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Nhiều ngày bảo trì dự kiến trên một xe (LD-5, docs/development/long_schedule_decisions.md): plannedMaintenanceDate
 * luôn là ngày gần nhất, các ngày sau nằm ở laterMaintenanceDates. Không chạm DB.
 */
class BusMaintenanceDaysTest {

    private static final LocalDate TODAY = LocalDate.of(2026, 12, 25);

    @Test
    void theNearestDayStaysInTheOldColumn_whateverTheOrderTheDaysAreAdded() {
        Bus bus = new Bus();
        bus.addPlannedMaintenance(TODAY.plusDays(20), TODAY);
        assertEquals(TODAY.plusDays(20), bus.getPlannedMaintenanceDate());
        assertTrue(bus.getLaterMaintenanceDates().isEmpty(), "một ngày: đúng như trước, bảng phụ trống");

        bus.addPlannedMaintenance(TODAY.plusDays(34), TODAY);
        bus.addPlannedMaintenance(TODAY.plusDays(6), TODAY);
        bus.addPlannedMaintenance(TODAY.plusDays(6), TODAY); // trùng: không thêm lần nữa

        assertEquals(TODAY.plusDays(6), bus.getPlannedMaintenanceDate(), "ngày gần nhất");
        assertEquals(List.of(TODAY.plusDays(6), TODAY.plusDays(20), TODAY.plusDays(34)),
                List.copyOf(bus.allPlannedMaintenanceDays()));
        assertEquals(2, bus.getLaterMaintenanceDates().size());
    }

    @Test
    void droppingADay_promotesTheNextOne() {
        Bus bus = busWith(6, 20, 34);

        bus.dropPlannedMaintenanceThrough(TODAY.plusDays(6));
        assertEquals(TODAY.plusDays(20), bus.getPlannedMaintenanceDate());
        assertEquals(1, bus.getLaterMaintenanceDates().size());

        bus.dropPlannedMaintenanceThrough(TODAY.plusDays(19));
        assertEquals(TODAY.plusDays(20), bus.getPlannedMaintenanceDate(), "chưa tới ngày 20: không bỏ gì");

        bus.clearPlannedMaintenance();
        assertNull(bus.getPlannedMaintenanceDate());
        assertTrue(bus.allPlannedMaintenanceDays().isEmpty());
    }

    /** Ngày đã qua mà chưa ghi nhận: còn hiện để Admin thấy, nhưng không còn hiệu lực; ngày sau nó vẫn hiệu lực. */
    @Test
    void aPastDay_isListedButNotActive_andIsReplacedWhenANewDayIsPlanned() {
        Bus bus = busWith(6, 20);
        LocalDate later = TODAY.plusDays(10); // ngày thứ 6 đã qua

        assertFalse(bus.hasPlannedMaintenance(later), "cột cũ đang giữ ngày đã qua");
        assertEquals(2, bus.allPlannedMaintenanceDays().size());
        assertEquals(List.of(TODAY.plusDays(20)), List.copyOf(bus.activeMaintenanceDays(later)));

        bus.addPlannedMaintenance(TODAY.plusDays(40), later);
        assertEquals(List.of(TODAY.plusDays(20), TODAY.plusDays(40)), List.copyOf(bus.allPlannedMaintenanceDays()));
        assertEquals(TODAY.plusDays(20), bus.getPlannedMaintenanceDate());
    }

    private static Bus busWith(int... daysAhead) {
        Bus bus = new Bus();
        for (int days : daysAhead) {
            bus.addPlannedMaintenance(TODAY.plusDays(days), TODAY);
        }
        return bus;
    }
}
