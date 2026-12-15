package poly.asmjav203.model;

import java.util.List;

/** JSON payload listing occupied and past time slots for a consultant on a given date. */
public record OccupiedSlotsResponse(List<String> occupied, List<String> past, List<String> unavailable) {
}
