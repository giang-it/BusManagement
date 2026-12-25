package giang.com.BusManagement.domain;

import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

/** Lỗi #51 — luật giờ của Xuất phát và Hoàn thành, trên chuyến 15:00 → 18:00. Hàm thuần, không cần Spring. */
class TripTimingRuleTest {

    private static final LocalDateTime DEPARTURE = LocalDateTime.of(2026, 12, 26, 15, 0);

    private static Trip trip(LocalDateTime arrival, Integer routeMinutes) {
        Trip trip = new Trip();
        trip.setId(1L);
        trip.setDepartureTime(DEPARTURE);
        trip.setArrivalTimeExpected(arrival);
        if (routeMinutes != null) {
            Route route = new Route();
            route.setEstimatedDuration(routeMinutes);
            trip.setRoute(route);
        }
        return trip;
    }

    @Test
    void departing_opensExactlyThirtyMinutesBefore_andNeverCloses() {
        assertNotNull(TripTimingRule.departRefusal(DEPARTURE, DEPARTURE.minusMinutes(30).minusSeconds(1)));
        assertNull(TripTimingRule.departRefusal(DEPARTURE, DEPARTURE.minusMinutes(30)), "đúng 14:30 thì được");
        assertNull(TripTimingRule.departRefusal(DEPARTURE, DEPARTURE.plusDays(3)), "chuyến trễ vẫn xuất phát được");
        assertNull(TripTimingRule.departRefusal(null, DEPARTURE), "chưa có giờ đi thì không có gì để so");
    }

    @Test
    void completing_opensExactlyThirtyMinutesBeforeTheExpectedArrival_andNeverCloses() {
        Trip trip = trip(DEPARTURE.plusHours(3), 60);

        assertEquals(LocalDateTime.of(2026, 12, 26, 17, 30), TripTimingRule.completeFrom(trip));
        assertNotNull(TripTimingRule.completeRefusal(trip, DEPARTURE.plusMinutes(149)));
        assertNull(TripTimingRule.completeRefusal(trip, DEPARTURE.plusMinutes(150)), "đúng 17:30 thì được");
        assertNull(TripTimingRule.completeRefusal(trip, DEPARTURE.plusDays(3)));
    }

    @Test
    void aTripWithoutAnArrivalTime_usesTheRouteDuration() {
        assertEquals(DEPARTURE.plusHours(2), TripTimingRule.expectedArrival(trip(null, 120)));
        assertEquals(DEPARTURE, TripTimingRule.expectedArrival(trip(null, null)));
    }

    /** Hai chuyến liền nhau cách đúng 1 giờ (mức nghỉ ít nhất của xe): hoàn thành được trước khi chuyến sau tới giờ bấm. */
    @Test
    void theRuleNeverLocksABusBetweenTwoTripsAnHourApart() {
        Trip first = trip(DEPARTURE.minusHours(1), 60);

        assertEquals(LocalDateTime.of(2026, 12, 26, 13, 30), TripTimingRule.completeFrom(first));
        assertEquals(LocalDateTime.of(2026, 12, 26, 14, 30), TripTimingRule.departFrom(DEPARTURE));
    }
}
