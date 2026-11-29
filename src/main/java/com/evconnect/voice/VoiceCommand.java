package com.evconnect.voice;

/** What the user asked for. Null fields mean "not mentioned". */
public class VoiceCommand {
    public enum Intent { SEARCH, BOOK, CONFIRM, DENY, NAVIGATE, MY_BOOKINGS, CANCEL_BOOKING, EMERGENCY, HELP, UNKNOWN }

    public Intent intent = Intent.UNKNOWN;
    public Double radiusKm;
    public Double maxPrice;
    public String connector;
    public String kind;          // PUBLIC or PRIVATE
    public boolean fastOnly;
    public boolean availableOnly;
    public String sort;          // DISTANCE or PRICE
    public boolean nearestOne;
    public Integer ordinal;      // "the second one" = 2
    public Integer durationMin;
    public Integer hour;         // 0-23
    public int minute;
    public boolean tomorrow;
    public String placeName;
    public Double placeLat;
    public Double placeLng;
}
