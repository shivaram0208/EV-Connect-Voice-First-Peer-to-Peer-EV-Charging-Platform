package com.evconnect;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.evconnect.geo.GeoUtils;
import com.evconnect.geo.SpatialGrid;
import com.evconnect.util.ChargeCalculator;
import com.evconnect.util.Privacy;
import com.evconnect.voice.VoiceCommand;
import com.evconnect.voice.VoiceIntentParser;
import java.util.Comparator;
import java.util.List;
import java.util.Random;
import org.junit.jupiter.api.Test;

class CoreLogicTest {
    private final VoiceIntentParser parser = new VoiceIntentParser();

    @Test
    void spatialIndexMatchesBruteForce() {
        Random random = new Random(7);
        SpatialGrid grid = new SpatialGrid();
        List<SpatialGrid.Point> points = java.util.stream.LongStream.range(0, 2000)
                .mapToObj(i -> new SpatialGrid.Point(i, 8 + random.nextDouble() * 27, 69 + random.nextDouble() * 25))
                .toList();
        points.forEach(grid::add);
        List<Long> expected = points.stream()
                .sorted(Comparator.comparingDouble((SpatialGrid.Point p) -> GeoUtils.haversineKm(11, 77, p.lat(), p.lng())))
                .limit(5).map(SpatialGrid.Point::id).toList();
        assertEquals(expected, grid.nearest(11, 77, 5).stream().map(SpatialGrid.Hit::id).toList());
    }

    @Test
    void understandsEnglishAndIndianLanguages() {
        VoiceCommand c = parser.parse("Show chargers available within 5 kilometres");
        assertEquals(VoiceCommand.Intent.SEARCH, c.intent);
        assertEquals(5.0, c.radiusKm);
        assertTrue(c.availableOnly);
        assertEquals(VoiceCommand.Intent.SEARCH, parser.parse("அருகில் உள்ள சார்ஜிங் நிலையத்தைக் காட்டு").intent);
        assertEquals(VoiceCommand.Intent.BOOK, parser.parse("पहला स्टेशन बुक करो").intent);
    }

    @Test
    void calculatesChargingTimeAndCost() {
        ChargeCalculator.Estimate e = ChargeCalculator.toTarget(30, 20, 80, 7.4, 0, 15);
        assertEquals(163, e.minutes());
        assertEquals(300.0, e.cost());
    }

    @Test
    void hidesPhoneNumbersInChat() {
        assertEquals("call [number hidden]", Privacy.mask("call 98765 43210"));
    }
}
