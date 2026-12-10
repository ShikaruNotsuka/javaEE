package uy.cargauy.ejb;

import java.util.List;

public final class TripStatus {
	
    public static final String ASSIGNED = "ASSIGNED";
    public static final String IN_PROGRESS = "IN_PROGRESS";
    public static final String FINISHED = "FINISHED";
    
    public static final String EVENT_TRIP_START = "TRIP_START";
    public static final String EVENT_TRIP_END = "TRIP_END";

    private TripStatus() {}
    
    public static String from(List<String> events) {
    	String status = ASSIGNED;
        	for (String event : events) {
        		if (EVENT_TRIP_START.equals(event)) {
                    status = IN_PROGRESS;
                } else if (EVENT_TRIP_END.equals(event)) {
                    status = FINISHED;
                }
            }
            return status;
    }

    public static boolean isActive(String status) {
    	return !FINISHED.equals(status);
    }
}