package giang.com.BusManagement.service;

import giang.com.BusManagement.domain.Bus;
import giang.com.BusManagement.domain.Driver;
import giang.com.BusManagement.domain.LocationRule;
import giang.com.BusManagement.domain.Trip;
import giang.com.BusManagement.domain.TripStatus;
import giang.com.BusManagement.dto.TripFollowUpDto;
import giang.com.BusManagement.dto.TripFollowUpDto.Kind;
import giang.com.BusManagement.repository.BusRepository;
import giang.com.BusManagement.repository.DriverRepository;
import giang.com.BusManagement.repository.TripRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * ĐỔI XE, ĐỔI NGƯỜI Ở MỘT CHUYẾN THÌ CHUYẾN SAU THIẾU AI (chủ dự án chốt 2026-12-23).
 *
 * <p>Chuyến đi và chuyến về là hai chuyến riêng, chỉ nối nhau qua vị trí: xe tới bến xa bằng chuyến này thì mới chạy
 * được chuyến kế từ bến đó. Đổi xe A thành xe B ở chuyến đi thì A không tới bến xa, mà chuyến về vẫn ghi A. Người cũng
 * vậy, và chuyến kế của người có thể khác chuyến kế của xe: máy chọn riêng từng chuyến, nên tài xế lên Đà Lạt buổi
 * sáng có thể về hôm sau bằng một xe khác (8 giờ lái/ngày). Vì thế xe và mỗi người được xét RIÊNG, mỗi thứ một dòng.
 *
 * <p>Ngoại lệ là lượt đi và lượt về của một vòng dự báo đã duyệt (Trip.forecastLoopId): cả vòng dùng chung một xe,
 * một kíp (QĐ-26), nên chỉ có một dòng "đổi lượt kia cho giống".
 *
 * <p>Người quyết, máy chỉ nhắc (QĐ-23): không gì bị chặn, không gì tự đổi. Bấm "Đổi ngay" là lưu form Sửa hộ Admin —
 * cùng {@link TripService#updateManualTrip(Trip, TripService.EditBaseline)}, cùng mọi luật. {@link #refusal} trả lời cho
 * cả lúc hiện hộp lẫn lúc bấm, nên nút đã hiện thì bấm được, trừ khi dữ liệu vừa đổi. "Để sau" không ghi gì; chuyến
 * đó mang nhãn "không ở bến đi" ở danh sách chuyến ({@link #misplaced}) tới khi được sửa.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class TripFollowUpService {

    /** Chuyến còn sửa được xe, người (cùng tập với chính sách sửa của AdminTripManagementController, trừ CANCELLED). */
    private static final Set<TripStatus> EDITABLE = Set.of(TripStatus.PENDING_APPROVAL, TripStatus.ACTIVE);

    /** Nạp lịch từ chừng này ngày trước để biết xe, người đang ở đâu; ai không chạy chuyến nào trong đó thì hỏi DB. */
    private static final int LOOK_BACK_DAYS = 7;

    private final TripService tripService;
    private final TripRepository tripRepository;
    private final BusRepository busRepository;
    private final DriverRepository driverRepository;

    /** Kết quả một lần "Đổi ngay": câu báo, cảnh báo của lần lưu (nếu có), và các dòng phát sinh từ chính lần đổi đó. */
    public record Applied(String message, String warning, List<TripFollowUpDto> next) {
    }

    /**
     * Một chuyến có xe hay người không ở bến đi, theo lịch hiện tại.
     *
     * @param busAt  bến mà xe đang đứng lúc khởi hành; null = xe không sao
     * @param people "tên (đang ở bến nào)" của từng người; rỗng = kíp không sao
     */
    public record Misplaced(String busAt, List<String> people) {
    }

    /**
     * Danh tính một dòng. ids: BUS = xe cũ, xe mới; PERSON = người cũ, người mới (0 = không có ai thay); LOOP = xe và
     * kíp của chuyến vừa sửa, để dòng của một trang cũ không áp nhầm khi chuyến đó đã được sửa lần nữa.
     */
    private record Key(Kind kind, Long sourceId, Long targetId, List<Long> ids) {

        String token() {
            return Stream.concat(Stream.of(kind.name(), sourceId.toString(), targetId.toString()),
                    ids.stream().map(String::valueOf)).collect(Collectors.joining("-"));
        }

        static Key parse(String token) {
            try {
                String[] parts = token.split("-");
                Kind kind = Kind.valueOf(parts[0]);
                List<Long> ids = Arrays.stream(parts).skip(3).map(Long::valueOf).toList();
                if (kind != Kind.LOOP && ids.size() != 2) {
                    throw new IllegalArgumentException(token);
                }
                return new Key(kind, Long.valueOf(parts[1]), Long.valueOf(parts[2]), ids);
            } catch (RuntimeException e) {
                throw new IllegalArgumentException("Yêu cầu đổi theo không hợp lệ. Hãy tải lại danh sách chuyến.");
            }
        }
    }

    // =========================================================================
    // TÌM: chuyến nào thiếu xe, thiếu người sau khi chuyến tripId vừa được sửa
    // =========================================================================

    /**
     * Gọi sau khi lưu form Sửa. Chỉ xét khi xe hay kíp vừa đổi; chuyến đã hủy thì không đưa ai đi đâu nên không có gì
     * để đổi theo (nhãn ở danh sách chuyến vẫn báo). Tuyến chưa có bến thì không biết vị trí, cũng không xét.
     *
     * @param before bản chụp trước khi sửa — cùng bản mà updateManualTrip nhận
     */
    @Transactional(readOnly = true)
    public List<TripFollowUpDto> after(Long tripId, TripService.EditBaseline before) {
        Trip source = tripRepository.findByIdWithDetails(tripId).orElse(null);
        if (source == null || source.getStatus() == TripStatus.CANCELLED || before.sameCrew(source)
                || LocationRule.legOf(source) == null) {
            return List.of();
        }
        List<Key> keys = loopKeys(source);
        if (keys.isEmpty()) {
            LocalDateTime since = before.arrival() != null ? before.arrival() : source.getArrivalTimeExpected();
            keys = new ArrayList<>();
            busKey(source, before.busId(), since).ifPresent(keys::add);
            keys.addAll(personKeys(source, replacedPeople(before, source), since));
        }
        return keys.stream().map(this::evaluate).flatMap(Optional::stream).toList();
    }

    /** Lượt còn sửa được của cùng vòng mà không cùng xe, cùng kíp (không kể vai) với chuyến vừa sửa. */
    private List<Key> loopKeys(Trip source) {
        if (source.getForecastLoopId() == null) {
            return List.of();
        }
        return tripRepository.findByForecastLoopIdOrderByDepartureTimeAsc(source.getForecastLoopId()).stream()
                .filter(leg -> !leg.getId().equals(source.getId()) && EDITABLE.contains(leg.getStatus()))
                .filter(leg -> !sameBusAndPeople(leg, source))
                .map(leg -> new Key(Kind.LOOP, source.getId(), leg.getId(), crewOf(source)))
                .toList();
    }

    /**
     * Chuyến thiếu xe: trước hết là chuyến kế của chính chiếc xe vừa bị thay. Chuyến đó không sao thì tìm chuyến sớm
     * nhất đang thiếu xe ở bến đến — khi Admin đổi A → B rồi đổi tiếp B → C, chuyến về vẫn ghi A chứ không ghi B.
     */
    private Optional<Key> busKey(Trip source, Long oldBusId, LocalDateTime since) {
        if (source.getBus() == null || source.getBus().getId().equals(oldBusId)) {
            return Optional.empty();
        }
        Long newBusId = source.getBus().getId();
        Optional<Trip> target = Optional.ofNullable(oldBusId).flatMap(busRepository::findById)
                .flatMap(bus -> tripRepository
                        .findFirstByBusAndStatusInAndDepartureTimeGreaterThanEqualOrderByDepartureTimeAscIdAsc(
                                bus, TripService.LOCATION_STATUSES, since))
                .filter(trip -> EDITABLE.contains(trip.getStatus()) && busAway(trip) != null);
        if (target.isEmpty()) {
            target = tripsLeavingTheDestination(source).stream()
                    .filter(trip -> trip.getBus() != null && !trip.getBus().getId().equals(newBusId))
                    .filter(trip -> busAway(trip) != null)
                    .findFirst();
        }
        return target.map(trip -> new Key(Kind.BUS, source.getId(), trip.getId(),
                List.of(trip.getBus().getId(), newBusId)));
    }

    /**
     * Cùng cách tìm cho từng người vừa bị thay: chuyến kế của chính họ, cho MỌI người trước; ai không có thì người vào
     * thay mới được ghép với một chỗ đang thiếu người ở bến đến mà chưa dòng nào nói tới, và họ chưa ngồi sẵn ở đó.
     */
    private List<Key> personKeys(Trip source, Map<Long, Long> swaps, LocalDateTime since) {
        List<Key> keys = new ArrayList<>();
        List<Long> unmatched = new ArrayList<>();
        swaps.forEach((oldId, newId) -> driverRepository.findById(oldId)
                .flatMap(person -> tripService.personTripDepartingFrom(person, since)
                        .filter(trip -> EDITABLE.contains(trip.getStatus()) && personAway(person, trip) != null))
                .ifPresentOrElse(trip -> keys.add(new Key(Kind.PERSON, source.getId(), trip.getId(),
                        List.of(oldId, newId != null ? newId : 0L))), () -> unmatched.add(newId)));
        for (Long newId : unmatched) {
            if (newId == null) {
                continue;
            }
            tripsLeavingTheDestination(source).stream()
                    .filter(trip -> personIn(trip, newId) == null)
                    .flatMap(trip -> people(trip).stream().filter(person -> personAway(person, trip) != null)
                            .map(person -> new Key(Kind.PERSON, source.getId(), trip.getId(),
                                    List.of(person.getUserId(), newId))))
                    .filter(key -> keys.stream().noneMatch(other -> other.targetId().equals(key.targetId())
                            && other.ids().get(0).equals(key.ids().get(0))))
                    .findFirst().ifPresent(keys::add);
        }
        return keys;
    }

    /**
     * Chuyến còn sửa được, đi từ bến đến của chuyến vừa sửa trong số ngày mà một xe tăng cường tìm lượt về
     * (LoopEconomics.COMPANION_SEARCH_DAYS), sớm trước. Xa hơn thế thì không còn là chuyến về của lần chạy này.
     */
    private List<Trip> tripsLeavingTheDestination(Trip source) {
        LocalDateTime from = TripService.arrivalOf(source);
        Long station = source.getRoute().getDestinationStation().getId();
        return tripRepository.findScheduleForAvailability(EDITABLE, from,
                        from.plusDays(LoopEconomics.COMPANION_SEARCH_DAYS)).stream()
                .filter(trip -> !trip.getDepartureTime().isBefore(from)
                        && station.equals(TripService.departureStationOf(trip)))
                .sorted(Comparator.comparing(Trip::getDepartureTime).thenComparing(Trip::getId))
                .toList();
    }

    /**
     * Ai thay ai: người đã rời chuyến → người vừa vào chuyến (null = không có ai). Cùng vai thì ghép với nhau trước
     * (tài xế chính, phụ xe), còn lại ghép theo thứ tự. Hai người chỉ đổi vai cho nhau thì không ai rời chuyến.
     */
    private static Map<Long, Long> replacedPeople(TripService.EditBaseline before, Trip now) {
        List<Long> old = Stream.concat(Stream.of(before.driverId(), before.assistantId()),
                before.coDriverIds().stream().sorted()).toList();
        List<Long> current = Stream.concat(Stream.of(idOf(now.getDriver()), idOf(now.getAssistant())),
                now.getCoDrivers().stream().map(Driver::getUserId).sorted()).toList();
        Map<Long, Long> swaps = new LinkedHashMap<>();
        Set<Long> left = new LinkedHashSet<>(old);
        left.remove(null);
        left.removeAll(current);
        Set<Long> joined = new LinkedHashSet<>(current);
        joined.remove(null);
        joined.removeAll(old);
        for (int role = 0; role < 2; role++) {
            if (left.contains(old.get(role)) && joined.remove(current.get(role))) {
                left.remove(old.get(role));
                swaps.put(old.get(role), current.get(role));
            }
        }
        for (Long person : left) {
            Long next = joined.stream().findFirst().orElse(null);
            joined.remove(next);
            swaps.put(person, next);
        }
        return swaps;
    }

    // =========================================================================
    // MỘT DÒNG: còn đúng không, và đổi ngay được không
    // =========================================================================

    /** Các dòng còn lại của hộp, tính lại theo dữ liệu lúc này; dòng nào hết việc thì biến mất. */
    @Transactional(readOnly = true)
    public List<TripFollowUpDto> refresh(Collection<String> tokens) {
        return tokens.stream().distinct().map(Key::parse).map(this::evaluate).flatMap(Optional::stream).toList();
    }

    /** Hộp sau một lần "Đổi ngay": các dòng còn lại, rồi các dòng mới phát sinh mà chưa có dòng nào nói tới. */
    @Transactional(readOnly = true)
    public List<TripFollowUpDto> remaining(Collection<String> tokens, List<TripFollowUpDto> found) {
        List<TripFollowUpDto> lines = new ArrayList<>(refresh(tokens));
        for (TripFollowUpDto line : found) {
            if (lines.stream().noneMatch(other -> other.kind() == line.kind() && other.tripId().equals(line.tripId())
                    && other.current().equals(line.current()))) {
                lines.add(line);
            }
        }
        return lines;
    }

    private Optional<TripFollowUpDto> evaluate(Key key) {
        Trip source = tripRepository.findByIdWithDetails(key.sourceId()).orElse(null);
        Trip target = tripRepository.findByIdWithDetails(key.targetId()).orElse(null);
        if (source == null || target == null || !stillNeeded(key, source, target)) {
            return Optional.empty();
        }
        Trip proposed = proposed(key, source, target);
        return Optional.of(new TripFollowUpDto(key.token(), key.kind(), source.getId(), target.getId(),
                target.getDepartureTime(), target.getRoute().getDeparturePointDisplay(),
                target.getRoute().getDestinationPointDisplay(), currentLabel(key, target),
                replacementLabel(key, source), target.getTotalSeats(), proposed.getTotalSeats(),
                refusal(key, source, target, proposed)));
    }

    /** Dòng còn đúng: chuyến vừa sửa vẫn chạy với xe / người mới, và chuyến kia vẫn ghi xe / người cũ đang ở bến khác. */
    private boolean stillNeeded(Key key, Trip source, Trip target) {
        if (source.getStatus() == TripStatus.CANCELLED || !EDITABLE.contains(target.getStatus())) {
            return false;
        }
        return switch (key.kind()) {
            case BUS -> isBus(source, key.ids().get(1)) && isBus(target, key.ids().get(0)) && busAway(target) != null;
            case PERSON -> {
                Driver old = personIn(target, key.ids().get(0));
                Long newId = key.ids().get(1);
                yield old != null && personAway(old, target) != null
                        && (newId == 0 || personIn(source, newId) != null);
            }
            case LOOP -> source.getForecastLoopId() != null
                    && source.getForecastLoopId().equals(target.getForecastLoopId())
                    && key.ids().equals(crewOf(source)) && !sameBusAndPeople(target, source);
        };
    }

    /**
     * Bản nháp của chuyến kia sau khi đổi — không phải entity đang quản lý, nên tính thử không ghi gì. Đổi xe thì số
     * ghế theo số chỗ của xe mới, như form Sửa tự điền (lỗi #47).
     */
    private static Trip proposed(Key key, Trip source, Trip target) {
        Trip draft = new Trip();
        draft.setId(target.getId());
        draft.setRoute(target.getRoute());
        draft.setDepartureTime(target.getDepartureTime());
        draft.setArrivalTimeExpected(target.getArrivalTimeExpected());
        draft.setStatus(target.getStatus());
        draft.setPrice(target.getPrice());
        draft.setTicketsSold(target.getTicketsSold());
        draft.setTotalSeats(target.getTotalSeats());
        draft.setBus(key.kind() == Kind.PERSON ? target.getBus() : source.getBus());
        Integer capacity = draft.getBus() != null ? TripService.seatCapacityOf(draft.getBus()) : null;
        if (capacity != null && !draft.getBus().equals(target.getBus())) {
            draft.setTotalSeats(capacity);
        }
        Trip crew = key.kind() == Kind.LOOP ? source : target;
        Function<Driver, Driver> swap = person -> key.kind() == Kind.PERSON && person != null
                && person.getUserId().equals(key.ids().get(0)) ? personIn(source, key.ids().get(1)) : person;
        draft.setDriver(swap.apply(crew.getDriver()));
        draft.setAssistant(swap.apply(crew.getAssistant()));
        draft.setCoDrivers(crew.getCoDrivers().stream().map(swap).filter(Objects::nonNull)
                .collect(Collectors.toCollection(ArrayList::new)));
        return draft;
    }

    /**
     * Vì sao chưa đổi ngay được; null = đổi được. Đủ các cổng mà lần lưu sẽ đi qua, cộng vị trí và km của cả hai
     * chuyến: máy đề xuất thì chặt hơn cổng (QĐ-23) — không mời một xe, một người rồi để chính họ kẹt ở chuyến sau.
     */
    private String refusal(Key key, Trip source, Trip target, Trip proposed) {
        if (key.kind() == Kind.PERSON && key.ids().get(1) == 0) {
            return "Chuyến #" + source.getId() + " không có ai thay vào chỗ người này.";
        }
        String locked = tripService.crewLockReason(target);
        if (locked != null) {
            return locked;
        }
        boolean newBus = !Objects.equals(proposed.getBus(), target.getBus());
        if (newBus && proposed.getTotalSeats() < target.getTicketsSold()) {
            return "Xe " + proposed.getBus().getLicensePlate() + " chỉ có " + proposed.getTotalSeats()
                    + " chỗ, chuyến đã bán " + target.getTicketsSold() + " vé.";
        }
        String gate = tripService.saveRefusal(proposed);
        if (gate != null) {
            return gate;
        }
        if (newBus) {
            String bus = tripService.busFollowRefusal(proposed.getBus(), source, target);
            if (bus != null) {
                return bus;
            }
        }
        Set<Long> already = TripService.peopleOf(target);
        return people(proposed).stream().filter(person -> !already.contains(person.getUserId()))
                .map(person -> tripService.personFollowRefusal(person, target))
                .filter(Objects::nonNull).findFirst().orElse(null);
    }

    // =========================================================================
    // "ĐỔI NGAY"
    // =========================================================================

    /**
     * Áp một dòng: hỏi lại từ đầu, rồi lưu qua đúng lối của form Sửa. Không còn hợp lệ thì ném kèm lý do và không ghi
     * gì. Lần đổi này cũng là một lần sửa chuyến, nên trả về luôn các chuyến mà chính nó làm thiếu xe, thiếu người.
     */
    @Transactional
    public Applied apply(String token) {
        Key key = Key.parse(token);
        TripFollowUpDto line = evaluate(key).orElseThrow(() -> new IllegalStateException("Chuyến #" + key.targetId()
                + " không còn cần đổi theo chuyến #" + key.sourceId() + " — một trong hai vừa được sửa."));
        if (line.refusal() != null) {
            throw new IllegalStateException(line.refusal());
        }
        Trip source = tripRepository.findByIdWithDetails(key.sourceId()).orElseThrow();
        Trip target = tripRepository.findByIdWithDetails(key.targetId()).orElseThrow();
        Trip proposed = proposed(key, source, target);
        TripService.EditBaseline before = TripService.EditBaseline.of(target);
        target.setBus(proposed.getBus());
        target.setTotalSeats(proposed.getTotalSeats());
        target.setDriver(proposed.getDriver());
        target.setAssistant(proposed.getAssistant());
        target.getCoDrivers().clear();
        target.getCoDrivers().addAll(proposed.getCoDrivers());
        String warning = tripService.updateManualTrip(target, before);
        log.info("🔁 Đổi theo chuyến #{}: chuyến #{} — {} → {}", source.getId(), target.getId(), line.current(),
                line.replacement());
        return new Applied("Đã đổi chuyến #" + target.getId() + ": " + line.current() + " → " + line.replacement()
                + (line.seats() == line.newSeats() ? "" : ", mở bán " + line.newSeats() + " ghế") + ".",
                warning, after(target.getId(), before));
    }

    // =========================================================================
    // NHÃN Ở DANH SÁCH CHUYẾN
    // =========================================================================

    /**
     * Các chuyến (từ hôm nay, chưa xuất phát) mà theo lịch xe hay người không đứng ở bến đi lúc khởi hành. Cùng luật với
     * ghi chú "⚠ đang ở …" của ô chọn. Ai không có chuyến nào trong lịch đã nạp thì hỏi DB. Không biết đang ở đâu (chưa
     * có bến nhà, chưa chạy chuyến nào) thì không gắn nhãn: nhãn nói "đang ở chỗ khác".
     *
     * @param everyStatus trips không lọc theo trạng thái, và có cả chuyến đã kết thúc của ít nhất LOOK_BACK_DAYS ngày
     *                    gần nhất: nó đã là lịch cần xem, khỏi quét bảng trips lần nữa
     */
    @Transactional(readOnly = true)
    public Map<Long, Misplaced> misplaced(Collection<Trip> trips, boolean everyStatus) {
        LocalDateTime today = LocalDate.now().atStartOfDay();
        List<Trip> upcoming = trips.stream().filter(trip -> EDITABLE.contains(trip.getStatus())
                && LocationRule.legOf(trip) != null && !trip.getDepartureTime().isBefore(today)).toList();
        if (upcoming.isEmpty()) {
            return Map.of();
        }
        Map<Long, List<LocationRule.Leg>> busLegs = new HashMap<>();
        Map<Long, List<LocationRule.Leg>> personLegs = new HashMap<>();
        LocalDateTime since = today.minusDays(LOOK_BACK_DAYS);
        // Cùng câu truy vấn với trang danh sách: nó nạp sẵn cả tài xế phụ, nên không có truy vấn theo từng chuyến.
        Collection<Trip> schedule = everyStatus ? trips
                : tripRepository.findForTripList(TripService.LOCATION_STATUSES, TripService.LOCATION_STATUSES, since);
        for (Trip trip : schedule) {
            LocationRule.Leg leg = LocationRule.legOf(trip); // null với chuyến đã hủy
            if (leg == null || leg.departure().isBefore(since)) {
                continue;
            }
            if (trip.getBus() != null) {
                busLegs.computeIfAbsent(trip.getBus().getId(), id -> new ArrayList<>()).add(leg);
            }
            for (Long person : TripService.peopleOf(trip)) {
                personLegs.computeIfAbsent(person, id -> new ArrayList<>()).add(leg);
            }
        }
        Map<Long, Misplaced> result = new HashMap<>();
        Map<Long, String> names = new HashMap<>();
        for (Trip trip : upcoming) {
            LocalDateTime departure = trip.getDepartureTime();
            Long start = TripService.departureStationOf(trip);
            String busAt = trip.getBus() == null ? null : awayFrom(start,
                    stationAt(busLegs.get(trip.getBus().getId()), departure,
                            () -> tripService.busStationAt(trip.getBus(), departure, null)), names);
            List<String> people = new ArrayList<>();
            for (Driver person : people(trip)) {
                String at = awayFrom(start, stationAt(personLegs.get(person.getUserId()), departure,
                        () -> tripService.personStationAt(person, departure, null)), names);
                if (at != null) {
                    people.add(person.getUser().getFullName() + " (đang ở " + at + ")");
                }
            }
            if (busAt != null || !people.isEmpty()) {
                result.put(trip.getId(), new Misplaced(busAt, people));
            }
        }
        return result;
    }

    private static Long stationAt(List<LocationRule.Leg> legs, LocalDateTime t, java.util.function.Supplier<Long> ask) {
        LocationRule.Leg last = LocationRule.lastLegArrivedBy(legs, t);
        return last != null ? last.toStationId() : ask.get();
    }

    /** Tên bến đang đứng khi biết chắc là khác bến đi; null khi đúng bến, hay không biết. */
    private String awayFrom(Long start, Long at, Map<Long, String> names) {
        return at == null || at.equals(start) ? null : names.computeIfAbsent(at, tripService::stationName);
    }

    private String busAway(Trip trip) {
        return LocationRule.legOf(trip) == null ? null : awayFrom(TripService.departureStationOf(trip),
                tripService.busStationAt(trip.getBus(), trip.getDepartureTime(), null), new HashMap<>());
    }

    private String personAway(Driver person, Trip trip) {
        return LocationRule.legOf(trip) == null ? null : awayFrom(TripService.departureStationOf(trip),
                tripService.personStationAt(person, trip.getDepartureTime(), null), new HashMap<>());
    }

    // =========================================================================
    // XE VÀ KÍP CỦA MỘT CHUYẾN
    // =========================================================================

    private static List<Driver> people(Trip trip) {
        return Stream.concat(Stream.of(trip.getDriver(), trip.getAssistant()).filter(Objects::nonNull),
                trip.getCoDrivers().stream()).toList();
    }

    private static Driver personIn(Trip trip, Long userId) {
        return people(trip).stream().filter(person -> person.getUserId().equals(userId)).findFirst().orElse(null);
    }

    private static boolean isBus(Trip trip, Long busId) {
        return trip.getBus() != null && trip.getBus().getId().equals(busId);
    }

    private static boolean sameBusAndPeople(Trip a, Trip b) {
        return Objects.equals(a.getBus(), b.getBus()) && TripService.peopleOf(a).equals(TripService.peopleOf(b));
    }

    private static Long idOf(Driver person) {
        return person != null ? person.getUserId() : null;
    }

    /** Xe, tài xế chính, phụ xe, rồi các tài xế phụ theo id; 0 = trống. */
    private static List<Long> crewOf(Trip trip) {
        return Stream.concat(
                Stream.of(trip.getBus() != null ? trip.getBus().getId() : null, idOf(trip.getDriver()),
                        idOf(trip.getAssistant())).map(id -> id != null ? id : 0L),
                trip.getCoDrivers().stream().map(Driver::getUserId).sorted()).toList();
    }

    private static String currentLabel(Key key, Trip target) {
        return switch (key.kind()) {
            case BUS -> "xe " + target.getBus().getLicensePlate();
            case PERSON -> personIn(target, key.ids().get(0)).getUser().getFullName() + " ("
                    + roleOf(target, key.ids().get(0)) + ")";
            case LOOP -> crewLabel(target);
        };
    }

    private static String replacementLabel(Key key, Trip source) {
        return switch (key.kind()) {
            case BUS -> "xe " + source.getBus().getLicensePlate();
            case PERSON -> key.ids().get(1) == 0 ? null
                    : personIn(source, key.ids().get(1)).getUser().getFullName();
            case LOOP -> crewLabel(source);
        };
    }

    private static String roleOf(Trip trip, Long userId) {
        return userId.equals(idOf(trip.getDriver())) ? "tài xế chính"
                : userId.equals(idOf(trip.getAssistant())) ? "phụ xe" : "tài xế phụ";
    }

    private static String crewLabel(Trip trip) {
        Bus bus = trip.getBus();
        return (bus != null ? "xe " + bus.getLicensePlate() : "chưa có xe") + ", "
                + people(trip).stream().map(person -> person.getUser().getFullName()).collect(Collectors.joining(", "));
    }
}
