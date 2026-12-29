package com.tilepad.tweakcore;

import org.junit.Test;
import java.util.*;
import static org.junit.Assert.*;

public class TravelTweaksTest {
    private static final int[] SCHEDULE = {22, 3, 6, 1, 31, 7, 31, 7, 3, 11, 12, 13};
    @Test public void theStatusDistanceIsFineNearHomeAndCoarseBeyond() {
        double mile = ChargeAwayPolicy.MILE_M;
        assertEquals("0.0 miles from Home. ", ChargeAwayPolicy.fromHome(20));
        assertEquals("1.5 miles from Home. ", ChargeAwayPolicy.fromHome(1.52 * mile));
        assertEquals("2.0 miles from Home. ", ChargeAwayPolicy.fromHome(1.99 * mile));
        assertEquals("2 miles from Home. ", ChargeAwayPolicy.fromHome(2.1 * mile));
        assertEquals("1234 miles from Home. ", ChargeAwayPolicy.fromHome(1234.4 * mile));
        // 50 miles at 60 mph, read every ten seconds: a new text about once a mile, not at each of the 300 readings.
        int texts = 0; String last = "";
        for (int i = 0; i <= 300; i++) { String now = ChargeAwayPolicy.fromHome(i * mile / 6); if (!now.equals(last)) texts++; last = now; }
        assertTrue("" + texts, texts <= 62);
        for (double miles = 0; miles < 300; miles += 0.07)
            assertEquals("… miles from Home. ", ChargeAwayPolicy.fromHome(miles * mile).replaceAll("\\d+(\\.\\d+)? miles from Home", "… miles from Home"));
    }
    @Test public void gpsParserUsesGpsNotPassiveOrOtherLocations() throws Exception {
        VehicleLocation f = VehicleLocation.parse("Last Known Locations:\n passive: Location[gps 88,99 acc=1 et=+1s]\n gps: Location[gps 35.1,-78.2 acc=3 accH=4 gpsstatus=3 t=123 et=+1d2h3m4s5ms alt=90]\n");
        assertEquals(35.1, f.latitude, .00001); assertEquals(-78.2, f.longitude, .00001);
        assertEquals(93784005L, f.elapsedMs); assertEquals(3, f.accuracy, 0);
    }
    @Test public void sdkLocationFormatWorksWithoutOemExtras() throws Exception {
        VehicleLocation f = VehicleLocation.parse("  gps: Location[gps 0.0,179.0 acc=20 et=+1m2s3ms]\n");
        assertTrue(f.usable(62004)); assertEquals(62003, f.elapsedMs);
    }
    @Test public void missingOrMalformedLocationCannotBecomeHome() {
        for (String dump : new String[]{"", "gps: null", "passive: Location[gps 1,2 acc=3 et=+1s]", "gps: Location[gps 1,2 acc=??? et=+1s]", "gps: Location[gps 1,2 acc=3 et=?!?]", "gps: Location[gps 1,2 acc=3 et=+1y]"}) {
            try { VehicleLocation.parse(dump); fail(dump); } catch (Exception expected) { }
        }
    }
    @Test public void staleFutureInaccurateAndInvalidCoordinatesAreRejected() {
        assertTrue(new VehicleLocation(35, -78, 150, 1000).usable(61000));
        assertFalse(new VehicleLocation(35, -78, 3, 1000).usable(61001));
        assertFalse(new VehicleLocation(35, -78, 3, 1001).usable(1000));
        assertFalse(new VehicleLocation(35, -78, 151, 1000).usable(1000));
        assertFalse(new VehicleLocation(91, -78, 3, 1000).usable(1000));
        assertFalse(new VehicleLocation(35, Double.NaN, 3, 1000).usable(1000));
        assertFalse(new VehicleLocation(35, -78, Double.POSITIVE_INFINITY, 1000).usable(1000));
    }
    @Test public void supportLocationSummaryExportsOnlyFlags() {
        String dump = "  Enabled Providers:\r\n    gps\r\n    passive\r\n"
            + "  Last Known Locations:\n    gps: Location[gps 45.123456,-75.654321 acc=175 et=+1s alt=123]\n"
            + "    passive: Location[gps 45.123456,-75.654321 acc=175 et=+1s]\n"
            + "    network: Location[network 1.23456,2.34567 extra=private]\n";
        assertEquals("gpsListedEnabled=true\nlastKnownLocationsSection=true\ngpsEntry=gps-location\n"
            + "passiveEntry=gps-location\nfix=parsed\ncoordinateRangeValid=true\n"
            + "accuracyWithinLimit=false\nageWithinLimit=false\n", VehicleLocation.diagnostics(dump, 61001));
    }
    @Test public void supportLocationSummaryDistinguishesMissingAndMalformedFixes() {
        String passiveOnly = "  Enabled Providers:\n    passive\n  Last Known Locations:\n"
            + "    passive: Location[gps 45.1,-75.6 acc=4 et=+1s]\n";
        assertEquals("gpsListedEnabled=false\nlastKnownLocationsSection=true\ngpsEntry=missing\n"
            + "passiveEntry=gps-location\nfix=no-match\n", VehicleLocation.diagnostics(passiveOnly, 1000));
        String malformed = "gps: Location[gps 45.1,-75.6 acc=private et=+1s]\n";
        assertEquals("gpsListedEnabled=unknown\nlastKnownLocationsSection=false\ngpsEntry=gps-location\n"
            + "passiveEntry=missing\nfix=invalid-fields\n", VehicleLocation.diagnostics(malformed, 1000));
    }
    @Test public void theNavigationsPositionCountsWhenFromThisBootAndAMinuteOldAtMost() {
        java.util.Properties p = new java.util.Properties();
        p.setProperty("boot", "b1"); p.setProperty("at", "1000"); p.setProperty("LAT", "45.5"); p.setProperty("LON", "-73.6");
        p.setProperty("TYPE", "1"); p.setProperty("HDOP", "9"); p.setProperty("received", "40"); p.setProperty("keys", "[HDOP, LAT, LON, TYPE]");
        VehicleLocation fix = VehicleLocation.nav(p, "b1", 61000);
        assertEquals(45.5, fix.latitude, 0); assertEquals(-73.6, fix.longitude, 0);
        assertNull(VehicleLocation.nav(p, "b1", 61001));
        assertNull(VehicleLocation.nav(p, "b2", 2000));
        // Before the navigation has a position it can send 0,0.
        p.setProperty("LAT", "0"); p.setProperty("LON", "0"); assertNull(VehicleLocation.nav(p, "b1", 2000));
        p.remove("LAT"); assertNull(VehicleLocation.nav(p, "b1", 2000));
        assertNull(VehicleLocation.nav(new java.util.Properties(), "b1", 2000));
        // The navigation's own error estimate is the accuracy: beyond 150 m it doesn't count.
        p.setProperty("LAT", "45.5"); p.setProperty("LON", "-73.6"); p.setProperty("fEHPE", "0.61");
        assertEquals(0.61, VehicleLocation.nav(p, "b1", 2000).accuracy, 1e-9);
        p.setProperty("fEHPE", "151"); assertNull(VehicleLocation.nav(p, "b1", 2000));
        p.remove("fEHPE");
        // The support log gets its age and quality, never the position.
        p.setProperty("LAT", "45.5"); p.setProperty("LON", "-73.6");
        String report = VehicleLocation.navDiagnostics(p, "b1", 4000);
        assertEquals("navFile=present\nnavSameBoot=true\nnavAgeMs=3000\nnavreceived=40\nnavTYPE=1\nnavHDOP=9\nnavPDOP=missing\nnavfEHPE=missing\n"
            + "navkeys=[HDOP, LAT, LON, TYPE]\nnavUsable=true\n", report);
        assertFalse(report.contains("45.5"));
        assertEquals("navFile=missing\n", VehicleLocation.navDiagnostics(null, "b1", 4000));
    }
    @Test public void onlyTheLastKnownLocationsSectionsGpsEntryCounts() {
        String dump = "  Active Records by Provider:\n    gps:\n      UpdateRecord[gps x]\n"
            + "  Last Known Locations:\n    passive: Location[gps 45.1,-75.6 acc=4 et=+1s]\n  Last Known Locations Coarse Intervals:\n";
        assertTrue(VehicleLocation.diagnostics(dump, 1000).contains("gpsEntry=missing\npassiveEntry=gps-location\n"));
    }
    @Test public void hysteresisHonoursStrictAwayAndInclusiveHomeBoundaries() {
        double mile = ChargeAwayPolicy.MILE_M;
        assertEquals(ChargeAwayPolicy.Zone.HOME, ChargeAwayPolicy.zone(ChargeAwayPolicy.Zone.HOME, 1.5*mile, 0));
        assertEquals(ChargeAwayPolicy.Zone.AWAY, ChargeAwayPolicy.zone(ChargeAwayPolicy.Zone.HOME, 1.5*mile+.01, 0));
        assertEquals(ChargeAwayPolicy.Zone.AWAY, ChargeAwayPolicy.zone(ChargeAwayPolicy.Zone.AWAY, mile+.01, 0));
        assertEquals(ChargeAwayPolicy.Zone.HOME, ChargeAwayPolicy.zone(ChargeAwayPolicy.Zone.AWAY, mile, 0));
        assertEquals(ChargeAwayPolicy.Zone.UNKNOWN, ChargeAwayPolicy.zone(ChargeAwayPolicy.Zone.UNKNOWN, 1.2*mile, 0));
    }
    @Test public void accuracyCircleMustCrossTheBoundary() {
        double mile = ChargeAwayPolicy.MILE_M;
        assertEquals(ChargeAwayPolicy.Zone.HOME, ChargeAwayPolicy.zone(ChargeAwayPolicy.Zone.HOME, 1.5*mile+100, 150));
        assertEquals(ChargeAwayPolicy.Zone.AWAY, ChargeAwayPolicy.zone(ChargeAwayPolicy.Zone.AWAY, mile-100, 150));
        assertEquals(ChargeAwayPolicy.Zone.AWAY, ChargeAwayPolicy.zone(ChargeAwayPolicy.Zone.HOME, 1.5*mile+151, 150));
        assertEquals(ChargeAwayPolicy.Zone.HOME, ChargeAwayPolicy.zone(ChargeAwayPolicy.Zone.AWAY, mile-151, 150));
    }
    @Test public void distanceHandlesZeroPolesAndTheDateLine() {
        assertEquals(0, ChargeAwayPolicy.distance(35, -78, 35, -78), .0001);
        assertEquals(22239, ChargeAwayPolicy.distance(0, 179.9, 0, -179.9), 10);
        assertTrue(ChargeAwayPolicy.distance(90, 0, 89.9, 180) > 11000);
    }
    @Test public void awayChangesOnlyTheMasterModeAndDropsOnlyFeedbackFields() {
        int[] request = ChargeAwayPolicy.request(SCHEDULE, ChargeAwayPolicy.mode(ChargeAwayPolicy.Zone.AWAY, SCHEDULE, -1));
        assertEquals(9, request.length); assertEquals(0, request[8]);
        for (int i=0;i<8;i++) assertEquals(SCHEDULE[i], request[i]);
        assertEquals(3, SCHEDULE[8]);
    }
    @Test public void returnHomeRestoresTheStockChoiceWithoutForcingOffPeakOnly() {
        int[] off = SCHEDULE.clone(); off[8]=0;
        assertEquals(3, ChargeAwayPolicy.mode(ChargeAwayPolicy.Zone.HOME, off, 1));
        assertEquals(2, ChargeAwayPolicy.mode(ChargeAwayPolicy.Zone.HOME, off, 0));
        assertEquals(3, ChargeAwayPolicy.mode(ChargeAwayPolicy.Zone.HOME, SCHEDULE, 0));
        assertEquals(0, ChargeAwayPolicy.mode(ChargeAwayPolicy.Zone.UNKNOWN, off, 1));
    }
    @Test public void unknownModeUnconfiguredTimesAndUnreadablePreferenceNeverEnable() {
        int[] off=SCHEDULE.clone();off[8]=0;
        try { ChargeAwayPolicy.mode(ChargeAwayPolicy.Zone.HOME,off,-1);fail(); } catch(IllegalArgumentException expected) { }
        off[0]=31;
        try { ChargeAwayPolicy.mode(ChargeAwayPolicy.Zone.HOME,off,1);fail(); } catch(IllegalArgumentException expected) { }
        assertEquals(0,ChargeAwayPolicy.mode(ChargeAwayPolicy.Zone.AWAY,off,-1));
        off[8]=255;
        try { ChargeAwayPolicy.validate(off);fail(); } catch(IllegalArgumentException expected) { }
        try { ChargeAwayPolicy.validate(new int[9]);fail(); } catch(IllegalArgumentException expected) { }
    }
    @Test public void homeCoordinatesAreValidatedAndBothParticipateInConfigChanges() {
        Config c=new Config(new Properties()), old=new Config(new Properties());
        c.set("homeLat","35.1");
        try {c.validateHome();fail();}catch(IllegalArgumentException expected) { }
        c.set("homeLon","-78.2");c.validateHome();assertTrue(c.hasHome());assertFalse(c.sameSettings(old));
        old.set("homeLat","35.1");old.set("homeLon","-78.2");assertTrue(c.sameSettings(old));
        for(String value:new String[]{"NaN","Infinity","-Infinity","181"}) {
            try{c.set("homeLon",value);fail(value);}catch(IllegalArgumentException expected) { }
        }
        c.set("projection","true");c.set("chargeaway","true");assertFalse(c.staticChanged(old));assertFalse(c.dstChanged(old));
    }
    @Test public void clearingHomeLeavesNoHome() {
        Config c=new Config(new Properties());
        c.set("homeLat","35.1");c.set("homeLon","-78.2");c.set("chargeaway","true");
        c.set("homeLat","");c.set("homeLon","");c.validateHome();
        assertFalse(c.hasHome());assertTrue(c.enabled("chargeaway"));
    }
    @Test public void projectionOpensOncePerConnectionAndUnknownDoesNotReopen() {
        ProjectionPolicy p=new ProjectionPolicy(0);
        assertEquals(1,p.observe(1));assertEquals(0,p.observe(1));assertEquals(0,p.observe(null));assertEquals(0,p.observe(1));
        assertEquals(0,p.observe(0));assertEquals(1,p.observe(1));assertEquals(2,p.observe(2));
    }
    @Test public void projectionRestartAndSimultaneousNoticesCannotStealFocusRepeatedly() {
        ProjectionPolicy p=new ProjectionPolicy(0);assertEquals(1,p.observe(3));assertEquals(0,p.observe(3));
        ProjectionPolicy restarted=new ProjectionPolicy(p.seen());assertEquals(0,restarted.observe(3));
        assertEquals(0,restarted.observe(255));assertEquals(0,restarted.observe(3));
        restarted.observe(0);assertEquals(2,restarted.observe(2));
    }
    @Test public void projectionReopensASessionThatSurvivedTheCarBeingOff() {
        ProjectionPolicy p=new ProjectionPolicy(0);assertEquals(2,p.observe(2));assertEquals(0,p.observe(2));
        p.newDrive();assertEquals(2,p.observe(2));assertEquals(0,p.observe(2));
        p.newDrive();assertEquals(0,p.observe(0));assertEquals(1,p.observe(1));
    }
}
