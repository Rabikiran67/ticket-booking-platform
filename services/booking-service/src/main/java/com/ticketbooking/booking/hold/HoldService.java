package com.ticketbooking.booking.hold;

import com.ticketbooking.booking.booking.BookingSeatRepository;
import com.ticketbooking.booking.catalog.CatalogGateway;
import com.ticketbooking.booking.catalog.CatalogSeatLayout;
import com.ticketbooking.booking.catalog.CatalogSeatLayout.Seat;
import com.ticketbooking.booking.catalog.CatalogShow;
import com.ticketbooking.booking.common.BadRequestException;
import com.ticketbooking.booking.common.GoneException;
import com.ticketbooking.booking.common.NotFoundException;
import com.ticketbooking.booking.common.SeatTakenException;
import com.ticketbooking.booking.common.ServiceUnavailableException;
import com.ticketbooking.booking.realtime.SeatChange;
import com.ticketbooking.booking.realtime.SeatUpdatePublisher;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import org.springframework.data.redis.RedisConnectionFailureException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Service;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.json.JsonMapper;

@Service
public class HoldService {

    private final CatalogGateway catalogGateway;
    private final BookingSeatRepository bookingSeatRepository;
    private final StringRedisTemplate redis;
    private final DefaultRedisScript<String> holdScript;
    private final DefaultRedisScript<Long> releaseScript;
    private final HoldProperties holdProperties;
    private final JsonMapper jsonMapper;
    private final SeatUpdatePublisher seatUpdates;

    public HoldService(
            CatalogGateway catalogGateway,
            BookingSeatRepository bookingSeatRepository,
            StringRedisTemplate redis,
            DefaultRedisScript<String> holdScript,
            DefaultRedisScript<Long> releaseScript,
            HoldProperties holdProperties,
            JsonMapper jsonMapper,
            SeatUpdatePublisher seatUpdates) {
        this.catalogGateway = catalogGateway;
        this.bookingSeatRepository = bookingSeatRepository;
        this.redis = redis;
        this.holdScript = holdScript;
        this.releaseScript = releaseScript;
        this.holdProperties = holdProperties;
        this.jsonMapper = jsonMapper;
        this.seatUpdates = seatUpdates;
    }

    public HoldResponse create(UUID userId, UUID showId, List<UUID> requestedSeatIds) {
        List<UUID> seatIds = distinct(requestedSeatIds);
        CatalogShow show = catalogGateway.requireBookable(showId);
        Map<UUID, HoldSeat> seatsById = seatsFor(showId, show);
        List<HoldSeat> chosen = new ArrayList<>();
        for (UUID seatId : seatIds) {
            HoldSeat seat = seatsById.get(seatId);
            if (seat == null) {
                throw new BadRequestException("A seat does not belong to this show");
            }
            chosen.add(seat);
        }
        List<UUID> alreadyBooked = bookingSeatRepository.findActiveSeatIds(showId, seatIds);
        if (!alreadyBooked.isEmpty()) {
            throw new SeatTakenException("Some seats are already booked", alreadyBooked);
        }
        UUID holdId = UUID.randomUUID();
        OffsetDateTime expiresAt = OffsetDateTime.now(ZoneOffset.UTC).plus(holdProperties.ttl());
        BigDecimal total = chosen.stream().map(HoldSeat::price).reduce(BigDecimal.ZERO, BigDecimal::add);
        HoldInfo info = new HoldInfo(holdId, userId, showId, List.copyOf(chosen), total, expiresAt);
        String previousHoldId = read(() -> redis.opsForValue().get(userHoldKey(userId, showId)));
        HoldInfo previous = previousHoldId == null ? null : readInfo(previousHoldId);
        String taken = acquire(info, previous);
        if (!taken.isBlank()) {
            throw new SeatTakenException("Some seats are already held", parseTaken(taken));
        }
        seatUpdates.changes(showId, changesFor(seatIds, previous));
        return HoldResponse.from(info, holdProperties.ttl().toSeconds());
    }

    public HoldResponse get(UUID userId, UUID holdId) {
        HoldInfo info = requireOwned(userId, holdId);
        Long ttl = read(() -> redis.getExpire(holdInfoKey(holdId), TimeUnit.SECONDS));
        long seconds = ttl == null || ttl < 0 ? 0 : ttl;
        return HoldResponse.from(info, seconds);
    }

    public void release(UUID userId, UUID holdId) {
        HoldInfo info = requireOwned(userId, holdId);
        releaseStored(info);
        seatUpdates.available(info.showId(), info.seats().stream().map(HoldSeat::seatId).toList());
    }

    public HoldInfo requireOwned(UUID userId, UUID holdId) {
        String json = read(() -> redis.opsForValue().get(holdInfoKey(holdId)));
        if (json == null) {
            throw new GoneException("Hold expired or not found");
        }
        HoldInfo info = parse(json);
        if (!info.userId().equals(userId)) {
            throw new NotFoundException("Hold not found");
        }
        return info;
    }

    public void releaseStored(HoldInfo info) {
        List<String> keys = info.seats().stream().map(seat -> seatKey(info.showId(), seat.seatId())).toList();
        read(() -> redis.execute(
                releaseScript,
                keys,
                info.holdId().toString(),
                holdInfoKey(info.holdId()),
                userHoldKey(info.userId(), info.showId())));
    }

    private String acquire(HoldInfo info, HoldInfo previous) {
        List<String> keys = new ArrayList<>();
        keys.add(holdInfoKey(info.holdId()));
        keys.add(userHoldKey(info.userId(), info.showId()));
        info.seats().forEach(seat -> keys.add(seatKey(info.showId(), seat.seatId())));
        List<String> args = new ArrayList<>();
        args.add(info.holdId().toString());
        args.add(Long.toString(holdProperties.ttl().toSeconds()));
        args.add(jsonMapper.writeValueAsString(info));
        args.add(previous == null ? "" : previous.holdId().toString());
        args.add(previous == null ? "" : holdInfoKey(previous.holdId()));
        if (previous != null) {
            previous.seats().forEach(seat -> args.add(seatKey(previous.showId(), seat.seatId())));
        }
        String result = read(() -> redis.execute(holdScript, keys, args.toArray()));
        return result == null ? "" : result;
    }

    private Map<UUID, HoldSeat> seatsFor(UUID showId, CatalogShow show) {
        CatalogSeatLayout layout = catalogGateway.getSeats(showId);
        Map<String, BigDecimal> prices = new LinkedHashMap<>();
        if (show.prices() != null) {
            show.prices().forEach(price -> prices.put(price.seatType(), price.price()));
        }
        Map<UUID, HoldSeat> seats = new LinkedHashMap<>();
        if (layout.rows() == null) {
            return seats;
        }
        for (CatalogSeatLayout.Row row : layout.rows()) {
            if (row.seats() == null) {
                continue;
            }
            for (Seat seat : row.seats()) {
                BigDecimal price = prices.get(seat.seatType());
                if (price == null) {
                    throw new BadRequestException("No price for seat type " + seat.seatType());
                }
                seats.put(seat.id(), new HoldSeat(seat.id(), row.rowLabel() + "-" + seat.seatNumber(), seat.seatType(), price));
            }
        }
        return seats;
    }

    private HoldInfo readInfo(String holdId) {
        String json = read(() -> redis.opsForValue().get(holdInfoKey(UUID.fromString(holdId))));
        return json == null ? null : parse(json);
    }

    private HoldInfo parse(String json) {
        try {
            return jsonMapper.readValue(json, HoldInfo.class);
        } catch (JacksonException exception) {
            throw new ServiceUnavailableException("Seat holds are unavailable");
        }
    }

    private List<UUID> parseTaken(String takenKeys) {
        List<UUID> ids = new ArrayList<>();
        for (String key : takenKeys.split(",")) {
            int split = key.lastIndexOf(':');
            ids.add(UUID.fromString(key.substring(split + 1)));
        }
        return ids;
    }

    private static List<SeatChange> changesFor(List<UUID> seatIds, HoldInfo previous) {
        ArrayList<SeatChange> changes = new ArrayList<>();
        HashSet<UUID> next = new HashSet<>(seatIds);
        if (previous != null) {
            for (HoldSeat old : previous.seats()) {
                if (!next.contains(old.seatId())) {
                    changes.add(new SeatChange(old.seatId(), "AVAILABLE"));
                }
            }
        }
        for (UUID seatId : seatIds) {
            changes.add(new SeatChange(seatId, "HELD"));
        }
        return changes;
    }

    private static List<UUID> distinct(List<UUID> seatIds) {
        LinkedHashSet<UUID> unique = new LinkedHashSet<>(seatIds);
        if (unique.size() != seatIds.size()) {
            throw new BadRequestException("Seat ids must be unique");
        }
        return List.copyOf(unique);
    }

    private <T> T read(RedisRead<T> read) {
        try {
            return read.get();
        } catch (RedisConnectionFailureException exception) {
            throw new ServiceUnavailableException("Seat holds are unavailable");
        }
    }

    public static String seatKey(UUID showId, UUID seatId) {
        return "hold:" + showId + ":" + seatId;
    }

    static String holdInfoKey(UUID holdId) {
        return "holdinfo:" + holdId;
    }

    static String userHoldKey(UUID userId, UUID showId) {
        return "userhold:" + userId + ":" + showId;
    }

    @FunctionalInterface
    private interface RedisRead<T> {
        T get();
    }
}
